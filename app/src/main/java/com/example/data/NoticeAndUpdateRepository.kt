package com.example.data

import com.example.BuildConfig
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext
import org.json.JSONArray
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

    fun attachListener(
      collectionPath: String = path,
      useCreatedAtOrder: Boolean = true,
    ) {
      if (closed) return
      try {
        val query: Query =
          if (useCreatedAtOrder) {
            db.collection(collectionPath)
              .orderBy("createdAt", Query.Direction.DESCENDING)
              .limit(50)
          } else {
            db.collection(collectionPath).limit(50)
          }
        activeRegistration =
          query.addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                if (useCreatedAtOrder &&
                  error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION
                ) {
                  runCatching { activeRegistration?.remove() }
                  attachListener(collectionPath = collectionPath, useCreatedAtOrder = false)
                  return@addSnapshotListener
                }
                if (
                  error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
                    collectionPath == OneClickLinks.NOTICES_COLLECTION
                ) {
                  runCatching { activeRegistration?.remove() }
                  attachListener(
                    collectionPath = OneClickLinks.SERVICE_NOTICES_COLLECTION,
                    useCreatedAtOrder = true,
                  )
                  return@addSnapshotListener
                }
                handleFirestoreError(error, OperationType.LIST, collectionPath)
                val removed = liveNotices.keys.toSet()
                liveNotices.clear()
                trySend(NoticesSnapshotEvent(activeNotices = emptyList(), removedIds = removed))
                return@addSnapshotListener
              }
              emitSnapshot(snapshot)
            } catch (t: Throwable) {
              handleFirestoreError(t, OperationType.LIST, collectionPath)
              trySend(NoticesSnapshotEvent(activeNotices = emptyList()))
            }
          }
      } catch (t: Throwable) {
        handleFirestoreError(t, OperationType.LIST, collectionPath)
        trySend(NoticesSnapshotEvent(activeNotices = emptyList()))
      }
    }

    attachListener(collectionPath = path, useCreatedAtOrder = true)

    awaitClose {
      closed = true
      runCatching { activeRegistration?.remove() }
    }
  }

  /**
   * Queries `https://oneclickinternetbroadbandservices.com/api/app-update?app=customer&t=<ts>` with
   * `Cache-Control: no-cache` on launch (supporting private GitHub repositories via backend
   * release proxy) with automatic fallback to real-time Firestore `app_config/android_update`
   * (and legacy `app_config/customer_android_update`).
   */
  @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
  fun observeUpdateConfig(refreshTrigger: Flow<Unit> = flowOf(Unit)): Flow<AppUpdateConfig?> {
    val firestoreConfigFlow = observeFirestoreUpdateConfig()
    val websiteApiFlow =
      refreshTrigger.flatMapLatest {
        flow {
          emit(null)
          emit(fetchWebsiteAppUpdateConfig())
        }
      }
    return combine(firestoreConfigFlow, websiteApiFlow) { fsConfig, apiConfig ->
      mergeUpdateConfigs(apiConfig = apiConfig, firestoreConfig = fsConfig)
    }
  }

  private fun observeFirestoreUpdateConfig(): Flow<AppUpdateConfig?> =
    combine(
      observeFirestoreUpdateDocument(OneClickLinks.UPDATE_CONFIG_FALLBACK_DOCUMENT),
      observeFirestoreUpdateDocument(OneClickLinks.UPDATE_CONFIG_DOCUMENT),
    ) { primaryFallback, legacyDoc ->
      mergeUpdateConfigs(apiConfig = primaryFallback, firestoreConfig = legacyDoc)
    }

  private fun observeFirestoreUpdateDocument(documentId: String): Flow<AppUpdateConfig?> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }
      // Emit null immediately so combine() never stalls waiting on Firestore before website API responds
      trySend(null)
      val path = "${OneClickLinks.UPDATE_CONFIG_COLLECTION}/$documentId"
      val registration =
        try {
          db
            .collection(OneClickLinks.UPDATE_CONFIG_COLLECTION)
            .document(documentId)
            .addSnapshotListener { snapshot, error ->
              try {
                if (error != null) {
                  handleFirestoreError(error, OperationType.GET, path)
                  trySend(null)
                  return@addSnapshotListener
                }

                val config = snapshot?.takeIf { it.exists() }?.toAppUpdateConfig()
                trySend(config)
              } catch (t: Throwable) {
                handleFirestoreError(t, OperationType.GET, path)
                trySend(null)
              }
            }
        } catch (t: Throwable) {
          handleFirestoreError(t, OperationType.GET, path)
          trySend(null)
          null
        }

      awaitClose { runCatching { registration?.remove() } }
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
      try {
        db
          .collection(OneClickLinks.UPDATE_CONFIG_COLLECTION)
          .document(OneClickLinks.PROMO_BANNERS_DOCUMENT)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                handleFirestoreError(error, OperationType.GET, path)
                trySend(PromoBannerConfig())
                return@addSnapshotListener
              }

              val config =
                snapshot?.takeIf { it.exists() }?.toPromoBannerConfig() ?: PromoBannerConfig()
              trySend(config)
            } catch (t: Throwable) {
              handleFirestoreError(t, OperationType.GET, path)
              trySend(PromoBannerConfig())
            }
          }
      } catch (t: Throwable) {
        handleFirestoreError(t, OperationType.GET, path)
        trySend(PromoBannerConfig())
        null
      }

    awaitClose { runCatching { registration?.remove() } }
  }

  private suspend fun fetchWebsiteAppUpdateConfig(): AppUpdateConfig? =
    withContext(Dispatchers.IO) {
      runCatching {
        val requestUrl = buildAppUpdateApiUrl(System.currentTimeMillis())
        val connection =
          (URL(requestUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            useCaches = false
            defaultUseCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty(
              "User-Agent",
              "OneClickFiber-Android/${BuildConfig.VERSION_CODE}",
            )
          }
        try {
          if (connection.responseCode !in 200..299) return@withContext null
          val body = connection.inputStream.bufferedReader().use { it.readText() }
          parseAppUpdateApiJson(body)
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
    if (isFlagOff(data["active"]) || isFlagOff(data["enabled"])) return null

    val rawCode =
      data["versionCode"]
        ?: data["version_code"]
        ?: data["latestVersionCode"]
        ?: data["latest_version_code"]
    val parsedCode = parseAnyPositiveInt(rawCode) ?: 0
    val rawBuildNumber =
      data["buildNumber"]
        ?: data["build_number"]
        ?: data["runNumber"]
        ?: data["run_number"]
        ?: data["githubRunNumber"]
        ?: data["github_run_number"]
        ?: data["build"]
    val parsedBuildNumber = parseAnyPositiveInt(rawBuildNumber) ?: 0

    val versionLabel =
      listOf("versionLabel", "versionName", "version_name", "version_label", "tag_name", "latestVersion")
        .firstNotNullOfOrNull { key -> (data[key] as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val baseVersionCode = parsedCode.takeIf { it > 0 } ?: parsePositiveVersionInt(versionLabel) ?: 0
    val effectiveVersionCode =
      resolveEffectiveRemoteVersionCode(
        remoteVersionCode = baseVersionCode,
        remoteBuildNumber = parsedBuildNumber,
      )
    if (effectiveVersionCode <= 0) return null

    val apkUrl =
      listOf("apkUrl", "apk_url", "downloadUrl", "download_url", "url")
        .firstNotNullOfOrNull { key ->
          normalizeHttpsApkUrl((data[key] as? String)?.trim().orEmpty())
        }
        .orEmpty()
    val releaseNotes =
      listOf("releaseNotes", "release_notes", "notes", "changelog", "body")
        .firstNotNullOfOrNull { key -> (data[key] as? String)?.trim()?.takeIf(String::isNotBlank) }
        .orEmpty()
    val updatedAt =
      get("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) as? Timestamp

    return AppUpdateConfig(
      versionCode = effectiveVersionCode,
      versionLabel = versionLabel.ifBlank { "v$effectiveVersionCode" },
      apkUrl = apkUrl.ifBlank { OneClickLinks.DEFAULT_APK_UPDATE_URL },
      releaseNotes = releaseNotes,
      updatedAt = updatedAt,
      buildNumber = parsedBuildNumber,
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
    internal fun buildAppUpdateApiUrl(timestampMs: Long = System.currentTimeMillis()): String {
      return "${OneClickLinks.APP_UPDATE_API_URL}&t=$timestampMs"
    }

    /**
     * Resolves a monotonic Android versionCode from remote metadata using
     * `maxOf(remoteVersionCode, 100 + remoteBuildNumber)`. Guards against double-offsetting when a
     * server mirrors an already-offset versionCode (>= 100) verbatim into `buildNumber`.
     */
    internal fun resolveEffectiveRemoteVersionCode(
      remoteVersionCode: Int,
      remoteBuildNumber: Int,
    ): Int {
      val safeVersionCode = remoteVersionCode.coerceAtLeast(0)
      if (remoteBuildNumber <= 0) return safeVersionCode
      val normalizedBuildCode =
        if (remoteBuildNumber >= 100 && remoteBuildNumber == safeVersionCode) {
          remoteBuildNumber
        } else if (safeVersionCode == 0 || remoteBuildNumber < safeVersionCode || remoteBuildNumber < 100) {
          100 + remoteBuildNumber
        } else {
          remoteBuildNumber
        }
      return maxOf(safeVersionCode, normalizedBuildCode)
    }

    internal fun mergeUpdateConfigs(
      apiConfig: AppUpdateConfig?,
      firestoreConfig: AppUpdateConfig?,
    ): AppUpdateConfig? {
      val apiEffective = apiConfig?.effectiveVersionCode ?: 0
      val fsEffective = firestoreConfig?.effectiveVersionCode ?: 0
      return when {
        apiConfig == null -> firestoreConfig?.copy(versionCode = fsEffective)
        firestoreConfig == null ->
          apiConfig.copy(
            versionCode = apiEffective,
            apkUrl = apiConfig.apkUrl.ifBlank { OneClickLinks.DEFAULT_APK_UPDATE_URL },
          )
        apiEffective > fsEffective ->
          apiConfig.copy(
            versionCode = apiEffective,
            apkUrl = apiConfig.apkUrl.ifBlank { firestoreConfig.apkUrl }.ifBlank {
              OneClickLinks.DEFAULT_APK_UPDATE_URL
            },
            releaseNotes = apiConfig.releaseNotes.ifBlank { firestoreConfig.releaseNotes },
          )
        fsEffective > apiEffective ->
          firestoreConfig.copy(
            versionCode = fsEffective,
            apkUrl = firestoreConfig.apkUrl.ifBlank { apiConfig.apkUrl }.ifBlank {
              OneClickLinks.DEFAULT_APK_UPDATE_URL
            },
            releaseNotes = firestoreConfig.releaseNotes.ifBlank { apiConfig.releaseNotes },
          )
        else ->
          apiConfig.copy(
            versionCode = apiEffective,
            versionLabel = apiConfig.versionLabel.ifBlank { firestoreConfig.versionLabel },
            apkUrl = apiConfig.apkUrl.ifBlank { firestoreConfig.apkUrl }.ifBlank {
              OneClickLinks.DEFAULT_APK_UPDATE_URL
            },
            releaseNotes = apiConfig.releaseNotes.ifBlank { firestoreConfig.releaseNotes },
            updatedAt = firestoreConfig.updatedAt ?: apiConfig.updatedAt,
            buildNumber = maxOf(apiConfig.buildNumber, firestoreConfig.buildNumber),
          )
      }
    }

    internal fun parseAppUpdateApiJson(rawJson: String): AppUpdateConfig? {
      val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
      if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) return null
      if (root.has("ok") && !root.optBoolean("ok", true)) return null
      if (root.has("success") && !root.optBoolean("success", true)) return null

      val payload =
        listOf("data", "update", "release", "customer", "app", "android")
          .firstNotNullOfOrNull { key -> root.optJSONObject(key) }
          ?: root

      if (payload.optBoolean("draft", false) || payload.optBoolean("prerelease", false)) return null
      if (payload.has("active") && !payload.optBoolean("active", true)) return null
      if (payload.has("enabled") && !payload.optBoolean("enabled", true)) return null

      val explicitVersionCode =
        listOf(
            "versionCode",
            "version_code",
            "latestVersionCode",
            "latest_version_code",
            "code",
          )
          .firstNotNullOfOrNull { key -> parseJsonPositiveInt(payload, key) }

      val explicitBuildNumber =
        listOf(
            "buildNumber",
            "build_number",
            "runNumber",
            "run_number",
            "githubRunNumber",
            "github_run_number",
            "build",
          )
          .firstNotNullOfOrNull { key -> parseJsonPositiveInt(payload, key) }
          ?: 0

      val versionLabel =
        listOf(
            "versionName",
            "version_name",
            "versionLabel",
            "version_label",
            "latestVersion",
            "latest_version",
            "tag_name",
            "tagName",
            "version",
          )
          .firstNotNullOfOrNull { key ->
            payload.optString(key, "").trim().takeIf { it.isNotBlank() && it != "null" }
          }
          .orEmpty()

      val baseVersionCode =
        explicitVersionCode
          ?: parsePositiveVersionInt(versionLabel)
          ?: parseJsonPositiveInt(payload, "version")
          ?: 0

      val effectiveVersionCode =
        resolveEffectiveRemoteVersionCode(
          remoteVersionCode = baseVersionCode,
          remoteBuildNumber = explicitBuildNumber,
        )
      if (effectiveVersionCode <= 0) return null

      val directUrl =
        listOf(
            "apkUrl",
            "apk_url",
            "downloadUrl",
            "download_url",
            "latestApkUrl",
            "latest_apk_url",
            "installerUrl",
            "installer_url",
            "url",
            "apk",
          )
          .firstNotNullOfOrNull { key ->
            normalizeHttpsApkUrl(payload.optString(key, ""))
          }

      val resolvedApkUrl =
        directUrl ?: extractApkUrlFromAssets(payload.optJSONArray("assets")).orEmpty()

      val releaseNotes =
        listOf("releaseNotes", "release_notes", "notes", "changelog", "body", "description", "message")
          .firstNotNullOfOrNull { key ->
            payload.optString(key, "").trim().takeIf { it.isNotBlank() && it != "null" }
          }
          .orEmpty()

      return AppUpdateConfig(
        versionCode = effectiveVersionCode,
        versionLabel = versionLabel.ifBlank { "v$effectiveVersionCode" },
        apkUrl = resolvedApkUrl,
        releaseNotes = releaseNotes,
        buildNumber = explicitBuildNumber,
      )
    }

    internal fun parseGitHubReleaseJson(rawJson: String): AppUpdateConfig? {
      val json = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
      if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return null

      val tagName = json.optString("tag_name").trim()
      val match = Regex("""^v?(\d+)$""").matchEntire(tagName) ?: return null
      val parsedTagNumber = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
      val effectiveVersionCode =
        resolveEffectiveRemoteVersionCode(
          remoteVersionCode = parsedTagNumber,
          remoteBuildNumber = parsedTagNumber,
        )

      val resolvedApkUrl =
        extractApkUrlFromAssets(json.optJSONArray("assets")) ?: OneClickLinks.DEFAULT_APK_UPDATE_URL
      val releaseNotes = json.optString("body").trim()

      return AppUpdateConfig(
        versionCode = effectiveVersionCode,
        versionLabel = tagName.ifBlank { "v$parsedTagNumber" },
        apkUrl = resolvedApkUrl,
        releaseNotes = releaseNotes,
        buildNumber = parsedTagNumber,
      )
    }

    private fun extractApkUrlFromAssets(assets: JSONArray?): String? {
      if (assets == null) return null
      var preferredApkUrl: String? = null
      var fallbackApkUrl: String? = null
      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name").trim()
        val url =
          normalizeHttpsApkUrl(
            asset.optString("downloadUrl").ifBlank { asset.optString("browser_download_url") }
          )
        if (name.endsWith(".apk", ignoreCase = true) && url != null) {
          if (name.contains("latest", ignoreCase = true)) {
            preferredApkUrl = url
          } else if (fallbackApkUrl == null) {
            fallbackApkUrl = url
          }
        }
      }
      return preferredApkUrl ?: fallbackApkUrl
    }

    private fun parseAnyPositiveInt(raw: Any?): Int? =
      when (raw) {
        is Number -> raw.toInt().takeIf { it > 0 }
        is String -> parsePositiveVersionInt(raw)
        else -> null
      }

    private fun parseJsonPositiveInt(obj: JSONObject, key: String): Int? {
      if (!obj.has(key) || obj.isNull(key)) return null
      return parseAnyPositiveInt(obj.opt(key))
    }

    private fun parsePositiveVersionInt(raw: String): Int? {
      val trimmed = raw.trim()
      if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
      val exact = Regex("""^v?(\d+)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
      if (exact != null) {
        return exact.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
      }
      return null
    }

    private fun normalizeHttpsApkUrl(rawUrl: String): String? {
      val trimmed = rawUrl.trim()
      if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
      if (trimmed.startsWith("/")) {
        return "${OneClickLinks.WEBSITE_URL}$trimmed"
      }
      return trimmed.takeIf { it.startsWith("https://", ignoreCase = true) }
    }
  }
}
