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
) {
  val hasActiveOrPastPlan: Boolean
    get() = activePlanName.isNotBlank() || expiryDate != null || speedMbps > 0

  val referralCode: String
    get() {
      val seed =
        userId.trim().replace(Regex("[^a-zA-Z0-9]"), "").uppercase().takeIf { it.length >= 4 }
          ?: mobile.filter(Char::isDigit).takeLast(4).takeIf { it.length == 4 }
          ?: "KLYNE"
      return "OCF-$seed"
    }
}

@Keep
@IgnoreExtraProperties
data class SupportTicket(
  @DocumentId val id: String = "",
  val ticketNo: String = "",
  val category: String = "",
  val description: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val email: String = "",
  val status: String = "Open",
  val technicianNote: String = "",
  val timestamp: Timestamp? = null,
)

data class TrackedBookingStatus(
  val bookingId: String = "",
  val txnId: String = "",
  val fullName: String = "",
  val mobile: String = "",
  val address: String = "",
  val area: String = "",
  val building: String = "",
  val flatNo: String = "",
  val status: String = "",
  val paymentStatus: String = "",
  val kycStatus: String = "",
  val technicianName: String = "",
  val technicianPhone: String = "",
  val currentStepIndex: Int = 0, // 0=Booked, 1=Payment/KYC, 2=Technician Assigned, 3=Active
  val googleMapsUrl: String? = null,
  val createdAt: Timestamp? = null,
)
