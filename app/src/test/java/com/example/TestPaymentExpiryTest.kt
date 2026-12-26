package com.example

import com.example.data.PaymentRecord
import com.example.data.TestPaymentCleanup
import com.example.ui.receipt.ReceiptUiState
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TestPaymentExpiryTest {

  @Test
  fun testTransactionDetection_matchesOnlyTestPrefixOrRoshandemoOrFlag() {
    assertTrue(TestPaymentCleanup.isTestTransaction(trackId = "TEST/12345", userId = "cust1"))
    assertTrue(TestPaymentCleanup.isTestTransaction(trackId = "test/99999", userId = ""))
    assertTrue(TestPaymentCleanup.isTestTransaction(trackId = "", userId = "roshandemo"))
    assertTrue(TestPaymentCleanup.isTestTransaction(trackId = "", userId = "RoshanDemo"))
    assertTrue(TestPaymentCleanup.isTestTransaction(trackId = "RENEW/10001", isTestPaymentFlag = true))

    // Real customer payments MUST NEVER be tagged as test payments
    assertFalse(TestPaymentCleanup.isTestTransaction(trackId = "NEW/55443", userId = "rohan_kalyan"))
    assertFalse(TestPaymentCleanup.isTestTransaction(trackId = "RENEW/88776", userId = "ocf_user_12"))
  }

  @Test
  fun testPayment_expiresStrictlyAt12Hours_andRealPaymentsNeverExpire() {
    val now = 1_766_700_000_000L
    val twelveHours = 12L * 60L * 60L * 1000L
    val expiresAt = TestPaymentCleanup.computeExpiresAtMillis(now)
    assertEquals(now + twelveHours, expiresAt)

    val activeTest =
      PaymentRecord(
        id = "test_active",
        trackId = "TEST/10001",
        userId = "roshandemo",
        amount = 10.0,
        isTestPayment = true,
        expiresAt = expiresAt,
        paidAt = Timestamp(Date(now)),
      )
    assertTrue(activeTest.isStrictTestTransaction)
    assertFalse(activeTest.isExpiredTestPayment(now + twelveHours - 1_000L))
    assertTrue(activeTest.isExpiredTestPayment(now + twelveHours))

    val realRenewal =
      PaymentRecord(
        id = "real_renew",
        trackId = "RENEW/20002",
        userId = "amit_ocf",
        amount = 599.0,
        paidAt = Timestamp(Date(now - 30L * 24L * 60L * 60L * 1000L)),
      )
    assertFalse(realRenewal.isStrictTestTransaction)
    assertFalse(realRenewal.isExpiredTestPayment(now))

    val realNewBooking =
      PaymentRecord(
        id = "real_new",
        trackId = "NEW/30003",
        userId = "priya_ocf",
        amount = 300.0,
        paidAt = Timestamp(Date(now - 10L * 24L * 60L * 60L * 1000L)),
      )
    assertFalse(realNewBooking.isStrictTestTransaction)
    assertFalse(realNewBooking.isExpiredTestPayment(now))
  }

  @Test
  fun receiptUiState_filteredBillsHidesExpiredTestPaymentsAndKeepsActiveOnes() {
    val now = System.currentTimeMillis()
    val thirteenHoursAgo = now - (13L * 60L * 60L * 1000L)
    val oneHourAgo = now - (1L * 60L * 60L * 1000L)

    val staleTest =
      PaymentRecord(
        id = "stale_test",
        trackId = "TEST/11111",
        userId = "roshandemo",
        amount = 10.0,
        isTestPayment = true,
        expiresAt = thirteenHoursAgo + TestPaymentCleanup.TEST_PAYMENT_TTL_MS,
        paidAt = Timestamp(Date(thirteenHoursAgo)),
      )
    val activeTest =
      PaymentRecord(
        id = "active_test",
        trackId = "TEST/22222",
        userId = "roshandemo",
        amount = 10.0,
        isTestPayment = true,
        expiresAt = oneHourAgo + TestPaymentCleanup.TEST_PAYMENT_TTL_MS,
        paidAt = Timestamp(Date(oneHourAgo)),
      )
    val realBill =
      PaymentRecord(
        id = "real_1",
        trackId = "RENEW/44556",
        userId = "rohan_ocf",
        amount = 599.0,
        paidAt = Timestamp(Date(thirteenHoursAgo)),
      )

    val uiState = ReceiptUiState(bills = listOf(staleTest, activeTest, realBill))
    val visibleIds = uiState.filteredBills.map { it.id }

    assertFalse("stale_test" in visibleIds)
    assertTrue("active_test" in visibleIds)
    assertTrue("real_1" in visibleIds)
    assertEquals("⏱ Auto-deletes in 12h", TestPaymentCleanup.AUTO_DELETE_BADGE_LABEL)
  }
}
