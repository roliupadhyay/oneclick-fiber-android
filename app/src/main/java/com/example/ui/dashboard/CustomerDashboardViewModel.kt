package com.example.ui.dashboard

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import com.example.security.PiiRedactor
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.auth.VerifiedCustomerSession
import com.example.data.AiEngineerUiState
import com.example.data.AiFiberEngineerRepository
import com.example.data.AreaOutageBroadcast
import com.example.data.AreaOutageRepository
import com.example.data.BillingLedgerRecord
import com.example.data.BillingLedgerRepository
import com.example.data.BookingRepository
import com.example.data.CctvCamera
import com.example.data.CctvCameraRepository
import com.example.data.ConnectedWifiDevice
import com.example.data.CustomerAccountRepository
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerKycDraft
import com.example.data.CustomerKycRepository
import com.example.data.FiberEngineerTelemetrySnapshot
import com.example.data.FiberSymptomPreset
import com.example.data.GenieAcsDeviceRecord
import com.example.data.GenieAcsDevicesRepository
import com.example.data.GenieAcsDevicesState
import com.example.data.KycDocumentSlot
import com.example.data.LiveTechnicianJob
import com.example.data.OltOnuRepository
import com.example.data.OltOutageAlertRepository
import com.example.data.OltOutageAlertState
import com.example.data.OnuRouterStatus
import com.example.data.OnuStatusRepository
import com.example.data.OpticalPowerReading
import com.example.data.PingLatencyTester
import com.example.data.PingMeasurementResult
import com.example.data.PlanHealthStatus
import com.example.data.PlansAndPaymentsRepository
import com.example.data.PonOutageEntry
import com.example.data.RouterCommandRepository
import com.example.data.SupportRepository
import com.example.data.TechnicianJobType
import com.example.data.WifiRouterCommandStatus
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.example.ui.components.CameraWizardSaveRequest
import com.example.widget.ExpiryWidgetStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerDashboardUiState(
  val isLoadingSummary: Boolean = false,
  val summary: CustomerAccountSummary = CustomerAccountSummary(),
  val oltOnuReading: OpticalPowerReading? = null,
  val isLoadingOltOnu: Boolean = false,
  val outageAlerts: OltOutageAlertState = OltOutageAlertState(),
  val technicianJobs: List<LiveTechnicianJob> = emptyList(),
  val latestWifiCommand: WifiRouterCommandStatus? = null,
  val isSubmittingWifiCommand: Boolean = false,
  val wifiCommandError: String? = null,
  val wifiCommandSubmittedId: String? = null,
  val onuStatus: OnuRouterStatus? = null,
  val isLoadingOnuStatus: Boolean = false,
  val onuStatusError: String? = null,
  val genieAcsDevicesState: GenieAcsDevicesState = GenieAcsDevicesState(),
  val latestRefreshCommand: WifiRouterCommandStatus? = null,
  val isSubmittingRefreshCommand: Boolean = false,
  val refreshCommandError: String? = null,
  val refreshCommandSubmittedId: String? = null,
  val kycDraft: CustomerKycDraft = CustomerKycDraft(),
  val isUploadingKyc: Boolean = false,
  val kycUploadError: String? = null,
  val kycUploadSuccess: Boolean = false,
  val aiEngineerState: AiEngineerUiState = AiEngineerUiState.Idle,
  val latestRebootCommand: WifiRouterCommandStatus? = null,
  val isSubmittingAiAutoFix: Boolean = false,
  val aiAutoFixError: String? = null,
  val latestGamingModeCommand: WifiRouterCommandStatus? = null,
  val isSubmittingGamingMode: Boolean = false,
  val gamingModeError: String? = null,
  val gamingModeOptimisticEnabled: Boolean? = null,
  val pingResult: PingMeasurementResult = PingMeasurementResult(),
  val isMeasuringPing: Boolean = false,
  val cctvCameras: List<CctvCamera> = emptyList(),
  val cameraForwardCommands: List<WifiRouterCommandStatus> = emptyList(),
  val isSavingCctvCamera: Boolean = false,
  val cctvError: String? = null,
  val billingLedgerRecords: List<BillingLedgerRecord> = emptyList(),
  val isLoadingBillingLedger: Boolean = false,
  val billingLedgerError: String? = null,
  val isOffline: Boolean = false,
  val isSubmittingLedgerPayment: Boolean = false,
  val ledgerPaymentError: String? = null,
  val ledgerPaymentNotice: String? = null,
  val activeAreaOutageBroadcasts: List<AreaOutageBroadcast> = emptyList(),
) {
  val baseOpticalPower: OpticalPowerReading
    get() =
      summary.opticalPower
        .let { base ->
          if (base.onuMac.isBlank() && summary.onuMac.isNotBlank()) base.copy(onuMac = summary.onuMac)
          else base
        }
        .mergeOltOnu(oltOnuReading)

  val matchedGenieAcsDevice: GenieAcsDeviceRecord?
    get() {
      val power = baseOpticalPower
      return genieAcsDevicesState.findMatchedDevice(
        ontSerial = power.ontSerial,
        onuMac = power.onuMac.ifBlank { summary.onuMac },
      )
    }

  val liveOpticalPower: OpticalPowerReading
    get() {
      val base = baseOpticalPower
      val genieSsid = matchedGenieAcsDevice?.wifiSsid.orEmpty()
      return if (base.wifiSsid.isBlank() && genieSsid.isNotBlank()) {
        base.copy(wifiSsid = genieSsid)
      } else {
        base
      }
    }

  val connectedWifiDevices: List<ConnectedWifiDevice>
    get() = matchedGenieAcsDevice?.connectedDevices.orEmpty()

  val connectedWifiDeviceCount: Int
    get() = matchedGenieAcsDevice?.totalDeviceCount ?: 0

  val activeAreaOutage: PonOutageEntry?
    get() =
      outageAlerts.findAffectedOutage(
        customerOlt = liveOpticalPower.olt,
        customerPon = liveOpticalPower.pon,
      )

  val shouldShowKycCard: Boolean
    get() =
      !summary.isKycVerified &&
        (!isLoadingSummary ||
          summary.userId.isNotBlank() ||
          summary.customerDocId.isNotBlank() ||
          kycDraft.hasAnySelection ||
          kycUploadSuccess)

  val isGamingModeEnabled: Boolean
    get() = gamingModeOptimisticEnabled ?: (latestGamingModeCommand?.enabled == true)

  val telemetrySnapshot: FiberEngineerTelemetrySnapshot
    get() =
      FiberEngineerTelemetrySnapshot.fromDashboard(
        summary = summary,
        liveOpticalPower = liveOpticalPower,
        connectedDevices = connectedWifiDevices,
        connectedDeviceCount = connectedWifiDeviceCount,
        activeAreaOutage = activeAreaOutage,
        gamingModeEnabled = isGamingModeEnabled,
        livePingMs = pingResult.avgMs,
      )
}

class CustomerDashboardViewModel(application: Application) : AndroidViewModel(application) {

  private val firestoreDb = runCatching { FirebaseProvider.firestoreOrNull(application) }.getOrNull()
  private val firebaseStorage = runCatching { FirebaseProvider.storageOrNull(application) }.getOrNull()
  private val bookingRepository = BookingRepository(db = firestoreDb, storage = firebaseStorage)
  private val kycRepository = CustomerKycRepository(firestore = firestoreDb, storage = firebaseStorage)
  private val supportRepository = SupportRepository(firestore = firestoreDb)
  private val routerCommandRepository = RouterCommandRepository(firestore = firestoreDb)
  private val oltOnuRepository = OltOnuRepository(firestore = firestoreDb)
  private val outageAlertRepository = OltOutageAlertRepository(firestore = firestoreDb)
  private val genieAcsDevicesRepository = GenieAcsDevicesRepository(firestore = firestoreDb)
  private val onuStatusRepository = OnuStatusRepository()
  private val aiFiberEngineerRepository = AiFiberEngineerRepository()
  private val pingLatencyTester = PingLatencyTester()
  private val cctvCameraRepository = CctvCameraRepository(firestore = firestoreDb)
  private val billingLedgerRepository = BillingLedgerRepository(firestore = firestoreDb)
  private val areaOutageRepository = AreaOutageRepository(firestore = firestoreDb)
  private val accountRepository =
    CustomerAccountRepository(
      firestore = firestoreDb,
      plansAndPaymentsRepository = PlansAndPaymentsRepository(firestoreDb),
    )

  private val prefs =
    runCatching { application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("DashboardVM", "Recovered dashboard coroutine error: ${PiiRedactor.redact(throwable.message)}")
    _uiState.update {
      it.copy(
        isLoadingSummary = false,
        isLoadingOltOnu = false,
        isUploadingKyc = false,
        isSubmittingAiAutoFix = false,
        isSubmittingGamingMode = false,
        isMeasuringPing = false,
        isSavingCctvCamera = false,
        isSubmittingLedgerPayment = false,
      )
    }
  }

  private val _uiState = MutableStateFlow(CustomerDashboardUiState())
  val uiState: StateFlow<CustomerDashboardUiState> = _uiState.asStateFlow()

  private var summaryJob: Job? = null
  private var technicianJobsListener: Job? = null
  private var routerCommandListener: Job? = null
  private var refreshCommandListener: Job? = null
  private var rebootCommandListener: Job? = null
  private var gamingModeCommandListener: Job? = null
  private var forwardCameraCommandListener: Job? = null
  private var cctvListener: Job? = null
  private var billingLedgerListener: Job? = null
  private var areaOutageListener: Job? = null
  private var aiDiagnosisJob: Job? = null
  private var pingMeasurementJob: Job? = null
  private var oltOnuListener: Job? = null
  private var outageAlertsListener: Job? = null
  private var genieAcsListener: Job? = null
  private var onuStatusJob: Job? = null
  private var boundOltOnuKey: String? = null
  private var boundRouterCommandUserId: String? = null
  private var boundCctvUserId: String? = null
  private var boundSession: VerifiedCustomerSession? = null
  private var boundKey: String? = null

  fun bindSession(session: VerifiedCustomerSession?) {
    if (session == null) {
      clearSession()
      return
    }
    val key = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundKey == key && summaryJob?.isActive == true && technicianJobsListener?.isActive == true) return
    boundKey = key
    boundSession = session
    summaryJob?.cancel()
    technicianJobsListener?.cancel()
    _uiState.update { it.copy(isLoadingSummary = true, isOffline = !isNetworkAvailable()) }
    ensureRouterCommandListener(session.customerId.orEmpty())
    ensureCctvListener(session.customerId.orEmpty())
    ensureOutageAlertsListener()
    ensureGenieAcsListener()
    ensureAreaOutageListener()
    ensureBillingLedgerListener(session.customerId.orEmpty())

    summaryJob =
      viewModelScope.launch(safeHandler) {
        accountRepository
          .observeAccountSummary(session)
          .catch { error ->
            Log.w("DashboardVM", "Summary sync error: ${PiiRedactor.redact(error.message)}")
            _uiState.update {
              it.copy(isLoadingSummary = false, isOffline = !isNetworkAvailable())
            }
          }
          .collect { summary ->
            val resolvedUserId = summary.userId.trim()
            if (resolvedUserId.isNotBlank() && !resolvedUserId.equals(session.customerId.orEmpty(), ignoreCase = true)) {
              val storedSessionId =
                session.sessionId.ifBlank { SessionStorage.getSessionId(getApplication()).orEmpty() }
                  .ifBlank { SessionStorage.generateNewSessionId() }
              val updatedSession =
                session.copy(customerId = resolvedUserId, sessionId = storedSessionId)
              runCatching { SessionStorage.save(getApplication(), updatedSession) }
              viewModelScope.launch(safeHandler) {
                com.example.auth.SingleDeviceSessionManager.registerSessionInFirestore(
                  firestore = firestoreDb,
                  session = updatedSession,
                  onlyIfRemoteBlankOrMatching = true,
                )
              }
              FirebaseProvider.syncCustomerTopics(
                context = getApplication(),
                userId = resolvedUserId,
                forceRetry = true,
              )
            }
            if (resolvedUserId.isNotBlank()) {
              ensureRouterCommandListener(resolvedUserId)
              ensureCctvListener(resolvedUserId)
              ensureBillingLedgerListener(resolvedUserId)
            }
            ensureOltOnuListener(
              ontSerial = summary.opticalPower.ontSerial,
              onuMac = summary.onuMac.ifBlank { summary.opticalPower.onuMac },
            )
            if (summary.status == PlanHealthStatus.NONE) {
              runCatching { prefs?.edit()?.remove(KEY_LAST_EXPIRY_ALERT)?.apply() }
            }
            _uiState.update { it.copy(isLoadingSummary = false, summary = summary) }
            ExpiryWidgetStorage.syncFromSessionAndSummary(
              context = getApplication(),
              session = session,
              summary = summary,
            )
            maybeSendExpiryReminder(summary)
          }
      }

    technicianJobsListener =
      viewModelScope.launch(safeHandler) {
        val bookingsFlow =
          bookingRepository
            .observeTrackedBookings(session = session)
            .catch { error ->
              Log.w("DashboardVM", "Booking tracker sync error: ${PiiRedactor.redact(error.message)}")
              emit(emptyList())
            }
        val ticketsFlow =
          supportRepository
            .observeMyTickets(session = session)
            .catch { error ->
              Log.w("DashboardVM", "Ticket tracker sync error: ${PiiRedactor.redact(error.message)}")
              emit(emptyList())
            }

        combine(bookingsFlow, ticketsFlow) { bookings, tickets ->
          val bookingJobs =
            bookings.map { b ->
              LiveTechnicianJob(
                id = "booking_${b.bookingId}",
                type = TechnicianJobType.BOOKING,
                referenceCode = b.bookingId,
                title = "₹300 New Fiber Connection",
                subtitle =
                  b.address.ifBlank {
                    listOf(b.flatNo, b.building, b.area)
                      .filter { it.isNotBlank() }
                      .joinToString(", ")
                  },
                status = b.status,
                technicianStatus = b.technicianStatus,
                technicianName = b.technicianName,
                technicianPhone = b.technicianPhone,
                completionOtp = b.completionOtp,
                step = b.trackingStep,
                timestampMillis = b.createdAt?.toDate()?.time ?: 0L,
              )
            }
          val ticketJobs =
            tickets.map { t ->
              LiveTechnicianJob(
                id = "ticket_${t.id}",
                type = TechnicianJobType.SUPPORT_TICKET,
                referenceCode = t.ticketNo,
                title = "Support: ${t.category}",
                subtitle = t.description,
                status = t.status,
                technicianStatus = t.technicianStatus,
                technicianName = t.technicianName,
                technicianPhone = t.technicianPhone,
                completionOtp = t.completionOtp,
                step = t.trackingStep,
                timestampMillis = t.timestamp?.toDate()?.time ?: 0L,
              )
            }
          (bookingJobs + ticketJobs)
            .sortedWith(
              compareBy<LiveTechnicianJob> { it.isCompleted }
                .thenByDescending { it.timestampMillis }
            )
            .take(5)
        }.collect { jobs ->
          _uiState.update { it.copy(technicianJobs = jobs) }
        }
      }
  }

  private fun ensureRouterCommandListener(rawUserId: String) {
    val cleanUserId = rawUserId.trim()
    if (cleanUserId.isBlank()) return
    if (
      boundRouterCommandUserId.equals(cleanUserId, ignoreCase = true) &&
        routerCommandListener?.isActive == true &&
        refreshCommandListener?.isActive == true &&
        rebootCommandListener?.isActive == true &&
        gamingModeCommandListener?.isActive == true &&
        forwardCameraCommandListener?.isActive == true
    ) {
      return
    }
    boundRouterCommandUserId = cleanUserId
    routerCommandListener?.cancel()
    refreshCommandListener?.cancel()
    rebootCommandListener?.cancel()
    gamingModeCommandListener?.cancel()
    forwardCameraCommandListener?.cancel()
    forwardCameraCommandListener =
      viewModelScope.launch(safeHandler) {
        routerCommandRepository
          .observeForwardCameraCommands(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "Forward camera command sync error: ${PiiRedactor.redact(error.message)}")
            emit(emptyList())
          }
          .collect { cmds ->
            _uiState.update { state -> state.copy(cameraForwardCommands = cmds) }
          }
      }
    routerCommandListener =
      viewModelScope.launch(safeHandler) {
        routerCommandRepository
          .observeLatestWifiCommand(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "Router command sync error: ${PiiRedactor.redact(error.message)}")
            emit(null)
          }
          .collect { latestCommand ->
            _uiState.update { state -> state.copy(latestWifiCommand = latestCommand) }
          }
      }
    refreshCommandListener =
      viewModelScope.launch(safeHandler) {
        routerCommandRepository
          .observeLatestRefreshCommand(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "Refresh router command sync error: ${PiiRedactor.redact(error.message)}")
            emit(null)
          }
          .collect { latestRefresh ->
            _uiState.update { state -> state.copy(latestRefreshCommand = latestRefresh) }
          }
      }
    rebootCommandListener =
      viewModelScope.launch(safeHandler) {
        routerCommandRepository
          .observeLatestRebootCommand(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "Reboot router command sync error: ${PiiRedactor.redact(error.message)}")
            emit(null)
          }
          .collect { latestReboot ->
            _uiState.update { state -> state.copy(latestRebootCommand = latestReboot) }
          }
      }
    gamingModeCommandListener =
      viewModelScope.launch(safeHandler) {
        routerCommandRepository
          .observeLatestGamingModeCommand(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "Gaming mode command sync error: ${PiiRedactor.redact(error.message)}")
            emit(null)
          }
          .collect { latestGaming ->
            _uiState.update { state ->
              val shouldKeepOptimistic =
                state.isSubmittingGamingMode ||
                  (state.gamingModeOptimisticEnabled != null &&
                    latestGaming != null &&
                    latestGaming.enabled != state.gamingModeOptimisticEnabled &&
                    (System.currentTimeMillis() - latestGaming.sortTimestampMillis) > 15_000L)
              state.copy(
                latestGamingModeCommand = latestGaming,
                gamingModeOptimisticEnabled =
                  if (shouldKeepOptimistic) state.gamingModeOptimisticEnabled else null,
              )
            }
          }
      }
  }

  private fun ensureCctvListener(rawUserId: String) {
    val cleanUserId = rawUserId.trim()
    if (cleanUserId.isBlank()) return
    if (boundCctvUserId.equals(cleanUserId, ignoreCase = true) && cctvListener?.isActive == true) {
      return
    }
    boundCctvUserId = cleanUserId
    cctvListener?.cancel()
    cctvListener =
      viewModelScope.launch(safeHandler) {
        cctvCameraRepository
          .observeCustomerCameras(cleanUserId)
          .catch { error ->
            Log.w("DashboardVM", "CCTV camera sync error: ${PiiRedactor.redact(error.message)}")
            emit(emptyList())
          }
          .collect { cameras ->
            _uiState.update { state -> state.copy(cctvCameras = cameras) }
          }
      }
  }

  private fun ensureOltOnuListener(ontSerial: String, onuMac: String) {
    val cleanSerial = ontSerial.trim()
    val cleanMac = onuMac.trim()
    if (cleanSerial.isBlank() && cleanMac.isBlank()) {
      if (boundOltOnuKey != null) {
        boundOltOnuKey = null
        oltOnuListener?.cancel()
        oltOnuListener = null
        _uiState.update { it.copy(oltOnuReading = null, isLoadingOltOnu = false) }
      }
      return
    }
    val key = "${cleanSerial.uppercase()}|${cleanMac.uppercase()}"
    if (boundOltOnuKey == key && oltOnuListener?.isActive == true) return
    boundOltOnuKey = key
    oltOnuListener?.cancel()
    _uiState.update { it.copy(isLoadingOltOnu = true) }
    oltOnuListener =
      viewModelScope.launch(safeHandler) {
        oltOnuRepository
          .observeLiveOnu(ontSerial = cleanSerial, onuMac = cleanMac)
          .catch { error ->
            Log.w("DashboardVM", "olt_onus_v2 sync error: ${PiiRedactor.redact(error.message)}")
            _uiState.update { it.copy(isLoadingOltOnu = false) }
          }
          .collect { onuReading ->
            _uiState.update { state ->
              state.copy(
                oltOnuReading = onuReading,
                isLoadingOltOnu = false,
              )
            }
          }
      }
  }

  private fun ensureOutageAlertsListener() {
    if (outageAlertsListener?.isActive == true) return
    outageAlertsListener =
      viewModelScope.launch(safeHandler) {
        outageAlertRepository
          .observeOutageAlerts()
          .catch { error ->
            Log.w("DashboardVM", "OUTAGE_ALERTS sync error: ${PiiRedactor.redact(error.message)}")
          }
          .collect { alertState ->
            _uiState.update { state -> state.copy(outageAlerts = alertState) }
          }
      }
  }

  private fun ensureGenieAcsListener() {
    if (genieAcsListener?.isActive == true) return
    genieAcsListener =
      viewModelScope.launch(safeHandler) {
        genieAcsDevicesRepository
          .observeDevices()
          .catch { error ->
            Log.w("DashboardVM", "GENIEACS_DEVICES sync error: ${PiiRedactor.redact(error.message)}")
          }
          .collect { devicesState ->
            _uiState.update { state -> state.copy(genieAcsDevicesState = devicesState) }
          }
      }
  }

  fun submitWifiChange(newSsid: String, newPassword: String) {
    if (_uiState.value.isSubmittingWifiCommand) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.matchedGenieAcsDevice?.ontSerial.orEmpty() }
        .trim()
    _uiState.update {
      it.copy(
        isSubmittingWifiCommand = true,
        wifiCommandError = null,
        wifiCommandSubmittedId = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      routerCommandRepository
        .submitUpdateWifiCommand(
          userId = userId,
          ontSerial = ontSerial,
          newSsid = newSsid,
          newPassword = newPassword,
        )
        .onSuccess { created ->
          ensureRouterCommandListener(userId)
          _uiState.update { state ->
            state.copy(
              isSubmittingWifiCommand = false,
              latestWifiCommand = created,
              wifiCommandSubmittedId = created.id,
              wifiCommandError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isSubmittingWifiCommand = false,
              wifiCommandError =
                error.localizedMessage ?: "Unable to queue Wi-Fi update right now.",
            )
          }
        }
    }
  }

  fun refreshOnuStatus() {
    val cleanMac = _uiState.value.summary.onuMac.trim()
    if (cleanMac.isBlank()) return
    fetchOnuStatus(cleanMac)
  }

  private fun fetchOnuStatus(onuMac: String) {
    val cleanMac = onuMac.trim()
    if (cleanMac.isBlank()) return
    onuStatusJob?.cancel()
    _uiState.update { it.copy(isLoadingOnuStatus = true, onuStatusError = null) }
    onuStatusJob =
      viewModelScope.launch(safeHandler) {
        onuStatusRepository
          .fetchOnuStatus(cleanMac)
          .onSuccess { status ->
            _uiState.update { state ->
              state.copy(
                onuStatus = status,
                isLoadingOnuStatus = false,
                onuStatusError = null,
              )
            }
          }
          .onFailure { error ->
            _uiState.update { state ->
              state.copy(
                isLoadingOnuStatus = false,
                onuStatusError = error.localizedMessage ?: "Unable to fetch router signal.",
              )
            }
          }
      }
  }

  fun clearWifiCommandFeedback() {
    _uiState.update { it.copy(wifiCommandError = null, wifiCommandSubmittedId = null) }
  }

  fun refreshConnectedDevices() {
    if (_uiState.value.isSubmittingRefreshCommand) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.matchedGenieAcsDevice?.ontSerial.orEmpty() }
        .trim()
    _uiState.update {
      it.copy(
        isSubmittingRefreshCommand = true,
        refreshCommandError = null,
        refreshCommandSubmittedId = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      routerCommandRepository
        .submitRefreshRouterCommand(
          userId = userId,
          ontSerial = ontSerial,
        )
        .onSuccess { created ->
          ensureRouterCommandListener(userId)
          _uiState.update { state ->
            state.copy(
              isSubmittingRefreshCommand = false,
              latestRefreshCommand = created,
              refreshCommandSubmittedId = created.id,
              refreshCommandError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isSubmittingRefreshCommand = false,
              refreshCommandError =
                error.localizedMessage ?: "Unable to queue router refresh right now.",
            )
          }
        }
    }
  }

  fun selectKycImage(slot: KycDocumentSlot, uri: Uri) {
    _uiState.update { state ->
      state.copy(
        kycDraft = state.kycDraft.withUri(slot, uri),
        kycUploadError = null,
        kycUploadSuccess = false,
      )
    }
  }

  fun clearKycImage(slot: KycDocumentSlot) {
    _uiState.update { state ->
      state.copy(
        kycDraft = state.kycDraft.withUri(slot, null),
        kycUploadError = null,
      )
    }
  }

  fun dismissKycFeedback() {
    _uiState.update { it.copy(kycUploadError = null, kycUploadSuccess = false) }
  }

  fun submitBroadbandKyc() {
    val current = _uiState.value
    if (current.isUploadingKyc) return
    val session = boundSession
    if (session == null) {
      _uiState.update {
        it.copy(kycUploadError = "Please sign in again to submit your KYC documents.")
      }
      return
    }
    if (!current.kycDraft.isComplete) {
      _uiState.update {
        it.copy(kycUploadError = "Please add your Live Photo, ID Proof Front, and ID Proof Back.")
      }
      return
    }

    _uiState.update {
      it.copy(
        isUploadingKyc = true,
        kycUploadError = null,
        kycUploadSuccess = false,
      )
    }

    viewModelScope.launch(safeHandler) {
      kycRepository
        .submitBroadbandKyc(
          context = getApplication(),
          session = session,
          summary = current.summary,
          draft = current.kycDraft,
        )
        .onSuccess { uploaded ->
          _uiState.update { state ->
            state.copy(
              isUploadingKyc = false,
              kycUploadError = null,
              kycUploadSuccess = true,
              kycDraft = CustomerKycDraft(),
              summary =
                state.summary.copy(
                  customerDocId =
                    state.summary.customerDocId.ifBlank {
                      uploaded.updatedDocIds.firstOrNull().orEmpty()
                    },
                  kycStatus = "submitted",
                  kycLivePhotoUrl = uploaded.livePhotoUrl,
                  kycIdFrontUrl = uploaded.idFrontUrl,
                  kycIdBackUrl = uploaded.idBackUrl,
                  kycSubmittedAt = java.util.Date(),
                ),
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isUploadingKyc = false,
              kycUploadError =
                error.localizedMessage ?: "Unable to upload KYC documents. Please try again.",
            )
          }
        }
    }
  }

  fun diagnoseSymptom(preset: FiberSymptomPreset) {
    askAiFiberEngineer("${preset.label}: ${preset.promptHint}")
  }

  fun askAiFiberEngineer(question: String) {
    val cleanQuestion = question.trim()
    if (cleanQuestion.isBlank()) return
    aiDiagnosisJob?.cancel()
    val snapshot = _uiState.value.telemetrySnapshot
    _uiState.update {
      it.copy(
        aiEngineerState = AiEngineerUiState.Loading(cleanQuestion),
        aiAutoFixError = null,
      )
    }
    aiDiagnosisJob =
      viewModelScope.launch(safeHandler) {
        try {
          val diagnosis =
            aiFiberEngineerRepository.diagnoseConnection(
              question = cleanQuestion,
              snapshot = snapshot,
              onStreamingChars = { charCount ->
                _uiState.update { state ->
                  state.copy(
                    aiEngineerState = AiEngineerUiState.Streaming(cleanQuestion, charCount),
                  )
                }
              },
            )
          _uiState.update { state ->
            state.copy(
              aiEngineerState = AiEngineerUiState.Success(cleanQuestion, diagnosis),
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w("DashboardVM", "AI Fiber Engineer diagnosis failed", e)
          val msg =
            e.localizedMessage
              ?.takeIf { it.isNotBlank() }
              ?: "Unable to run AI Fiber Diagnostics right now. Please check your internet and retry."
          _uiState.update { state ->
            state.copy(aiEngineerState = AiEngineerUiState.Error(cleanQuestion, msg))
          }
        }
      }
  }

  fun submitAiRebootRouter() {
    if (_uiState.value.isSubmittingAiAutoFix) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.matchedGenieAcsDevice?.ontSerial.orEmpty() }
        .trim()
    _uiState.update { it.copy(isSubmittingAiAutoFix = true, aiAutoFixError = null) }
    viewModelScope.launch(safeHandler) {
      routerCommandRepository
        .submitRebootRouterCommand(userId = userId, ontSerial = ontSerial)
        .onSuccess { created ->
          ensureRouterCommandListener(userId)
          _uiState.update { state ->
            state.copy(
              isSubmittingAiAutoFix = false,
              latestRebootCommand = created,
              aiAutoFixError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isSubmittingAiAutoFix = false,
              aiAutoFixError =
                error.localizedMessage ?: "Unable to queue router reboot right now.",
            )
          }
        }
    }
  }

  fun toggleGamingMode(enabled: Boolean) {
    if (_uiState.value.isSubmittingGamingMode) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.matchedGenieAcsDevice?.ontSerial.orEmpty() }
        .trim()
    _uiState.update {
      it.copy(
        isSubmittingGamingMode = true,
        gamingModeOptimisticEnabled = enabled,
        gamingModeError = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      routerCommandRepository
        .submitGamingModeCommand(
          userId = userId,
          ontSerial = ontSerial,
          enabled = enabled,
        )
        .onSuccess { created ->
          ensureRouterCommandListener(userId)
          _uiState.update { state ->
            state.copy(
              isSubmittingGamingMode = false,
              latestGamingModeCommand = created,
              gamingModeOptimisticEnabled = enabled,
              gamingModeError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isSubmittingGamingMode = false,
              gamingModeOptimisticEnabled = null,
              gamingModeError =
                error.localizedMessage ?: "Unable to update Turbo Gaming Mode right now.",
            )
          }
        }
    }
  }

  fun measureLivePing() {
    pingMeasurementJob?.cancel()
    _uiState.update { it.copy(isMeasuringPing = true) }
    pingMeasurementJob =
      viewModelScope.launch(safeHandler) {
        val result = pingLatencyTester.measurePing()
        _uiState.update { state ->
          state.copy(
            pingResult = result,
            isMeasuringPing = false,
          )
        }
      }
  }

  fun saveCameraFromWizard(request: CameraWizardSaveRequest) {
    if (_uiState.value.isSavingCctvCamera) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.summary.onuMac }
        .trim()
    val cleanUrls = request.streamUrls.map { it.trim() }.filter { it.isNotBlank() }
    if (cleanUrls.isEmpty()) {
      _uiState.update { it.copy(cctvError = "Provide at least one valid camera stream URL.") }
      return
    }

    _uiState.update { it.copy(isSavingCctvCamera = true, cctvError = null) }
    viewModelScope.launch(safeHandler) {
      val resolvedLanIp =
        request.cameraIp.trim()
          .ifBlank { CctvCamera.extractPrivateIpv4FromStreamUrl(cleanUrls.first()).orEmpty() }
      val existingIps =
        currentState.cctvCameras.mapNotNull { it.resolvedCameraIp.takeIf(String::isNotBlank) }.toSet()
      val extPort =
        if (resolvedLanIp.isNotBlank()) {
          RouterCommandRepository.computeExternalPort(existingIps, resolvedLanIp)
        } else {
          ""
        }

      val createdList = mutableListOf<CctvCamera>()
      var lastError: Throwable? = null
      cleanUrls.forEachIndexed { index, url ->
        val chNum = index + 1
        val camTitle =
          if (cleanUrls.size > 1) "${request.cameraName} • Ch $chNum"
          else request.cameraName
        cctvCameraRepository
          .addCamera(
            userId = userId,
            cameraName = camTitle,
            location = request.location,
            streamUrl = url,
            brand = request.brand.displayName,
            serialNumber = request.serialNumber,
            verifyCode = request.verifyCode,
            channelNumber = chNum,
            totalChannels = cleanUrls.size,
            cameraIp = resolvedLanIp,
            extPort = extPort,
            pairingMethod = request.pairingMethod.storageKey,
          )
          .onSuccess { created -> createdList.add(created) }
          .onFailure { err -> lastError = err }
      }

      if (createdList.isNotEmpty()) {
        // Automatically write `router_commands` -> `forward_camera` for 4G/5G anywhere viewing
        if (resolvedLanIp.isNotBlank()) {
          val intPort = CctvCamera.extractPortFromStreamUrl(cleanUrls.first())
          routerCommandRepository
            .submitForwardCameraCommand(
              userId = userId,
              ontSerial = ontSerial,
              cameraIp = resolvedLanIp,
              extPort = extPort.ifBlank { RouterCommandRepository.DEFAULT_EXT_PORT_BASE.toString() },
              intPort = intPort,
              cameraName = request.cameraName,
            )
            .onSuccess { cmd ->
              ensureRouterCommandListener(userId)
              _uiState.update { state ->
                state.copy(
                  cameraForwardCommands =
                    (listOf(cmd) + state.cameraForwardCommands.filterNot { it.id == cmd.id })
                      .sortedByDescending { it.sortTimestampMillis }
                )
              }
            }
        }
        ensureCctvListener(userId)
        _uiState.update { state ->
          val createdIds = createdList.map { it.id }.toSet()
          val merged =
            (createdList + state.cctvCameras.filterNot { it.id in createdIds })
              .sortedWith(
                compareByDescending<CctvCamera> { it.createdAt?.time ?: 0L }
                  .thenBy { it.channelNumber }
              )
          state.copy(
            isSavingCctvCamera = false,
            cctvError = null,
            cctvCameras = merged,
          )
        }
      } else {
        _uiState.update { state ->
          state.copy(
            isSavingCctvCamera = false,
            cctvError = lastError?.localizedMessage ?: "Unable to save CCTV camera right now.",
          )
        }
      }
    }
  }

  fun addCctvCamera(
    cameraName: String,
    location: String,
    streamUrl: String,
  ) {
    if (_uiState.value.isSavingCctvCamera) return
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val ontSerial =
      currentState.liveOpticalPower.ontSerial
        .ifBlank { currentState.summary.onuMac }
        .trim()
    val resolvedLanIp = CctvCamera.extractPrivateIpv4FromStreamUrl(streamUrl).orEmpty()
    val existingIps =
      currentState.cctvCameras.mapNotNull { it.resolvedCameraIp.takeIf(String::isNotBlank) }.toSet()
    val extPort =
      if (resolvedLanIp.isNotBlank()) {
        RouterCommandRepository.computeExternalPort(existingIps, resolvedLanIp)
      } else {
        ""
      }
    _uiState.update { it.copy(isSavingCctvCamera = true, cctvError = null) }
    viewModelScope.launch(safeHandler) {
      cctvCameraRepository
        .addCamera(
          userId = userId,
          cameraName = cameraName,
          location = location,
          streamUrl = streamUrl,
          cameraIp = resolvedLanIp,
          extPort = extPort,
        )
        .onSuccess { created ->
          if (resolvedLanIp.isNotBlank()) {
            val intPort = CctvCamera.extractPortFromStreamUrl(streamUrl)
            routerCommandRepository.submitForwardCameraCommand(
              userId = userId,
              ontSerial = ontSerial,
              cameraIp = resolvedLanIp,
              extPort = extPort,
              intPort = intPort,
              cameraName = cameraName,
            )
            ensureRouterCommandListener(userId)
          }
          ensureCctvListener(userId)
          _uiState.update { state ->
            val merged =
              (listOf(created) + state.cctvCameras.filterNot { it.id == created.id })
                .sortedByDescending { it.createdAt?.time ?: 0L }
            state.copy(
              isSavingCctvCamera = false,
              cctvError = null,
              cctvCameras = merged,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              isSavingCctvCamera = false,
              cctvError = error.localizedMessage ?: "Unable to save CCTV camera right now.",
            )
          }
        }
    }
  }

  fun deleteCctvCamera(cameraId: String) {
    val currentState = _uiState.value
    val userId =
      currentState.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    viewModelScope.launch(safeHandler) {
      cctvCameraRepository
        .deleteCamera(userId = userId, cameraId = cameraId)
        .onSuccess {
          _uiState.update { state ->
            state.copy(
              cctvCameras = state.cctvCameras.filterNot { it.id == cameraId },
              cctvError = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update { state ->
            state.copy(
              cctvError = error.localizedMessage ?: "Unable to delete CCTV camera.",
            )
          }
        }
    }
  }

  fun clearCctvError() {
    _uiState.update { it.copy(cctvError = null) }
  }

  private fun isNetworkAvailable(): Boolean {
    return runCatching {
      val cm =
        getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE)
          as? ConnectivityManager ?: return true
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)
  }

  fun retryBillingLedger() {
    val cleanUid =
      _uiState.value.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    val online = isNetworkAvailable()
    _uiState.update { it.copy(isOffline = !online, billingLedgerError = null) }
    if (cleanUid.isNotBlank()) {
      ensureBillingLedgerListener(cleanUid)
    } else {
      boundSession?.let { bindSession(it) }
    }
  }

  private fun ensureBillingLedgerListener(userId: String) {
    val cleanUid = userId.trim()
    if (cleanUid.isBlank()) return
    val online = isNetworkAvailable()
    billingLedgerListener?.cancel()
    _uiState.update {
      it.copy(
        isLoadingBillingLedger = true,
        billingLedgerError = null,
        isOffline = !online,
      )
    }
    billingLedgerListener =
      viewModelScope.launch(safeHandler) {
        billingLedgerRepository
          .observeCustomerLedger(cleanUid)
          .catch { err ->
            Log.w("DashboardVM", "Billing ledger sync error: ${PiiRedactor.redact(err.message)}")
            _uiState.update { state ->
              state.copy(
                isLoadingBillingLedger = false,
                isOffline = !isNetworkAvailable(),
                billingLedgerError =
                  if (!isNetworkAvailable()) {
                    "You are offline. Reconnect to view live invoices."
                  } else {
                    "Unable to sync billing ledger right now. Please try again."
                  },
              )
            }
          }
          .collect { records ->
            _uiState.update { state ->
              state.copy(
                billingLedgerRecords = records,
                isLoadingBillingLedger = false,
                billingLedgerError = null,
                isOffline = !isNetworkAvailable(),
              )
            }
          }
      }
  }

  fun payRemainingBalance(ledgerId: String, amount: Double, utr: String, method: String) {
    if (_uiState.value.isSubmittingLedgerPayment) return
    val ownerUid =
      _uiState.value.summary.userId
        .ifBlank { boundSession?.customerId.orEmpty() }
        .trim()
    if (ownerUid.isBlank()) {
      _uiState.update {
        it.copy(
          isSubmittingLedgerPayment = false,
          ledgerPaymentError = "Please sign in again to pay your remaining balance.",
        )
      }
      return
    }
    _uiState.update {
      it.copy(
        isSubmittingLedgerPayment = true,
        ledgerPaymentError = null,
        ledgerPaymentNotice = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      billingLedgerRepository
        .payRemainingBalance(ownerUid, ledgerId, amount, utr, method)
        .onSuccess { serverVerified ->
          _uiState.update { state ->
            state.copy(
              isSubmittingLedgerPayment = false,
              ledgerPaymentError = null,
              ledgerPaymentNotice =
                if (serverVerified) {
                  "Payment verified and invoice updated."
                } else {
                  "UTR locked and submitted for verification. Your invoice will update once verified."
                },
            )
          }
        }
        .onFailure { err ->
          _uiState.update { state ->
            state.copy(
              isSubmittingLedgerPayment = false,
              ledgerPaymentError = err.localizedMessage ?: "Payment failed.",
            )
          }
        }
    }
  }

  private fun ensureAreaOutageListener() {
    if (areaOutageListener?.isActive == true) return
    areaOutageListener =
      viewModelScope.launch(safeHandler) {
        areaOutageRepository
          .observeActiveOutages()
          .catch { err ->
            Log.w("DashboardVM", "Area outage sync error: ${PiiRedactor.redact(err.message)}")
          }
          .collect { broadcasts ->
            _uiState.update { state -> state.copy(activeAreaOutageBroadcasts = broadcasts) }
          }
      }
  }

  fun clearSession() {
    summaryJob?.cancel()
    summaryJob = null
    technicianJobsListener?.cancel()
    technicianJobsListener = null
    routerCommandListener?.cancel()
    routerCommandListener = null
    refreshCommandListener?.cancel()
    refreshCommandListener = null
    rebootCommandListener?.cancel()
    rebootCommandListener = null
    gamingModeCommandListener?.cancel()
    gamingModeCommandListener = null
    forwardCameraCommandListener?.cancel()
    forwardCameraCommandListener = null
    cctvListener?.cancel()
    cctvListener = null
    billingLedgerListener?.cancel()
    billingLedgerListener = null
    areaOutageListener?.cancel()
    areaOutageListener = null
    aiDiagnosisJob?.cancel()
    aiDiagnosisJob = null
    pingMeasurementJob?.cancel()
    pingMeasurementJob = null
    oltOnuListener?.cancel()
    oltOnuListener = null
    outageAlertsListener?.cancel()
    outageAlertsListener = null
    genieAcsListener?.cancel()
    genieAcsListener = null
    onuStatusJob?.cancel()
    onuStatusJob = null
    boundOltOnuKey = null
    boundRouterCommandUserId = null
    boundCctvUserId = null
    boundSession = null
    boundKey = null
    _uiState.value = CustomerDashboardUiState()
    if (SessionStorage.load(getApplication()) == null) {
      ExpiryWidgetStorage.clearOnLogout(getApplication())
    }
  }

  private fun maybeSendExpiryReminder(summary: CustomerAccountSummary) {
    val daysLeft = summary.daysRemaining ?: return
    val expiryMillis = summary.expiryDate?.time ?: return
    if (summary.status != PlanHealthStatus.EXPIRING_SOON && summary.status != PlanHealthStatus.EXPIRED) {
      return
    }

    val dedupKey = "${summary.userId.ifBlank { summary.mobile }}_$expiryMillis"
    val lastNotified = runCatching { prefs?.getString(KEY_LAST_EXPIRY_ALERT, null) }.getOrNull()
    if (lastNotified == dedupKey) return

    runCatching { prefs?.edit()?.putString(KEY_LAST_EXPIRY_ALERT, dedupKey)?.apply() }
    val body =
      when {
        daysLeft < 0 ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan has expired. Tap to renew instantly via PayU."
        daysLeft == 0 ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan expires today! Renew now to stay connected."
        else ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan expires in $daysLeft day(s). Renew anytime with 1 tap."
      }
    NotificationHelper.showHighPriorityAlert(
      context = getApplication(),
      title = "OneClick Fiber Plan Reminder",
      body = body,
      notificationKey = "expiry_$dedupKey",
    )
  }

  companion object {
    private const val PREFS_NAME = "oneclick_dashboard_alerts"
    private const val KEY_LAST_EXPIRY_ALERT = "last_expiry_alert_key"
  }
}
