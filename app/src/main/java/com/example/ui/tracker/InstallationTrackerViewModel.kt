package com.example.ui.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.VerifiedCustomerSession
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import android.util.Log
import com.example.data.TrackedBookingStatus
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InstallationTrackerUiState(
  val searchQuery: String = "",
  val isLoading: Boolean = false,
  val hasSearched: Boolean = false,
  val errorMessage: String? = null,
  val bookings: List<TrackedBookingStatus> = emptyList(),
)

class InstallationTrackerViewModel(
  private val repository: BookingRepository,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(InstallationTrackerUiState())
  val uiState: StateFlow<InstallationTrackerUiState> = _uiState.asStateFlow()

  private var trackingJob: Job? = null
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("TrackerVM", "Recovered tracker error: ${throwable.message}")
    _uiState.update {
      it.copy(
        isLoading = false,
        errorMessage = throwable.localizedMessage ?: "Unable to fetch booking status.",
      )
    }
  }

  fun onSearchQueryChange(value: String) {
    val limited = value.take(64)
    _uiState.update { it.copy(searchQuery = limited, errorMessage = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "tracker_query",
      intent = "Typing in Track Booking",
      screenName = "Track Connection",
      typedText = limited,
    )
  }

  fun trackForSessionOrPrefill(session: VerifiedCustomerSession?, prefillQuery: String? = null) {
    val cleanPrefill = prefillQuery?.trim().orEmpty()
    if (cleanPrefill.isNotBlank()) {
      _uiState.update { it.copy(searchQuery = cleanPrefill, errorMessage = null) }
      startTracking(query = cleanPrefill, session = session)
    } else if (session != null) {
      startTracking(query = null, session = session)
    }
  }

  fun search(session: VerifiedCustomerSession?) {
    val q = _uiState.value.searchQuery.trim()
    if (q.isBlank() && session == null) {
      _uiState.update {
        it.copy(errorMessage = "Enter your 10-digit registered mobile number or Booking ID.")
      }
      return
    }
    if (q.isNotBlank() && q.length < 6) {
      _uiState.update {
        it.copy(errorMessage = "Enter a valid 10-digit mobile number or full Booking ID.")
      }
      return
    }
    logTracker?.logAction(
      intent = "Searched Booking Track ID",
      screenName = "Track Connection",
      typedText = q,
    )
    startTracking(query = q.ifBlank { null }, session = session)
  }

  private fun startTracking(query: String?, session: VerifiedCustomerSession?) {
    trackingJob?.cancel()
    _uiState.update { it.copy(isLoading = true, hasSearched = true, errorMessage = null) }
    trackingJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeTrackedBookings(query = query, session = session)
          .catch { error ->
            Log.w("TrackerVM", "Tracking stream error: ${error.message}")
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = error.localizedMessage ?: "Unable to fetch booking status.",
              )
            }
          }
          .collect { items ->
            _uiState.update {
              it.copy(
                isLoading = false,
                bookings = items,
                errorMessage = null,
              )
            }
          }
      }
  }
}
