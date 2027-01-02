package com.example.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpAuthClient
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.ui.components.VerificationBadgeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CustomerLoginMode(val label: String) {
  MOBILE("Mobile Number"),
  USER_ID("User ID"),
}

data class CustomerLoginUiState(
  val loginMode: CustomerLoginMode = CustomerLoginMode.MOBILE,
  val selectedChannel: OtpChannel = OtpChannel.SMS,
  val identifier: String = "",
  val identifierFocused: Boolean = false,
  val identifierBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val identifierError: String? = null,
  val otpSent: Boolean = false,
  val requestId: String? = null,
  val otp: String = "",
  val otpFocused: Boolean = false,
  val otpBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val otpError: String? = null,
  val statusMessage: String? = null,
  val isSendingOtp: Boolean = false,
  val isVerifyingOtp: Boolean = false,
  val verifyingSecondsLeft: Int = 0,
  val resendSecondsLeft: Int = 0,
  val resolvedCustomerName: String = "",
  val resolvedMaskedMobile: String = "",
  val resolvedUserId: String = "",
  val verifiedSession: VerifiedCustomerSession? = null,
) {
  val overallBadge: VerificationBadgeState
    get() =
      if (otpSent) {
        when {
          isVerifyingOtp -> VerificationBadgeState.SCANNING
          otpBadge != VerificationBadgeState.IDLE -> otpBadge
          otpFocused -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      } else {
        when {
          isSendingOtp -> VerificationBadgeState.SCANNING
          identifierBadge != VerificationBadgeState.IDLE -> identifierBadge
          identifierFocused -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      }
}

class CustomerLoginViewModel(
  application: Application,
  private val logTracker: CustomerLogTracker? = null,
) : AndroidViewModel(application) {

  private val _uiState = MutableStateFlow(CustomerLoginUiState())
  val uiState: StateFlow<CustomerLoginUiState> = _uiState.asStateFlow()

  private var countdownJob: Job? = null
  private var verifyCountdownJob: Job? = null
  private var successNavigationJob: Job? = null

  fun selectLoginMode(mode: CustomerLoginMode) {
    if (_uiState.value.loginMode == mode) return
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    _uiState.update { state ->
      state.copy(
        loginMode = mode,
        identifier = "",
        identifierBadge = VerificationBadgeState.IDLE,
        identifierError = null,
        otpSent = false,
        requestId = null,
        otp = "",
        otpBadge = VerificationBadgeState.IDLE,
        otpError = null,
        statusMessage = null,
        isVerifyingOtp = false,
        verifyingSecondsLeft = 0,
        resendSecondsLeft = 0,
        resolvedCustomerName = "",
        resolvedMaskedMobile = "",
        resolvedUserId = "",
      )
    }
  }

  fun selectChannel(channel: OtpChannel) {
    if (_uiState.value.selectedChannel == channel) return
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    _uiState.update { state ->
      state.copy(
        selectedChannel = channel,
        otpSent = false,
        requestId = null,
        otp = "",
        otpBadge = VerificationBadgeState.IDLE,
        otpError = null,
        statusMessage = null,
        isVerifyingOtp = false,
        verifyingSecondsLeft = 0,
        resendSecondsLeft = 0,
      )
    }
  }

  fun onIdentifierFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val nextBadge =
        when {
          state.identifierBadge == VerificationBadgeState.ERROR -> VerificationBadgeState.ERROR
          state.identifierBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.identifier.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(identifierFocused = focused, identifierBadge = nextBadge)
    }
  }

  fun onIdentifierChange(value: String) {
    val currentMode = _uiState.value.loginMode
    val sanitized =
      if (currentMode == CustomerLoginMode.MOBILE) {
        val digits = value.filter(Char::isDigit)
        if (digits.length > 10) {
          OtpAuthClient.extractIndianMobile10(digits).ifBlank { digits.takeLast(10) }
        } else {
          digits
        }
      } else {
        value.trimStart()
      }
    _uiState.update { state ->
      val isReady =
        if (currentMode == CustomerLoginMode.MOBILE) {
          OtpAuthClient.normalizeIndianPhoneE164(sanitized).isNotEmpty()
        } else {
          sanitized.length >= 2
        }
      val nextBadge =
        when {
          sanitized.isEmpty() && !state.identifierFocused -> VerificationBadgeState.IDLE
          isReady -> VerificationBadgeState.SUCCESS
          else -> VerificationBadgeState.SCANNING
        }

      state.copy(
        identifier = sanitized,
        identifierError = null,
        identifierBadge = nextBadge,
        statusMessage = null,
      )
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "login_identifier",
      intent = "Typing in Customer Login",
      screenName = "Customer Login",
      typedText = sanitized,
      userIdOverride = sanitized.takeIf { it.isNotBlank() },
    )
  }

  fun onOtpFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val nextBadge =
        when {
          state.otpBadge == VerificationBadgeState.ERROR -> VerificationBadgeState.ERROR
          state.otpBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.otp.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(otpFocused = focused, otpBadge = nextBadge)
    }
  }

  fun onOtpChange(value: String) {
    val digits = value.filter(Char::isDigit).take(6)
    _uiState.update { state ->
      state.copy(
        otp = digits,
        otpError = null,
        otpBadge =
          if (digits.isEmpty() && !state.otpFocused) VerificationBadgeState.IDLE
          else VerificationBadgeState.SCANNING,
      )
    }
    if (digits.isNotEmpty()) {
      logTracker?.scheduleTypingLog(
        fieldKey = "login_otp",
        intent = "Entering Login OTP",
        screenName = "Customer Login",
        typedText = "${digits.length} OTP digit(s) entered",
      )
    }
  }

  fun sendOtp() {
    val state = _uiState.value
    if (state.isSendingOtp) return

    val cleanIdentifier = state.identifier.trim()
    val validationError =
      when (state.loginMode) {
        CustomerLoginMode.MOBILE -> {
          if (OtpAuthClient.normalizeIndianPhoneE164(cleanIdentifier).isEmpty()) {
            "Please enter a valid 10-digit Indian mobile number."
          } else {
            null
          }
        }
        CustomerLoginMode.USER_ID -> {
          if (cleanIdentifier.length < 2) "Please enter your Customer User ID." else null
        }
      }
    if (validationError != null) {
      _uiState.update {
        it.copy(
          identifierBadge = VerificationBadgeState.ERROR,
          identifierError = validationError,
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isSendingOtp = true,
        identifierBadge = VerificationBadgeState.SCANNING,
        identifierError = null,
        statusMessage = null,
      )
    }

    viewModelScope.launch {
      logTracker?.logAction(
        intent = "Requested Login OTP (${state.loginMode.name})",
        screenName = "Customer Login",
        typedText = cleanIdentifier,
        userIdOverride = cleanIdentifier.takeIf { it.isNotBlank() },
      )
      val result = OtpAuthClient.sendOtp(getApplication(), state.selectedChannel, cleanIdentifier)
      result
        .onSuccess { sent ->
          _uiState.update {
            it.copy(
              isSendingOtp = false,
              otpSent = true,
              requestId = sent.requestId,
              otp = "",
              otpError = null,
              otpBadge = VerificationBadgeState.SCANNING,
              identifierBadge = VerificationBadgeState.SUCCESS,
              resolvedCustomerName = sent.customerName,
              resolvedMaskedMobile = sent.maskedMobile,
              resolvedUserId = sent.resolvedUserId,
              statusMessage = sent.message,
            )
          }
          startResendCountdown()
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSendingOtp = false,
              identifierBadge = VerificationBadgeState.ERROR,
              identifierError =
                error.localizedMessage ?: "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).",
            )
          }
        }
    }
  }

  fun resendOtp() {
    val state = _uiState.value
    if (state.resendSecondsLeft > 0 || state.isSendingOtp) return
    sendOtp()
  }

  fun verifyOtp(onVerifiedNavigate: (VerifiedCustomerSession) -> Unit) {
    val state = _uiState.value
    if (state.isVerifyingOtp) return

    if (state.otp.length !in 4..6) {
      _uiState.update {
        it.copy(
          otpBadge = VerificationBadgeState.ERROR,
          otpError = "Please enter the complete 6-digit OTP.",
          verifyingSecondsLeft = 0,
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isVerifyingOtp = true,
        verifyingSecondsLeft = 0,
        otpBadge = VerificationBadgeState.SCANNING,
        otpError = null,
        statusMessage = null,
      )
    }

    verifyCountdownJob?.cancel()
    verifyCountdownJob =
      viewModelScope.launch {
        val result =
          OtpAuthClient.verifyOtp(
            context = getApplication(),
            channel = state.selectedChannel,
            rawIdentifier = state.identifier,
            otp = state.otp,
            requestId = state.requestId,
          )

        result
          .onSuccess { rawSession ->
            val resolvedId =
              state.resolvedUserId.takeIf { it.isNotBlank() } ?: rawSession.customerId
            val session =
              rawSession.copy(
                customerId = resolvedId,
                sessionId = com.example.auth.SessionStorage.generateNewSessionId(),
              )
            logTracker?.updateIdentity(
              userId = session.customerId?.takeIf { it.isNotBlank() } ?: session.identifier,
            )
            logTracker?.logAction(
              intent = "Customer Logged In",
              screenName = "Customer Login",
              typedText = session.identifier,
              userIdOverride = session.customerId?.takeIf { it.isNotBlank() } ?: session.identifier,
            )
            _uiState.update {
              it.copy(
                isVerifyingOtp = false,
                verifyingSecondsLeft = 0,
                otpBadge = VerificationBadgeState.SUCCESS,
                otpError = null,
                statusMessage = "OTP verified! Opening your dashboard…",
                verifiedSession = session,
              )
            }
            successNavigationJob?.cancel()
            successNavigationJob =
              viewModelScope.launch {
                delay(650L)
                onVerifiedNavigate(session)
              }
          }
          .onFailure { error ->
            _uiState.update {
              it.copy(
                isVerifyingOtp = false,
                verifyingSecondsLeft = 0,
                otpBadge = VerificationBadgeState.ERROR,
                otpError = error.localizedMessage ?: "Incorrect or expired OTP. Please try again.",
              )
            }
          }
      }
  }

  fun editIdentifier() {
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    successNavigationJob?.cancel()
    _uiState.update {
      it.copy(
        otpSent = false,
        otp = "",
        otpBadge = VerificationBadgeState.IDLE,
        otpError = null,
        statusMessage = null,
        isVerifyingOtp = false,
        verifyingSecondsLeft = 0,
        resendSecondsLeft = 0,
      )
    }
  }

  fun resetAll() {
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    successNavigationJob?.cancel()
    _uiState.value = CustomerLoginUiState()
  }

  private fun startResendCountdown() {
    countdownJob?.cancel()
    countdownJob =
      viewModelScope.launch {
        for (sec in 30 downTo 1) {
          _uiState.update { it.copy(resendSecondsLeft = sec) }
          delay(1_000L)
        }
        _uiState.update { it.copy(resendSecondsLeft = 0) }
      }
  }

  override fun onCleared() {
    super.onCleared()
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    successNavigationJob?.cancel()
  }
}
