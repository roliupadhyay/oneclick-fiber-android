package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object KycDocumentTypes {
  const val APP_SOURCE = "OneClick Fiber App"
  const val SHOW_AT_INSTALLATION = "Show at Installation"
  const val MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L // 10 MB

  val OPTIONS =
    listOf(
      "Aadhaar Card",
      "PAN Card",
      "Voter ID",
      "Driving License",
      "Electricity Bill / Rent Agreement",
    )
}

@Keep
@IgnoreExtraProperties
data class ConnectionBooking(
  @DocumentId val id: String = "",
  val leadId: String = "",
  val source: String = KycDocumentTypes.APP_SOURCE,
  val name: String = "",
  val fullName: String = "",
  val mobile: String = "",
  val whatsapp: String = "",
  val email: String? = null,
  val address: String = "",
  val area: String = "",
  val building: String = "",
  val flatNo: String = "",
  val pin: String = KalyanEastData.SERVICE_PIN,
  val amount: Long = KalyanEastData.CONNECTION_AMOUNT_INR.toLong(),
  val paymentStatus: String = STATUS_PENDING_PAYMENT,
  val status: String = STATUS_PENDING_PAYMENT,
  val txnId: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val planPackage: String = "Fiber Connection • ₹300",
  val paymentMethod: String = "PayU UPI",
  val utr: String = "",
  val googleMapsUrl: String? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val documentType: String = "",
  val documentUrl: String = KycDocumentTypes.SHOW_AT_INSTALLATION,
  val completionOtp: String = "",
  val technicianStatus: String = STATUS_AWAITING_TECHNICIAN,
  val technicianName: String = "",
  val referralCode: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  companion object {
    const val STATUS_PENDING_PAYMENT = "Pending Payment"
    const val STATUS_AWAITING_TECHNICIAN = "Awaiting Technician"
  }
}

data class BookingConfirmation(
  val bookingId: String,
  val leadId: String,
  val txnId: String,
  val fullName: String,
  val mobile: String,
  val whatsapp: String,
  val email: String?,
  val area: String,
  val building: String,
  val flatNo: String,
  val pin: String,
  val amount: Int,
  val status: String,
  val googleMapsUrl: String?,
  val documentType: String,
  val documentUrl: String,
  val checkoutUrlLaunched: String?,
  val checkoutError: String?,
  val completionOtp: String = "",
  val technicianStatus: String = ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
  val trackId: String = "",
  val invoiceNo: String = "",
  val utr: String = "",
  val paymentMethod: String = "PayU UPI",
  val referralCode: String = "",
)

data class BookingDraft(
  val leadId: String,
  val fullName: String,
  val mobile: String,
  val whatsapp: String,
  val email: String,
  val area: String,
  val building: String,
  val flatNo: String,
  val googleMapsUrl: String?,
  val latitude: Double?,
  val longitude: Double?,
  val documentType: String,
  val documentUrl: String,
  val showAtInstallation: Boolean,
  val referralCode: String = "",
)

data class PartialLeadDraft(
  val leadId: String,
  val name: String,
  val mobile: String,
  val whatsapp: String,
  val email: String,
  val area: String,
  val detectedArea: String?,
  val building: String,
  val flatNo: String,
  val googleMapsUrl: String?,
  val latitude: Double?,
  val longitude: Double?,
  val documentType: String,
  val showAtInstallation: Boolean,
)
