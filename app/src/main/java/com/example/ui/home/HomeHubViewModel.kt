package com.example.ui.home

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppNotice
import com.example.data.AppUpdateConfig
import com.example.data.NoticeAndUpdateRepository
import com.example.data.OneClickLinks
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.example.update.ApkUpdateDownloader
import com.example.update.InstallLaunchResult
import com.example.update.UpdateDownloadState
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeHubUiState(
  val notices: List<AppNotice> = emptyList(),
  val unreadCount: Int = 0,
  val isNoticeSheetOpen: Boolean = false,
  val availableUpdate: AppUpdateConfig? = null,
  val isUpdateDialogVisible: Boolean = false,
  val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
)

class HomeHubViewModel(application: Application) : AndroidViewModel(application) {

  private val prefs =
    runCatching { application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
  private val firebaseReady =
    runCatching { FirebaseProvider.ensureInitialized(application) != null }.getOrDefault(false)
  private val repository =
    NoticeAndUpdateRepository(
      runCatching { FirebaseProvider.firestoreOrNull(application) }.getOrNull()
    )

  private val safeCoroutineHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w(TAG, "Recovered HomeHub coroutine error: ${throwable.message}")
  }

  private val _uiState = MutableStateFlow(HomeHubUiState())
  val uiState: StateFlow<HomeHubUiState> = _uiState.asStateFlow()

  private var hasCompletedInitialNoticeSync = false
  private var dismissedUpdateVersionCode: Int = 0
  private var downloadJob: Job? = null

  init {
    runCatching { NotificationHelper.ensureHighPriorityChannel(application) }
    subscribeToCustomerTopic()
    observeLiveNotices()
    observeSerialUpdates()
  }

  private fun subscribeToCustomerTopic() {
    if (!firebaseReady) return
    viewModelScope.launch(Dispatchers.IO + safeCoroutineHandler) {
      runCatching {
        FirebaseMessaging.getInstance().subscribeToTopic(OneClickLinks.FCM_TOPIC_ALL_CUSTOMERS)
      }.onFailure { error ->
        Log.w(TAG, "FCM topic subscription skipped: ${error.message}")
      }
    }
  }

  private fun observeLiveNotices() {
    viewModelScope.launch(safeCoroutineHandler) {
      repository
        .observeNotices()
        .catch { error ->
          Log.w(TAG, "Notices listener error: ${error.message}")
          emit(emptyList())
        }
        .collect { notices ->
          val seenIds = readStringSet(KEY_SEEN_NOTICE_IDS)
          val notifiedIds = readStringSet(KEY_NOTIFIED_NOTICE_IDS).toMutableSet()

          if (!hasCompletedInitialNoticeSync) {
            hasCompletedInitialNoticeSync = true
            // Seed existing notices as already notified on cold start to prevent alert spam
            notices.forEach { notifiedIds.add(it.id) }
            saveStringSet(KEY_NOTIFIED_NOTICE_IDS, notifiedIds)
          } else {
            // Trigger high-priority lock-screen notification for every newly published notice
            val newNotices = notices.filter { it.id.isNotBlank() && it.id !in notifiedIds }
            newNotices.forEach { notice ->
              NotificationHelper.showHighPriorityAlert(
                context = getApplication(),
                title = notice.title,
                body = notice.body,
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
              markAllNoticesSeen(notices)
              0
            } else {
              notices.count { it.id.isNotBlank() && it.id !in seenIds }
            }

          _uiState.update { state ->
            state.copy(
              notices = notices,
              unreadCount = unreadCount,
            )
          }
        }
    }
  }

  private fun observeSerialUpdates() {
    viewModelScope.launch(safeCoroutineHandler) {
      repository
        .observeUpdateConfig()
        .catch { error ->
          Log.w(TAG, "Update config listener error: ${error.message}")
          emit(null)
        }
        .collect { config ->
          val currentVersionCode = BuildConfig.VERSION_CODE
          val isNewer = config != null && config.versionCode > currentVersionCode

          if (isNewer && config != null) {
            val lastNotifiedVersion =
              runCatching { prefs?.getInt(KEY_NOTIFIED_UPDATE_VERSION_CODE, 0) ?: 0 }.getOrDefault(0)
            if (lastNotifiedVersion < config.versionCode) {
              runCatching {
                prefs?.edit()?.putInt(KEY_NOTIFIED_UPDATE_VERSION_CODE, config.versionCode)?.apply()
              }
              val label = config.versionLabel.ifBlank { "Build ${config.versionCode}" }
              NotificationHelper.showUpdateAvailableNotification(
                context = getApplication(),
                versionLabel = label,
                versionCode = config.versionCode,
              )
            }
          }

          _uiState.update { state ->
            state.copy(
              availableUpdate = if (isNewer) config else null,
              isUpdateDialogVisible =
                isNewer &&
                  (state.isUpdateDialogVisible || config?.versionCode != dismissedUpdateVersionCode),
            )
          }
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

  fun refreshInstallPermissionState() {
    val state = _uiState.value.updateDownloadState as? UpdateDownloadState.ReadyToInstall ?: return
    val allowed = ApkUpdateDownloader.canRequestPackageInstalls(getApplication())
    if (allowed && state.needsInstallPermission) {
      _uiState.update { it.copy(updateDownloadState = state.copy(needsInstallPermission = false)) }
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
    private const val KEY_NOTIFIED_UPDATE_VERSION_CODE = "notified_update_version_code"
  }
}
