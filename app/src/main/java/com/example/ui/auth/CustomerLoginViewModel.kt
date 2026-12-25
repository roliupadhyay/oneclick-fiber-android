package com.example.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpAuthClient
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.ui.components.VerificationBadgeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerLoginUiState(
  val selectedChannel: OtpChannel = OtpChannel.WHATSAPP,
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
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CustomerLoginUiState())
  val uiState: StateFlow<CustomerLoginUiState> = _uiState.asStateFlow()

  private var countdownJob: Job? = null
  private var verifyCountdownJob: Job? = null
  private var successNavigationJob: Job? = null

  fun selectChannel(channel: OtpChannel) {
    if (_uiState.value.selectedChannel == channel) return
    countdownJob?.cancel()
    verifyCountdownJob?.cancel()
    _uiState.update { state ->
      val keepIdentifier =
        (channel == OtpChannel.EMAIL) == (state.selectedChannel == OtpChannel.EMAIL)
      state.copy(
        selectedChannel = channel,
        identifier = if (keepIdentifier) state.identifier else "",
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
    val currentChannel = _uiState.value.selectedChannel
    val sanitized =
      if (currentChannel == OtpChannel.EMAIL) value.trimStart()
      else value.filter(Char::isDigit).take(10)
    _uiState.update { state ->
      val nextBadge =
        when {
          sanitized.isEmpty() && !state.identifierFocused -> VerificationBadgeState.IDLE
          state.selectedChannel != OtpChannel.EMAIL &&
            sanitized.length == 10 &&
            BookingRepository.INDIAN_MOBILE_REGEX.matches(sanitized) ->
            VerificationBadgeState.SUCCESS
          state.selectedChannel == OtpChannel.EMAIL &&
            BookingRepository.EMAIL_REGEX.matches(sanitized.trim()) ->
            VerificationBadgeState.SUCCESS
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
      mobileOverride =
        if (currentChannel != OtpChannel.EMAIL) sanitized.takeIf { it.isNotBlank() } else null,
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

    val isEmail = state.selectedChannel == OtpChannel.EMAIL
    val valid =
      if (isEmail) {
        val trimmed = state.identifier.trim()
        trimmed.length <= 120 && BookingRepository.EMAIL_REGEX.matches(trimmed)
      } else {
        BookingRepository.INDIAN_MOBILE_REGEX.matches(state.identifier)
      }

    if (!valid) {
      _uiState.update {
        it.copy(
          identifierBadge = VerificationBadgeState.ERROR,
          identifierError =
            if (isEmail) "Enter a valid email address."
            else "Enter a valid 10-digit Indian mobile number.",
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
        intent = "Requested Login OTP (${state.selectedChannel.apiKey})",
        screenName = "Customer Login",
        typedText = state.identifier,
        userIdOverride = state.identifier.trim().takeIf { it.isNotBlank() },
        mobileOverride =
          if (state.selectedChannel != OtpChannel.EMAIL) state.identifier else null,
      )
      val result = OtpAuthClient.sendOtp(state.selectedChannel, state.identifier)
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
                error.localizedMessage ?: "Failed to send OTP. Please try again.",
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
          otpError = "Please enter the 4 to 6-digit OTP.",
          verifyingSecondsLeft = 0,
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isVerifyingOtp = true,
        verifyingSecondsLeft = 10,
        otpBadge = VerificationBadgeState.SCANNING,
        otpError = null,
        statusMessage = null,
      )
    }

    verifyCountdownJob?.cancel()
    verifyCountdownJob =
      viewModelScope.launch {
        val result =
          coroutineScope {
            val authDeferred = async {
              OtpAuthClient.verifyOtp(
                channel = state.selectedChannel,
                rawIdentifier = state.identifier,
                otp = state.otp,
                requestId = state.requestId,
              )
            }
            for (sec in 10 downTo 1) {
              _uiState.update { it.copy(verifyingSecondsLeft = sec) }
              delay(1_000L)
            }
            authDeferred.await()
          }

        result
          .onSuccess { rawSession ->
            val session =
              rawSession.copy(sessionId = com.example.auth.SessionStorage.generateNewSessionId())
            val verifiedMobile =
              if (session.channel != OtpChannel.EMAIL) session.identifier else null
            logTracker?.updateIdentity(
              userId = session.customerId?.takeIf { it.isNotBlank() } ?: session.identifier,
              mobile = verifiedMobile,
            )
            logTracker?.logAction(
              intent = "Customer Logged In",
              screenName = "Customer Login",
              typedText = session.identifier,
              userIdOverride = session.customerId?.takeIf { it.isNotBlank() } ?: session.identifier,
              mobileOverride = verifiedMobile,
            )
            // Strictly play Happy Smile face in emerald badge for 1.5s before navigating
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
                delay(1_500L)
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
