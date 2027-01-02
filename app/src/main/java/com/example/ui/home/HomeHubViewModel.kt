package com.example.ui.home

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.auth.SessionStorage
import com.example.auth.VerifiedCustomerSession
import com.example.data.AppNotice
import com.example.data.AppUpdateConfig
import com.example.data.AreaOutageBroadcast
import com.example.data.AreaOutageRepository
import com.example.data.NoticeAndUpdateRepository
import com.example.data.OneClickLinks
import com.example.data.PromoBannerConfig
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.example.update.ApkUpdateDownloader
import com.example.update.InstallLaunchResult
import com.example.update.UpdateDownloadState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeHubUiState(
  val notices: List<AppNotice> = emptyList(),
  val marqueeNotices: List<AppNotice> = emptyList(),
  val unreadCount: Int = 0,
  val isNoticeSheetOpen: Boolean = false,
  val activePopupNotice: AppNotice? = null,
  val availableUpdate: AppUpdateConfig? = null,
  val isUpdateDialogVisible: Boolean = false,
  val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
  val promoBanner: PromoBannerConfig = PromoBannerConfig(),
  val activeAreaOutages: List<AreaOutageBroadcast> = emptyList(),
)

class HomeHubViewModel(application: Application) : AndroidViewModel(application) {

  private val prefs =
    runCatching { application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
  private val firebaseReady =
    runCatching { FirebaseProvider.ensureInitialized(application) != null }.getOrDefault(false)
  private val firestoreDb =
    runCatching { FirebaseProvider.firestoreOrNull(application) }.getOrNull()
  private val repository = NoticeAndUpdateRepository(firestoreDb)
  private val areaOutageRepository = AreaOutageRepository(firestoreDb)

  private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w(TAG, "Recovered HomeHub coroutine error: ${com.example.security.PiiRedactor.redact(throwable.message)}")
  }

  private val customerIdsFlow =
    MutableStateFlow(
      buildCustomerIdSet(
        session = runCatching { SessionStorage.load(application) }.getOrNull(),
        extraUserId = null,
      )
    )
  private val manuallyDismissedPopupIds = MutableStateFlow<Set<String>>(emptySet())
  private val manuallyOpenedPopup = MutableStateFlow<AppNotice?>(null)

  private val _uiState = MutableStateFlow(HomeHubUiState())
  val uiState: StateFlow<HomeHubUiState> = _uiState.asStateFlow()

  private val updateRefreshTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  private var lastUpdateCheckAtMs: Long = System.currentTimeMillis()
  private var hasCompletedInitialNoticeSync = false
  private var dismissedUpdateVersionCode: Int = 0
  private var downloadJob: Job? = null

  init {
    runCatching { NotificationHelper.ensureHighPriorityChannel(application) }
    subscribeToCustomerTopic()
    observeLiveNotices()
    observeSerialUpdates()
    observeLivePromoBanner()
    observeLiveAreaOutages()
  }

  fun bindCustomerIdentity(
    session: VerifiedCustomerSession?,
    summaryUserId: String? = null,
  ) {
    customerIdsFlow.value = buildCustomerIdSet(session = session, extraUserId = summaryUserId)
  }

  fun clearSession() {
    customerIdsFlow.value = emptySet()
    manuallyOpenedPopup.value = null
    manuallyDismissedPopupIds.value = emptySet()
    hasCompletedInitialNoticeSync = false
    _uiState.update { state ->
      val broadcastOnly = state.notices.filter { !it.isTargeted }
      state.copy(
        notices = broadcastOnly,
        marqueeNotices = state.marqueeNotices.filter { !it.isTargeted },
        activePopupNotice = state.activePopupNotice?.takeUnless { it.isTargeted },
        unreadCount = 0,
        isNoticeSheetOpen = false,
      )
    }
  }

  private fun subscribeToCustomerTopic() {
    if (!firebaseReady) return
    viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
      FirebaseProvider.subscribeToCustomerTopicSafely(getApplication())
    }
  }

  private fun observeLiveNotices() {
    viewModelScope.launch(safeCoroutineHandler) {
      combine(
        repository.observeNoticeEvents().catch { error ->
          Log.w(TAG, "Notices listener error: ${com.example.security.PiiRedactor.redact(error.message)}")
          emit(NoticeAndUpdateRepository.NoticesSnapshotEvent(emptyList()))
        },
        customerIdsFlow,
        manuallyDismissedPopupIds,
        manuallyOpenedPopup,
      ) { event, customerIds, sessionDismissed, manualPopup ->
        Quadruple(
          event.activeNotices.filter { it.isVisibleTo(customerIds) },
          event.removedIds,
          sessionDismissed,
          manualPopup,
        )
      }.collect { (visibleNotices, removedIds, sessionDismissed, manualPopup) ->
        val seenIds = readStringSet(KEY_SEEN_NOTICE_IDS).toMutableSet()
        val notifiedIds = readStringSet(KEY_NOTIFIED_NOTICE_IDS).toMutableSet()
        val persistedDismissed = readStringSet(KEY_DISMISSED_POPUP_IDS).toMutableSet()

        if (removedIds.isNotEmpty()) {
          // Immediately cancel any lingering system notification & clear tracking sets
          removedIds.forEach { removedId ->
            NotificationHelper.cancelAlert(getApplication(), "notice_$removedId")
          }
          val removedNotified = notifiedIds.removeAll(removedIds)
          val removedSeen = seenIds.removeAll(removedIds)
          val removedDismissed = persistedDismissed.removeAll(removedIds)
          if (removedNotified) saveStringSet(KEY_NOTIFIED_NOTICE_IDS, notifiedIds)
          if (removedSeen) saveStringSet(KEY_SEEN_NOTICE_IDS, seenIds)
          if (removedDismissed) saveStringSet(KEY_DISMISSED_POPUP_IDS, persistedDismissed)
          if (sessionDismissed.any { it in removedIds }) {
            manuallyDismissedPopupIds.update { it - removedIds }
          }
        }

        val acknowledgedPopupIds = persistedDismissed + (sessionDismissed - removedIds)

        if (!hasCompletedInitialNoticeSync) {
          hasCompletedInitialNoticeSync = true
          // Seed existing notices as already notified on cold start to prevent push-alert spam
          visibleNotices.forEach { if (it.id.isNotBlank()) notifiedIds.add(it.id) }
          saveStringSet(KEY_NOTIFIED_NOTICE_IDS, notifiedIds)
        } else {
          // Trigger high-priority bilingual lock-screen notification for newly arrived visible notices
          val newNotices = visibleNotices.filter { it.id.isNotBlank() && it.id !in notifiedIds }
          newNotices.forEach { notice ->
            NotificationHelper.showHighPriorityAlert(
              context = getApplication(),
              title = notice.notificationTitle,
              body = notice.notificationBody,
              notificationKey = "notice_${notice.id}",
            )
            notifiedIds.add(notice.id)
          }
          if (newNotices.isNotEmpty()) {
            saveStringSet(KEY_NOTIFIED_NOTICE_IDS, notifiedIds)
          }
        }

        val unreadCount =
          if (_uiState.value.isNoticeSheetOpen) {
            markAllNoticesSeen(visibleNotices)
            0
          } else {
            visibleNotices.count { it.id.isNotBlank() && it.id !in seenIds }
          }

        // Validate any manually opened popup against the live active visibleNotices snapshot.
        // If deleted (`DocumentChange.Type.REMOVED`), toggled OFF, or retargeted away, close instantly!
        val visibleById = visibleNotices.associateBy { it.id }
        val validatedManualPopup =
          manualPopup?.let { opened ->
            if (opened.id in removedIds) null else visibleById[opened.id]
          }
        if (manualPopup != null && validatedManualPopup == null) {
          NotificationHelper.cancelAlert(getApplication(), "notice_${manualPopup.id}")
          manuallyOpenedPopup.value = null
        }

        val nextAutoPopup =
          visibleNotices
            .sortedWith(
              compareByDescending<AppNotice> { it.isTargeted }
                .thenByDescending { it.priority.equals("high", ignoreCase = true) }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
            .firstOrNull { notice ->
              notice.id.isNotBlank() && notice.id !in acknowledgedPopupIds
            }

        val marqueeNotices =
          visibleNotices.filter { notice ->
            notice.id.isNotBlank() && notice.id in acknowledgedPopupIds
          }

        _uiState.update { state ->
          state.copy(
            notices = visibleNotices,
            marqueeNotices = marqueeNotices,
            unreadCount = unreadCount,
            activePopupNotice = validatedManualPopup ?: nextAutoPopup,
          )
        }
      }
    }
  }

  fun dismissPopupNotice(noticeId: String) {
    val cleanId = noticeId.trim()
    manuallyOpenedPopup.value = null
    val updatedDismissed =
      if (cleanId.isNotBlank()) {
        val next = readStringSet(KEY_DISMISSED_POPUP_IDS) + cleanId
        saveStringSet(KEY_DISMISSED_POPUP_IDS, next)
        val updatedSeen = readStringSet(KEY_SEEN_NOTICE_IDS) + cleanId
        saveStringSet(KEY_SEEN_NOTICE_IDS, updatedSeen)
        manuallyDismissedPopupIds.update { it + cleanId }
        next
      } else {
        readStringSet(KEY_DISMISSED_POPUP_IDS)
      }
    val sessionDismissed = manuallyDismissedPopupIds.value
    _uiState.update { state ->
      val currentId = state.activePopupNotice?.id
      val acknowledged = updatedDismissed + sessionDismissed
      val nextMarquee =
        state.notices.filter { notice ->
          notice.id.isNotBlank() && (notice.id in acknowledged || notice.id == cleanId)
        }
      val nextActivePopup =
        if (cleanId.isBlank() || currentId == cleanId) {
          state.notices
            .sortedWith(
              compareByDescending<AppNotice> { it.isTargeted }
                .thenByDescending { it.priority.equals("high", ignoreCase = true) }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
            .firstOrNull { notice ->
              notice.id.isNotBlank() && notice.id !in acknowledged && notice.id != cleanId
            }
        } else {
          state.activePopupNotice
        }
      state.copy(
        activePopupNotice = nextActivePopup,
        marqueeNotices = nextMarquee,
      )
    }
  }

  fun showPopupNotice(notice: AppNotice) {
    val liveMatch = _uiState.value.notices.firstOrNull { it.id == notice.id && it.active }
    if (liveMatch != null) {
      manuallyOpenedPopup.value = liveMatch
    } else {
      manuallyOpenedPopup.value = null
    }
  }

  private fun observeSerialUpdates() {
    viewModelScope.launch(safeCoroutineHandler) {
      repository
        .observeUpdateConfig(updateRefreshTrigger.onStart { emit(Unit) })
        .catch { error ->
          Log.w(TAG, "Update config listener error: ${com.example.security.PiiRedactor.redact(error.message)}")
          emit(null)
        }
        .collect { config ->
          val currentVersionCode = BuildConfig.VERSION_CODE
          val effectiveRemoteCode = config?.effectiveVersionCode ?: 0
          val resolvedConfig = config?.copy(versionCode = effectiveRemoteCode)
          val isNewer = resolvedConfig != null && effectiveRemoteCode > currentVersionCode

          if (isNewer && resolvedConfig != null) {
            val lastNotifiedVersion =
              runCatching { prefs?.getInt(KEY_NOTIFIED_UPDATE_VERSION_CODE, 0) ?: 0 }.getOrDefault(0)
            if (lastNotifiedVersion < effectiveRemoteCode) {
              runCatching {
                prefs?.edit()?.putInt(KEY_NOTIFIED_UPDATE_VERSION_CODE, effectiveRemoteCode)?.apply()
              }
              val label = resolvedConfig.versionLabel.ifBlank { "Build $effectiveRemoteCode" }
              NotificationHelper.showUpdateAvailableNotification(
                context = getApplication(),
                versionLabel = label,
                versionCode = effectiveRemoteCode,
              )
            }
          }

          _uiState.update { state ->
            state.copy(
              availableUpdate = if (isNewer) resolvedConfig else null,
              isUpdateDialogVisible =
                isNewer &&
                  (state.isUpdateDialogVisible || effectiveRemoteCode != dismissedUpdateVersionCode),
            )
          }
        }
    }
  }

  private fun observeLivePromoBanner() {
    viewModelScope.launch(safeCoroutineHandler) {
      repository
        .observePromoBannerConfig()
        .catch { error ->
          Log.w(TAG, "Promo banner listener error: ${com.example.security.PiiRedactor.redact(error.message)}")
          emit(PromoBannerConfig())
        }
        .collect { config ->
          _uiState.update { state -> state.copy(promoBanner = config) }
        }
    }
  }

  private fun observeLiveAreaOutages() {
    viewModelScope.launch(safeCoroutineHandler) {
      areaOutageRepository
        .observeActiveOutages()
        .catch { error ->
          Log.w(TAG, "Area outage listener error: ${com.example.security.PiiRedactor.redact(error.message)}")
          emit(emptyList())
        }
        .collect { broadcasts ->
          _uiState.update { state -> state.copy(activeAreaOutages = broadcasts) }
        }
    }
  }

  fun openNoticeSheet() {
    markAllNoticesSeen(_uiState.value.notices)
    _uiState.update { it.copy(isNoticeSheetOpen = true, unreadCount = 0) }
  }

  fun closeNoticeSheet() {
    _uiState.update { it.copy(isNoticeSheetOpen = false) }
  }

  fun openUpdateDialog() {
    if (_uiState.value.availableUpdate != null) {
      _uiState.update { it.copy(isUpdateDialogVisible = true) }
    }
  }

  fun dismissUpdateDialog() {
    if (_uiState.value.updateDownloadState is UpdateDownloadState.Downloading) return
    val updateVersion = _uiState.value.availableUpdate?.versionCode ?: 0
    if (updateVersion > 0) {
      dismissedUpdateVersionCode = updateVersion
    }
    _uiState.update { it.copy(isUpdateDialogVisible = false) }
  }

  fun startUpdateDownload() {
    val config = _uiState.value.availableUpdate ?: return
    if (_uiState.value.updateDownloadState is UpdateDownloadState.Downloading) return

    val apkUrl = config.apkUrl.ifBlank { OneClickLinks.DEFAULT_APK_UPDATE_URL }
    val appContext = getApplication<Application>()

    _uiState.update {
      it.copy(
        isUpdateDialogVisible = true,
        updateDownloadState = UpdateDownloadState.Downloading(progressPercent = null, downloadedMb = 0.0, totalMb = null),
      )
    }
    NotificationHelper.showUpdateDownloadProgress(appContext, progressPercent = null, completed = false)

    downloadJob?.cancel()
    downloadJob =
      viewModelScope.launch {
        val result =
          ApkUpdateDownloader.downloadApk(
            context = appContext,
            apkUrl = apkUrl,
            versionCode = config.versionCode,
          ) { progress ->
            _uiState.update { it.copy(updateDownloadState = progress) }
            NotificationHelper.showUpdateDownloadProgress(
              context = appContext,
              progressPercent = progress.progressPercent,
              completed = false,
            )
          }

        result
          .onSuccess { apkFile ->
            NotificationHelper.showUpdateDownloadProgress(
              context = appContext,
              progressPercent = 100,
              completed = true,
            )
            val installResult = ApkUpdateDownloader.installApk(appContext, apkFile.absolutePath)
            _uiState.update {
              it.copy(
                updateDownloadState =
                  when (installResult) {
                    InstallLaunchResult.SIGNATURE_MISMATCH ->
                      UpdateDownloadState.Error(
                        "Current build uses a different signing key. Uninstall this test build once, then install the new release APK."
                      )
                    InstallLaunchResult.FAILED ->
                      UpdateDownloadState.Error("Could not launch installer for downloaded APK.")
                    else ->
                      UpdateDownloadState.ReadyToInstall(
                        apkPath = apkFile.absolutePath,
                        needsInstallPermission = installResult == InstallLaunchResult.NEEDS_PERMISSION,
                      )
                  }
              )
            }
          }
          .onFailure { error ->
            NotificationHelper.cancelUpdateDownloadNotification(appContext)
            _uiState.update {
              it.copy(
                updateDownloadState =
                  UpdateDownloadState.Error(
                    error.localizedMessage?.takeIf(String::isNotBlank)
                      ?: "Unable to download update. Please check your internet and try again."
                  )
              )
            }
          }
      }
  }

  fun installReadyUpdate() {
    val state = _uiState.value.updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return
    val appContext = getApplication<Application>()
    val installResult = ApkUpdateDownloader.installApk(appContext, state.apkPath)
    _uiState.update {
      it.copy(
        updateDownloadState =
          when (installResult) {
            InstallLaunchResult.LAUNCHED -> state.copy(needsInstallPermission = false)
            InstallLaunchResult.NEEDS_PERMISSION -> state.copy(needsInstallPermission = true)
            InstallLaunchResult.SIGNATURE_MISMATCH ->
              UpdateDownloadState.Error(
                "Current build uses a different signing key. Uninstall this test build once, then install the new release APK."
              )
            InstallLaunchResult.FAILED ->
              UpdateDownloadState.Error("Update file expired or missing. Please download again.")
          }
      )
    }
  }

  fun refreshUpdateCheckIfStale(minIntervalMs: Long = 5 * 60_000L) {
    val now = System.currentTimeMillis()
    if (now - lastUpdateCheckAtMs >= minIntervalMs) {
      lastUpdateCheckAtMs = now
      updateRefreshTrigger.tryEmit(Unit)
    }
  }

  fun refreshInstallPermissionState() {
    val state = _uiState.value.updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return
    val allowed = ApkUpdateDownloader.canRequestPackageInstalls(getApplication())
    if (allowed && state.needsInstallPermission) {
      installReadyUpdate()
    }
  }

  private fun markAllNoticesSeen(notices: List<AppNotice>) {
    if (notices.isEmpty()) return
    val seenIds = readStringSet(KEY_SEEN_NOTICE_IDS).toMutableSet()
    notices.forEach { if (it.id.isNotBlank()) seenIds.add(it.id) }
    saveStringSet(KEY_SEEN_NOTICE_IDS, seenIds)
  }

  private fun readStringSet(key: String): Set<String> {
    return runCatching { prefs?.getStringSet(key, emptySet())?.toSet() }.getOrNull().orEmpty()
  }

  private fun saveStringSet(key: String, values: Set<String>) {
    // Keep SharedPreferences bounded to the most recent 200 notice IDs
    val bounded = if (values.size > 200) values.toList().takeLast(200).toSet() else values
    runCatching { prefs?.edit()?.putStringSet(key, bounded)?.apply() }
  }

  companion object {
    private const val TAG = "HomeHubViewModel"
    private const val PREFS_NAME = "oneclick_home_hub_prefs"
    private const val KEY_SEEN_NOTICE_IDS = "seen_notice_ids"
    private const val KEY_NOTIFIED_NOTICE_IDS = "notified_notice_ids"
    private const val KEY_DISMISSED_POPUP_IDS = "dismissed_popup_notice_ids"
    private const val KEY_NOTIFIED_UPDATE_VERSION_CODE = "notified_update_version_code"

    private fun buildCustomerIdSet(
      session: VerifiedCustomerSession?,
      extraUserId: String?,
    ): Set<String> {
      return setOfNotNull(
        session?.customerId?.trim()?.takeIf { it.isNotBlank() },
        session?.identifier?.trim()?.takeIf { it.isNotBlank() },
        extraUserId?.trim()?.takeIf { it.isNotBlank() },
      )
    }
  }
}

private data class Quadruple<A, B, C, D>(
  val first: A,
  val second: B,
  val third: C,
  val fourth: D,
)
