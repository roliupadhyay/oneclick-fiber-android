package com.example.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.ActivityAndServiceRepository
import com.example.data.BookingRepository
import com.example.data.ServiceRequestItem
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

data class CustomerProfileUiState(
  // Editable profile
  val customerName: String = "",
  val mobile: String = "",
  val email: String = "",
  val userId: String = "",
  val currentBuildingArea: String = "",
  val profileMobileBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val profileEmailBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val isSavingProfile: Boolean = false,
  val profileFeedback: String? = null,
  val profileError: String? = null,
  // 1. Address Update Request
  val newArea: String = "",
  val newBuilding: String = "",
  val newFlatNo: String = "",
  val addressBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val isSubmittingAddress: Boolean = false,
  val addressFeedback: String? = null,
  val addressError: String? = null,
  // 2. Wi-Fi Password Change Request
  val newWifiPassword: String = "",
  val wifiBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val isSubmittingWifi: Boolean = false,
  val wifiFeedback: String? = null,
  val wifiError: String? = null,
  // 3. MAC Reset Request
  val macRemark: String = "",
  val macBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val isSubmittingMac: Boolean = false,
  val macFeedback: String? = null,
  val macError: String? = null,
  // Live submitted requests history from (default) Firestore
  val myRequests: List<ServiceRequestItem> = emptyList(),
)

class CustomerProfileViewModel(
  private val repository: ActivityAndServiceRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CustomerProfileUiState())
  val uiState: StateFlow<CustomerProfileUiState> = _uiState.asStateFlow()

  private var activeSession: VerifiedCustomerSession? = null
  private var requestsJob: Job? = null
  private var boundKey: String? = null
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("CustomerProfileVM", "Recovered profile listener error: ${throwable.message}")
  }

  fun bindSession(session: VerifiedCustomerSession?) {
    if (session == null) {
      clearSession()
      return
    }
    val key = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundKey == key && requestsJob?.isActive == true) return

    activeSession = session
    boundKey = key
    val initialMobile =
      if (session.channel != OtpChannel.EMAIL) session.identifier.filter(Char::isDigit).takeLast(10)
      else ""
    val initialEmail = if (session.channel == OtpChannel.EMAIL) session.identifier.trim() else ""

    _uiState.update { state ->
      state.copy(
        mobile = state.mobile.ifBlank { initialMobile },
        email = state.email.ifBlank { initialEmail },
        userId = state.userId.ifBlank { session.customerId.orEmpty() },
        profileMobileBadge =
          if (initialMobile.length == 10) VerificationBadgeState.SUCCESS else state.profileMobileBadge,
        profileEmailBadge =
          if (initialEmail.isNotBlank()) VerificationBadgeState.SUCCESS else state.profileEmailBadge,
      )
    }

    requestsJob?.cancel()
    requestsJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeMyServiceRequests(session)
          .catch { emit(emptyList()) }
          .collect { list ->
            _uiState.update { it.copy(myRequests = list) }
          }
      }
  }

  fun clearSession() {
    requestsJob?.cancel()
    requestsJob = null
    activeSession = null
    boundKey = null
    _uiState.value = CustomerProfileUiState()
  }

  fun onNameChange(value: String) {
    _uiState.update { it.copy(customerName = value.take(100), profileError = null, profileFeedback = null) }
  }

  fun onMobileChange(value: String) {
    val digits = value.filter(Char::isDigit).take(10)
    val badge =
      when {
        digits.length == 10 && BookingRepository.INDIAN_MOBILE_REGEX.matches(digits) ->
          VerificationBadgeState.SUCCESS
        digits.length == 10 -> VerificationBadgeState.ERROR
        digits.isNotEmpty() -> VerificationBadgeState.SCANNING
        else -> VerificationBadgeState.IDLE
      }
    _uiState.update {
      it.copy(mobile = digits, profileMobileBadge = badge, profileError = null, profileFeedback = null)
    }
  }

  fun onMobileFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.profileMobileBadge == VerificationBadgeState.ERROR -> VerificationBadgeState.ERROR
          state.profileMobileBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.mobile.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(profileMobileBadge = next)
    }
  }

  fun onEmailChange(value: String) {
    val trimmed = value.trim()
    val badge =
      when {
        trimmed.isEmpty() -> VerificationBadgeState.IDLE
        BookingRepository.EMAIL_REGEX.matches(trimmed) -> VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(email = value.take(120), profileEmailBadge = badge, profileError = null, profileFeedback = null)
    }
  }

  fun onEmailFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.profileEmailBadge == VerificationBadgeState.ERROR -> VerificationBadgeState.ERROR
          state.profileEmailBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.email.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(profileEmailBadge = next)
    }
  }

  fun onUserIdChange(value: String) {
    _uiState.update { it.copy(userId = value.take(64), profileError = null, profileFeedback = null) }
  }

  fun onCurrentAddressChange(value: String) {
    _uiState.update { it.copy(currentBuildingArea = value.take(160), profileError = null, profileFeedback = null) }
  }

  fun saveProfile() {
    val session = activeSession ?: return
    val state = _uiState.value
    if (state.customerName.trim().length < 2) {
      _uiState.update { it.copy(profileError = "Enter your full name (at least 2 characters).") }
      return
    }
    if (state.mobile.isNotBlank() && !BookingRepository.INDIAN_MOBILE_REGEX.matches(state.mobile)) {
      _uiState.update {
        it.copy(
          profileMobileBadge = VerificationBadgeState.ERROR,
          profileError = "Enter a valid 10-digit Indian mobile number.",
        )
      }
      return
    }
    if (state.email.isNotBlank() && !BookingRepository.EMAIL_REGEX.matches(state.email.trim())) {
      _uiState.update {
        it.copy(
          profileEmailBadge = VerificationBadgeState.ERROR,
          profileError = "Enter a valid email address or leave blank.",
        )
      }
      return
    }

    _uiState.update { it.copy(isSavingProfile = true, profileError = null, profileFeedback = null) }
    viewModelScope.launch {
      repository
        .saveCustomerProfile(
          session = session,
          customerName = state.customerName,
          mobile = state.mobile,
          email = state.email,
          userId = state.userId,
          currentBuildingArea = state.currentBuildingArea,
        )
        .onSuccess {
          _uiState.update {
            it.copy(isSavingProfile = false, profileFeedback = "Profile saved & synced.")
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSavingProfile = false,
              profileError = error.message ?: "Could not save profile right now.",
            )
          }
        }
    }
  }

  // --- 1. Address Update Request ---
  fun onNewAreaSelected(area: String) {
    _uiState.update {
      it.copy(
        newArea = area,
        addressBadge = VerificationBadgeState.SCANNING,
        addressError = null,
        addressFeedback = null,
      )
    }
  }

  fun onNewBuildingChange(building: String) {
    _uiState.update {
      it.copy(
        newBuilding = building.take(120),
        addressBadge = if (building.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        addressError = null,
        addressFeedback = null,
      )
    }
  }

  fun onNewFlatNoChange(flat: String) {
    _uiState.update {
      it.copy(
        newFlatNo = flat.take(60),
        addressBadge = if (flat.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        addressError = null,
        addressFeedback = null,
      )
    }
  }

  fun submitAddressUpdate() {
    val state = _uiState.value
    if (state.newArea.isBlank() || state.newBuilding.trim().length < 2 || state.newFlatNo.trim().isEmpty()) {
      _uiState.update {
        it.copy(
          addressBadge = VerificationBadgeState.ERROR,
          addressError = "Select Kalyan East (421306) area and enter building & flat/room no.",
        )
      }
      return
    }

    _uiState.update { it.copy(isSubmittingAddress = true, addressError = null, addressFeedback = null) }
    viewModelScope.launch {
      repository
        .submitAddressUpdateRequest(
          customerName = state.customerName,
          userId = state.userId.ifBlank { activeSession?.customerId.orEmpty() },
          mobile = state.mobile,
          area = state.newArea,
          building = state.newBuilding,
          flatNo = state.newFlatNo,
        )
        .onSuccess {
          _uiState.update {
            it.copy(
              isSubmittingAddress = false,
              addressBadge = VerificationBadgeState.SUCCESS,
              addressFeedback = "Address update request submitted (Status: Pending).",
              newBuilding = "",
              newFlatNo = "",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmittingAddress = false,
              addressBadge = VerificationBadgeState.ERROR,
              addressError = error.message ?: "Failed to submit address update request.",
            )
          }
        }
    }
  }

  // --- 2. Wi-Fi Password Change Request ---
  fun onWifiPasswordChange(value: String) {
    val badge =
      when {
        value.isEmpty() -> VerificationBadgeState.IDLE
        value.length >= 8 -> VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(
        newWifiPassword = value.take(63),
        wifiBadge = badge,
        wifiError = null,
        wifiFeedback = null,
      )
    }
  }

  fun onWifiPasswordFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.wifiBadge == VerificationBadgeState.ERROR -> VerificationBadgeState.ERROR
          state.wifiBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.newWifiPassword.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(wifiBadge = next)
    }
  }

  fun submitWifiPasswordChange() {
    val state = _uiState.value
    if (state.newWifiPassword.length < 8) {
      _uiState.update {
        it.copy(
          wifiBadge = VerificationBadgeState.ERROR,
          wifiError = "Wi-Fi password must be at least 8 characters.",
        )
      }
      return
    }

    _uiState.update { it.copy(isSubmittingWifi = true, wifiError = null, wifiFeedback = null) }
    viewModelScope.launch {
      repository
        .submitWifiPasswordChangeRequest(
          customerName = state.customerName,
          userId = state.userId.ifBlank { activeSession?.customerId.orEmpty() },
          mobile = state.mobile,
          newWifiPassword = state.newWifiPassword,
        )
        .onSuccess {
          _uiState.update {
            it.copy(
              isSubmittingWifi = false,
              wifiBadge = VerificationBadgeState.SUCCESS,
              wifiFeedback = "Wi-Fi password change request sent (Status: Pending).",
              newWifiPassword = "",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmittingWifi = false,
              wifiBadge = VerificationBadgeState.ERROR,
              wifiError = error.message ?: "Failed to submit Wi-Fi password request.",
            )
          }
        }
    }
  }

  // --- 3. MAC Reset Request ---
  fun onMacRemarkChange(value: String) {
    _uiState.update {
      it.copy(
        macRemark = value.take(160),
        macBadge = if (value.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        macError = null,
        macFeedback = null,
      )
    }
  }

  fun submitMacReset() {
    val state = _uiState.value
    _uiState.update { it.copy(isSubmittingMac = true, macError = null, macFeedback = null) }
    viewModelScope.launch {
      repository
        .submitMacResetRequest(
          customerName = state.customerName,
          userId = state.userId.ifBlank { activeSession?.customerId.orEmpty() },
          mobile = state.mobile,
          remark = state.macRemark,
        )
        .onSuccess {
          _uiState.update {
            it.copy(
              isSubmittingMac = false,
              macBadge = VerificationBadgeState.SUCCESS,
              macFeedback = "MAC reset request submitted (Status: Pending).",
              macRemark = "",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmittingMac = false,
              macBadge = VerificationBadgeState.ERROR,
              macError = error.message ?: "Failed to submit MAC reset request.",
            )
          }
        }
    }
  }
}
