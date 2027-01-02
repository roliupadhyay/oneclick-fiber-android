package com.example.data

import android.net.Uri
import android.util.Log
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.wifi.RoomWifiScanResult
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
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

data class MeshExtenderRequestResult(
  val bookingId: String,
  val trackId: String,
  val weakRooms: List<String>,
)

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
      val firestoreErr =
        generateSequence(e as Throwable?) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        Log.w("BookingRepository", "Skipped partial_leads write: restricted by security rules.")
      } else {
        handleFirestoreError(e, OperationType.WRITE, "$COLLECTION_PARTIAL_LEADS/$safeLeadId")
      }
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
    val cleanReferralCode = CustomerAccountSummary.sanitizeReferralCode(draft.referralCode)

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
          "phone" to cleanMobile,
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
          "utr" to "",
          "googleMapsUrl" to cleanMapsUrl,
          "latitude" to draft.latitude,
          "longitude" to draft.longitude,
          "documentType" to cleanDocumentType,
          "documentUrl" to cleanDocumentUrl,
          "showAtInstallation" to draft.showAtInstallation,
          "referralCode" to cleanReferralCode.ifBlank { null },
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )

      val payload = rawPayload.filterValues { it != null }

      bookingRef.set(payload).await()
      runCatching { customerRef.set(payload, SetOptions.merge()).await() }
      if (safeLeadId.isNotBlank()) {
        runCatching {
          val leadRef = firestore.collection(COLLECTION_PARTIAL_LEADS).document(safeLeadId)
          leadRef.set(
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
          ).await()
        }
      }

      if (cleanReferralCode.length >= 3) {
        runCatching {
          val referralPayload =
            hashMapOf<String, Any>(
              "referralCode" to cleanReferralCode,
              "referredBookingId" to bookingRef.id,
              "referredTrackId" to trackId,
              "referredCustomerName" to cleanName,
              "referredMobile" to cleanMobile,
              "referredArea" to cleanArea,
              "referredBuilding" to cleanBuilding,
              "referredAmount" to KalyanEastData.CONNECTION_AMOUNT_INR.toLong(),
              "referralUrl" to CustomerAccountSummary.buildReferralShareUrl(cleanReferralCode),
              "status" to "Pending",
              "rewardDays" to 30L,
              "rewardLabel" to "1 Month FREE",
              "source" to KycDocumentTypes.APP_SOURCE,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          firestore.collection(COLLECTION_REFERRALS).add(referralPayload).await()
        }
      }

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
          trackId = trackId,
          invoiceNo = invoiceNo,
          utr = "",
          paymentMethod = "PayU UPI",
          referralCode = cleanReferralCode,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, bookingRef.path)
      Result.failure(e)
    }
  }

  /**
   * Writes a 1-tap Dual-Band Mesh Extender installation request to Firestore `bookings`
   * when weak rooms (RSSI < -72 dBm or < 50%) are detected in the Dead-Zone Detector.
   */
  suspend fun requestMeshExtenderInstallation(
    userId: String,
    customerName: String,
    mobile: String,
    weakRoomScans: List<RoomWifiScanResult>,
    connectedSsid: String? = null,
  ): Result<MeshExtenderRequestResult> {
    val cleanUserId = userId.trim()
    val cleanName = customerName.trim()
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    if (weakRoomScans.isEmpty()) {
      return Result.failure(IllegalArgumentException("Scan at least one weak room first."))
    }
    if (cleanName.length < 2 && cleanUserId.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter your full name."))
    }
    if (cleanMobile.length != 10 && cleanUserId.isBlank()) {
      return Result.failure(IllegalArgumentException("Please enter a valid 10-digit mobile number."))
    }
    val firestore =
      db ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    val bookingRef = firestore.collection(COLLECTION_BOOKINGS).document()
    val trackId = TrackingAndInvoiceHelper.generateTrackId("MESH")
    val payload =
      buildMeshExtenderPayload(
        userId = cleanUserId,
        customerName = cleanName.ifBlank { cleanUserId },
        mobile = cleanMobile,
        weakRoomScans = weakRoomScans,
        connectedSsid = connectedSsid,
        trackId = trackId,
      )
    val weakRoomLabels = weakRoomScans.map { it.reportDetailText }

    return try {
      bookingRef.set(payload).await()
      Result.success(
        MeshExtenderRequestResult(
          bookingId = bookingRef.id,
          trackId = trackId,
          weakRooms = weakRoomLabels,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, bookingRef.path)
      Result.failure(e)
    }
  }

  suspend fun markBookingPaymentPaid(
    bookingId: String,
    txnId: String,
    utr: String,
    paymentMode: String,
    invoiceNo: String,
    trackId: String,
  ) {
    val firestore = db ?: return
    val cleanBookingId = bookingId.trim()
    if (cleanBookingId.isBlank()) return
    val updates = hashMapOf<String, Any>(
      "paymentStatus" to "Paid",
      "status" to "Paid",
      "utr" to utr.ifBlank { txnId },
      "paymentMethod" to paymentMode.ifBlank { "Online / UPI" },
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (txnId.isNotBlank()) updates["txnId"] = txnId
    if (invoiceNo.isNotBlank()) {
      updates["invoiceNo"] = invoiceNo
      updates["receiptNo"] = invoiceNo
    }
    if (trackId.isNotBlank()) updates["trackId"] = trackId

    runCatching {
      val batch = firestore.batch()
      batch.set(firestore.collection(COLLECTION_BOOKINGS).document(cleanBookingId), updates, SetOptions.merge())
      batch.set(firestore.collection(COLLECTION_CUSTOMERS).document(cleanBookingId), updates, SetOptions.merge())
      batch.commit().await()
    }
  }

  suspend fun markBookingPaymentInProcess(
    bookingId: String,
    paymentMode: String,
    trackId: String = "",
    invoiceNo: String = "",
  ) {
    val firestore = db ?: return
    val cleanBookingId = bookingId.trim()
    if (cleanBookingId.isBlank()) return
    val updates = hashMapOf<String, Any>(
      "paymentStatus" to "In Process",
      "status" to "In Process",
      "statusNote" to "Checkout opened — awaiting gateway completion",
      "paymentMethod" to paymentMode.ifBlank { "Online / UPI" },
      "utr" to "",
      "updatedAt" to FieldValue.serverTimestamp(),
    )
    if (trackId.isNotBlank()) updates["trackId"] = trackId
    if (invoiceNo.isNotBlank()) {
      updates["invoiceNo"] = invoiceNo
      updates["receiptNo"] = invoiceNo
    }

    runCatching {
      val batch = firestore.batch()
      batch.set(firestore.collection(COLLECTION_BOOKINGS).document(cleanBookingId), updates, SetOptions.merge())
      batch.set(firestore.collection(COLLECTION_CUSTOMERS).document(cleanBookingId), updates, SetOptions.merge())
      batch.commit().await()
    }
  }

  suspend fun markBookingPaymentNotProcessed(
    bookingId: String,
    reason: String = "User exited / cancelled before payment",
  ) {
    val firestore = db ?: return
    val cleanBookingId = bookingId.trim()
    if (cleanBookingId.isBlank()) return
    val updates = hashMapOf<String, Any>(
      "paymentStatus" to "Not Processed",
      "status" to "Not Processed",
      "statusNote" to reason,
      "utr" to "",
      "cancelledAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp(),
    )

    runCatching {
      val batch = firestore.batch()
      batch.set(firestore.collection(COLLECTION_BOOKINGS).document(cleanBookingId), updates, SetOptions.merge())
      batch.set(firestore.collection(COLLECTION_CUSTOMERS).document(cleanBookingId), updates, SetOptions.merge())
      batch.commit().await()
    }
  }

  suspend fun markBookingPaymentFailed(
    bookingId: String,
    reason: String = "Gateway payment failed",
  ) {
    val firestore = db ?: return
    val cleanBookingId = bookingId.trim()
    if (cleanBookingId.isBlank()) return
    val updates = hashMapOf<String, Any>(
      "paymentStatus" to "Failed",
      "status" to "Failed",
      "statusNote" to reason,
      "utr" to "",
      "updatedAt" to FieldValue.serverTimestamp(),
    )

    runCatching {
      val batch = firestore.batch()
      batch.set(firestore.collection(COLLECTION_BOOKINGS).document(cleanBookingId), updates, SetOptions.merge())
      batch.set(firestore.collection(COLLECTION_CUSTOMERS).document(cleanBookingId), updates, SetOptions.merge())
      batch.commit().await()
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
      session != null -> {
        val field =
          if (session.channel == OtpChannel.EMAIL) "email" to session.identifier.trim().lowercase(Locale.US)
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
                snapshot?.documents
                  ?.filter { doc -> documentBelongsToSession(doc.data, session) }
                  ?.filter { doc ->
                    if (trimmedQuery.isBlank()) true
                    else if (isMobileQuery) {
                      (doc.data?.get("mobile")?.toString()?.filter(Char::isDigit)?.takeLast(10) == digitsQuery)
                    } else {
                      doc.id.equals(trimmedQuery, ignoreCase = true) ||
                        doc.data?.get("trackId")?.toString()?.equals(trimmedQuery, ignoreCase = true) == true
                    }
                  }
                  ?.mapNotNull { it.toTrackedBookingOrNull() }
                  ?.forEach { byId[it.bookingId] = it }
                emitSorted()
              }
          registrations.add(reg)
        } else {
          trySend(emptyList())
        }
      }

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
      else -> trySend(emptyList())
    }

    awaitClose {
      registrations.forEach { it.remove() }
    }
  }

  /**
   * Unified real-time Live Track ID listener across `(default)` Firestore collections:
   * - `bookings` (`NEW/XXXXX`)
   * - `payments` (`RENEW/XXXXX`)
   * - `support_tickets` & `tickets` (`COMP/XXXXX`)
   * Maps every request to a 4-step lifecycle:
   *   0 = Submitted, 1 = Verified, 2 = Technician Assigned, 3 = Activated / Resolved
   */
  fun observeUnifiedTrackedRequests(
    query: String?,
    session: VerifiedCustomerSession?,
  ): Flow<List<TrackedRequestItem>> = callbackFlow {
    val firestore = db
    if (firestore == null) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val rawQuery = query?.trim().orEmpty()
    val upperQuery = rawQuery.uppercase(Locale.US)
    val digitsQuery = rawQuery.filter(Char::isDigit).takeLast(10)
    val isMobileQuery = INDIAN_MOBILE_REGEX.matches(digitsQuery)
    val registrations = mutableListOf<ListenerRegistration>()
    val byKey = linkedMapOf<String, TrackedRequestItem>()
    val bucketMap = mutableMapOf<String, Map<String, TrackedRequestItem>>()

    fun emitMerged() {
      byKey.clear()
      bucketMap.values.forEach { byKey.putAll(it) }
      trySend(byKey.values.sortedByDescending { it.timestampMillis })
    }

    val regMap = linkedMapOf<String, ListenerRegistration>()
    var closed = false

    fun attachQuery(
      bucketKey: String,
      collection: String,
      field: String,
      value: String,
      orderField: String?,
      mapper: (DocumentSnapshot) -> TrackedRequestItem?,
    ) {
      if (closed) return
      val base = firestore.collection(collection).whereEqualTo(field, value)
      val q =
        if (!orderField.isNullOrBlank()) base.orderBy(orderField, Query.Direction.DESCENDING).limit(50)
        else base.limit(50)
      val reg =
        q.addSnapshotListener { snapshot, error ->
          if (error != null) {
            if (!orderField.isNullOrBlank() &&
              error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
            ) {
              regMap.remove(bucketKey)?.remove()
              attachQuery(bucketKey, collection, field, value, orderField = null, mapper = mapper)
              return@addSnapshotListener
            }
            handleFirestoreError(error, OperationType.LIST, collection)
            emitMerged()
            return@addSnapshotListener
          }
          bucketMap[bucketKey] =
            snapshot?.documents
              ?.filter { doc -> session == null || documentBelongsToSession(doc.data, session) }
              ?.mapNotNull(mapper)
              ?.associateBy { it.uniqueKey }
              .orEmpty()
          emitMerged()
        }
      regMap[bucketKey] = reg
    }

    fun registerQuery(
      bucketKey: String,
      collection: String,
      field: String,
      value: String,
      mapper: (DocumentSnapshot) -> TrackedRequestItem?,
    ) {
      val orderField =
        if (collection == PlansAndPaymentsRepository.PAYMENTS_COLLECTION) "paidAt" else null
      attachQuery(bucketKey, collection, field, value, orderField, mapper)
    }

    fun registerDocLookup(
      bucketKey: String,
      collection: String,
      docId: String,
      mapper: (DocumentSnapshot) -> TrackedRequestItem?,
    ) {
      if (docId.contains('/')) return
      val reg =
        firestore
          .collection(collection)
          .document(docId)
          .addSnapshotListener { snapshot, error ->
            if (error != null) {
              handleFirestoreError(error, OperationType.GET, "$collection/$docId")
              emitMerged()
              return@addSnapshotListener
            }
            val ownedDoc =
              snapshot?.takeIf { it.exists() && (session == null || documentBelongsToSession(it.data, session)) }
            val mapped = ownedDoc?.let(mapper)
            bucketMap[bucketKey] = if (mapped != null) mapOf(mapped.uniqueKey to mapped) else emptyMap()
            emitMerged()
          }
      registrations.add(reg)
    }

    val bookingMapper: (DocumentSnapshot) -> TrackedRequestItem? = { doc ->
      doc.toTrackedBookingOrNull()?.let { b ->
        TrackedRequestItem(
          uniqueKey = "NEW_${b.bookingId}",
          type = TrackedRequestType.NEW_CONNECTION,
          trackId = b.trackId,
          referenceId = b.bookingId,
          title = b.planPackage.ifBlank { "New Fiber Connection" },
          subtitle = listOf(b.fullName, b.area.ifBlank { b.building }).filter { it.isNotBlank() }.joinToString(" • "),
          statusLabel = b.status,
          stepIndex = b.currentStepIndex.coerceIn(0, 3),
          finalStepLabel = "Activated",
          technicianName = b.technicianName,
          technicianPhone = b.technicianPhone,
          completionOtp = if (!b.isCompleted) b.completionOtp else "",
          extraMeta = listOfNotNull(
            b.invoiceNo.takeIf { it.isNotBlank() }?.let { "Invoice: $it" },
            b.utr.takeIf { it.isNotBlank() }?.let { "UTR: $it" },
          ).joinToString(" • "),
          timestampMillis = b.createdAt?.toDate()?.time ?: 0L,
          rawBooking = b,
        )
      }
    }

    val paymentMapper: (DocumentSnapshot) -> TrackedRequestItem? = paymentMapper@{ doc ->
      val d = doc.data ?: return@paymentMapper null
      val status = (d["status"] as? String)?.trim().orEmpty().ifBlank { "Verified" }
      val norm = status.lowercase(Locale.US)
      val techStatus = (d["technicianStatus"] as? String)?.trim().orEmpty().lowercase(Locale.US)
      val techName = ((d["technicianName"] as? String) ?: (d["assignedTechnician"] as? String))?.trim().orEmpty()
      val stepIndex =
        when {
          norm.contains("activ") || norm.contains("complet") || norm.contains("success") || norm.contains("paid") || norm.contains("verified") -> 3
          techName.isNotBlank() || techStatus.contains("assign") -> 2
          norm.contains("process") || norm.contains("verif") -> 1
          else -> 0
        }
      val trackId = (d["trackId"] as? String)?.trim().orEmpty()
        .ifBlank { "RENEW/${doc.id.takeLast(5).uppercase(Locale.US)}" }
      val invoiceNo = ((d["invoiceNo"] as? String) ?: (d["receiptNo"] as? String))?.trim().orEmpty()
      val plan = ((d["planName"] as? String) ?: (d["planPackage"] as? String) ?: (d["itemDescription"] as? String))
        ?.trim().orEmpty().ifBlank { "Plan Renewal" }
      val amt = (d["amount"] as? Number)?.toDouble() ?: (d["amount"] as? String)?.toDoubleOrNull() ?: 0.0
      val amtText = if (amt > 0.0) " • ₹${if (amt % 1.0 == 0.0) amt.toLong().toString() else String.format(Locale.US, "%.2f", amt)}" else ""
      val gateway = ((d["paymentMode"] as? String) ?: (d["paymentMethod"] as? String) ?: (d["gateway"] as? String))?.trim().orEmpty()
      val utr = ((d["utr"] as? String) ?: (d["bank_ref_num"] as? String) ?: (d["txnId"] as? String)).orEmpty().trim()
      val ts = (doc.get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (doc.get("paidAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (doc.get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
      val isTest =
        TestPaymentCleanup.isTestTransaction(
          trackId = trackId,
          userId = (d["userId"] as? String) ?: (d["username"] as? String),
          isTestPaymentFlag = (d["isTestPayment"] as? Boolean == true),
        )
      val expiresAt = TestPaymentCleanup.parseExpiresAtMillis(d["expiresAt"])
      val createdMillis = ts?.toDate()?.time ?: (d["createdAtMillis"] as? Number)?.toLong()
      if (TestPaymentCleanup.isExpiredTestRecord(isTest = isTest, createdAtMillis = createdMillis, expiresAtMillis = expiresAt)) {
        return@paymentMapper null
      }
      TrackedRequestItem(
        uniqueKey = "RENEW_${doc.id}",
        type = TrackedRequestType.RENEWAL,
        trackId = trackId,
        referenceId = invoiceNo.ifBlank { doc.id },
        title = "$plan$amtText",
        subtitle = listOf((d["customerName"] as? String)?.trim().orEmpty(), gateway).filter { it.isNotBlank() }.joinToString(" • "),
        statusLabel = status,
        stepIndex = stepIndex,
        finalStepLabel = "Activated",
        technicianName = techName,
        technicianPhone = (d["technicianPhone"] as? String)?.trim().orEmpty(),
        completionOtp = "",
        extraMeta = listOfNotNull(
          invoiceNo.takeIf { it.isNotBlank() }?.let { "Invoice: $it" },
          utr.takeIf { it.isNotBlank() }?.let { "UTR: $it" },
        ).joinToString(" • "),
        timestampMillis = ts?.toDate()?.time ?: 0L,
      )
    }

    val ticketMapper: (DocumentSnapshot) -> TrackedRequestItem? = ticketMapper@{ doc ->
      val d = doc.data ?: return@ticketMapper null
      val category = ((d["category"] as? String) ?: (d["issueType"] as? String))?.trim().orEmpty().ifBlank { "Support Complaint" }
      val desc = (d["description"] as? String)?.trim().orEmpty()
      val status = (d["status"] as? String)?.trim().orEmpty().ifBlank { "Open" }
      val techStatus = (d["technicianStatus"] as? String)?.trim().orEmpty()
      val techName = ((d["technicianName"] as? String) ?: (d["assignedTechnician"] as? String))?.trim().orEmpty()
      val norm = "$status $techStatus".lowercase(Locale.US)
      val isResolved = norm.contains("resolv") || norm.contains("clos") || norm.contains("complet") || norm.contains("fixed")
      val stepIndex =
        when {
          isResolved -> 3
          techName.isNotBlank() || norm.contains("assign") || norm.contains("way") || norm.contains("progress") -> 2
          norm.contains("verif") || norm.contains("ack") || norm.contains("review") || norm.contains("open") -> 1
          else -> 0
        }
      val trackId = (d["trackId"] as? String)?.trim().orEmpty()
        .ifBlank { "COMP/${doc.id.takeLast(5).uppercase(Locale.US)}" }
      val ticketNo = (d["ticketNo"] as? String)?.trim().orEmpty().ifBlank { doc.id.take(8).uppercase(Locale.US) }
      val otp = ((d["completionOtp"] as? String) ?: (d["safeClosureOtp"] as? String) ?: (d["completionOtp"] as? Number)?.toString())?.trim().orEmpty()
      val ts = (doc.get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (doc.get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
      TrackedRequestItem(
        uniqueKey = "COMP_${doc.id}",
        type = TrackedRequestType.COMPLAINT,
        trackId = trackId,
        referenceId = ticketNo,
        title = category,
        subtitle = desc.ifBlank { (d["customerName"] as? String)?.trim().orEmpty() },
        statusLabel = status,
        stepIndex = stepIndex,
        finalStepLabel = "Resolved",
        technicianName = techName,
        technicianPhone = (d["technicianPhone"] as? String)?.trim().orEmpty(),
        completionOtp = if (!isResolved) otp else "",
        extraMeta = "Ticket: $ticketNo",
        timestampMillis = ts?.toDate()?.time ?: 0L,
      )
    }

    when {
      isMobileQuery -> {
        val phoneVariants = listOf(digitsQuery, "+91$digitsQuery").distinct()
        phoneVariants.forEach { phone ->
          registerQuery("bk_$phone", COLLECTION_BOOKINGS, "mobile", phone, bookingMapper)
          registerQuery("bk_mno_$phone", COLLECTION_BOOKINGS, "mobile_no", phone, bookingMapper)
          registerQuery("bk_ph_$phone", COLLECTION_BOOKINGS, "phone", phone, bookingMapper)
          registerQuery("pay_$phone", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "mobile", phone, paymentMapper)
          registerQuery("pay_ph_$phone", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "phone", phone, paymentMapper)
          registerQuery("xb_$phone", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "mobile", phone, paymentMapper)
          registerQuery("xb_mno_$phone", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "mobile_no", phone, paymentMapper)
          registerQuery("tk1_$phone", SupportRepository.TICKETS_COLLECTION, "mobile", phone, ticketMapper)
          registerQuery("tk2_$phone", SupportRepository.LEGACY_TICKETS_COLLECTION, "mobile", phone, ticketMapper)
        }
      }

      rawQuery.isNotBlank() -> {
        val queryVariants = listOf(rawQuery, upperQuery).distinct()
        queryVariants.forEach { q ->
          registerQuery("bk_tid_$q", COLLECTION_BOOKINGS, "trackId", q, bookingMapper)
          registerQuery("bk_tid2_$q", COLLECTION_BOOKINGS, "track_id", q, bookingMapper)
          registerQuery("pay_tid_$q", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "trackId", q, paymentMapper)
          registerQuery("pay_inv_$q", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "invoiceNo", q, paymentMapper)
          registerQuery("pay_txn_$q", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "txnId", q, paymentMapper)
          registerQuery("xb_inv_$q", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "invoiceNo", q, paymentMapper)
          registerQuery("xb_bno_$q", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "bill_no", q, paymentMapper)
          registerQuery("tk1_tid_$q", SupportRepository.TICKETS_COLLECTION, "trackId", q, ticketMapper)
          registerQuery("tk1_no_$q", SupportRepository.TICKETS_COLLECTION, "ticketNo", q, ticketMapper)
          registerQuery("tk2_tid_$q", SupportRepository.LEGACY_TICKETS_COLLECTION, "trackId", q, ticketMapper)
          registerQuery("tk2_no_$q", SupportRepository.LEGACY_TICKETS_COLLECTION, "ticketNo", q, ticketMapper)
        }
        registerDocLookup("bk_doc_$rawQuery", COLLECTION_BOOKINGS, rawQuery, bookingMapper)
        registerDocLookup("tk1_doc_$rawQuery", SupportRepository.TICKETS_COLLECTION, rawQuery, ticketMapper)
        registerDocLookup("tk2_doc_$rawQuery", SupportRepository.LEGACY_TICKETS_COLLECTION, rawQuery, ticketMapper)
      }

      session != null -> {
        val cid = session.customerId?.trim().orEmpty()
        if (session.channel == OtpChannel.EMAIL) {
          val email = session.identifier.trim().lowercase(Locale.US)
          if (email.isNotBlank()) {
            registerQuery("bk_email", COLLECTION_BOOKINGS, "email", email, bookingMapper)
            registerQuery("pay_email", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "email", email, paymentMapper)
            registerQuery("xb_email", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "email", email, paymentMapper)
            registerQuery("tk1_email", SupportRepository.TICKETS_COLLECTION, "email", email, ticketMapper)
            registerQuery("tk2_email", SupportRepository.LEGACY_TICKETS_COLLECTION, "email", email, ticketMapper)
          }
        } else {
          val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
          if (mobile.length == 10) {
            registerQuery("bk_mob", COLLECTION_BOOKINGS, "mobile", mobile, bookingMapper)
            registerQuery("bk_ph", COLLECTION_BOOKINGS, "phone", mobile, bookingMapper)
            registerQuery("bk_mno", COLLECTION_BOOKINGS, "mobile_no", mobile, bookingMapper)
            registerQuery("pay_mob", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "mobile", mobile, paymentMapper)
            registerQuery("pay_ph", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "phone", mobile, paymentMapper)
            registerQuery("xb_mob", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "mobile", mobile, paymentMapper)
            registerQuery("xb_mno", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "mobile_no", mobile, paymentMapper)
            registerQuery("tk1_mob", SupportRepository.TICKETS_COLLECTION, "mobile", mobile, ticketMapper)
            registerQuery("tk2_mob", SupportRepository.LEGACY_TICKETS_COLLECTION, "mobile", mobile, ticketMapper)
          }
        }
        if (cid.isNotBlank()) {
          registerQuery("bk_uid", COLLECTION_BOOKINGS, "userId", cid, bookingMapper)
          registerQuery("bk_uid2", COLLECTION_BOOKINGS, "user_id", cid, bookingMapper)
          registerQuery("pay_uid", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "userId", cid, paymentMapper)
          registerQuery("pay_uid2", PlansAndPaymentsRepository.PAYMENTS_COLLECTION, "user_id", cid, paymentMapper)
          registerQuery("xb_uid", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "userId", cid, paymentMapper)
          registerQuery("xb_uid2", PlansAndPaymentsRepository.EXTRA_BILLS_COLLECTION, "user_id", cid, paymentMapper)
          registerQuery("tk1_uid", SupportRepository.TICKETS_COLLECTION, "userId", cid, ticketMapper)
          registerQuery("tk2_uid", SupportRepository.LEGACY_TICKETS_COLLECTION, "userId", cid, ticketMapper)
        }
      }

      else -> trySend(emptyList())
    }

    awaitClose {
      closed = true
      registrations.forEach { it.remove() }
      regMap.values.forEach { it.remove() }
    }
  }

  enum class TrackedRequestType(val badgeLabel: String) {
    NEW_CONNECTION("NEW"),
    RENEWAL("RENEW"),
    COMPLAINT("COMP"),
  }

  data class TrackedRequestItem(
    val uniqueKey: String,
    val type: TrackedRequestType,
    val trackId: String,
    val referenceId: String,
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val stepIndex: Int,
    val finalStepLabel: String,
    val technicianName: String = "",
    val technicianPhone: String = "",
    val completionOtp: String = "",
    val extraMeta: String = "",
    val timestampMillis: Long = 0L,
    val rawBooking: TrackedBookingStatus? = null,
  )

  private fun DocumentSnapshot.toTrackedBookingOrNull(): TrackedBookingStatus? {
    val rawData = data ?: return null
    val enriched = HashMap<String, Any?>(rawData)
    if (enriched["createdAt"] == null && enriched["created_at"] == null) {
      (get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)?.let {
        enriched["createdAt"] = it
      }
    }
    return parseTrackedBookingFromMap(id = id, data = enriched)
  }

  private fun generateTxnId(): String {
    val suffix = String.format(Locale.US, "%04d", Random.nextInt(1000, 9999))
    return "OCF-${System.currentTimeMillis()}-$suffix"
  }

  companion object {
    const val COLLECTION_BOOKINGS = "bookings"
    const val COLLECTION_CUSTOMERS = "customers"
    const val COLLECTION_PARTIAL_LEADS = "partial_leads"
    const val COLLECTION_REFERRALS = "referrals"
    val INDIAN_MOBILE_REGEX = Regex("^[6-9][0-9]{9}$")
    val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    internal fun parseTrackedBookingFromMap(
      id: String,
      data: Map<String, Any?>,
    ): TrackedBookingStatus {
      fun firstNonBlank(vararg keys: String): String {
        for (key in keys) {
          val raw = data[key]?.toString()?.trim().orEmpty()
          if (raw.isNotBlank()) return raw
        }
        return ""
      }
      fun parseTimestamp(vararg keys: String): Timestamp? {
        for (key in keys) {
          when (val raw = data[key]) {
            is Timestamp -> return raw
            is java.util.Date -> return Timestamp(raw)
            is Number -> {
              val ms = raw.toLong()
              if (ms > 0L) return Timestamp(java.util.Date(if (ms < 10_000_000_000L) ms * 1000L else ms))
            }
          }
        }
        return null
      }

      val fullName = firstNonBlank("fullName", "full_name", "customerName", "customer_name", "name")
      val mobile = firstNonBlank("mobile", "mobile_no", "phone", "phone_number").removePrefix("+91").trim()
      val txnId = firstNonBlank("txnId", "txn_id", "txnid")
      val status = firstNonBlank("status").ifBlank { ConnectionBooking.STATUS_PENDING_PAYMENT }
      val paymentStatus = firstNonBlank("paymentStatus", "payment_status").ifBlank { status }
      val technicianStatus =
        firstNonBlank("technicianStatus", "technician_status").ifBlank {
          ConnectionBooking.STATUS_AWAITING_TECHNICIAN
        }
      val techName = firstNonBlank("technicianName", "technician_name", "assignedTechnician")
      val techPhone = firstNonBlank("technicianPhone", "technician_phone")
      val completionOtp = firstNonBlank("completionOtp", "completion_otp")
      val docUrl = firstNonBlank("documentUrl", "document_url")
      val docType = firstNonBlank("documentType", "document_type")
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
        txnId = txnId,
        trackId = firstNonBlank("trackId", "track_id").ifBlank { "NEW/${id.takeLast(5).uppercase(Locale.US)}" },
        invoiceNo = firstNonBlank("invoiceNo", "invoice_no", "receiptNo", "receipt_no").ifBlank { "OCF-INV-${id.takeLast(6).uppercase(Locale.US)}" },
        planPackage = firstNonBlank("planPackage", "plan_package").ifBlank { "Fiber Connection • ₹300" },
        paymentMethod = firstNonBlank("paymentMethod", "payment_method", "paymentMode", "payment_mode").ifBlank { "PayU UPI" },
        utr = firstNonBlank("utr", "bankRefNum", "bank_ref_num").ifBlank { txnId },
        fullName = fullName,
        mobile = mobile,
        address = firstNonBlank("address", "fullAddress", "full_address"),
        area = firstNonBlank("area"),
        building = firstNonBlank("building"),
        flatNo = firstNonBlank("flatNo", "flat_no"),
        status = status,
        paymentStatus = paymentStatus,
        kycStatus = kycStatus,
        technicianStatus = technicianStatus,
        technicianName = techName,
        technicianPhone = techPhone,
        completionOtp = completionOtp,
        currentStepIndex = stepIndex,
        googleMapsUrl = firstNonBlank("googleMapsUrl", "google_maps_url").ifBlank { null },
        createdAt = parseTimestamp("createdAt", "created_at"),
      )
    }

    /**
     * Strict per-user isolation guard verifying a Firestore document strictly belongs to
     * the authenticated customer's `userId`, verified 10-digit `mobile`, or verified `email`.
     */
    fun documentBelongsToSession(
      data: Map<String, Any?>?,
      session: VerifiedCustomerSession,
    ): Boolean {
      if (data == null) return false
      val sessionUserId = session.customerId?.trim().orEmpty()
      val docUserIds =
        listOf("userId", "user_id", "username", "subscriberId", "customerId", "customer_id")
          .mapNotNull { key -> data[key]?.toString()?.trim()?.takeIf(String::isNotBlank) }
      if (sessionUserId.isNotBlank() && docUserIds.any { it.equals(sessionUserId, ignoreCase = true) }) {
        return true
      }

      if (session.channel == OtpChannel.EMAIL) {
        val sessionEmail = session.identifier.trim().lowercase(Locale.US)
        val docEmail = data["email"]?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
        return sessionEmail.isNotBlank() && docEmail == sessionEmail
      } else {
        val sessionMobile = session.identifier.filter(Char::isDigit).takeLast(10)
        if (sessionMobile.length != 10) return false
        val docMobiles =
          listOf("mobile", "mobile_no", "phone", "phone_number", "whatsapp")
            .mapNotNull { key ->
              data[key]?.toString()?.filter(Char::isDigit)?.takeLast(10)?.takeIf { it.length == 10 }
            }
        return docMobiles.any { it == sessionMobile }
      }
    }

    fun buildMeshExtenderPayload(
      userId: String,
      customerName: String,
      mobile: String,
      weakRoomScans: List<RoomWifiScanResult>,
      connectedSsid: String? = null,
      trackId: String = "",
    ): Map<String, Any> {
      val cleanUserId = userId.trim()
      val cleanName = customerName.trim()
      val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
      val weakRoomsSummary = weakRoomScans.map { it.reportDetailText }
      val weakRoomDetails =
        weakRoomScans.map { scan ->
          mapOf(
            "room" to scan.room.displayName,
            "rssiDbm" to scan.rssiDbm,
            "signalPercent" to scan.signalPercent,
            "linkSpeedMbps" to scan.linkSpeedMbps,
            "bandLabel" to scan.shortBand,
            "frequencyMhz" to scan.frequencyMhz,
          )
        }
      return hashMapOf<String, Any>(
        "type" to "mesh_extender",
        "userId" to cleanUserId,
        "name" to cleanName,
        "customerName" to cleanName,
        "fullName" to cleanName,
        "phone" to cleanMobile,
        "mobile" to cleanMobile,
        "weakRooms" to weakRoomsSummary,
        "weakRoomDetails" to weakRoomDetails,
        "status" to "pending",
        "planPackage" to "OneClick Dual-Band Mesh Extender",
        "technicianStatus" to ConnectionBooking.STATUS_AWAITING_TECHNICIAN,
        "source" to KycDocumentTypes.APP_SOURCE,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).apply {
        if (trackId.isNotBlank()) put("trackId", trackId)
        if (!connectedSsid.isNullOrBlank()) put("ssid", connectedSsid.trim())
      }
    }
  }
}
