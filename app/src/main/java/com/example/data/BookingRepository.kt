package com.example.data

import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale
import kotlin.random.Random

class BookingRepository(
  private val db: FirebaseFirestore?,
  private val storage: FirebaseStorage? = null,
) {

  suspend fun uploadKycDocument(
    leadId: String,
    fileUri: Uri,
    fileName: String,
    mimeType: String?,
  ): Result<String> {
    val firebaseStorage =
      storage ?: return Result.failure(IllegalStateException("Firebase Storage is unavailable."))
    val safeLeadId = leadId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "lead" }
    val safeName =
      fileName
        .replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        .takeLast(80)
        .ifBlank { "kyc_doc" }
    val ref = firebaseStorage.reference.child("kyc_documents/$safeLeadId/${System.currentTimeMillis()}_$safeName")

    return try {
      val metadata =
        StorageMetadata.Builder()
          .apply { if (!mimeType.isNullOrBlank()) setContentType(mimeType) }
          .build()
      ref.putFile(fileUri, metadata).await()
      val downloadUrl = ref.downloadUrl.await().toString()
      Result.success(downloadUrl)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  /**
   * Upserts partial booking entries immediately to `(default)` Firestore `partial_leads`
   * and updates the linked `customer_activities` entry without duplicating rows per keystroke.
   */
  suspend fun upsertPartialLead(
    lead: PartialLeadDraft,
    isFirstSync: Boolean,
  ): Result<Unit> {
    val cleanName = lead.name.trim()
    if (cleanName.isEmpty()) return Result.success(Unit)
    val safeLeadId = lead.leadId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    if (safeLeadId.isBlank()) return Result.failure(IllegalArgumentException("Invalid leadId"))

    val cleanMobile = lead.mobile.filter(Char::isDigit).takeLast(10)
    val cleanWhatsapp = lead.whatsapp.filter(Char::isDigit).takeLast(10)
    val cleanEmail = lead.email.trim()
    val cleanArea = lead.area.trim()
    val cleanDetectedArea = lead.detectedArea?.trim().orEmpty()
    val cleanBuilding = lead.building.trim()
    val cleanFlat = lead.flatNo.trim()
    val formattedAddress =
      listOf(cleanFlat, cleanBuilding, cleanArea.ifBlank { cleanDetectedArea })
        .filter { it.isNotBlank() }
        .joinToString(", ")
        .let { if (it.isNotBlank()) "$it - ${KalyanEastData.SERVICE_PIN}" else "" }

    val firestore = db ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    return try {
      val payload =
        mutableMapOf<String, Any>(
          "leadId" to safeLeadId,
          "source" to KycDocumentTypes.APP_SOURCE,
          "name" to cleanName,
          "fullName" to cleanName,
          "pin" to KalyanEastData.SERVICE_PIN,
          "showAtInstallation" to lead.showAtInstallation,
          "status" to "Partial Lead",
          "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
          if (isFirstSync) put("createdAt", FieldValue.serverTimestamp())
          if (cleanMobile.isNotEmpty()) put("mobile", cleanMobile)
          if (cleanWhatsapp.isNotEmpty()) put("whatsapp", cleanWhatsapp)
          if (cleanEmail.isNotEmpty()) put("email", cleanEmail)
          if (cleanArea.isNotEmpty()) put("area", cleanArea)
          if (cleanDetectedArea.isNotEmpty()) put("detectedArea", cleanDetectedArea)
          if (cleanBuilding.isNotEmpty()) put("building", cleanBuilding)
          if (cleanFlat.isNotEmpty()) put("flatNo", cleanFlat)
          if (formattedAddress.isNotEmpty()) put("address", formattedAddress)
          if (!lead.googleMapsUrl.isNullOrBlank()) put("googleMapsUrl", lead.googleMapsUrl.trim())
          if (lead.latitude != null) put("latitude", lead.latitude)
          if (lead.longitude != null) put("longitude", lead.longitude)
          if (lead.documentType.isNotBlank()) put("documentType", lead.documentType.trim())
        }

      val leadRef = firestore.collection(COLLECTION_PARTIAL_LEADS).document(safeLeadId)
      val activityRef = firestore.collection(ActivityAndServiceRepository.ACTIVITIES_COLLECTION).document("lead_$safeLeadId")

      val activityDetails =
        buildList {
          add("Partial ₹300 lead ($safeLeadId)")
          if (cleanArea.isNotBlank()) add(cleanArea)
          else if (cleanDetectedArea.isNotBlank()) add(cleanDetectedArea)
          if (lead.documentType.isNotBlank()) add(lead.documentType)
        }.joinToString(" • ")

      val activityPayload =
        mutableMapOf<String, Any>(
          "type" to "PARTIAL_LEAD",
          "source" to KycDocumentTypes.APP_SOURCE,
          "leadId" to safeLeadId,
          "customerName" to cleanName,
          "mobile" to cleanMobile,
          "status" to "Partial Lead",
          "details" to activityDetails,
          "timestamp" to FieldValue.serverTimestamp(),
        ).apply {
          if (cleanEmail.isNotEmpty()) put("email", cleanEmail)
          if (!lead.googleMapsUrl.isNullOrBlank()) put("googleMapsUrl", lead.googleMapsUrl.trim())
        }

      val batch = firestore.batch()
      batch.set(leadRef, payload, SetOptions.merge())
      batch.set(activityRef, activityPayload, SetOptions.merge())
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_PARTIAL_LEADS/$safeLeadId")
      Result.failure(e)
    }
  }

  /**
   * Atomically writes the complete customer booking record to BOTH `bookings` AND `customers`
   * collections in `(default)` Firestore DB, and marks the matching `partial_leads` doc as Converted.
   */
  suspend fun createBooking(draft: BookingDraft): Result<BookingConfirmation> {
    val cleanName = draft.fullName.trim()
    val cleanMobile = draft.mobile.filter(Char::isDigit)
    val cleanWhatsapp = draft.whatsapp.filter(Char::isDigit)
    val cleanEmail = draft.email.trim()
    val cleanArea = draft.area.trim()
    val cleanBuilding = draft.building.trim()
    val cleanFlat = draft.flatNo.trim()
    val cleanMapsUrl = draft.googleMapsUrl?.trim()?.takeIf { it.isNotEmpty() }
    val cleanDocumentType = draft.documentType.trim()
    val cleanDocumentUrl =
      draft.documentUrl.trim().ifBlank { KycDocumentTypes.SHOW_AT_INSTALLATION }
    val safeLeadId = draft.leadId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")

    val firestore = db ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val txnId = generateTxnId()
    val bookingRef = firestore.collection(COLLECTION_BOOKINGS).document()
    val customerRef = firestore.collection(COLLECTION_CUSTOMERS).document(bookingRef.id)

    return try {
      require(cleanName.length in 2..100) { "Please enter a valid full name." }
      require(INDIAN_MOBILE_REGEX.matches(cleanMobile)) {
        "Please enter a valid 10-digit Indian mobile number."
      }
      require(INDIAN_MOBILE_REGEX.matches(cleanWhatsapp)) {
        "Please enter a valid 10-digit WhatsApp number."
      }
      require(EMAIL_REGEX.matches(cleanEmail) && cleanEmail.length <= 120) {
        "Please enter a valid email address."
      }
      require(cleanArea.length in 2..100) { "Please select an area in Kalyan East (421306)." }
      require(cleanBuilding.length in 2..120) { "Please select or enter your building name." }
      require(cleanFlat.length in 1..60) { "Please enter your flat / room number." }
      require(cleanDocumentType in KycDocumentTypes.OPTIONS) {
        "Please select a KYC document type."
      }

      val formattedAddress = "$cleanFlat, $cleanBuilding, $cleanArea - ${KalyanEastData.SERVICE_PIN}"

      val rawPayload =
        mutableMapOf<String, Any?>(
          "leadId" to safeLeadId.ifBlank { null },
          "source" to KycDocumentTypes.APP_SOURCE,
          "name" to cleanName,
          "fullName" to cleanName,
          "mobile" to cleanMobile,
          "whatsapp" to cleanWhatsapp,
          "email" to cleanEmail,
          "address" to formattedAddress,
          "area" to cleanArea,
          "building" to cleanBuilding,
          "flatNo" to cleanFlat,
          "pin" to KalyanEastData.SERVICE_PIN,
          "amount" to KalyanEastData.CONNECTION_AMOUNT_INR.toLong(),
          "paymentStatus" to ConnectionBooking.STATUS_PENDING_PAYMENT,
          "status" to ConnectionBooking.STATUS_PENDING_PAYMENT,
          "txnId" to txnId,
          "googleMapsUrl" to cleanMapsUrl,
          "latitude" to draft.latitude,
          "longitude" to draft.longitude,
          "documentType" to cleanDocumentType,
          "documentUrl" to cleanDocumentUrl,
          "showAtInstallation" to draft.showAtInstallation,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val payload = rawPayload.filterValues { it != null }

      val batch = firestore.batch()
      batch.set(bookingRef, payload)
      batch.set(customerRef, payload, SetOptions.merge())
      if (safeLeadId.isNotBlank()) {
        val leadRef = firestore.collection(COLLECTION_PARTIAL_LEADS).document(safeLeadId)
        batch.set(
          leadRef,
          mapOf(
            "leadId" to safeLeadId,
            "source" to KycDocumentTypes.APP_SOURCE,
            "status" to "Converted",
            "bookingId" to bookingRef.id,
            "txnId" to txnId,
            "documentType" to cleanDocumentType,
            "documentUrl" to cleanDocumentUrl,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
          SetOptions.merge(),
        )
      }
      batch.commit().await()

      Result.success(
        BookingConfirmation(
          bookingId = bookingRef.id,
          leadId = safeLeadId,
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
          documentType = cleanDocumentType,
          documentUrl = cleanDocumentUrl,
          checkoutUrlLaunched = null,
          checkoutError = null,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, bookingRef.path)
      Result.failure(e)
    }
  }

  private fun generateTxnId(): String {
    val suffix = String.format(Locale.US, "%04d", Random.nextInt(1000, 9999))
    return "OCF-${System.currentTimeMillis()}-$suffix"
  }

  companion object {
    const val COLLECTION_BOOKINGS = "bookings"
    const val COLLECTION_CUSTOMERS = "customers"
    const val COLLECTION_PARTIAL_LEADS = "partial_leads"
    val INDIAN_MOBILE_REGEX = Regex("^[6-9][0-9]{9}$")
    val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
  }
}
