package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.auth.SingleDeviceSessionManager
import com.example.auth.SingleDeviceSessionManager.RemoteSessionEntry
import com.example.auth.VerifiedCustomerSession
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class SingleDeviceSessionTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    SessionStorage.clear(context)
  }

  @After
  fun tearDown() {
    SessionStorage.clear(context)
  }

  @Test
  fun generateNewSessionId_returnsUniqueValidUuids() {
    val first = SessionStorage.generateNewSessionId()
    val second = SessionStorage.generateNewSessionId()

    assertNotEquals(first, second)
    assertEquals(first, UUID.fromString(first).toString())
    assertEquals(second, UUID.fromString(second).toString())
  }

  @Test
  fun sessionStorage_persistsAndClearsSessionIdPrivately() {
    val sessionId = SessionStorage.generateNewSessionId()
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "ocf_user_101",
        token = "tok_live_abc",
        sessionId = sessionId,
      )

    SessionStorage.save(context, session)
    val loaded = SessionStorage.load(context)

    assertNotNull(loaded)
    assertEquals(OtpChannel.WHATSAPP, loaded?.channel)
    assertEquals("9876543210", loaded?.identifier)
    assertEquals("ocf_user_101", loaded?.customerId)
    assertEquals("tok_live_abc", loaded?.token)
    assertEquals(sessionId, loaded?.sessionId)
    assertEquals(sessionId, SessionStorage.getSessionId(context))

    SessionStorage.clear(context)
    assertNull(SessionStorage.load(context))
    assertNull(SessionStorage.getSessionId(context))
  }

  @Test
  fun sessionStorage_loadsLegacyPlaintextJsonWithoutSessionId() {
    val prefs = context.getSharedPreferences(SessionStorage.PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit()
      .putString(
        "verified_session_json",
        """{"channel":"sms","identifier":"9876500000","customerId":"legacy_42"}""",
      )
      .commit()

    val loaded = SessionStorage.load(context)
    assertNotNull(loaded)
    assertEquals("legacy_42", loaded?.customerId)
    assertEquals("", loaded?.sessionId)

    val (upgraded, wasGenerated) = SingleDeviceSessionManager.ensureSessionWithId(loaded!!)
    assertTrue(wasGenerated)
    assertTrue(upgraded.sessionId.isNotBlank())

    val (kept, wasGeneratedAgain) = SingleDeviceSessionManager.ensureSessionWithId(upgraded)
    assertFalse(wasGeneratedAgain)
    assertEquals(upgraded.sessionId, kept.sessionId)
  }

  @Test
  fun isRemoteSessionConflict_onlyTriggersOnNonBlankMismatch() {
    assertFalse(SingleDeviceSessionManager.isRemoteSessionConflict("uuid-1", "uuid-1"))
    assertFalse(SingleDeviceSessionManager.isRemoteSessionConflict("uuid-1", null))
    assertFalse(SingleDeviceSessionManager.isRemoteSessionConflict("uuid-1", ""))
    assertFalse(SingleDeviceSessionManager.isRemoteSessionConflict("uuid-1", "   "))
    assertFalse(SingleDeviceSessionManager.isRemoteSessionConflict("", "uuid-2"))

    assertTrue(SingleDeviceSessionManager.isRemoteSessionConflict("uuid-old", "uuid-new"))
    assertTrue(SingleDeviceSessionManager.isRemoteSessionConflict(" uuid-old ", "uuid-new"))
  }

  @Test
  fun pickAuthoritativeRemoteSessionId_prefersLatestTimestampThenDirectDoc() {
    val entries =
      listOf(
        RemoteSessionEntry(
          docId = "old_booking_doc",
          sessionId = "session-old",
          updatedAtMillis = 1_000L,
          isDirectUserIdDoc = false,
        ),
        RemoteSessionEntry(
          docId = "ocf_user_101",
          sessionId = "session-direct-newer",
          updatedAtMillis = 2_000L,
          isDirectUserIdDoc = true,
        ),
        RemoteSessionEntry(
          docId = "alt_doc",
          sessionId = "session-alt-same-time",
          updatedAtMillis = 2_000L,
          isDirectUserIdDoc = false,
        ),
      )

    assertEquals(
      "session-direct-newer",
      SingleDeviceSessionManager.pickAuthoritativeRemoteSessionId(entries),
    )

    val withEvenNewer =
      entries +
        RemoteSessionEntry(
          docId = "alt_doc_latest",
          sessionId = "session-newest",
          updatedAtMillis = 3_000L,
          isDirectUserIdDoc = false,
        )

    assertEquals(
      "session-newest",
      SingleDeviceSessionManager.pickAuthoritativeRemoteSessionId(withEvenNewer),
    )
  }

  @Test
  fun sessionStorage_writesExplicitUserIdMobileAndTokenFields() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "+91 98765 43210",
        customerId = "OCF_777",
        token = "ocf_tok_uuid_123",
        sessionId = SessionStorage.generateNewSessionId(),
      )
    SessionStorage.save(context, session)

    val prefs = context.getSharedPreferences(SessionStorage.PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString("verified_session_json", null)
    assertNotNull(raw)
    // In JVM Robolectric (no hardware Keystore) payload falls back to plaintext JSON in MODE_PRIVATE prefs.
    if (raw != null && !raw.startsWith("enc_v1:")) {
      val json = org.json.JSONObject(raw)
      assertEquals("OCF_777", json.optString("userId"))
      assertEquals("9876543210", json.optString("mobile"))
      assertEquals("ocf_tok_uuid_123", json.optString("token"))
    }
    val loaded = SessionStorage.load(context)
    assertEquals("OCF_777", loaded?.customerId)
    assertEquals("ocf_tok_uuid_123", loaded?.token)
  }

  @Test
  fun documentBelongsToSession_strictlyIsolatesOtherCustomersRecords() {
    val phoneSession =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_1001",
        token = "tok_1",
      )
    val emailSession =
      VerifiedCustomerSession(
        channel = OtpChannel.EMAIL,
        identifier = "owner@example.com",
        customerId = "OCF_2002",
        token = "tok_2",
      )

    assertTrue(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("userId" to "OCF_1001", "mobile" to "9000000000"),
        phoneSession,
      ),
    )
    assertTrue(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("user_id" to "ocf_1001"),
        phoneSession,
      ),
    )
    assertTrue(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("mobile" to "+91 9876543210"),
        phoneSession,
      ),
    )
    assertFalse(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("userId" to "OCF_OTHER", "mobile" to "9123456789", "email" to "other@example.com"),
        phoneSession,
      ),
    )
    assertFalse(
      com.example.data.BookingRepository.documentBelongsToSession(null, phoneSession),
    )

    assertTrue(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("email" to "Owner@Example.com"),
        emailSession,
      ),
    )
    assertFalse(
      com.example.data.BookingRepository.documentBelongsToSession(
        mapOf("email" to "someoneelse@example.com", "userId" to "OCF_9999"),
        emailSession,
      ),
    )
  }
}
