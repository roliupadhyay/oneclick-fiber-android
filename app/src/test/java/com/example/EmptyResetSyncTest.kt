package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountSummary
import com.example.data.PlanHealthStatus
import com.example.widget.ExpiryWidgetStorage
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EmptyResetSyncTest {

  @Test
  fun expiryWidgetStorage_clearsCachedPlanImmediatelyOnEmptySummary() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "9876543210",
        token = "test_token",
        customerId = "rohan_ocf",
        sessionId = "sess_1",
      )

    ExpiryWidgetStorage.syncFromSessionAndSummary(
      context = context,
      session = session,
      summary =
        CustomerAccountSummary(
          userId = "rohan_ocf",
          activePlanName = "100 Mbps Unlimited",
          speedMbps = 100,
          expiryDate = Date(System.currentTimeMillis() + 86_400_000L * 10),
          daysRemaining = 10,
          status = PlanHealthStatus.ACTIVE,
        ),
    )
    assertEquals("100 Mbps Unlimited", ExpiryWidgetStorage.load(context).planName)

    // Simulate global reset where customers & payments are wiped to 0
    ExpiryWidgetStorage.syncFromSessionAndSummary(
      context = context,
      session = session,
      summary = CustomerAccountSummary(status = PlanHealthStatus.NONE),
    )
    val cleared = ExpiryWidgetStorage.load(context)
    assertEquals("", cleared.planName)
    assertEquals(0, cleared.speedMbps)
    assertNull(cleared.expiryDateMillis)
    assertNull(cleared.storedDaysRemaining)
  }
}
