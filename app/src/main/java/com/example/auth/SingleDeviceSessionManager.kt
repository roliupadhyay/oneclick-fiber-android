package com.example.auth

import android.util.Log
import com.example.data.BookingRepository
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Enforces strict single-device login protection for OneClick Fiber customers.
 * Syncs a unique device-bound UUID sessionId to `(default)` Firestore DB at
 * `customers/{userId}.activeAppSessionId` (and matching existing customer docs by
 * userId/username/mobile/email) and automatically flags older sessions when a newer
 * login writes a different sessionId.
 */
object SingleDeviceSessionManager {
  const val FIELD_ACTIVE_APP_SESSION_ID = "activeAppSessionId"
  const val FIELD_ACTIVE_APP_SESSION_UPDATED_AT = "activeAppSessionUpdatedAt"
  const val FIELD_ACTIVE_APP_PLATFORM = "activeAppPlatform"
  private const val PLATFORM_ANDROID_CUSTOMER = "android_customer"
  private const val TAG = "SingleDeviceSession"

  private val inFlightRegistrations: MutableSet<String> =
    Collections.newSetFromMap(ConcurrentHashMap())

  /**
   * Pure check determining whether a remote `activeAppSessionId` supersedes this device.
   * Returns true strictly when both IDs are non-blank and do not match.
   */
  fun isRemoteSessionConflict(
    localSessionId: String,
    remoteSessionId: String?,
  ): Boolean {
    val local = localSessionId.trim()
    val remote = remoteSessionId?.trim().orEmpty()
    return local.isNotBlank() && remote.isNotBlank() && local != remote
  }

  /**
   * Ensures a session carries a non-blank UUID sessionId.
   * Returns (sessionWithId, wasGenerated).
   */
  fun ensureSessionWithId(session: VerifiedCustomerSession): Pair<VerifiedCustomerSession, Boolean> {
    return if (session.sessionId.isNotBlank()) {
      session to false
    } else {
      session.copy(sessionId = SessionStorage.generateNewSessionId()) to true
    }
  }

  /**
   * Chooses the most recently updated non-blank `activeAppSessionId` across matching customer docs.
   */
  fun pickAuthoritativeRemoteSessionId(
    entries: Collection<RemoteSessionEntry>,
  ): String? {
    return entries
      .filter { it.sessionId.isNotBlank() }
      .maxWithOrNull(
        compareBy<RemoteSessionEntry>(
          { it.updatedAtMillis },
          { if (it.isDirectUserIdDoc) 1 else 0 },
        )
      )
      ?.sessionId
  }

  /**
   * Synchronously marks a freshly created sessionId as in-flight before launching
   * [registerSessionInFirestore], eliminating any race window with the snapshot listener.
   */
  fun markRegistrationPending(sessionId: String) {
    val clean = sessionId.trim()
    if (clean.isNotBlank()) inFlightRegistrations.add(clean)
  }

  /**
   * Syncs the device's UUID `sessionId` to `(default)` Firestore DB `customers/{userId}`.
   * Uses `inFlightRegistrations` so the real-time listener does not misinterpret a stale
   * pre-write snapshot from the previous device as a conflict during login.
   *
   * When [onlyIfRemoteBlankOrMatching] is true (e.g., upgrading a legacy session or syncing a
   * newly discovered userId), skips writing if a matched doc already holds a different
   * non-blank `activeAppSessionId` so a newer device's session is never overwritten.
   */
  suspend fun registerSessionInFirestore(
    firestore: FirebaseFirestore?,
    session: VerifiedCustomerSession,
    onlyIfRemoteBlankOrMatching: Boolean = false,
  ): Result<String> {
    val db = firestore ?: return Result.failure(IllegalStateException("Firestore unavailable"))
    val (sessionWithId, _) = ensureSessionWithId(session)
    val localSessionId = sessionWithId.sessionId.trim()
    inFlightRegistrations.add(localSessionId)

    return try {
      val targetRefs = resolveTargetDocRefs(db, sessionWithId)
      if (onlyIfRemoteBlankOrMatching && targetRefs.isNotEmpty()) {
        val existingEntries =
          targetRefs.mapNotNull { ref ->
            val snap = runCatching { ref.get().await() }.getOrNull() ?: return@mapNotNull null
            if (!snap.exists()) return@mapNotNull null
            val remoteId = snap.getString(FIELD_ACTIVE_APP_SESSION_ID)?.trim().orEmpty()
            if (remoteId.isBlank()) null
            else {
              RemoteSessionEntry(
                docId = snap.id,
                sessionId = remoteId,
                updatedAtMillis = extractUpdatedAtMillis(snap),
                isDirectUserIdDoc = false,
              )
            }
          }
        val authoritativeRemote = pickAuthoritativeRemoteSessionId(existingEntries)
        if (isRemoteSessionConflict(localSessionId, authoritativeRemote)) {
          return Result.success(authoritativeRemote.orEmpty())
        }
      }

      val payload =
        buildMap<String, Any> {
          put(FIELD_ACTIVE_APP_SESSION_ID, localSessionId)
          put(FIELD_ACTIVE_APP_SESSION_UPDATED_AT, FieldValue.serverTimestamp())
          put(FIELD_ACTIVE_APP_PLATFORM, PLATFORM_ANDROID_CUSTOMER)
          val cid = sessionWithId.customerId?.trim().orEmpty()
          if (cid.isNotBlank()) put("userId", cid)
          if (sessionWithId.channel == OtpChannel.EMAIL) {
            val email = sessionWithId.identifier.trim().lowercase()
            if (email.isNotBlank()) put("email", email)
          } else {
            val mobile = sessionWithId.identifier.filter(Char::isDigit).takeLast(10)
            if (mobile.length == 10) put("mobile", mobile)
          }
        }

      targetRefs.forEach { ref ->
        ref.set(payload, SetOptions.merge()).await()
      }
      Result.success(localSessionId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to sync activeAppSessionId: ${com.example.security.PiiRedactor.redact(e.message)}")
      Result.failure(e)
    } finally {
      inFlightRegistrations.remove(localSessionId)
    }
  }

  /**
   * Clears `activeAppSessionId` on explicit logout only when the remote value still matches
   * this device's `sessionId`, ensuring an older phone never wipes a newer device's login.
   */
  suspend fun clearSessionInFirestoreIfMatching(
    firestore: FirebaseFirestore?,
    session: VerifiedCustomerSession,
  ) {
    val db = firestore ?: return
    val localSessionId = session.sessionId.trim()
    if (localSessionId.isBlank()) return
    try {
      val targetRefs = resolveTargetDocRefs(db, session)
      targetRefs.forEach { ref ->
        val snap = ref.get().await()
        val remoteId = snap.getString(FIELD_ACTIVE_APP_SESSION_ID)?.trim().orEmpty()
        if (snap.exists() && remoteId == localSessionId) {
          ref.update(
            mapOf(
              FIELD_ACTIVE_APP_SESSION_ID to FieldValue.delete(),
              FIELD_ACTIVE_APP_SESSION_UPDATED_AT to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Unable to clear activeAppSessionId on logout: ${com.example.security.PiiRedactor.redact(e.message)}")
    }
  }

  /**
   * Listens in real time to `customers` documents matching [session].
   * Emits `true` immediately when another phone writes a different `activeAppSessionId`.
   */
  fun observeRemoteSessionConflict(
    firestore: FirebaseFirestore?,
    session: VerifiedCustomerSession,
  ): Flow<Boolean> = callbackFlow {
    val db = firestore
    val localSessionId = session.sessionId.trim()
    if (db == null || localSessionId.isBlank()) {
      trySend(false)
      awaitClose {}
      return@callbackFlow
    }

    val directDocId = sanitizeFallbackDocId(session)
    val docEntries = ConcurrentHashMap<String, RemoteSessionEntry>()
    val registrations = mutableListOf<ListenerRegistration>()
    var emittedConflict = false

    fun evaluateConflict() {
      if (emittedConflict) return
      if (inFlightRegistrations.contains(localSessionId)) return
      val remoteSessionId = pickAuthoritativeRemoteSessionId(docEntries.values)
      if (isRemoteSessionConflict(localSessionId = localSessionId, remoteSessionId = remoteSessionId)) {
        emittedConflict = true
        trySend(true)
      }
    }

    fun recordDoc(snapshot: DocumentSnapshot, isDirectUserIdDoc: Boolean) {
      if (snapshot.metadata.hasPendingWrites()) return
      if (!snapshot.exists()) {
        docEntries.remove(snapshot.id)
        return
      }
      val remoteSessionId = snapshot.getString(FIELD_ACTIVE_APP_SESSION_ID)?.trim().orEmpty()
      val updatedAtMillis = extractUpdatedAtMillis(snapshot)
      if (remoteSessionId.isNotBlank()) {
        docEntries[snapshot.id] =
          RemoteSessionEntry(
            docId = snapshot.id,
            sessionId = remoteSessionId,
            updatedAtMillis = updatedAtMillis,
            isDirectUserIdDoc = isDirectUserIdDoc,
          )
      } else {
        docEntries.remove(snapshot.id)
      }
      evaluateConflict()
    }

    // 1. Direct document listener: customers/{userId}
    if (directDocId != null) {
      try {
        val reg =
          db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .document(directDocId)
            .addSnapshotListener { snapshot, error ->
              try {
                if (error != null) {
                  Log.w(TAG, "Direct session doc listener error: ${com.example.security.PiiRedactor.redact(error.message)}")
                  return@addSnapshotListener
                }
                if (snapshot != null) {
                  recordDoc(snapshot, isDirectUserIdDoc = true)
                }
              } catch (t: Throwable) {
                Log.w(TAG, "Direct session callback skipped safely: ${com.example.security.PiiRedactor.redact(t.message)}")
              }
            }
        registrations.add(reg)
      } catch (t: Throwable) {
        Log.w(TAG, "Direct session listener skipped safely: ${com.example.security.PiiRedactor.redact(t.message)}")
      }
    }

    // 2. Query listeners for any existing customer doc matched by userId/username/mobile/email
    val filters = buildCustomerQueryFilters(session)
    filters.forEach { (field, value) ->
      try {
        val reg =
          db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo(field, value)
            .limit(5)
            .addSnapshotListener { snapshot, error ->
              try {
                if (error != null) {
                  Log.w(TAG, "Query session listener error ($field): ${com.example.security.PiiRedactor.redact(error.message)}")
                  return@addSnapshotListener
                }
                snapshot?.documents?.forEach { doc ->
                  recordDoc(doc, isDirectUserIdDoc = doc.id == directDocId)
                }
              } catch (t: Throwable) {
                Log.w(TAG, "Query session callback skipped safely ($field): ${com.example.security.PiiRedactor.redact(t.message)}")
              }
            }
        registrations.add(reg)
      } catch (t: Throwable) {
        Log.w(TAG, "Query session listener skipped safely ($field): ${com.example.security.PiiRedactor.redact(t.message)}")
      }
    }

    awaitClose {
      registrations.forEach { reg -> runCatching { reg.remove() } }
    }
  }

  private suspend fun resolveTargetDocRefs(
    db: FirebaseFirestore,
    session: VerifiedCustomerSession,
  ): List<DocumentReference> {
    val collection = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
    val matchedById = linkedMapOf<String, DocumentReference>()

    val cid = session.customerId?.trim().orEmpty()
    if (cid.isNotBlank()) {
      val sanitizedCid = sanitizeDocId(cid)
      if (sanitizedCid.isNotBlank()) {
        val directRef = collection.document(sanitizedCid)
        val snap = runCatching { directRef.get().await() }.getOrNull()
        if (snap != null && snap.exists()) {
          matchedById[directRef.id] = directRef
        }
      }
    }

    buildCustomerQueryFilters(session).forEach { (field, value) ->
      val snap =
        runCatching {
          collection.whereEqualTo(field, value).limit(5).get().await()
        }.getOrNull()
      snap?.documents?.forEach { doc ->
        matchedById[doc.id] = doc.reference
      }
    }

    if (matchedById.isNotEmpty()) {
      return matchedById.values.toList()
    }

    val fallbackId = sanitizeFallbackDocId(session)
    return if (fallbackId != null) {
      listOf(collection.document(fallbackId))
    } else {
      emptyList()
    }
  }

  private fun buildCustomerQueryFilters(session: VerifiedCustomerSession): List<Pair<String, String>> {
    return buildList {
      val cid = session.customerId?.trim().orEmpty()
      if (cid.isNotBlank()) {
        add("userId" to cid)
        add("username" to cid)
      }
      if (session.channel == OtpChannel.EMAIL) {
        val email = session.identifier.trim().lowercase()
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
  }

  private fun sanitizeFallbackDocId(session: VerifiedCustomerSession): String? {
    val cid = session.customerId?.trim().orEmpty()
    if (cid.isNotBlank()) {
      return sanitizeDocId(cid).ifBlank { null }
    }
    return if (session.channel == OtpChannel.EMAIL) {
      val email = session.identifier.trim().lowercase()
      sanitizeDocId(email).ifBlank { null }
    } else {
      val mobile = session.identifier.filter(Char::isDigit).takeLast(10)
      if (mobile.length == 10) mobile else sanitizeDocId(session.identifier).ifBlank { null }
    }
  }

  private fun sanitizeDocId(raw: String): String {
    return raw.trim()
      .replace("/", "_")
      .replace("\\", "_")
      .replace(" ", "_")
      .take(120)
  }

  private fun extractUpdatedAtMillis(snapshot: DocumentSnapshot): Long {
    val value = snapshot.get(FIELD_ACTIVE_APP_SESSION_UPDATED_AT)
    return when (value) {
      is Timestamp -> value.toDate().time
      is Number -> value.toLong()
      else -> 0L
    }
  }

  data class RemoteSessionEntry(
    val docId: String,
    val sessionId: String,
    val updatedAtMillis: Long,
    val isDirectUserIdDoc: Boolean,
  )
}
