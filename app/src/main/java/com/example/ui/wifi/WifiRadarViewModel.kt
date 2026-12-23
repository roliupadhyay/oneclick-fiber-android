package com.example.ui.wifi

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.wifi.WifiRadarHelper
import com.example.wifi.WifiSignalReading
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class WifiRadarViewModel(application: Application) : AndroidViewModel(application) {

  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("WifiRadarVM", "Recovered Wi-Fi radar error: ${throwable.message}")
  }

  private val _uiState = MutableStateFlow(WifiSignalReading())
  val uiState: StateFlow<WifiSignalReading> = _uiState.asStateFlow()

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
            Log.w("WifiRadarVM", "Live Wi-Fi stream failed: ${err.message}")
          }
          .collect { reading ->
            _uiState.value = reading
          }
      }
  }

  fun stopMonitoring() {
    monitorJob?.cancel()
    monitorJob = null
  }

  fun refreshImmediately() {
    runCatching {
      _uiState.value = WifiRadarHelper.readCurrentWifiState(getApplication())
    }
  }

  override fun onCleared() {
    super.onCleared()
    stopMonitoring()
  }
}
