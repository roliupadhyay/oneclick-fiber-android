package com.example.ui.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.data.SupportCategories
import com.example.data.SupportRepository
import com.example.data.SupportTicket
import android.util.Log
import com.example.ui.components.VerificationBadgeState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SupportUiState(
  val selectedCategory: String = SupportCategories.OPTIONS.first(),
  val customerName: String = "",
  val contactMobile: String = "",
  val description: String = "",
  val ticketBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val isSubmitting: Boolean = false,
  val submitFeedback: String? = null,
  val submitError: String? = null,
  val myTickets: List<SupportTicket> = emptyList(),
)

class SupportViewModel(
  private val repository: SupportRepository,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SupportUiState())
  val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

  private var activeSession: VerifiedCustomerSession? = null
  private var ticketsJob: Job? = null
  private var boundKey: String? = null
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("SupportVM", "Recovered support tickets listener error: ${com.example.security.PiiRedactor.redact(throwable.message)}")
  }

  fun bindSession(session: VerifiedCustomerSession?, prefillName: String = "") {
    if (session == null) {
      clearSession()
      return
    }
    val key = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundKey == key && ticketsJob?.isActive == true) {
      if (prefillName.isNotBlank() && _uiState.value.customerName.isBlank()) {
        _uiState.update { it.copy(customerName = prefillName) }
      }
      return
    }
    activeSession = session
    boundKey = key

    val defaultMobile =
      if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
      else ""

    _uiState.update { state ->
      state.copy(
        customerName = state.customerName.ifBlank { prefillName },
        contactMobile = state.contactMobile.ifBlank { defaultMobile },
      )
    }

    ticketsJob?.cancel()
    ticketsJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeMyTickets(session)
          .catch { emit(emptyList()) }
          .collect { list ->
            _uiState.update { it.copy(myTickets = list) }
          }
      }
  }

  fun clearSession() {
    ticketsJob?.cancel()
    ticketsJob = null
    activeSession = null
    boundKey = null
    _uiState.value = SupportUiState()
  }

  fun selectCategory(category: String) {
    _uiState.update {
      it.copy(
        selectedCategory = category,
        submitError = null,
        submitFeedback = null,
      )
    }
    logTracker?.logAction(
      intent = "Selected Complaint Category",
      screenName = "Complaint",
      typedText = category,
    )
  }

  fun onNameChange(value: String) {
    val limited = value.take(80)
    _uiState.update { it.copy(customerName = limited, submitError = null, submitFeedback = null) }
    logTracker?.updateIdentity(customerName = limited)
    logTracker?.scheduleTypingLog(
      fieldKey = "support_name",
      intent = "Typing in Complaint",
      screenName = "Complaint",
      typedText = "Name: $limited",
      customerNameOverride = limited,
    )
  }

  fun onMobileChange(value: String) {
    val digits = value.filter(Char::isDigit).take(10)
    _uiState.update { it.copy(contactMobile = digits, submitError = null, submitFeedback = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "support_mobile",
      intent = "Typing in Complaint",
      screenName = "Complaint",
      typedText = "Callback Mobile: $digits",
      mobileOverride = digits,
    )
  }

  fun onDescriptionChange(value: String) {
    val limited = value.take(300)
    val trimmed = limited.trim()
    val badge =
      when {
        trimmed.isEmpty() -> VerificationBadgeState.IDLE
        trimmed.length >= 6 -> VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(
        description = limited,
        ticketBadge = badge,
        submitError = null,
        submitFeedback = null,
      )
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "support_description",
      intent = "Typing in Complaint",
      screenName = "Complaint",
      typedText = limited,
    )
  }

  fun submitTicket() {
    val session = activeSession
    val state = _uiState.value
    if (state.isSubmitting) return

    if (session == null && !BookingRepository.INDIAN_MOBILE_REGEX.matches(state.contactMobile)) {
      _uiState.update {
        it.copy(
          ticketBadge = VerificationBadgeState.ERROR,
          submitError = "Enter a valid 10-digit callback mobile number so our engineer can reach you.",
        )
      }
      return
    }

    if (state.contactMobile.isNotBlank() && !BookingRepository.INDIAN_MOBILE_REGEX.matches(state.contactMobile)) {
      _uiState.update {
        it.copy(
          ticketBadge = VerificationBadgeState.ERROR,
          submitError = "Enter a valid 10-digit callback mobile number.",
        )
      }
      return
    }

    if (state.description.trim().length < 6) {
      _uiState.update {
        it.copy(
          ticketBadge = VerificationBadgeState.ERROR,
          submitError = "Please describe your issue briefly (at least 6 characters).",
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isSubmitting = true,
        ticketBadge = VerificationBadgeState.SCANNING,
        submitError = null,
        submitFeedback = null,
      )
    }

    viewModelScope.launch {
      repository
        .createSupportTicket(
          session = session,
          customerName = state.customerName.ifBlank {
            state.contactMobile.takeIf { it.isNotBlank() }?.let { "Subscriber $it" } ?: "OneClick Subscriber"
          },
          mobile = state.contactMobile,
          category = state.selectedCategory,
          description = state.description,
        )
        .onSuccess { created ->
          val displayId = created.trackId.ifBlank { created.ticketNo }
          logTracker?.logAction(
            intent = "Submitted Complaint Ticket ($displayId)",
            screenName = "Complaint",
            typedText = "${state.selectedCategory}: ${state.description.trim()}",
          )
          _uiState.update {
            it.copy(
              isSubmitting = false,
              ticketBadge = VerificationBadgeState.SUCCESS,
              description = "",
              submitFeedback =
                "Ticket $displayId raised! Safe Completion OTP: ${created.completionOtp}",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmitting = false,
              ticketBadge = VerificationBadgeState.ERROR,
              submitError = error.localizedMessage ?: "Unable to submit ticket. Please try again.",
            )
          }
        }
    }
  }
}
