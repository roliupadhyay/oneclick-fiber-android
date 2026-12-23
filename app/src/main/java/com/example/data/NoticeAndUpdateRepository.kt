package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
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
        .whereEqualTo("active", true)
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

  private fun DocumentSnapshot.toAppNoticeOrNull(): AppNotice? {
    val data = data ?: return null
    val active = (data["active"] as? Boolean) ?: true
    if (!active) return null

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

    val title = legacyTitle.ifBlank { titleEn }.ifBlank { titleMr }
    val body = legacyBody.ifBlank { messageEn }.ifBlank { messageMr }
    if (title.isBlank() && body.isBlank()) return null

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
    val targetUserId = (data["targetUserId"] as? String)?.trim().orEmpty()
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
