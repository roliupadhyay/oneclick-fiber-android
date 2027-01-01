package com.example.ui.wifi

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BookingRepository
import com.example.data.MeshExtenderRequestResult
import com.example.firebase.FirebaseProvider
import com.example.wifi.RoomWifiScanResult
import com.example.wifi.WifiRadarHelper
import com.example.wifi.WifiScanRoom
import com.example.wifi.WifiSignalReading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WifiDeadZoneUiState(
  val signal: WifiSignalReading = WifiSignalReading(),
  val roomScans: Map<WifiScanRoom, RoomWifiScanResult> = emptyMap(),
  val scanNotice: String? = null,
  val isSubmittingMeshRequest: Boolean = false,
  val meshRequestResult: MeshExtenderRequestResult? = null,
  val meshRequestError: String? = null,
) {
  val orderedScannedRooms: List<RoomWifiScanResult>
    get() = WifiScanRoom.entries.mapNotNull { roomScans[it] }

  val weakRoomScans: List<RoomWifiScanResult>
    get() = orderedScannedRooms.filter { it.isWeakOrDeadZone }

  val hasWeakRooms: Boolean
    get() = weakRoomScans.isNotEmpty()

  fun withCapturedRoom(
    room: WifiScanRoom,
    reading: WifiSignalReading = signal,
  ): WifiDeadZoneUiState {
    if (!reading.isConnected) {
      return copy(
        scanNotice =
          "Connect to your OneClick Wi-Fi network first to measure ${room.displayName} signal.",
      )
    }
    val captured =
      RoomWifiScanResult(
        room = room,
        rssiDbm = reading.rssiDbm,
        signalPercent = reading.signalPercent,
        linkSpeedMbps = reading.linkSpeedMbps,
        bandLabel = reading.bandLabel,
        frequencyMhz = reading.frequencyMhz,
      )
    val updatedScans = roomScans + (room to captured)
    return copy(
      roomScans = updatedScans,
      scanNotice = null,
      meshRequestError = null,
    )
  }
}

class WifiRadarViewModel(application: Application) : AndroidViewModel(application) {

  private val firestoreDb by lazy {
    runCatching { FirebaseProvider.firestoreOrNull(getApplication()) }.getOrNull()
  }
  private val bookingRepository by lazy { BookingRepository(db = firestoreDb) }

  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("WifiRadarVM", "Recovered Wi-Fi radar error: ${com.example.security.PiiRedactor.redact(throwable.message)}")
    _uiState.update { it.copy(isSubmittingMeshRequest = false) }
  }

  private val _uiState = MutableStateFlow(WifiDeadZoneUiState())
  val uiState: StateFlow<WifiDeadZoneUiState> = _uiState.asStateFlow()

  private var monitorJob: Job? = null

  fun startMonitoring() {
    if (monitorJob?.isActive == true) {
      refreshImmediately()
      return
    }
    monitorJob =
      viewModelScope.launch(safeHandler) {
        WifiRadarHelper
          .observeLiveWifiSignal(getApplication())
          .catch { err ->
            Log.w("WifiRadarVM", "Live Wi-Fi stream failed: ${com.example.security.PiiRedactor.redact(err.message)}")
          }
          .collect { reading ->
            _uiState.update { it.copy(signal = reading) }
          }
      }
  }

  fun stopMonitoring() {
    monitorJob?.cancel()
    monitorJob = null
  }

  fun refreshImmediately() {
    runCatching {
      val latest = WifiRadarHelper.readCurrentWifiState(getApplication())
      _uiState.update { it.copy(signal = latest) }
    }
  }

  fun scanRoom(room: WifiScanRoom) {
    val latest =
      runCatching { WifiRadarHelper.readCurrentWifiState(getApplication()) }
        .getOrElse { _uiState.value.signal }
    _uiState.update { state ->
      state.copy(signal = latest).withCapturedRoom(room = room, reading = latest)
    }
  }

  fun clearRoomScans() {
    _uiState.update { state ->
      state.copy(
        roomScans = emptyMap(),
        scanNotice = null,
        meshRequestResult = null,
        meshRequestError = null,
      )
    }
  }

  fun requestMeshExtenderInstallation(
    userId: String,
    customerName: String,
    mobile: String,
  ) {
    val current = _uiState.value
    if (current.isSubmittingMeshRequest) return
    val weakScans = current.weakRoomScans
    if (weakScans.isEmpty()) {
      _uiState.update {
        it.copy(meshRequestError = "Scan rooms first — no dead-zone rooms under -72 dBm detected yet.")
      }
      return
    }

    _uiState.update {
      it.copy(
        isSubmittingMeshRequest = true,
        meshRequestError = null,
      )
    }

    viewModelScope.launch(safeHandler) {
      try {
        bookingRepository
          .requestMeshExtenderInstallation(
            userId = userId,
            customerName = customerName,
            mobile = mobile,
            weakRoomScans = weakScans,
            connectedSsid = current.signal.ssid,
          )
          .onSuccess { created ->
            _uiState.update { state ->
              state.copy(
                isSubmittingMeshRequest = false,
                meshRequestResult = created,
                meshRequestError = null,
              )
            }
          }
          .onFailure { error ->
            _uiState.update { state ->
              state.copy(
                isSubmittingMeshRequest = false,
                meshRequestError =
                  error.localizedMessage
                    ?: "Unable to submit Mesh Extender request right now.",
              )
            }
          }
      } catch (e: CancellationException) {
        throw e
      }
    }
  }

  fun clearFeedback() {
    _uiState.update { it.copy(scanNotice = null, meshRequestError = null) }
  }

  override fun onCleared() {
    super.onCleared()
    stopMonitoring()
  }
}
