package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.auth.FirebasePhoneDispatchResult
import com.example.auth.FoundCustomerRecord
import com.example.auth.HttpStatusException
import com.example.auth.OtpAuthClient
import com.example.auth.OtpAuthProviderMode
import com.example.auth.OtpChannel
import com.example.ui.auth.CustomerLoginMode
import com.example.ui.auth.CustomerLoginViewModel
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OtpFallbackAndStartupHardeningTest {

  @After
  fun tearDown() {
    OtpAuthClient.clearPendingState()
  }

  @Test
  fun normalizeIndianPhoneE164_handlesAllValidFormatsAndRejectsInvalid() {
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("9876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("09876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("919876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("00919876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("+91 98765-43210"))
    assertEquals("+917208749934", OtpAuthClient.normalizeIndianPhoneE164(" +91-72087 49934 "))

    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164(""))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("12345"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("5551234567"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("987654321099"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("user_id_abc"))
  }

  @Test
  fun loginViewModel_pastingPlus91NumberStripsPrefixCleanly() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val vm = CustomerLoginViewModel(app)
    vm.selectLoginMode(CustomerLoginMode.MOBILE)
    vm.onIdentifierChange("+91 98765-43210")
    assertEquals("9876543210", vm.uiState.value.identifier)

    vm.onIdentifierChange("09876543210")
    assertEquals("9876543210", vm.uiState.value.identifier)
  }

  @Test
  fun sendOtp_fallsBackToBackendEndpointWhenFirebasePhoneAuthFails() = runTest {
    val postedCalls = mutableListOf<Pair<String, JSONObject>>()
    val customer =
      FoundCustomerRecord(
        userId = "dinesh_click",
        customerName = "Dinesh Kumar",
        mobile = "09876543210",
        email = "dinesh@example.com",
      )

    val result =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.SMS,
        cleanIdentifier = "9876543210",
        customer = customer,
        firebaseDispatcher = { phoneE164 ->
          assertEquals("+919876543210", phoneE164)
          FirebasePhoneDispatchResult.Failed("ERROR_APP_NOT_AUTHORIZED on sideloaded APK")
        },
        postJsonFn = { url, body ->
          postedCalls.add(url to body)
          Result.success(
            JSONObject()
              .put("success", true)
              .put("sessionId", "bk_sess_42")
              .put("message", "OTP sent via backup SMS gateway.")
          )
        },
        persistLegacyOtpSession = { _, _, _ -> false },
      )

    assertTrue(result.isSuccess)
    val sent = result.getOrThrow()
    assertEquals(OtpAuthProviderMode.BACKEND_FALLBACK, sent.providerMode)
    assertEquals("bk_sess_42", sent.requestId)
    assertEquals("OTP sent via backup SMS gateway.", sent.message)
    assertEquals(1, postedCalls.size)
    assertEquals(OtpAuthClient.BACKEND_SEND_OTP_ENDPOINT, postedCalls[0].first)
    assertEquals("+919876543210", postedCalls[0].second.getString("phone"))
    assertEquals("+919876543210", postedCalls[0].second.getString("phoneE164"))
    assertEquals("9876543210", postedCalls[0].second.getString("mobile"))
  }

  @Test
  fun sendOtp_usesFirebasePhoneAuthDirectlyWithoutDuplicateBackendCall() = runTest {
    val postedCalls = mutableListOf<String>()
    val customer =
      FoundCustomerRecord(
        userId = "amit_click",
        customerName = "Amit Sharma",
        mobile = "9876543210",
        email = "amit@example.com",
      )

    val result =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.SMS,
        cleanIdentifier = "9876543210",
        customer = customer,
        firebaseDispatcher = { phoneE164 ->
          assertEquals("+919876543210", phoneE164)
          FirebasePhoneDispatchResult.CodeSent("fb_ver_123")
        },
        postJsonFn = { url, _ ->
          postedCalls.add(url)
          Result.success(JSONObject())
        },
        persistLegacyOtpSession = { _, _, _ -> true },
      )

    assertTrue(result.isSuccess)
    assertEquals(OtpAuthProviderMode.FIREBASE_PHONE_AUTH, result.getOrThrow().providerMode)
    assertEquals("fb_ver_123", OtpAuthClient.lastVerificationId)
    assertTrue("Should not send duplicate backend OTP when Firebase succeeded", postedCalls.isEmpty())
  }

  @Test
  fun verifyOtp_callsBackendVerifyEndpointAndRejectsExplicit401WithoutBypass() = runTest {
    OtpAuthClient.lastNormalizedPhoneE164 = "+919876543210"
    OtpAuthClient.lastBackendSessionId = "bk_sess_99"
    val postedUrls = mutableListOf<String>()
    var capturedToken = ""

    val successResult =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.SMS,
        rawIdentifier = "9876543210",
        otp = "654321",
        requestId = "bk_sess_99",
        verifyFirebaseCredential = { _, _ -> Result.failure(IllegalStateException("unused")) },
        postJsonFn = { url, body ->
          postedUrls.add(url)
          assertEquals("+919876543210", body.getString("phone"))
          assertEquals("bk_sess_99", body.getString("sessionId"))
          Result.success(
            JSONObject()
              .put("verified", true)
              .put("userId", "dinesh_click")
              .put("customToken", "ct_firebase_demo")
              .put("token", "srv_tok_1")
          )
        },
        verifyLegacyFirestoreOtp = { _, _ -> Result.success("should_not_be_called") },
        onBackendCustomToken = { capturedToken = it },
      )

    assertTrue(successResult.isSuccess)
    assertEquals(listOf(OtpAuthClient.BACKEND_VERIFY_OTP_ENDPOINT), postedUrls)
    assertEquals("dinesh_click", successResult.getOrThrow().customerId)
    assertEquals("ct_firebase_demo", capturedToken)

    // Explicit HTTP 401 must never fall back to Firestore otp_sessions
    var legacyTouched = false
    val rejectedResult =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.SMS,
        rawIdentifier = "9876543210",
        otp = "000000",
        requestId = "bk_sess_99",
        verifyFirebaseCredential = { _, _ -> Result.failure(IllegalStateException("unused")) },
        postJsonFn = { _, _ ->
          Result.failure(HttpStatusException(401, "Invalid OTP code."))
        },
        verifyLegacyFirestoreOtp = { _, _ ->
          legacyTouched = true
          Result.success("should_never_bypass")
        },
      )

    assertTrue(rejectedResult.isFailure)
    assertFalse("Explicit 401 rejection must not hit legacy Firestore fallback", legacyTouched)
  }

  @Test
  fun sendOtp_fallsBackToLegacyRouteWhenBackendEndpointReturns404() = runTest {
    val calledUrls = mutableListOf<String>()
    val customer =
      FoundCustomerRecord(
        userId = "legacy_user",
        customerName = "Legacy Customer",
        mobile = "9876543210",
        email = "legacy@example.com",
      )

    val result =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.SMS,
        cleanIdentifier = "9876543210",
        customer = customer,
        firebaseDispatcher = { FirebasePhoneDispatchResult.Failed("Play Integrity failed") },
        postJsonFn = { url, _ ->
          calledUrls.add(url)
          if (url == OtpAuthClient.BACKEND_SEND_OTP_ENDPOINT) {
            Result.failure(HttpStatusException(404, "Not found"))
          } else {
            Result.success(JSONObject().put("success", true).put("message", "Legacy OTP sent."))
          }
        },
        persistLegacyOtpSession = { _, phoneE164, _ ->
          assertEquals("+919876543210", phoneE164)
          true
        },
      )

    assertTrue(result.isSuccess)
    assertEquals(OtpAuthProviderMode.LEGACY_SERVER, result.getOrThrow().providerMode)
    assertEquals(2, calledUrls.size)
    assertEquals(OtpAuthClient.BACKEND_SEND_OTP_ENDPOINT, calledUrls[0])
    assertTrue(calledUrls[1].endsWith("/api/customer-otp"))
  }
}
