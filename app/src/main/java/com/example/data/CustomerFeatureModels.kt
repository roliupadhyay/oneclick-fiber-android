package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.util.Date

enum class PlanHealthStatus {
  NONE,
  ACTIVE,
  EXPIRING_SOON,
  EXPIRED,
}

data class CustomerAccountSummary(
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val email: String = "",
  val address: String = "",
  val activePlanName: String = "",
  val speedMbps: Int = 0,
  val validityDays: Int = 0,
  val lastAmountInr: Int = 0,
  val lastPaymentDate: Date? = null,
  val expiryDate: Date? = null,
  val daysRemaining: Int? = null,
  val status: PlanHealthStatus = PlanHealthStatus.NONE,
  val matchingPlanId: String? = null,
  val opticalPower: OpticalPowerReading = OpticalPowerReading(),
  val onuMac: String = "",
  val customerDocId: String = "",
  val kycStatus: String = "",
  val kycLivePhotoUrl: String = "",
  val kycIdFrontUrl: String = "",
  val kycIdBackUrl: String = "",
  val kycSubmittedAt: Date? = null,
  val ulkaTvStatus: String = "",
  val ulkaTvActive: Boolean = false,
  val ulkaSubscriberId: String = "",
  val ulkaBoxMac: String = "",
  val ulkaTvPlanName: String = "",
) {
  val hasActiveOrPastPlan: Boolean
    get() = activePlanName.isNotBlank() || expiryDate != null || speedMbps > 0

  val normalizedUlkaTvStatus: String
    get() = ulkaTvStatus.trim().lowercase(java.util.Locale.US)

  val isUlkaTvActive: Boolean
    get() =
      ulkaTvActive ||
        normalizedUlkaTvStatus in setOf("active", "activated", "enabled", "live", "subscribed")

  val ulkaTvStatusLabel: String
    get() = if (isUlkaTvActive) "Active" else "Not Activated"

  val normalizedKycStatus: String
    get() = kycStatus.trim().lowercase(java.util.Locale.US)

  val isKycVerified: Boolean
    get() = normalizedKycStatus == "verified"

  val isKycSubmitted: Boolean
    get() = normalizedKycStatus == "submitted" || normalizedKycStatus == "under_review"

  val isKycRejected: Boolean
    get() =
      normalizedKycStatus == "rejected" ||
        normalizedKycStatus == "declined" ||
        normalizedKycStatus == "reupload_required"

  val referralCode: String
    get() =
      computeReferralCode(
        userId = userId,
        customerName = customerName,
        mobile = mobile,
      )

  val hasPersonalReferralCode: Boolean
    get() = referralCode.isNotBlank()

  val referralShareUrl: String
    get() = buildReferralShareUrl(referralCode)

  companion object {
    const val REFERRAL_BASE_URL = "https://oneclickinternetbroadbandservices.com"

    fun computeReferralCode(
      userId: String,
      customerName: String = "",
      mobile: String = "",
    ): String {
      val cleanUserId = userId.trim().replace(Regex("[^a-zA-Z0-9]"), "").uppercase()
      if (cleanUserId.isNotEmpty()) {
        return "OCF-${cleanUserId.take(6)}"
      }
      val cleanName = customerName.trim().replace(Regex("[^a-zA-Z0-9]"), "").uppercase()
      if (cleanName.isNotEmpty()) {
        return "OCF-${cleanName.take(6)}"
      }
      val digits = mobile.filter(Char::isDigit).takeLast(6)
      if (digits.length >= 4) {
        return "OCF-$digits"
      }
      return ""
    }

    fun sanitizeReferralCode(raw: String?): String {
      if (raw.isNullOrBlank()) return ""
      return raw.trim()
        .uppercase()
        .replace(Regex("[^A-Z0-9\\-]"), "")
        .take(20)
    }

    fun buildReferralShareUrl(referralCode: String): String {
      val clean = sanitizeReferralCode(referralCode)
      return if (clean.isNotEmpty()) {
        "$REFERRAL_BASE_URL/?ref=$clean"
      } else {
        REFERRAL_BASE_URL
      }
    }

    fun extractReferralCodeFromUri(uri: android.net.Uri?): String? {
      val raw = uri?.getQueryParameter("ref") ?: return null
      return sanitizeReferralCode(raw).takeIf { it.length >= 3 }
    }
  }
}

@Keep
@IgnoreExtraProperties
data class SupportTicket(
  @DocumentId val id: String = "",
  val ticketNo: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val category: String = "",
  val description: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val email: String = "",
  val status: String = "Open",
  val technicianStatus: String = ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
  val technicianName: String = "",
  val technicianPhone: String = "",
  val technicianNote: String = "",
  val completionOtp: String = "",
  val timestamp: Timestamp? = null,
) {
  val trackingStep: Int
    get() = TechnicianTrackingHelper.deriveTicketStep(status, technicianStatus, technicianName)

  val isCompleted: Boolean
    get() = trackingStep >= 3
}

data class TrackedBookingStatus(
  val bookingId: String = "",
  val txnId: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val planPackage: String = "Fiber Connection • ₹300",
  val paymentMethod: String = "PayU UPI",
  val utr: String = "",
  val fullName: String = "",
  val mobile: String = "",
  val address: String = "",
  val area: String = "",
  val building: String = "",
  val flatNo: String = "",
  val status: String = "",
  val paymentStatus: String = "",
  val kycStatus: String = "",
  val technicianStatus: String = ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
  val technicianName: String = "",
  val technicianPhone: String = "",
  val completionOtp: String = "",
  val currentStepIndex: Int = 0, // 0=Booked, 1=Payment/KYC, 2=Technician Assigned, 3=Active
  val googleMapsUrl: String? = null,
  val createdAt: Timestamp? = null,
) {
  val trackingStep: Int
    get() =
      TechnicianTrackingHelper.deriveBookingStep(
        status = status,
        paymentStatus = paymentStatus,
        technicianStatus = technicianStatus,
        technicianName = technicianName,
      )

  val isCompleted: Boolean
    get() = trackingStep >= 3
}

enum class TechnicianJobType {
  BOOKING,
  SUPPORT_TICKET,
}

data class LiveTechnicianJob(
  val id: String,
  val type: TechnicianJobType,
  val referenceCode: String,
  val title: String,
  val subtitle: String,
  val status: String,
  val technicianStatus: String,
  val technicianName: String,
  val technicianPhone: String,
  val completionOtp: String,
  val step: Int, // 1=Request Received, 2=Technician Assigned, 3=Installed & Verified / Resolved
  val timestampMillis: Long,
) {
  val isCompleted: Boolean
    get() = step >= 3
}

object TechnicianTrackingHelper {
  fun generateCompletionOtp(): String = kotlin.random.Random.nextInt(1000, 10000).toString()

  fun deriveBookingStep(
    status: String,
    paymentStatus: String,
    technicianStatus: String,
    technicianName: String,
  ): Int {
    val combined = "$status $paymentStatus $technicianStatus".lowercase(java.util.Locale.US)
    val completed =
      combined.contains("installed") ||
        combined.contains("verified") ||
        combined.contains("completed") ||
        combined.contains("closed") ||
        status.equals("Active", ignoreCase = true) ||
        technicianStatus.equals("Installed & Verified", ignoreCase = true)
    if (completed) return 3

    val assigned =
      technicianName.isNotBlank() ||
        combined.contains("assign") ||
        combined.contains("dispatch") ||
        combined.contains("splic") ||
        combined.contains("en route") ||
        combined.contains("on the way")
    return if (assigned) 2 else 1
  }

  fun deriveTicketStep(
    status: String,
    technicianStatus: String,
    technicianName: String,
  ): Int {
    val combined = "$status $technicianStatus".lowercase(java.util.Locale.US)
    val completed =
      combined.contains("resolved") ||
        combined.contains("closed") ||
        combined.contains("verified") ||
        combined.contains("completed")
    if (completed) return 3

    val assigned =
      technicianName.isNotBlank() ||
        combined.contains("assign") ||
        combined.contains("dispatch") ||
        combined.contains("in progress") ||
        combined.contains("visiting")
    return if (assigned) 2 else 1
  }
}
