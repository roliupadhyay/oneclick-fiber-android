package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import org.json.JSONObject

class NoticeAndUpdateRepository(private val firestore: FirebaseFirestore?) {

  data class NoticesSnapshotEvent(
    val activeNotices: List<AppNotice>,
    val removedIds: Set<String> = emptySet(),
  )

  fun observeNotices(): Flow<List<AppNotice>> = callbackFlow {
    observeNoticeEvents().collect { event -> trySend(event.activeNotices) }
  }

  /**
   * Real-time listener on `(default)` Firestore DB `notices` collection (project `oneclick-internet`).
   * Explicitly handles [DocumentChange.Type.REMOVED] and any toggled-OFF state (`active = false`,
   * `isActive = false`, `enabled = false`, `visible = false`, or inactive `status`) so deleted or
   * deactivated broadcast (`All Customers`) and targeted (`Single User ID`) notices vanish instantly.
   */
  fun observeNoticeEvents(): Flow<NoticesSnapshotEvent> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(NoticesSnapshotEvent(emptyList()))
      awaitClose {}
      return@callbackFlow
    }
    val path = OneClickLinks.NOTICES_COLLECTION
    val liveNotices = linkedMapOf<String, AppNotice>()
    var activeRegistration: ListenerRegistration? = null
    var closed = false

    fun emitSnapshot(snapshot: QuerySnapshot?) {
      if (snapshot == null) return
      val removedIds = linkedSetOf<String>()

      // 1. Explicitly handle incremental document changes (especially REMOVED / toggled-OFF)
      for (change in snapshot.documentChanges) {
        val doc = change.document
        val docId = doc.id
        when (change.type) {
          DocumentChange.Type.REMOVED -> {
            liveNotices.remove(docId)
            removedIds.add(docId)
          }
          DocumentChange.Type.ADDED,
          DocumentChange.Type.MODIFIED -> {
            val parsed = doc.toAppNoticeOrNull()
            if (parsed == null) {
              if (liveNotices.remove(docId) != null || change.type == DocumentChange.Type.MODIFIED) {
                removedIds.add(docId)
              }
            } else {
              liveNotices[docId] = parsed
            }
          }
        }
      }

      // 2. Full snapshot reconciliation so zero stale notice IDs can ever linger
      val activeDocIds = snapshot.documents.map { it.id }.toSet()
      val staleKeys = liveNotices.keys.filter { it !in activeDocIds }
      staleKeys.forEach { staleId ->
        liveNotices.remove(staleId)
        removedIds.add(staleId)
      }
      snapshot.documents.forEach { doc ->
        val parsed = doc.toAppNoticeOrNull()
        if (parsed == null) {
          if (liveNotices.remove(doc.id) != null) {
            removedIds.add(doc.id)
          }
        } else {
          liveNotices[doc.id] = parsed
        }
      }

      val sorted =
        liveNotices.values.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

      trySend(NoticesSnapshotEvent(activeNotices = sorted, removedIds = removedIds))
    }

    fun attachListener(useCreatedAtOrder: Boolean) {
      if (closed) return
      val query: Query =
        if (useCreatedAtOrder) {
          db.collection(path)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
        } else {
          db.collection(path).limit(50)
        }
      activeRegistration =
        query.addSnapshotListener { snapshot, error ->
          if (error != null) {
            if (useCreatedAtOrder &&
              error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
            ) {
              activeRegistration?.remove()
              attachListener(useCreatedAtOrder = false)
              return@addSnapshotListener
            }
            handleFirestoreError(error, OperationType.LIST, path)
            val removed = liveNotices.keys.toSet()
            liveNotices.clear()
            trySend(NoticesSnapshotEvent(activeNotices = emptyList(), removedIds = removed))
            return@addSnapshotListener
          }
          emitSnapshot(snapshot)
        }
    }

    attachListener(useCreatedAtOrder = true)

    awaitClose {
      closed = true
      activeRegistration?.remove()
    }
  }

  /**
   * Combines real-time Firestore `app_config/customer_android_update` with a safe direct lookup of
   * GitHub Releases (`/releases/latest`) so hosted APK updates are auto-detected even without manual
   * Firestore config edits.
   */
  fun observeUpdateConfig(): Flow<AppUpdateConfig?> {
    val firestoreConfigFlow = observeFirestoreUpdateConfig()
    val githubReleaseFlow = flow {
      emit(null)
      emit(fetchLatestGitHubReleaseConfig())
    }
    return combine(firestoreConfigFlow, githubReleaseFlow) { fsConfig, ghConfig ->
      when {
        fsConfig == null -> ghConfig
        ghConfig == null -> fsConfig
        ghConfig.versionCode > fsConfig.versionCode -> ghConfig
        fsConfig.versionCode > ghConfig.versionCode -> fsConfig
        else ->
          fsConfig.copy(
            apkUrl = fsConfig.apkUrl.ifBlank { ghConfig.apkUrl },
            releaseNotes = fsConfig.releaseNotes.ifBlank { ghConfig.releaseNotes },
          )
      }
    }
  }

  private fun observeFirestoreUpdateConfig(): Flow<AppUpdateConfig?> = callbackFlow {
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

  /**
   * Real-time listener on `app_config/promo_banners` inside `(default)` Firestore DB
   * (project `oneclick-internet`). Emits default inactive config when missing or on error so
   * the Home Screen falls back cleanly to `R.drawable.promo_banner_main`.
   */
  fun observePromoBannerConfig(): Flow<PromoBannerConfig> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(PromoBannerConfig())
      awaitClose {}
      return@callbackFlow
    }
    val path = "${OneClickLinks.UPDATE_CONFIG_COLLECTION}/${OneClickLinks.PROMO_BANNERS_DOCUMENT}"
    val registration =
      db
        .collection(OneClickLinks.UPDATE_CONFIG_COLLECTION)
        .document(OneClickLinks.PROMO_BANNERS_DOCUMENT)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.GET, path)
            trySend(PromoBannerConfig())
            return@addSnapshotListener
          }

          val config =
            snapshot?.takeIf { it.exists() }?.toPromoBannerConfig() ?: PromoBannerConfig()
          trySend(config)
        }

    awaitClose { registration.remove() }
  }

  private suspend fun fetchLatestGitHubReleaseConfig(): AppUpdateConfig? =
    withContext(Dispatchers.IO) {
      runCatching {
        val connection =
          (URL(OneClickLinks.GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "OneClickFiber-Android")
          }
        try {
          if (connection.responseCode !in 200..299) return@withContext null
          val body = connection.inputStream.bufferedReader().use { it.readText() }
          parseGitHubReleaseJson(body)
        } finally {
          connection.disconnect()
        }
      }.getOrNull()
    }

  private fun isFlagOff(raw: Any?): Boolean =
    when (raw) {
      is Boolean -> !raw
      is Number -> raw.toInt() == 0
      is String -> {
        val norm = raw.trim().lowercase()
        norm == "false" || norm == "0" || norm == "off" || norm == "no" ||
          norm == "inactive" || norm == "disabled" || norm == "hidden" || norm == "deleted"
      }
      else -> false
    }

  private fun DocumentSnapshot.toAppNoticeOrNull(): AppNotice? {
    val data = data ?: return null
    val statusStr = (data["status"] as? String)?.trim()?.lowercase().orEmpty()
    val statusOff =
      statusStr in setOf("inactive", "off", "disabled", "deleted", "archived", "hidden", "expired")
    if (
      statusOff ||
        isFlagOff(data["active"]) ||
        isFlagOff(data["isActive"]) ||
        isFlagOff(data["enabled"]) ||
        isFlagOff(data["visible"])
    ) {
      return null
    }
    val active = true

    val titleEn = (data["titleEn"] as? String)?.trim().orEmpty()
    val titleMr = (data["titleMr"] as? String)?.trim().orEmpty()
    val messageEn = (data["messageEn"] as? String)?.trim().orEmpty()
    val messageMr = (data["messageMr"] as? String)?.trim().orEmpty()

    val legacyTitle = (data["title"] as? String)?.trim().orEmpty()
    val legacyBody =
      ((data["body"] as? String)
          ?: (data["message"] as? String)
          ?: (data["description"] as? String))
        ?.trim()
        .orEmpty()

    val attachmentUrl =
      listOf("attachmentUrl", "fileUrl", "downloadUrl", "mediaUrl")
        .firstNotNullOfOrNull { key -> (data[key] as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val attachmentName =
      listOf("attachmentName", "fileName", "documentName")
        .firstNotNullOfOrNull { key -> (data[key] as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()

    val title = legacyTitle.ifBlank { titleEn }.ifBlank { titleMr }
    val body = legacyBody.ifBlank { messageEn }.ifBlank { messageMr }
    if (title.isBlank() && body.isBlank() && attachmentUrl.isBlank()) return null

    val createdAt =
      (get("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("timestamp", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)
        ?: (get("publishedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp)

    val type = (data["type"] as? String)?.trim().orEmpty()
    val category = (data["category"] as? String)?.trim().orEmpty().ifBlank { type }
    val priority =
      (data["priority"] as? String)?.trim().orEmpty().ifBlank {
        if (
          type.contains("alert", ignoreCase = true) ||
            type.contains("cut", ignoreCase = true) ||
            type.contains("reminder", ignoreCase = true)
        ) {
          "high"
        } else {
          "normal"
        }
      }
    val rawTargetUserId =
      listOf("targetUserId", "targetUser", "userId", "subscriberId", "customerId")
        .firstNotNullOfOrNull { key -> (data[key] as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val targetUserId =
      if (
        rawTargetUserId.equals("all", ignoreCase = true) ||
          rawTargetUserId.equals("all_customers", ignoreCase = true) ||
          rawTargetUserId.equals("all customers", ignoreCase = true) ||
          rawTargetUserId.equals("broadcast", ignoreCase = true) ||
          rawTargetUserId.equals("everyone", ignoreCase = true)
      ) {
        ""
      } else {
        rawTargetUserId
      }
    val area = (data["area"] as? String)?.trim().orEmpty()

    return AppNotice(
      id = id,
      title = title.ifBlank { "OneClick Fiber Alert" },
      body = body,
      category = category,
      priority = priority,
      createdAt = createdAt,
      active = active,
      targetUserId = targetUserId,
      area = area,
      type = type,
      titleEn = titleEn,
      titleMr = titleMr,
      messageEn = messageEn,
      messageMr = messageMr,
      attachmentUrl = attachmentUrl,
      attachmentName = attachmentName,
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

  private fun DocumentSnapshot.toPromoBannerConfig(): PromoBannerConfig {
    val data = data ?: return PromoBannerConfig()
    val active = (data["active"] as? Boolean) ?: false
    val imageUrl = (data["imageUrl"] as? String)?.trim().orEmpty()
    val actionType =
      (data["actionType"] as? String)?.trim().orEmpty().ifBlank {
        PromoBannerConfig.ACTION_BOOK_CONNECTION
      }
    return PromoBannerConfig(
      imageUrl = imageUrl,
      active = active,
      actionType = actionType,
    )
  }

  companion object {
    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateConfig? {
      val json = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
      if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return null

      val tagName = json.optString("tag_name").trim()
      val match = Regex("""^v?(\d+)$""").matchEntire(tagName) ?: return null
      val versionCode = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null

      val assets = json.optJSONArray("assets")
      var preferredApkUrl: String? = null
      var fallbackApkUrl: String? = null
      if (assets != null) {
        for (i in 0 until assets.length()) {
          val asset = assets.optJSONObject(i) ?: continue
          val name = asset.optString("name").trim()
          val url = asset.optString("browser_download_url").trim()
          if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
            if (name.contains("latest", ignoreCase = true)) {
              preferredApkUrl = url
            } else if (fallbackApkUrl == null) {
              fallbackApkUrl = url
            }
          }
        }
      }

      val resolvedApkUrl =
        preferredApkUrl ?: fallbackApkUrl ?: OneClickLinks.DEFAULT_APK_UPDATE_URL
      val releaseNotes = json.optString("body").trim()

      return AppUpdateConfig(
        versionCode = versionCode,
        versionLabel = tagName.ifBlank { "v$versionCode" },
        apkUrl = resolvedApkUrl,
        releaseNotes = releaseNotes,
      )
    }
  }
}
