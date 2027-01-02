package com.example.data

import android.util.Log
import androidx.annotation.Keep
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.firebase.FirebaseProvider
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class ServiceRequestItem(
  @DocumentId val id: String = "",
  val type: String = "",
  val trackId: String = "",
  val invoiceNo: String = "",
  val customerName: String = "",
  val userId: String = "",
  val mobile: String = "",
  val summary: String = "",
  val status: String = "Pending",
  val timestamp: Timestamp? = null,
)

class ActivityAndServiceRepository(private val firestore: FirebaseFirestore?) {

  /**
   * Immediately logs every customer app action to `(default)` Firestore `customer_activities`.
   * Fire-and-forget safe wrapper: logs failures via handleFirestoreError without crashing UI flows.
   */
  suspend fun logActivity(
    type: String,
    customerName: String = "",
    userId: String = "",
    mobile: String = "",
    email: String = "",
    details: String = "",
    status: String = "Logged",
  ): Result<Unit> {
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val authUser = FirebaseProvider.authOrNull()?.currentUser ?: return Result.success(Unit)
    return try {
      val payload =
        hashMapOf<String, Any>(
          "type" to type,
          "customerUid" to authUser.uid,
          "customerName" to customerName.trim(),
          "userId" to userId.trim(),
          "mobile" to mobile.filter(Char::isDigit).takeLast(10),
          "status" to status,
          "timestamp" to FieldValue.serverTimestamp(),
        ).apply {
          if (email.isNotBlank()) put("email", email.trim())
          if (details.isNotBlank()) put("details", details.trim())
        }

      db.collection(ACTIVITIES_COLLECTION).add(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val firestoreErr =
        generateSequence(e as Throwable?) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        Log.w("ActivityAndServiceRepo", "Skipped customer_activities write: restricted by rules.")
      } else {
        handleFirestoreError(e, OperationType.CREATE, ACTIVITIES_COLLECTION)
      }
      Result.failure(e)
    }
  }

  suspend fun saveCustomerProfile(
    session: VerifiedCustomerSession,
    customerName: String,
    mobile: String,
    email: String,
    userId: String,
    currentBuildingArea: String,
  ): Result<Unit> {
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    val docId =
      userId.trim().takeIf { it.isNotBlank() }
        ?: cleanMobile.takeIf { it.length == 10 }
        ?: session.identifier.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    return try {
      val payload =
        hashMapOf<String, Any>(
          "customerName" to customerName.trim(),
          "mobile" to cleanMobile,
          "email" to email.trim(),
          "userId" to userId.trim(),
          "currentAddress" to currentBuildingArea.trim(),
          "verifiedChannel" to session.channel.apiKey,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db
        .collection(PROFILES_COLLECTION)
        .document(docId)
        .set(payload, SetOptions.merge())
        .await()

      logActivity(
        type = "PROFILE_UPDATE",
        customerName = customerName,
        userId = userId,
        mobile = cleanMobile,
        email = email,
        details = "Profile updated ($currentBuildingArea)",
        status = "Completed",
      )
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "$PROFILES_COLLECTION/$docId")
      Result.failure(e)
    }
  }

  suspend fun submitAddressUpdateRequest(
    customerName: String,
    userId: String,
    mobile: String,
    area: String,
    building: String,
    flatNo: String,
  ): Result<String> {
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    val formattedAddress = listOf(flatNo.trim(), building.trim(), area.trim()).filter { it.isNotBlank() }.joinToString(", ")
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_REQ)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()

    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    return try {
      val payload =
        hashMapOf<String, Any>(
          "type" to TYPE_ADDRESS_UPDATE,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "customerName" to customerName.trim(),
          "userId" to userId.trim(),
          "mobile" to cleanMobile,
          "newAddress" to formattedAddress,
          "area" to area.trim(),
          "building" to building.trim(),
          "flatNo" to flatNo.trim(),
          "status" to "Pending",
          "timestamp" to FieldValue.serverTimestamp(),
        )
      val ref = db.collection(SERVICE_REQUESTS_COLLECTION).add(payload).await()

      logActivity(
        type = TYPE_ADDRESS_UPDATE,
        customerName = customerName,
        userId = userId,
        mobile = cleanMobile,
        details = "Address update requested: $formattedAddress",
        status = "Pending",
      )
      Result.success(ref.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, SERVICE_REQUESTS_COLLECTION)
      Result.failure(e)
    }
  }

  suspend fun submitWifiPasswordChangeRequest(
    customerName: String,
    userId: String,
    mobile: String,
    newWifiPassword: String,
  ): Result<String> {
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_REQ)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    return try {
      val payload =
        hashMapOf<String, Any>(
          "type" to TYPE_WIFI_PASSWORD_CHANGE,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "customerName" to customerName.trim(),
          "userId" to userId.trim(),
          "mobile" to cleanMobile,
          "newWifiPassword" to newWifiPassword,
          "status" to "Pending",
          "timestamp" to FieldValue.serverTimestamp(),
        )
      val ref = db.collection(SERVICE_REQUESTS_COLLECTION).add(payload).await()

      // Do NOT duplicate plaintext Wi-Fi password into the general activity audit log
      logActivity(
        type = TYPE_WIFI_PASSWORD_CHANGE,
        customerName = customerName,
        userId = userId,
        mobile = cleanMobile,
        details = "Wi-Fi password change requested",
        status = "Pending",
      )
      Result.success(ref.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, SERVICE_REQUESTS_COLLECTION)
      Result.failure(e)
    }
  }

  suspend fun submitMacResetRequest(
    customerName: String,
    userId: String,
    mobile: String,
    remark: String,
  ): Result<String> {
    val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_REQ)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()
    val db =
      firestore ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    return try {
      val payload =
        hashMapOf<String, Any>(
          "type" to TYPE_MAC_RESET,
          "trackId" to trackId,
          "invoiceNo" to invoiceNo,
          "customerName" to customerName.trim(),
          "userId" to userId.trim(),
          "mobile" to cleanMobile,
          "macResetRequested" to true,
          "remark" to remark.trim(),
          "status" to "Pending",
          "timestamp" to FieldValue.serverTimestamp(),
        )
      val ref = db.collection(SERVICE_REQUESTS_COLLECTION).add(payload).await()

      logActivity(
        type = TYPE_MAC_RESET,
        customerName = customerName,
        userId = userId,
        mobile = cleanMobile,
        details = if (remark.isNotBlank()) "MAC reset requested: ${remark.trim()}" else "MAC reset requested",
        status = "Pending",
      )
      Result.success(ref.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, SERVICE_REQUESTS_COLLECTION)
      Result.failure(e)
    }
  }

  fun observeMyServiceRequests(session: VerifiedCustomerSession): Flow<List<ServiceRequestItem>> =
    callbackFlow {
      val filterField =
        when {
          !session.customerId.isNullOrBlank() -> "userId" to session.customerId.trim()
          session.channel != OtpChannel.EMAIL ->
            "mobile" to session.identifier.filter(Char::isDigit).takeLast(10)
          else -> null
        }

      val db = firestore
      if (db == null || filterField == null || filterField.second.isBlank()) {
        trySend(emptyList())
        awaitClose {}
        return@callbackFlow
      }

      val registration =
        db
          .collection(SERVICE_REQUESTS_COLLECTION)
          .whereEqualTo(filterField.first, filterField.second)
          .limit(30)
          .addSnapshotListener { snapshot, error ->
            if (error != null) {
              handleFirestoreError(error, OperationType.LIST, SERVICE_REQUESTS_COLLECTION)
              trySend(emptyList())
              return@addSnapshotListener
            }

            val items =
              snapshot
                ?.documents
                ?.mapNotNull { doc -> doc.toServiceRequestItem() }
                ?.sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                .orEmpty()
            trySend(items)
          }

      awaitClose { registration.remove() }
    }

  /**
   * Real-time 0-second listener on `(default)` Firestore `customers` collection
   * scoped strictly to the verified customer session (`userId`, `username`, `mobile`, `phone`, `email`).
   * Emits profile metadata and all `visibleToCustomer == true` PDF Document Vault entries.
   */
  fun observeCustomerVault(session: VerifiedCustomerSession): Flow<CustomerVaultSnapshot?> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val filters =
        buildList<Pair<String, String>> {
          val cid = session.customerId?.trim().orEmpty()
          if (cid.isNotBlank()) {
            add("userId" to cid)
            add("username" to cid)
          }
          if (session.channel == OtpChannel.EMAIL) {
            val email = session.identifier.trim().lowercase(java.util.Locale.ROOT)
            if (email.isNotBlank()) add("email" to email)
          } else {
            val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
            if (mobile.length == 10) {
              add("mobile" to mobile)
              add("phone" to mobile)
              add("mobile" to "+91$mobile")
            }
          }
        }.distinct()

      if (filters.isEmpty()) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val docsByFilter = mutableMapOf<Int, List<DocumentSnapshot>>()
      val registrations = mutableListOf<ListenerRegistration>()

      fun emitMerged() {
        val uniqueDocs = linkedMapOf<String, DocumentSnapshot>()
        docsByFilter.values.flatten().forEach { doc -> uniqueDocs[doc.id] = doc }
        if (uniqueDocs.isEmpty()) {
          trySend(null)
          return
        }
        val mergedDocs = linkedMapOf<String, CustomerVaultDocument>()
        var primary: DocumentSnapshot? = null
        uniqueDocs.values.forEach { doc ->
          val data = doc.data ?: return@forEach
          if (primary == null) primary = doc
          CustomerVaultParser.parseVisibleDocuments(doc.id, data).forEach { vaultDoc ->
            val key = vaultDoc.id.ifBlank { vaultDoc.fileUrl }
            val existing = mergedDocs[key]
            if (existing == null || (vaultDoc.uploadedAt?.time ?: 0L) >= (existing.uploadedAt?.time ?: 0L)) {
              mergedDocs[key] = vaultDoc
            }
          }
        }
        val pData = primary?.data.orEmpty()
        trySend(
          CustomerVaultSnapshot(
            docId = primary?.id.orEmpty(),
            userId =
              ((pData["userId"] as? String) ?: (pData["username"] as? String) ?: primary?.id)
                ?.trim()
                .orEmpty(),
            customerName =
              ((pData["fullName"] as? String) ?: (pData["customerName"] as? String) ?: (pData["name"] as? String))
                ?.trim()
                .orEmpty(),
            mobile =
              ((pData["mobile"] as? String) ?: (pData["phone"] as? String))
                ?.filter(Char::isDigit)
                ?.takeLast(10)
                .orEmpty(),
            email = (pData["email"] as? String)?.trim().orEmpty(),
            address =
              ((pData["address"] as? String) ?: (pData["fullAddress"] as? String))
                ?.trim()
                .orEmpty(),
            documents = mergedDocs.values.sortedByDescending { it.uploadedAt?.time ?: 0L },
          )
        )
      }

      filters.forEachIndexed { index, (field, value) ->
        val reg =
          db
            .collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo(field, value)
            .limit(5)
            .addSnapshotListener { snapshot, error ->
              if (error != null) {
                handleFirestoreError(error, OperationType.LIST, BookingRepository.COLLECTION_CUSTOMERS)
                return@addSnapshotListener
              }
              docsByFilter[index] = snapshot?.documents.orEmpty()
              emitMerged()
            }
        registrations.add(reg)
      }

      awaitClose { registrations.forEach { it.remove() } }
    }

  private fun DocumentSnapshot.toServiceRequestItem(): ServiceRequestItem? {
    val data = data ?: return null
    val type = (data["type"] as? String)?.trim().orEmpty()
    if (type.isBlank()) return null

    val summary =
      when (type) {
        TYPE_ADDRESS_UPDATE -> (data["newAddress"] as? String).orEmpty()
        TYPE_WIFI_PASSWORD_CHANGE -> "Wi-Fi Password Change"
        TYPE_MAC_RESET ->
          (data["remark"] as? String)?.takeIf(String::isNotBlank) ?: "Router MAC Reset"
        else -> type
      }

    return ServiceRequestItem(
      id = id,
      type = type,
      trackId = (data["trackId"] as? String)?.trim().orEmpty().ifBlank { "REQ/${id.takeLast(5).uppercase(java.util.Locale.US)}" },
      invoiceNo = (data["invoiceNo"] as? String)?.trim().orEmpty().ifBlank { "OCF-INV-${id.takeLast(6).uppercase(java.util.Locale.US)}" },
      customerName = (data["customerName"] as? String).orEmpty(),
      userId = (data["userId"] as? String).orEmpty(),
      mobile = (data["mobile"] as? String).orEmpty(),
      summary = summary,
      status = (data["status"] as? String)?.ifBlank { "Pending" } ?: "Pending",
      timestamp = get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp,
    )
  }

  companion object {
    const val ACTIVITIES_COLLECTION = "customer_activities"
    const val SERVICE_REQUESTS_COLLECTION = "service_requests"
    const val PROFILES_COLLECTION = "customer_profiles"

    const val TYPE_OTP_LOGIN = "OTP_LOGIN"
    const val TYPE_BOOKING_300 = "BOOKING_300"
    const val TYPE_PLAN_RENEWAL = "PLAN_RENEWAL"
    const val TYPE_BILL_PDF_DOWNLOAD = "BILL_PDF_DOWNLOAD"
    const val TYPE_ADDRESS_UPDATE = "ADDRESS_UPDATE"
    const val TYPE_WIFI_PASSWORD_CHANGE = "WIFI_PASSWORD_CHANGE"
    const val TYPE_MAC_RESET = "MAC_RESET"
  }
}
