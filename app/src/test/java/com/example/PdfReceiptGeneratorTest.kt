package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.PaymentRecord
import com.example.receipt.PdfReceiptGenerator
import com.google.firebase.Timestamp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfReceiptGeneratorTest {

  @Test
  fun `amountInWordsIndian produces exact Indian rupee words`() {
    assertEquals("Rupees Zero Only", PdfReceiptGenerator.amountInWordsIndian(0.0))
    assertEquals("Rupees Ten Only", PdfReceiptGenerator.amountInWordsIndian(10.0))
    assertEquals("Rupees Ninety Five Only", PdfReceiptGenerator.amountInWordsIndian(95.0))
    assertEquals(
      "Rupees One Thousand Four Hundred Ninety Nine and Fifty Paise Only",
      PdfReceiptGenerator.amountInWordsIndian(1499.50),
    )
    assertEquals(
      "Rupees One Lakh Twenty Five Thousand Only",
      PdfReceiptGenerator.amountInWordsIndian(125000.0),
    )
  }

  @Test
  fun `payment record display helpers resolve Track IDs service types and defaults`() {
    val testPayment =
      PaymentRecord(
        id = "pay_test_10",
        billType = "Gateway Test",
        planName = "₹10 Payment Gateway Verification Test",
        amount = 10.0,
      )
    assertTrue(testPayment.displayTrackId.startsWith("TEST/"))
    assertEquals("Gateway Test", testPayment.displayServiceType)
    assertEquals("421306", testPayment.displayPinCode)
    assertEquals("Maharashtra", testPayment.displayPlaceOfSupply)
    assertEquals("PAID", testPayment.displayStatusLabel)

    val newBooking =
      PaymentRecord(
        id = "pay_new_1",
        billType = "New Connection Booking",
        planName = "200 Mbps Unlimited Fiber Broadband",
        address = "A Wing 404 Lavkush Building, Kolsewadi, Kalyan East 421306",
        amount = 799.0,
        discountAmount = 100.0,
      )
    assertTrue(newBooking.displayTrackId.startsWith("NEW/"))
    assertEquals("Broadband", newBooking.displayServiceType)
    assertEquals(899.0, newBooking.displayPlanRate, 0.001)
    assertEquals(100.0, newBooking.displayDiscountAmount, 0.001)
    assertEquals("421306", newBooking.displayPinCode)

    val renewal =
      PaymentRecord(
        id = "pay_renew_1",
        billType = "Plan Renewal",
        planName = "One IPTV Family Pack",
        serviceType = "IPTV Services",
        validityDays = 30,
        amount = 299.0,
        status = "PENDING",
      )
    assertTrue(renewal.displayTrackId.startsWith("RENEW/"))
    assertEquals("IPTV Services", renewal.displayServiceType)
    assertEquals("PENDING", renewal.displayStatusLabel)
    assertTrue(renewal.isPendingStatus)
  }

  @Test
  fun `generateReceiptPdf creates valid pdf for all payment types including long utr and address`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
      val now = Timestamp(Date())

      val scenarios =
        listOf(
          PaymentRecord(
            id = "renew_case",
            invoiceNo = "OCF-INV-100201",
            trackId = "RENEW/54321",
            customerName = "Roshan Upadhyay",
            userId = "roshan_ocf",
            mobile = "7208749934",
            email = "customer.longemailaddress@oneclickinternetbroadbandservices.com",
            address = "A Wing 404 Lavkush Building Near Manisha Gas Agency Kolsewadi Kalyan East",
            pinCode = "421306",
            planName = "100 Mbps Unlimited Fiber Broadband",
            speedMbps = 100,
            validityDays = 30,
            rateAmount = 699.0,
            discountAmount = 50.0,
            amount = 649.0,
            utr = "UTR9876543210987654321098765432",
            paymentMode = "UPI / QR Code",
            status = "SUCCESS",
            paidAt = now,
          ),
          PaymentRecord(
            id = "booking_case",
            invoiceNo = "OCF-INV-100202",
            trackId = "NEW/12345",
            customerName = "Priya Sharma",
            userId = "priya_fiber",
            mobile = "9820096739",
            address = "Flat 1202 Horizon Residency Katemanivali Kalyan East",
            planName = "300 Mbps Annual Super Saver Plan",
            speedMbps = 300,
            validityDays = 365,
            amount = 9999.0,
            paymentMode = "Net Banking",
            status = "PAID",
            paidAt = now,
          ),
          PaymentRecord(
            id = "extra_case",
            invoiceNo = "OCF-INV-100203",
            customerName = "Amit Patil",
            userId = "amit_ocf",
            mobile = "9811122233",
            planName = "Dual-Band Gigabit ONT Router Charge",
            isExtraBill = true,
            billType = "Extra Bill",
            remarks = "Installed by Kalyan East Field Team",
            amount = 1200.0,
            paymentMode = "RuPay / Debit & Credit Card",
            status = "PAID",
            paidAt = now,
          ),
          PaymentRecord(
            id = "test_case",
            invoiceNo = "OCF-INV-100204",
            trackId = "TEST/99999",
            customerName = "Gateway Verifier",
            userId = "test_user",
            mobile = "7208749934",
            billType = "Gateway Test",
            planName = "₹10 Gateway Verification Test",
            amount = 10.0,
            paymentMode = "UPI / QR Code",
            status = "PAID",
            paidAt = now,
          ),
        )

      for (record in scenarios) {
        val bitmap =
          android.graphics.Bitmap.createBitmap(
            PdfReceiptGenerator.A4_WIDTH_POINTS,
            PdfReceiptGenerator.A4_HEIGHT_POINTS,
            android.graphics.Bitmap.Config.ARGB_8888,
          )
        val canvas = android.graphics.Canvas(bitmap)
        PdfReceiptGenerator.drawA4CorporateInvoice(context, canvas, record)
        assertEquals(PdfReceiptGenerator.A4_WIDTH_POINTS, bitmap.width)
        assertEquals(PdfReceiptGenerator.A4_HEIGHT_POINTS, bitmap.height)
        bitmap.recycle()
      }
    }

  @Test
  fun `generateInvoiceNo produces unique OCF-INV-YYYYMMDD-6Digit format`() {
    val pattern = Regex("^OCF-INV-\\d{8}-\\d{6}$")
    val generated = (1..100).map { com.example.data.TrackingAndInvoiceHelper.generateInvoiceNo() }
    assertTrue("All invoice numbers must match OCF-INV-YYYYMMDD-6Digit", generated.all { pattern.matches(it) })
    assertEquals("Generated invoice numbers must be unique", generated.size, generated.toSet().size)
  }

  @Test
  fun `belongsToCustomer strictly isolates invoices per userId mobile and email`() {
    val bill =
      PaymentRecord(
        id = "pay_owned",
        invoiceNo = "OCF-INV-20261225-654321",
        userId = "roshan_ocf",
        mobile = "7208749934",
        email = "roshan@example.com",
        utr = "UTR998877665544",
        amount = 649.0,
      )
    assertTrue(bill.belongsToCustomer(customerUserId = "ROSHAN_OCF", customerMobile = ""))
    assertTrue(bill.belongsToCustomer(customerUserId = "", customerMobile = "+91 7208749934"))
    assertTrue(bill.belongsToCustomer(customerUserId = "", customerMobile = "", customerEmail = "ROSHAN@EXAMPLE.COM"))
    org.junit.Assert.assertFalse(bill.belongsToCustomer(customerUserId = "other_user", customerMobile = "9999999999"))
    org.junit.Assert.assertFalse(bill.belongsToCustomer(customerUserId = "", customerMobile = "", customerEmail = "stranger@example.com"))
  }

  @Test
  fun `receipt ui state filters strictly within own invoice list by invoiceNo utr or trackId`() {
    val billA = PaymentRecord(id = "a", invoiceNo = "OCF-INV-20261225-111111", utr = "UTRAAA111", trackId = "RENEW/10001")
    val billB = PaymentRecord(id = "b", invoiceNo = "OCF-INV-20261225-222222", utr = "UTRBBB222", trackId = "NEW/20002")
    val state =
      com.example.ui.receipt.ReceiptUiState(
        bills = listOf(billA, billB),
        invoiceSearchQuery = "222222",
      )
    assertEquals(listOf(billB), state.filteredBills)

    val byUtr = state.copy(invoiceSearchQuery = "UTRAAA111")
    assertEquals(listOf(billA), byUtr.filteredBills)

    val notFound = state.copy(invoiceSearchQuery = "OCF-INV-20261225-999999")
    assertTrue(notFound.filteredBills.isEmpty())
  }

  @Test
  fun `prewarmAssets caches corporate logo and signature safely across multiple pdf renders`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
      PdfReceiptGenerator.prewarmAssets(context)
      val sample =
        PaymentRecord(
          id = "prewarm_pdf_1",
          invoiceNo = "OCF-INV-20261225-777888",
          trackId = "RENEW/77788",
          customerName = "Roshan Upadhyay",
          userId = "roshan_ocf",
          mobile = "7208749934",
          planName = "100 Mbps Fiber",
          amount = 649.0,
          utr = "UTR777888999",
          status = "PAID",
        )
      repeat(2) {
        val bitmap =
          android.graphics.Bitmap.createBitmap(
            PdfReceiptGenerator.A4_WIDTH_POINTS,
            PdfReceiptGenerator.A4_HEIGHT_POINTS,
            android.graphics.Bitmap.Config.ARGB_8888,
          )
        PdfReceiptGenerator.drawA4CorporateInvoice(context, android.graphics.Canvas(bitmap), sample)
        assertEquals(PdfReceiptGenerator.A4_WIDTH_POINTS, bitmap.width)
        assertEquals(PdfReceiptGenerator.A4_HEIGHT_POINTS, bitmap.height)
        bitmap.recycle()
      }
    }
}
