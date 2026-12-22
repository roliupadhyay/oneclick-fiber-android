package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ConnectionBooking(
  @DocumentId val id: String = "",
  val fullName: String = "",
  val mobile: String = "",
  val whatsapp: String = "",
  val email: String? = null,
  val area: String = "",
  val building: String = "",
  val flatNo: String = "",
  val pin: String = KalyanEastData.SERVICE_PIN,
  val amount: Long = KalyanEastData.CONNECTION_AMOUNT_INR.toLong(),
  val status: String = STATUS_PENDING_PAYMENT,
  val txnId: String = "",
  val googleMapsUrl: String? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  companion object {
    const val STATUS_PENDING_PAYMENT = "Pending Payment"
  }
}

data class BookingConfirmation(
  val bookingId: String,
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
  val checkoutUrlLaunched: String?,
  val checkoutError: String?,
)

data class BookingDraft(
  val fullName: String,
  val mobile: String,
  val whatsapp: String,
  val email: String?,
  val area: String,
  val building: String,
  val flatNo: String,
  val googleMapsUrl: String?,
  val latitude: Double?,
  val longitude: Double?,
)
