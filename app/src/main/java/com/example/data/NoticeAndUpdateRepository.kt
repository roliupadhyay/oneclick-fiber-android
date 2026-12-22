package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class NoticeAndUpdateRepository(private val firestore: FirebaseFirestore?) {

  fun observeNotices(): Flow<List<AppNotice>> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }
    val path = OneClickLinks.NOTICES_COLLECTION
    val registration =
      db
        .collection(path)
        .limit(50)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.LIST, path)
            trySend(emptyList())
            return@addSnapshotListener
          }

          val notices =
            snapshot
              ?.documents
              ?.mapNotNull { doc -> doc.toAppNoticeOrNull() }
              ?.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
              .orEmpty()

          trySend(notices)
        }

    awaitClose { registration.remove() }
  }

  fun observeUpdateConfig(): Flow<AppUpdateConfig?> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(null)
      awaitClose {}
      return@callbackFlow
    }
    val path = "${OneClickLinks.UPDATE_CONFIG_COLLECTION}/${OneClickLinks.UPDATE_CONFIG_DOCUMENT}"
    val registration =
      db
        .collection(OneClickLinks.UPDATE_CONFIG_COLLECTION)
        .document(OneClickLinks.UPDATE_CONFIG_DOCUMENT)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.GET, path)
            trySend(null)
            return@addSnapshotListener
          }

          val config = snapshot?.takeIf { it.exists() }?.toAppUpdateConfig()
          trySend(config)
        }

    awaitClose { registration.remove() }
  }

  private fun DocumentSnapshot.toAppNoticeOrNull(): AppNotice? {
    val data = data ?: return null
    val title = (data["title"] as? String)?.trim().orEmpty()
    val body =
      ((data["body"] as? String)
          ?: (data["message"] as? String)
          ?: (data["description"] as? String))
        ?.trim()
        .orEmpty()
    if (title.isBlank() && body.isBlank()) return null

    val createdAt =
      (get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("publishedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)

    val category = (data["category"] as? String)?.trim().orEmpty()
    val priority = (data["priority"] as? String)?.trim().orEmpty().ifBlank { "normal" }

    return AppNotice(
      id = id,
      title = title.ifBlank { "OneClick Fiber Alert" },
      body = body,
      category = category,
      priority = priority,
      createdAt = createdAt,
    )
  }

  private fun DocumentSnapshot.toAppUpdateConfig(): AppUpdateConfig? {
    val data = data ?: return null
    val remoteVersionCode = (data["versionCode"] as? Number)?.toInt() ?: 0
    if (remoteVersionCode <= 0) return null

    val versionLabel =
      (data["versionLabel"] as? String)?.trim().orEmpty().ifBlank {
        (data["versionName"] as? String)?.trim().orEmpty()
      }
    val apkUrl =
      (data["apkUrl"] as? String)?.trim().orEmpty().ifBlank {
        (data["downloadUrl"] as? String)?.trim().orEmpty()
      }
    val releaseNotes = (data["releaseNotes"] as? String)?.trim().orEmpty()
    val updatedAt =
      get("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp

    return AppUpdateConfig(
      versionCode = remoteVersionCode,
      versionLabel = versionLabel,
      apkUrl = apkUrl.ifBlank { OneClickLinks.DEFAULT_APK_UPDATE_URL },
      releaseNotes = releaseNotes,
      updatedAt = updatedAt,
    )
  }
}
