package com.example.data

import android.net.Uri
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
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
      val completionOtp = TechnicianTrackingHelper.generateCompletionOtp()
      val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_NEW)
      val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()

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
          "completionOtp" to completionOtp,
          "technicianStatus" to ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
          "txnId" to txnId,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "planPackage" to "Fiber Connection • ₹300",
          "paymentMethod" to "PayU UPI",
          "utr" to txnId,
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
            "completionOtp" to completionOtp,
            "technicianStatus" to ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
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
          completionOtp = completionOtp,
          technicianStatus = ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, bookingRef.path)
      Result.failure(e)
    }
  }

  fun observeTrackedBookings(
    query: String? = null,
    session: VerifiedCustomerSession? = null,
  ): Flow<List<TrackedBookingStatus>> = callbackFlow {
    val firestore = db
    if (firestore == null) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val trimmedQuery = query?.trim().orEmpty()
    val digitsQuery = trimmedQuery.filter(Char::isDigit).takeLast(10)
    val isMobileQuery = INDIAN_MOBILE_REGEX.matches(digitsQuery)
    val registrations = mutableListOf<ListenerRegistration>()
    val byId = linkedMapOf<String, TrackedBookingStatus>()

    fun emitSorted() {
      trySend(byId.values.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L })
    }

    when {
      isMobileQuery -> {
        val reg =
          firestore
            .collection(COLLECTION_BOOKINGS)
            .whereEqualTo("mobile", digitsQuery)
            .limit(20)
            .addSnapshotListener { snapshot, error ->
              if (error != null) {
                handleFirestoreError(error, OperationType.LIST, COLLECTION_BOOKINGS)
                emitSorted()
                return@addSnapshotListener
              }
              byId.clear()
              snapshot?.documents?.mapNotNull { it.toTrackedBookingOrNull() }?.forEach {
                byId[it.bookingId] = it
              }
              emitSorted()
            }
        registrations.add(reg)
      }

      trimmedQuery.length >= 6 -> {
        val reg =
          firestore
            .collection(COLLECTION_BOOKINGS)
            .document(trimmedQuery)
            .addSnapshotListener { snapshot, error ->
              if (error != null) {
                handleFirestoreError(error, OperationType.GET, "$COLLECTION_BOOKINGS/$trimmedQuery")
                emitSorted()
                return@addSnapshotListener
              }
              byId.clear()
              snapshot?.takeIf { it.exists() }?.toTrackedBookingOrNull()?.let {
                byId[it.bookingId] = it
              }
              emitSorted()
            }
        registrations.add(reg)
      }

      session != null -> {
        val field =
          if (session.channel == OtpChannel.EMAIL) "email" to session.identifier.trim().lowercase()
          else "mobile" to session.identifier.filter(Char::isDigit).takeLast(10)
        if (field.second.isNotBlank()) {
          val reg =
            firestore
              .collection(COLLECTION_BOOKINGS)
              .whereEqualTo(field.first, field.second)
              .limit(20)
              .addSnapshotListener { snapshot, error ->
                if (error != null) {
                  handleFirestoreError(error, OperationType.LIST, COLLECTION_BOOKINGS)
                  emitSorted()
                  return@addSnapshotListener
                }
                byId.clear()
                snapshot?.documents?.mapNotNull { it.toTrackedBookingOrNull() }?.forEach {
                  byId[it.bookingId] = it
                }
                emitSorted()
              }
          registrations.add(reg)
        } else {
          trySend(emptyList())
        }
      }

      else -> trySend(emptyList())
    }

    awaitClose { registrations.forEach { it.remove() } }
  }

  private fun DocumentSnapshot.toTrackedBookingOrNull(): TrackedBookingStatus? {
    val data = data ?: return null
    val fullName =
      ((data["fullName"] as? String) ?: (data["name"] as? String))?.trim().orEmpty()
    val mobile = (data["mobile"] as? String)?.trim().orEmpty()
    val status = (data["status"] as? String)?.trim().orEmpty().ifBlank { ConnectionBooking.STATUS_PENDING_PAYMENT }
    val paymentStatus = (data["paymentStatus"] as? String)?.trim().orEmpty().ifBlank { status }
    val technicianStatus =
      (data["technicianStatus"] as? String)?.trim().orEmpty().ifBlank {
        ConnectionBooking.STATUS_AWAITING_TECHNICIAN
      }
    val techName =
      ((data["technicianName"] as? String) ?: (data["assignedTechnician"] as? String))?.trim().orEmpty()
    val techPhone = (data["technicianPhone"] as? String)?.trim().orEmpty()
    val completionOtp =
      ((data["completionOtp"] as? String) ?: (data["completionOtp"] as? Number)?.toString())
        ?.trim()
        .orEmpty()
    val docUrl = (data["documentUrl"] as? String)?.trim().orEmpty()
    val docType = (data["documentType"] as? String)?.trim().orEmpty()
    val kycStatus =
      when {
        docUrl == KycDocumentTypes.SHOW_AT_INSTALLATION -> "Show at Installation"
        docUrl.startsWith("http") -> "$docType (Uploaded)"
        docType.isNotBlank() -> docType
        else -> "Pending"
      }

    val trackingStep =
      TechnicianTrackingHelper.deriveBookingStep(
        status = status,
        paymentStatus = paymentStatus,
        technicianStatus = technicianStatus,
        technicianName = techName,
      )
    val normalizedStatus = "$status $paymentStatus $technicianStatus".lowercase(Locale.US)
    val stepIndex =
      when {
        trackingStep >= 3 -> 3
        trackingStep == 2 -> 2
        normalizedStatus.contains("paid") ||
          normalizedStatus.contains("success") ||
          normalizedStatus.contains("confirm") -> 1
        else -> 0
      }

    return TrackedBookingStatus(
      bookingId = id,
      txnId = (data["txnId"] as? String)?.trim().orEmpty(),
      trackId = (data["trackId"] as? String)?.trim().orEmpty().ifBlank { "NEW/${id.takeLast(5).uppercase(Locale.US)}" },
      invoiceNo = (data["invoiceNo"] as? String)?.trim().orEmpty().ifBlank { "OCF-INV-${id.takeLast(6).uppercase(Locale.US)}" },
      planPackage = (data["planPackage"] as? String)?.trim().orEmpty().ifBlank { "Fiber Connection • ₹300" },
      paymentMethod = (data["paymentMethod"] as? String)?.trim().orEmpty().ifBlank { "PayU UPI" },
      utr = (data["utr"] as? String)?.trim().orEmpty().ifBlank { data["txnId"] as? String ?: "" },
      fullName = fullName,
      mobile = mobile,
      address = (data["address"] as? String)?.trim().orEmpty(),
      area = (data["area"] as? String)?.trim().orEmpty(),
      building = (data["building"] as? String)?.trim().orEmpty(),
      flatNo = (data["flatNo"] as? String)?.trim().orEmpty(),
      status = status,
      paymentStatus = paymentStatus,
      kycStatus = kycStatus,
      technicianStatus = technicianStatus,
      technicianName = techName,
      technicianPhone = techPhone,
      completionOtp = completionOtp,
      currentStepIndex = stepIndex,
      googleMapsUrl = (data["googleMapsUrl"] as? String)?.trim(),
      createdAt = get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp,
    )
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
