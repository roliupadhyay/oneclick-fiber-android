package com.example

import com.example.data.PaymentRecord
import com.example.payment.ReceiptAlertClient
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CompactPaymentReceiptTest {

  private fun samplePayment() =
    PaymentRecord(
      id = "pay_sample_1",
      invoiceNo = "OCF-INV-20261226-445566",
      trackId = "RENEW/44556",
      customerName = "Rohan Sharma",
      userId = "rohan_ocf",
      mobile = "9876543210",
      email = "rohan@example.com",
      planName = "100 Mbps Unlimited (30 Days)",
      amount = 599.0,
      utr = "pay_RzpUtr998877",
      paymentMode = "Razorpay (UPI)",
      status = "Paid",
    )

  @Test
  fun buildCompanyWhatsAppUrl_targets917208749934WithAllRequiredFields() {
    val payment = samplePayment()
    val url = ReceiptAlertClient.buildCompanyWhatsAppUrl(payment)

    assertTrue(url.startsWith("https://wa.me/917208749934?text="))
    val decoded = URLDecoder.decode(url.substringAfter("?text="), Charsets.UTF_8.name())
    assertTrue(decoded.contains("Rohan Sharma"))
    assertTrue(decoded.contains("rohan_ocf"))
    assertTrue(decoded.contains("9876543210"))
    assertTrue(decoded.contains("100 Mbps Unlimited"))
    assertTrue(decoded.contains("599"))
    assertTrue(decoded.contains("OCF-INV-20261226-445566"))
    assertTrue(decoded.contains("pay_RzpUtr998877"))
  }

  @Test
  fun buildReceiptAlertPayload_includesCompanyPhoneAndCustomerPhone() {
    val payment = samplePayment()
    val payload = ReceiptAlertClient.buildReceiptAlertPayload(payment)

    assertEquals("917208749934", payload.getString("companyPhone"))
    assertEquals("917208749934", payload.getString("adminPhone"))
    assertEquals("919876543210", payload.getString("phone"))
    assertEquals("OCF-INV-20261226-445566", payload.getString("invoiceNo"))
    assertEquals("pay_RzpUtr998877", payload.getString("utr"))
  }
}
