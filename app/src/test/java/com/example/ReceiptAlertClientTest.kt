package com.example

import com.example.data.BookingConfirmation
import com.example.data.OneClickLinks
import com.example.data.PaymentRecord
import com.example.payment.ReceiptAlertClient
import com.example.payment.toPaymentRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiptAlertClientTest {

  @Test
  fun buildInvoiceUrl_encodesInvoiceIdForWebsiteViewer() {
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/?invoiceId=OCF-INV-20261225-123456",
      ReceiptAlertClient.buildInvoiceUrl(" OCF-INV-20261225-123456 "),
    )
    assertEquals(
      OneClickLinks.WEBSITE_URL,
      ReceiptAlertClient.buildInvoiceUrl("   "),
    )
  }

  @Test
  fun buildReceiptAlertPayload_includesAllRequiredFieldsAndPhonePrefix() {
    val payment =
      PaymentRecord(
        id = "pay_1",
        txnId = "OCF-PL-998877",
        trackId = "RENEW/45123",
        invoiceNo = "OCF-INV-20261225-654321",
        customerName = "Rohan Sharma",
        userId = "rohan102",
        mobile = "+91 9876543210",
        email = "rohan@example.com",
        planName = "200 Mbps Unlimited",
        amount = 499.0,
        paymentMode = "PayU UPI",
        utr = "UTR9876543210",
        status = "SUCCESS",
      )

    val json = ReceiptAlertClient.buildReceiptAlertPayload(payment, eventType = "PAYMENT_PAID")

    assertEquals("OCF-INV-20261225-654321", json.getString("invoiceNo"))
    assertEquals("OCF-INV-20261225-654321", json.getString("invoiceId"))
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/?invoiceId=OCF-INV-20261225-654321",
      json.getString("invoiceUrl"),
    )
    assertEquals("OCF-PL-998877", json.getString("txnId"))
    assertEquals("RENEW/45123", json.getString("trackId"))
    assertEquals("UTR9876543210", json.getString("utr"))
    assertEquals("Rohan Sharma", json.getString("customerName"))
    assertEquals("rohan102", json.getString("userId"))
    assertEquals("9876543210", json.getString("mobile"))
    assertEquals("919876543210", json.getString("phone"))
    assertEquals("PAID", json.getString("status"))
    assertEquals("PAYMENT_PAID", json.getString("eventType"))
    assertEquals("android_customer", json.getString("source"))
  }

  @Test
  fun buildWhatsAppReceiptMessage_includesInvoiceLinkUtrAndCorporateHeader() {
    val payment =
      PaymentRecord(
        id = "pay_2",
        txnId = "OCF-TXN-7788",
        trackId = "NEW/11223",
        invoiceNo = "OCF-INV-20261225-112233",
        customerName = "Aarti Patil",
        userId = "aarti_fiber",
        planName = "100 Mbps Unlimited",
        amount = 400.0,
        paymentMode = "Razorpay",
        utr = "412345678901",
        status = "PAID",
      )

    val message = ReceiptAlertClient.buildWhatsAppReceiptMessage(payment)

    assertTrue(message.contains("ONECLICK INTERNET BROADBAND SERVICES"))
    assertTrue(message.contains("OCF-INV-20261225-112233"))
    assertTrue(message.contains("412345678901"))
    assertTrue(
      message.contains(
        "https://oneclickinternetbroadbandservices.com/?invoiceId=OCF-INV-20261225-112233"
      )
    )
  }

  @Test
  fun bookingConfirmationToPaymentRecord_preservesTrackingInvoiceAndUtr() {
    val confirmation =
      BookingConfirmation(
        bookingId = "OCF-BK-9901",
        leadId = "lead_1",
        txnId = "OCF-NEW-123456",
        fullName = "Suresh Kadam",
        mobile = "9820011223",
        whatsapp = "9820011223",
        email = "suresh@example.com",
        area = "Kolsewadi",
        building = "Lavkush Building",
        flatNo = "A-404",
        pin = "421306",
        amount = 300,
        status = "PAID",
        googleMapsUrl = null,
        documentType = "Aadhaar Card",
        documentUrl = "Show at Installation",
        checkoutUrlLaunched = null,
        checkoutError = null,
        trackId = "NEW/55667",
        invoiceNo = "OCF-INV-20261225-556677",
        utr = "BANKUTR889900",
        paymentMethod = "PayU UPI",
      )

    val record = confirmation.toPaymentRecord()

    assertEquals("OCF-BK-9901", record.id)
    assertEquals("NEW/55667", record.displayTrackId)
    assertEquals("OCF-INV-20261225-556677", record.displayInvoiceNo)
    assertEquals("BANKUTR889900", record.displayUtr)
    assertEquals(300.0, record.amount, 0.01)
    assertEquals("PAID", record.displayStatusLabel)
  }
}
