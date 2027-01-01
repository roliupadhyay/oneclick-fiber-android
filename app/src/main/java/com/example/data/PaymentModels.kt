package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Locale

object TestPaymentCleanup {
  const val TEST_PAYMENT_TTL_MS: Long = 12L * 60L * 60L * 1000L
  const val TEST_TRACK_PREFIX: String = "TEST/"
  const val DEMO_TEST_USER_ID: String = "roshandemo"
  const val AUTO_DELETE_BADGE_LABEL: String = "⏱ Auto-deletes in 12h"

  fun isTestTransaction(
    trackId: String? = null,
    userId: String? = null,
    isTestPaymentFlag: Boolean = false,
  ): Boolean {
    if (isTestPaymentFlag) return true
    val cleanTrack = trackId?.trim().orEmpty()
    if (cleanTrack.startsWith(TEST_TRACK_PREFIX, ignoreCase = true)) return true
    val cleanUser = userId?.trim().orEmpty()
    return cleanUser.equals(DEMO_TEST_USER_ID, ignoreCase = true)
  }

  fun computeExpiresAtMillis(nowMillis: Long = System.currentTimeMillis()): Long =
    nowMillis + TEST_PAYMENT_TTL_MS

  fun parseExpiresAtMillis(raw: Any?): Long? =
    when (raw) {
      is Number -> raw.toLong().takeIf { it > 0L }
      is Timestamp -> raw.toDate().time.takeIf { it > 0L }
      is String -> raw.trim().toLongOrNull()?.takeIf { it > 0L }
      else -> null
    }

  fun isExpiredTestRecord(
    isTest: Boolean,
    createdAtMillis: Long?,
    expiresAtMillis: Long?,
    nowMillis: Long = System.currentTimeMillis(),
  ): Boolean {
    if (!isTest) return false
    if (createdAtMillis != null && createdAtMillis > 0L && (nowMillis - createdAtMillis) >= TEST_PAYMENT_TTL_MS) {
      return true
    }
    if (expiresAtMillis != null && expiresAtMillis > 0L && nowMillis >= expiresAtMillis) {
      return true
    }
    return false
  }
}

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
  @DocumentId val id: String = "",
  val receiptNo: String = "",
  val txnId: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val planPackage: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val email: String = "",
  val address: String = "",
  val planName: String = "",
  val itemDescription: String = "",
  val speedMbps: Int = 0,
  val validityDays: Int = 0,
  val validityLabel: String = "",
  val amount: Double = 0.0,
  val paymentMode: String = "",
  val paymentMethod: String = "",
  val utr: String = "",
  val status: String = "",
  val billType: String = "",
  val isExtraBill: Boolean = false,
  val remarks: String = "",
  val issuedBy: String = "",
  val paidAt: Timestamp? = null,
  val pinCode: String = "",
  val placeOfSupply: String = "Maharashtra",
  val discountAmount: Double = 0.0,
  val rateAmount: Double = 0.0,
  val serviceStartDate: Timestamp? = null,
  val serviceEndDate: Timestamp? = null,
  val serviceType: String = "",
  val isTestPayment: Boolean = false,
  val expiresAt: Long? = null,
  val paidAmount: Double = 0.0,
  val balanceDue: Double = 0.0,
  val promiseDate: String = "",
  val baseMonths: Int = 0,
  val extraFreeMonths: Int = 0,
) {
  val isStrictTestTransaction: Boolean
    get() =
      TestPaymentCleanup.isTestTransaction(
        trackId = trackId,
        userId = userId,
        isTestPaymentFlag = isTestPayment,
      )

  fun isExpiredTestPayment(nowMillis: Long = System.currentTimeMillis()): Boolean =
    TestPaymentCleanup.isExpiredTestRecord(
      isTest = isStrictTestTransaction,
      createdAtMillis = paidAt?.toDate()?.time,
      expiresAtMillis = expiresAt,
      nowMillis = nowMillis,
    )

  val isGatewayTest: Boolean
    get() {
      val hay = "$billType $planName $itemDescription $planPackage $trackId".lowercase(Locale.US)
      return hay.contains("test/") ||
        hay.contains("gateway test") ||
        hay.contains("₹10") ||
        (amount in 9.0..11.0 && hay.contains("test"))
    }

  val isNewBooking: Boolean
    get() {
      val hay = "$billType $trackId $planName".lowercase(Locale.US)
      return hay.contains("new/") || hay.contains("new connection") || hay.contains("booking")
    }

  val isIptvService: Boolean
    get() {
      val hay = "$serviceType $billType $planName $itemDescription $planPackage".lowercase(Locale.US)
      return hay.contains("iptv") || hay.contains("tv pack") || hay.contains("channel")
    }

  val displayTrackId: String
    get() {
      if (trackId.isNotBlank()) return trackId.trim()
      val prefix =
        when {
          isGatewayTest -> TrackingAndInvoiceHelper.PREFIX_TEST
          isNewBooking -> TrackingAndInvoiceHelper.PREFIX_NEW
          else -> TrackingAndInvoiceHelper.PREFIX_RENEW
        }
      val num = (kotlin.math.abs(id.hashCode()) % 90000) + 10000
      return "$prefix/${String.format(Locale.US, "%05d", num)}"
    }

  val displayInvoiceNo: String
    get() {
      if (invoiceNo.isNotBlank()) return invoiceNo.trim()
      return TrackingAndInvoiceHelper.formatFallbackInvoiceNo(
        seed = id.ifBlank { txnId.ifBlank { utr } },
        date = paidAt?.toDate(),
      )
    }

  val displayReceiptId: String
    get() = displayInvoiceNo.ifBlank { receiptNo.ifBlank { txnId.ifBlank { id } } }

  /**
   * Strict customer privacy check: returns true ONLY when this payment record belongs
   * to the provided customer userId, 10-digit mobile number, or email address.
   */
  fun belongsToCustomer(
    customerUserId: String?,
    customerMobile: String?,
    customerEmail: String? = null,
  ): Boolean {
    val cleanReqId = customerUserId?.trim().orEmpty()
    val cleanReqMobile = customerMobile?.filter(Char::isDigit)?.takeLast(10).orEmpty()
    val cleanReqEmail = customerEmail?.trim()?.lowercase(Locale.US).orEmpty()

    val docUserId = userId.trim()
    val docMobile = mobile.filter(Char::isDigit).takeLast(10)
    val docEmail = email.trim().lowercase(Locale.US)

    if (cleanReqId.isNotBlank() && docUserId.isNotBlank() && docUserId.equals(cleanReqId, ignoreCase = true)) {
      return true
    }
    if (cleanReqMobile.length == 10 && docMobile.length == 10 && docMobile == cleanReqMobile) {
      return true
    }
    if (cleanReqMobile.length == 10 && docUserId.filter(Char::isDigit).takeLast(10) == cleanReqMobile && docUserId.all { it.isDigit() || it == '+' }) {
      return true
    }
    if (cleanReqEmail.isNotBlank() && docEmail.isNotBlank() && docEmail == cleanReqEmail) {
      return true
    }
    return false
  }

  val displayAmountFormatted: String
    get() = "₹${String.format(Locale.US, "%.2f", amount)}"

  val displayAmountPlain: String
    get() = String.format(Locale.US, "%.2f", amount)

  val displayDiscountAmount: Double
    get() = discountAmount.coerceAtLeast(0.0)

  val displayPlanRate: Double
    get() = if (rateAmount > 0.0) rateAmount else (amount + displayDiscountAmount).coerceAtLeast(0.0)

  val displayServiceType: String
    get() =
      when {
        serviceType.isNotBlank() -> serviceType.trim()
        isGatewayTest -> "Gateway Test"
        isIptvService -> "IPTV Services"
        isExtraBill -> "Add-on / Service"
        else -> "Broadband"
      }

  val displayNatureOfService: String
    get() =
      when {
        isGatewayTest -> "Broadband Internet / Gateway Test"
        isIptvService && !planName.contains("fiber", ignoreCase = true) -> "Broadband Internet / IPTV Services"
        else -> "Broadband Internet / IPTV Services"
      }

  val displayPinCode: String
    get() {
      val explicit = pinCode.filter(Char::isDigit)
      if (explicit.length == 6) return explicit
      val extracted = Regex("\\b\\d{6}\\b").find(address)?.value
      return extracted ?: "421306"
    }

  val displayPlaceOfSupply: String
    get() = placeOfSupply.trim().ifBlank { "Maharashtra" }

  val displayCleanAddress: String
    get() {
      val raw = address.trim()
      return raw.ifBlank { "Kalyan East, Maharashtra" }
    }

  val displayItemDescription: String
    get() =
      itemDescription.ifBlank {
        planName.ifBlank {
          if (speedMbps > 0) "$speedMbps Mbps Unlimited Fiber Broadband"
          else if (isGatewayTest) "₹10 Gateway Verification Test"
          else if (isExtraBill) "Broadband Service / Add-on Charge"
          else "OneClick Fiber Broadband Plan"
        }
      }

  val displayValidity: String
    get() =
      when {
        validityLabel.isNotBlank() -> validityLabel.trim()
        validityDays > 0 -> "$validityDays Days"
        isGatewayTest -> "One-Time"
        isExtraBill -> "One-Time Charge"
        else -> "30 Days"
      }

  val displayPlanAndValidity: String
    get() {
      val base = displayItemDescription
      val validity =
        when {
          validityLabel.isNotBlank() -> validityLabel.trim()
          validityDays > 0 -> "$validityDays Days"
          else -> ""
        }
      return if (validity.isNotBlank() && !base.contains(validity, ignoreCase = true) && !base.contains("day", ignoreCase = true)) {
        "$base ($validity)"
      } else {
        base
      }
    }

  val displayPaymentMode: String
    get() = paymentMode.ifBlank { paymentMethod.ifBlank { "UPI / Online Gateway" } }

  val displayTxnId: String
    get() = txnId.trim().ifBlank { displayReceiptId.ifBlank { "—" } }

  val displayUtr: String
    get() = utr.trim().ifBlank { txnId.trim().ifBlank { displayReceiptId.ifBlank { "—" } } }

  val displayBillCategoryLabel: String
    get() =
      when {
        isGatewayTest -> "Gateway Test"
        isExtraBill && billType.isNotBlank() -> billType.trim()
        isExtraBill -> "Operator-Issued Add-on Bill"
        billType.isNotBlank() -> billType.trim()
        else -> "Fiber Broadband Plan"
      }

  val displayStatusLabel: String
    get() {
      val normalized = status.trim().uppercase(Locale.US)
      return when {
        normalized.contains("PENDING VERIFICATION") -> "PENDING VERIFICATION"
        balanceDue > 0.0 -> "BALANCE DUE"
        normalized.isBlank() -> "PAID"
        normalized == "SUCCESS" || normalized == "CAPTURED" || normalized == "COMPLETED" || normalized == "VERIFIED" -> "PAID"
        else -> normalized
      }
    }

  val isPendingStatus: Boolean
    get() {
      if (balanceDue > 0.0) return true
      val normalized = status.lowercase(Locale.US)
      return normalized.contains("pending") ||
        normalized.contains("process") ||
        normalized.contains("not processed") ||
        normalized.contains("cancel") ||
        normalized.contains("unpaid") ||
        normalized.contains("due") ||
        normalized.contains("await") ||
        normalized.contains("fail")
    }

  fun resolveServiceStartDate(): java.util.Date? =
    serviceStartDate?.toDate() ?: paidAt?.toDate()

  fun resolveServiceEndDate(): java.util.Date? {
    serviceEndDate?.toDate()?.let { return it }
    if (validityDays <= 0 || isGatewayTest || isExtraBill) return null
    val start = resolveServiceStartDate() ?: return null
    return java.util.Calendar.getInstance().apply {
      time = start
      add(java.util.Calendar.DAY_OF_YEAR, (validityDays - 1).coerceAtLeast(0))
    }.time
  }
}
