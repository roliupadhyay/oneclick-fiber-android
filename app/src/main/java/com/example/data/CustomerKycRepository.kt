package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale

enum class KycDocumentSlot(
  val storageKey: String,
  val label: String,
) {
  LIVE_PHOTO("live_photo", "Live Photo"),
  ID_FRONT("id_front", "ID Proof Front"),
  ID_BACK("id_back", "ID Proof Back"),
}

data class CustomerKycDraft(
  val livePhotoUri: Uri? = null,
  val idFrontUri: Uri? = null,
  val idBackUri: Uri? = null,
) {
  val selectedCount: Int
    get() = listOfNotNull(livePhotoUri, idFrontUri, idBackUri).size

  val hasAnySelection: Boolean
    get() = selectedCount > 0

  val isComplete: Boolean
    get() = livePhotoUri != null && idFrontUri != null && idBackUri != null

  fun uriFor(slot: KycDocumentSlot): Uri? =
    when (slot) {
      KycDocumentSlot.LIVE_PHOTO -> livePhotoUri
      KycDocumentSlot.ID_FRONT -> idFrontUri
      KycDocumentSlot.ID_BACK -> idBackUri
    }

  fun withUri(slot: KycDocumentSlot, uri: Uri?): CustomerKycDraft =
    when (slot) {
      KycDocumentSlot.LIVE_PHOTO -> copy(livePhotoUri = uri)
      KycDocumentSlot.ID_FRONT -> copy(idFrontUri = uri)
      KycDocumentSlot.ID_BACK -> copy(idBackUri = uri)
    }
}

data class UploadedKycResult(
  val updatedDocIds: List<String>,
  val livePhotoUrl: String,
  val idFrontUrl: String,
  val idBackUrl: String,
)

/**
 * Handles customer Broadband KYC photo capture/selection, image compression,
 * Firebase Storage upload, and customer-scoped Firestore `customers` update (`kycStatus: "submitted"`).
 */
class CustomerKycRepository(
  private val firestore: FirebaseFirestore?,
  private val storage: FirebaseStorage?,
) {

  suspend fun submitBroadbandKyc(
    context: Context,
    session: VerifiedCustomerSession,
    summary: CustomerAccountSummary,
    draft: CustomerKycDraft,
  ): Result<UploadedKycResult> {
    if (!draft.isComplete) {
      return Result.failure(
        IllegalArgumentException("Please capture or upload your Live Photo, ID Proof Front, and ID Proof Back."),
      )
    }
    val firebaseStorage =
      storage
        ?: return Result.failure(IllegalStateException("Cloud file storage is unavailable right now."))
    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Customer database is unavailable right now."))

    val ownerKey = resolveSafeOwnerKey(session, summary)
    if (ownerKey.isBlank()) {
      return Result.failure(
        IllegalStateException("Customer account details are still syncing. Please wait a moment and try again."),
      )
    }

    return try {
      val timestamp = System.currentTimeMillis()
      val livePhotoUrl =
        uploadSlotImage(
          context = context,
          firebaseStorage = firebaseStorage,
          ownerKey = ownerKey,
          slot = KycDocumentSlot.LIVE_PHOTO,
          uri = draft.livePhotoUri!!,
          timestamp = timestamp,
        )
      val idFrontUrl =
        uploadSlotImage(
          context = context,
          firebaseStorage = firebaseStorage,
          ownerKey = ownerKey,
          slot = KycDocumentSlot.ID_FRONT,
          uri = draft.idFrontUri!!,
          timestamp = timestamp,
        )
      val idBackUrl =
        uploadSlotImage(
          context = context,
          firebaseStorage = firebaseStorage,
          ownerKey = ownerKey,
          slot = KycDocumentSlot.ID_BACK,
          uri = draft.idBackUri!!,
          timestamp = timestamp,
        )

      val targetRefs = resolveCustomerDocumentRefs(db, session, summary)
      val payload =
        buildSubmittedKycUpdatePayload(
          livePhotoUrl = livePhotoUrl,
          idFrontUrl = idFrontUrl,
          idBackUrl = idBackUrl,
          userId = summary.userId.ifBlank { session.customerId.orEmpty() },
          mobile =
            summary.mobile.ifBlank {
              if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
              else ""
            },
        )

      val updatedIds =
        if (targetRefs.isNotEmpty()) {
          val batch = db.batch()
          targetRefs.forEach { ref -> batch.set(ref, payload, SetOptions.merge()) }
          batch.commit().await()
          targetRefs.map { it.id }
        } else {
          val fallbackRef = db.collection(BookingRepository.COLLECTION_CUSTOMERS).document(ownerKey)
          fallbackRef.set(payload, SetOptions.merge()).await()
          listOf(fallbackRef.id)
        }

      Result.success(
        UploadedKycResult(
          updatedDocIds = updatedIds,
          livePhotoUrl = livePhotoUrl,
          idFrontUrl = idFrontUrl,
          idBackUrl = idBackUrl,
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, BookingRepository.COLLECTION_CUSTOMERS)
      Result.failure(e)
    }
  }

  private suspend fun uploadSlotImage(
    context: Context,
    firebaseStorage: FirebaseStorage,
    ownerKey: String,
    slot: KycDocumentSlot,
    uri: Uri,
    timestamp: Long,
  ): String {
    val prepared = readAndCompressImage(context, uri, slot)
    val objectPath = "customer_kyc/$ownerKey/${slot.storageKey}_$timestamp.${prepared.extension}"
    val ref = firebaseStorage.reference.child(objectPath)
    val metadata = StorageMetadata.Builder().setContentType(prepared.mimeType).build()
    ref.putBytes(prepared.bytes, metadata).await()
    return ref.downloadUrl.await().toString()
  }

  private suspend fun resolveCustomerDocumentRefs(
    db: FirebaseFirestore,
    session: VerifiedCustomerSession,
    summary: CustomerAccountSummary,
  ): List<DocumentReference> {
    val matchedRefs = linkedMapOf<String, DocumentReference>()
    val collection = db.collection(BookingRepository.COLLECTION_CUSTOMERS)

    val directDocId = summary.customerDocId.trim()
    if (directDocId.isNotBlank()) {
      val snapshot = runCatching { collection.document(directDocId).get().await() }.getOrNull()
      if (snapshot != null && snapshot.exists() && BookingRepository.documentBelongsToSession(snapshot.data, session)) {
        matchedRefs[snapshot.reference.path] = snapshot.reference
      }
    }

    val cleanUserId = summary.userId.ifBlank { session.customerId.orEmpty() }.trim()
    if (cleanUserId.isNotBlank()) {
      val userIdSnap =
        runCatching { collection.whereEqualTo("userId", cleanUserId).limit(5).get().await() }.getOrNull()
      userIdSnap?.documents
        ?.filter { BookingRepository.documentBelongsToSession(it.data, session) }
        ?.forEach { doc -> matchedRefs[doc.reference.path] = doc.reference }
    }

    if (matchedRefs.isEmpty()) {
      if (session.channel == OtpChannel.EMAIL) {
        val email = session.identifier.trim().lowercase(Locale.US)
        if (email.isNotBlank()) {
          val emailSnap =
            runCatching { collection.whereEqualTo("email", email).limit(5).get().await() }.getOrNull()
          emailSnap?.documents
            ?.filter { BookingRepository.documentBelongsToSession(it.data, session) }
            ?.forEach { doc -> matchedRefs[doc.reference.path] = doc.reference }
        }
      } else {
        val mobile =
          summary.mobile.ifBlank { session.identifier }.filter(Char::isDigit).takeLast(10)
        if (mobile.length == 10) {
          val mobileSnap =
            runCatching { collection.whereEqualTo("mobile", mobile).limit(5).get().await() }.getOrNull()
          mobileSnap?.documents
            ?.filter { BookingRepository.documentBelongsToSession(it.data, session) }
            ?.forEach { doc -> matchedRefs[doc.reference.path] = doc.reference }
        }
      }
    }

    return matchedRefs.values.toList()
  }

  private suspend fun readAndCompressImage(
    context: Context,
    uri: Uri,
    slot: KycDocumentSlot,
  ): PreparedKycUpload =
    withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      var sizeBytes: Long? = null
      resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (idx >= 0 && !cursor.isNull(idx)) {
            sizeBytes = cursor.getLong(idx)
          }
        }
      }
      if (sizeBytes != null && sizeBytes!! > MAX_RAW_INPUT_BYTES) {
        throw IllegalArgumentException("${slot.label} image is larger than 15 MB. Please choose a smaller photo.")
      }

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }

      if (bounds.outWidth > 0 && bounds.outHeight > 0) {
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
          resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
          }
        if (decoded != null) {
          val scaled = downscaleIfNeeded(decoded, MAX_DIMENSION_PX)
          val out = ByteArrayOutputStream()
          scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
          if (scaled !== decoded) decoded.recycle()
          scaled.recycle()
          val bytes = out.toByteArray()
          if (bytes.isNotEmpty() && bytes.size <= KycDocumentTypes.MAX_FILE_SIZE_BYTES) {
            return@withContext PreparedKycUpload(
              bytes = bytes,
              mimeType = "image/jpeg",
              extension = "jpg",
            )
          }
        }
      }

      val rawBytes =
        resolver.openInputStream(uri)?.use { it.readBytes() }
          ?: throw IllegalStateException("Could not read ${slot.label} image from device.")
      if (rawBytes.isEmpty()) {
        throw IllegalStateException("Selected ${slot.label} file is empty.")
      }
      if (rawBytes.size > KycDocumentTypes.MAX_FILE_SIZE_BYTES) {
        throw IllegalArgumentException("${slot.label} must be 10 MB or smaller.")
      }
      val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
      val extension = if (mimeType.contains("png")) "png" else "jpg"
      PreparedKycUpload(bytes = rawBytes, mimeType = mimeType, extension = extension)
    }

  private fun calculateInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    var inSampleSize = 1
    var halfW = width / 2
    var halfH = height / 2
    while (halfW / inSampleSize >= maxDimension || halfH / inSampleSize >= maxDimension) {
      inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
  }

  private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
    val maxSide = maxOf(bitmap.width, bitmap.height)
    if (maxSide <= maxDimension || maxSide <= 0) return bitmap
    val ratio = maxDimension.toFloat() / maxSide.toFloat()
    val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
    val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
  }

  private data class PreparedKycUpload(
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String,
  )

  companion object {
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 84
    private const val MAX_RAW_INPUT_BYTES = 15L * 1024L * 1024L

    fun createCameraTempUri(
      context: Context,
      slot: KycDocumentSlot,
    ): Uri {
      val kycDir = File(context.cacheDir, "kyc").apply { mkdirs() }
      val file = File(kycDir, "kyc_${slot.storageKey}_${System.currentTimeMillis()}.jpg")
      return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun resolveSafeOwnerKey(
      session: VerifiedCustomerSession,
      summary: CustomerAccountSummary,
    ): String {
      val raw =
        summary.userId
          .ifBlank { session.customerId.orEmpty() }
          .ifBlank { session.identifier }
          .trim()
      return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_').take(64)
    }

    fun buildSubmittedKycUpdatePayload(
      livePhotoUrl: String,
      idFrontUrl: String,
      idBackUrl: String,
      userId: String = "",
      mobile: String = "",
    ): Map<String, Any> =
      mutableMapOf<String, Any>(
        "kycStatus" to "submitted",
        "kyc_status" to "submitted",
        "kycLivePhotoUrl" to livePhotoUrl,
        "kycIdFrontUrl" to idFrontUrl,
        "kycIdBackUrl" to idBackUrl,
        "kycDocuments" to
          mapOf(
            "livePhotoUrl" to livePhotoUrl,
            "idFrontUrl" to idFrontUrl,
            "idBackUrl" to idBackUrl,
          ),
        "kycSubmittedAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).apply {
        val cleanUserId = userId.trim()
        val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
        if (cleanUserId.isNotBlank()) put("userId", cleanUserId)
        if (cleanMobile.length == 10) put("mobile", cleanMobile)
      }
  }
}
