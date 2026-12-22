package com.example.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

class BookingRepository(private val db: FirebaseFirestore) {

  suspend fun createBooking(draft: BookingDraft): Result<BookingConfirmation> {
    val cleanName = draft.fullName.trim()
    val cleanMobile = draft.mobile.filter(Char::isDigit)
    val cleanWhatsapp = draft.whatsapp.filter(Char::isDigit)
    val cleanEmail = draft.email?.trim()?.takeIf { it.isNotEmpty() }
    val cleanArea = draft.area.trim()
    val cleanBuilding = draft.building.trim()
    val cleanFlat = draft.flatNo.trim()
    val cleanMapsUrl = draft.googleMapsUrl?.trim()?.takeIf { it.isNotEmpty() }

    val txnId = generateTxnId()
    val docRef = db.collection(COLLECTION_BOOKINGS).document()

    return try {
      require(cleanName.length in 2..100) { "Please enter a valid full name." }
      require(INDIAN_MOBILE_REGEX.matches(cleanMobile)) {
        "Please enter a valid 10-digit Indian mobile number."
      }
      require(INDIAN_MOBILE_REGEX.matches(cleanWhatsapp)) {
        "Please enter a valid 10-digit WhatsApp number."
      }
      if (cleanEmail != null) {
        require(EMAIL_REGEX.matches(cleanEmail) && cleanEmail.length <= 120) {
          "Please enter a valid email address."
        }
      }
      require(cleanArea.length in 2..100) { "Please select an area in Kalyan East (421306)." }
      require(cleanBuilding.length in 2..120) { "Please select or enter your building name." }
      require(cleanFlat.length in 1..60) { "Please enter your flat / room number." }

      val rawPayload =
        mutableMapOf<String, Any?>(
          "fullName" to cleanName,
          "mobile" to cleanMobile,
          "whatsapp" to cleanWhatsapp,
          "email" to cleanEmail,
          "area" to cleanArea,
          "building" to cleanBuilding,
          "flatNo" to cleanFlat,
          "pin" to KalyanEastData.SERVICE_PIN,
          "amount" to KalyanEastData.CONNECTION_AMOUNT_INR.toLong(),
          "status" to ConnectionBooking.STATUS_PENDING_PAYMENT,
          "txnId" to txnId,
          "googleMapsUrl" to cleanMapsUrl,
          "latitude" to draft.latitude,
          "longitude" to draft.longitude,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val payload = rawPayload.filterValues { it != null }
      docRef.set(payload).await()

      Result.success(
        BookingConfirmation(
          bookingId = docRef.id,
          txnId = txnId,
          fullName = cleanName,
          mobile = cleanMobile,
          whatsapp = cleanWhatsapp,
          email = cleanEmail,
          area = cleanArea,
          building = cleanBuilding,
          flatNo = cleanFlat,
          pin = KalyanEastData.SERVICE_PIN,
          amount = KalyanEastData.CONNECTION_AMOUNT_INR,
          status = ConnectionBooking.STATUS_PENDING_PAYMENT,
          googleMapsUrl = cleanMapsUrl,
          checkoutUrlLaunched = null,
          checkoutError = null,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docRef.path)
      Result.failure(e)
    }
  }

  private fun generateTxnId(): String {
    val suffix = String.format(Locale.US, "%04d", Random.nextInt(1000, 9999))
    return "OCF-${System.currentTimeMillis()}-$suffix"
  }

  companion object {
    const val COLLECTION_BOOKINGS = "bookings"
    val INDIAN_MOBILE_REGEX = Regex("^[6-9][0-9]{9}$")
    val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
  }
}
