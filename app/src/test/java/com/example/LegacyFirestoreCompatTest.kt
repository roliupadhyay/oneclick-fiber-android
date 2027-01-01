package com.example

import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.BillingLedgerRecord
import com.example.data.BookingRepository
import com.example.data.CustomerAccountRepository
import com.example.data.PlansAndPaymentsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LegacyFirestoreCompatTest {

  @Test
  fun legacyCustomerDoc_parsesSnakeCaseFieldsAndEpochMillisExpiry() {
    val expiryMs = 1_800_000_000_000L
    val legacyDoc =
      mapOf<String, Any?>(
        "customer_id" to "legacy_rohan",
        "full_name" to "Rohan Verma",
        "mobile_no" to "+919876543210",
        "full_address" to "B-201, Sai Krupa, Kalyan East",
        "plan_name" to "100 Mbps Legacy",
        "speed_mbps" to "100",
        "validity_days" to 90L,
        "expiry_date" to expiryMs,
        "onu_mac" to "AA:BB:CC:DD:EE:FF",
        "kyc_status" to "verified",
      )

    val parsed = CustomerAccountRepository.parseCustomerDocInfo("legacy_rohan", legacyDoc)
    assertEquals("legacy_rohan", parsed.docId)
    assertEquals("legacy_rohan", parsed.userId)
    assertEquals("Rohan Verma", parsed.name)
    assertEquals("9876543210", parsed.mobile)
    assertEquals("B-201, Sai Krupa, Kalyan East", parsed.address)
    assertEquals("100 Mbps Legacy", parsed.planName)
    assertEquals(100, parsed.speedMbps)
    assertEquals(90, parsed.validityDays)
    assertEquals(expiryMs, parsed.expiryDate?.time)
    assertEquals("AA:BB:CC:DD:EE:FF", parsed.onuMac)
    assertEquals("verified", parsed.kycStatus)

    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "9876543210",
        customerId = "legacy_rohan",
        token = "tok",
      )
    assertTrue(BookingRepository.documentBelongsToSession(legacyDoc, session))
  }

  @Test
  fun legacyBookingDoc_parsesSnakeCaseFieldsWithoutDroppingRecord() {
    val createdMs = 1_750_000_000_000L
    val legacyBooking =
      mapOf<String, Any?>(
        "customer_name" to "Priya Nair",
        "phone_number" to "+919988776655",
        "txn_id" to "OCF-OLD-1234",
        "track_id" to "TRK-OLD-01",
        "invoice_no" to "INV-OLD-77",
        "plan_package" to "Fiber 300 Setup",
        "payment_method" to "Cash",
        "payment_status" to "Paid",
        "technician_status" to "Installed",
        "technician_name" to "Suresh",
        "technician_phone" to "9123456780",
        "completion_otp" to 4321,
        "full_address" to "Flat 4, Lotus",
        "flat_no" to "4",
        "document_url" to "Show at Installation",
        "document_type" to "Aadhaar Card",
        "created_at" to createdMs,
      )

    val parsed = BookingRepository.parseTrackedBookingFromMap("bk_legacy_1", legacyBooking)
    assertEquals("bk_legacy_1", parsed.bookingId)
    assertEquals("Priya Nair", parsed.fullName)
    assertEquals("9988776655", parsed.mobile)
    assertEquals("OCF-OLD-1234", parsed.txnId)
    assertEquals("TRK-OLD-01", parsed.trackId)
    assertEquals("INV-OLD-77", parsed.invoiceNo)
    assertEquals("Fiber 300 Setup", parsed.planPackage)
    assertEquals("Cash", parsed.paymentMethod)
    assertEquals("Paid", parsed.paymentStatus)
    assertEquals("Suresh", parsed.technicianName)
    assertEquals("4321", parsed.completionOtp)
    assertEquals("Flat 4, Lotus", parsed.address)
    assertEquals(createdMs, parsed.createdAt?.toDate()?.time)
  }

  @Test
  fun legacyStandaloneExtraBill_parsesAsExtraBillWithZeroDataLoss() {
    val billDateMs = 1_740_000_000L // seconds epoch
    val legacyExtraBill =
      mapOf<String, Any?>(
        "bill_no" to "XB-2025-0042",
        "user_id" to "dinesh_click",
        "mobile_no" to "+919876543210",
        "customer_name" to "Dinesh Patil",
        "description" to "Dual-Band Router Upgrade",
        "total_amount" to "750.50",
        "payment_method" to "UPI",
        "payment_status" to "Paid",
        "issued_by" to "Admin Desk",
        "bill_date" to billDateMs,
        "remarks" to "Historical add-on invoice",
      )

    val record =
      PlansAndPaymentsRepository.parsePaymentRecordFromMap(
        id = "xb_42",
        data = legacyExtraBill,
        forceExtraBill = true,
      )
    assertNotNull(record)
    assertTrue("Standalone extra_bills record must be flagged isExtraBill", record?.isExtraBill == true)
    assertEquals("XB-2025-0042", record?.receiptNo)
    assertEquals("XB-2025-0042", record?.invoiceNo)
    assertEquals("dinesh_click", record?.userId)
    assertEquals("9876543210", record?.mobile)
    assertEquals("Dinesh Patil", record?.customerName)
    assertEquals("Dual-Band Router Upgrade", record?.itemDescription)
    assertEquals(750.50, record?.amount ?: 0.0, 0.001)
    assertEquals("UPI", record?.paymentMethod)
    assertEquals("Admin Desk", record?.issuedBy)
    assertEquals("Historical add-on invoice", record?.remarks)
    assertEquals(billDateMs * 1000L, record?.paidAt?.toDate()?.time)
    assertFalse(record?.isPendingStatus ?: true)
  }

  @Test
  fun legacyBillingLedger_parsesSnakeCaseFieldsAndStringNumbers() {
    val legacyLedger =
      mapOf<String, Any?>(
        "invoice_no" to "OCI-2026-0088",
        "user_id" to "legacy_uid",
        "mobile_no" to "9876543210",
        "customer_name" to "Amit Shah",
        "plan_name" to "200 Mbps Quarterly",
        "speed_mbps" to "200",
        "base_months" to 3,
        "extra_free_months" to 1,
        "total_amount" to "2400",
        "paid_amount" to "1000",
        "balance_due" to "1400",
        "promise_date" to "10 Feb 2027",
        "payment_status" to "Partial",
        "payment_method" to "Cash",
        "issued_by" to "Legacy Operator",
      )

    val parsed = BillingLedgerRecord.fromFirestoreMap("led_old_88", legacyLedger)
    assertEquals("led_old_88", parsed.id)
    assertEquals("OCI-2026-0088", parsed.invoiceNo)
    assertEquals("legacy_uid", parsed.customerUid)
    assertEquals("9876543210", parsed.customerPhone)
    assertEquals(200, parsed.speedMbps)
    assertEquals(3, parsed.baseMonths)
    assertEquals(1, parsed.extraFreeMonths)
    assertEquals(2400.0, parsed.totalAmount, 0.001)
    assertEquals(1000.0, parsed.paidAmount, 0.001)
    assertEquals(1400.0, parsed.balanceDue, 0.001)
    assertEquals("BALANCE DUE", parsed.displayStatus)
    assertEquals("10 Feb 2027", parsed.promiseDate)
    assertEquals("Cash", parsed.paymentMethod)
  }
}
