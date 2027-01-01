package com.example.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.ActivityAndServiceRepository
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.data.CustomerVaultDocument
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
  // Real-time synced PDF Document Vault from customers/{userId}
  val vaultDocuments: List<CustomerVaultDocument> = emptyList(),
  val isLoadingDocuments: Boolean = false,
  val vaultSyncActive: Boolean = false,
)

class CustomerProfileViewModel(
  private val repository: ActivityAndServiceRepository,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CustomerProfileUiState())
  val uiState: StateFlow<CustomerProfileUiState> = _uiState.asStateFlow()

  private var activeSession: VerifiedCustomerSession? = null
  private var requestsJob: Job? = null
  private var vaultJob: Job? = null
  private var boundKey: String? = null
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("CustomerProfileVM", "Recovered profile listener error: ${com.example.security.PiiRedactor.redact(throwable.message)}")
  }

  fun bindSession(session: VerifiedCustomerSession?) {
    if (session == null) {
      clearSession()
      return
    }
    val key = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundKey == key && requestsJob?.isActive == true && vaultJob?.isActive == true) return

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
        isLoadingDocuments = true,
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

    vaultJob?.cancel()
    vaultJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeCustomerVault(session)
          .catch { emit(null) }
          .collect { snapshot ->
            _uiState.update { state ->
              val updatedMobile = state.mobile.ifBlank { snapshot?.mobile.orEmpty() }
              val updatedEmail = state.email.ifBlank { snapshot?.email.orEmpty() }
              state.copy(
                customerName = state.customerName.ifBlank { snapshot?.customerName.orEmpty() },
                userId = state.userId.ifBlank { snapshot?.userId.orEmpty() },
                mobile = updatedMobile,
                email = updatedEmail,
                currentBuildingArea = state.currentBuildingArea.ifBlank { snapshot?.address.orEmpty() },
                profileMobileBadge =
                  if (updatedMobile.length == 10 && BookingRepository.INDIAN_MOBILE_REGEX.matches(updatedMobile)) {
                    VerificationBadgeState.SUCCESS
                  } else {
                    state.profileMobileBadge
                  },
                profileEmailBadge =
                  if (updatedEmail.isNotBlank() && BookingRepository.EMAIL_REGEX.matches(updatedEmail)) {
                    VerificationBadgeState.SUCCESS
                  } else {
                    state.profileEmailBadge
                  },
                vaultDocuments = snapshot?.documents.orEmpty(),
                isLoadingDocuments = false,
                vaultSyncActive = true,
              )
            }
          }
      }
  }

  fun clearSession() {
    requestsJob?.cancel()
    requestsJob = null
    vaultJob?.cancel()
    vaultJob = null
    activeSession = null
    boundKey = null
    _uiState.value = CustomerProfileUiState()
  }

  fun onNameChange(value: String) {
    val limited = value.take(100)
    _uiState.update { it.copy(customerName = limited, profileError = null, profileFeedback = null) }
    logTracker?.updateIdentity(customerName = limited)
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_name",
      intent = "Typing in Customer Profile",
      screenName = "Customer Profile",
      typedText = "Name: $limited",
      customerNameOverride = limited,
    )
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
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_mobile",
      intent = "Typing in Customer Profile",
      screenName = "Customer Profile",
      typedText = "Mobile: $digits",
      mobileOverride = digits,
    )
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
    val limited = value.take(120)
    val trimmed = limited.trim()
    val badge =
      when {
        trimmed.isEmpty() -> VerificationBadgeState.IDLE
        BookingRepository.EMAIL_REGEX.matches(trimmed) -> VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(email = limited, profileEmailBadge = badge, profileError = null, profileFeedback = null)
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_email",
      intent = "Typing in Customer Profile",
      screenName = "Customer Profile",
      typedText = "Email: $limited",
    )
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
    val limited = value.take(64)
    _uiState.update { it.copy(userId = limited, profileError = null, profileFeedback = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_userid",
      intent = "Typing in Customer Profile",
      screenName = "Customer Profile",
      typedText = "User ID: $limited",
      userIdOverride = limited.trim().takeIf { it.isNotBlank() },
    )
  }

  fun onCurrentAddressChange(value: String) {
    val limited = value.take(160)
    _uiState.update { it.copy(currentBuildingArea = limited, profileError = null, profileFeedback = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_current_address",
      intent = "Typing in Customer Profile",
      screenName = "Customer Profile",
      typedText = "Address: $limited",
    )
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
          logTracker?.logAction(
            intent = "Saved Customer Profile",
            screenName = "Customer Profile",
            typedText = state.customerName.trim(),
            userIdOverride = state.userId.trim().takeIf { it.isNotBlank() },
            customerNameOverride = state.customerName.trim().takeIf { it.isNotBlank() },
            mobileOverride = state.mobile.trim().takeIf { it.isNotBlank() },
          )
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
    logTracker?.logAction(
      intent = "Selected Shift Area in Profile",
      screenName = "Customer Profile",
      typedText = area,
    )
  }

  fun onNewBuildingChange(building: String) {
    val limited = building.take(120)
    _uiState.update {
      it.copy(
        newBuilding = limited,
        addressBadge = if (limited.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        addressError = null,
        addressFeedback = null,
      )
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_new_building",
      intent = "Typing Shift Address in Profile",
      screenName = "Customer Profile",
      typedText = "New Building: $limited",
    )
  }

  fun onNewFlatNoChange(flat: String) {
    val limited = flat.take(60)
    _uiState.update {
      it.copy(
        newFlatNo = limited,
        addressBadge = if (limited.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        addressError = null,
        addressFeedback = null,
      )
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_new_flat",
      intent = "Typing Shift Address in Profile",
      screenName = "Customer Profile",
      typedText = "New Flat: $limited",
    )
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
          logTracker?.updateLocation(area = state.newArea, building = state.newBuilding)
          logTracker?.logAction(
            intent = "Submitted Address Shift Request",
            screenName = "Customer Profile",
            typedText = "${state.newFlatNo.trim()}, ${state.newBuilding.trim()}, ${state.newArea}",
          )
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
    val limited = value.take(63)
    val badge =
      when {
        limited.isEmpty() -> VerificationBadgeState.IDLE
        limited.length >= 8 -> VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(
        newWifiPassword = limited,
        wifiBadge = badge,
        wifiError = null,
        wifiFeedback = null,
      )
    }
    if (limited.isNotEmpty()) {
      logTracker?.scheduleTypingLog(
        fieldKey = "profile_wifi_pw",
        intent = "Typing New Wi-Fi Password in Profile",
        screenName = "Customer Profile",
        typedText = "${limited.length} characters entered",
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
          logTracker?.logAction(
            intent = "Submitted Wi-Fi Password Change",
            screenName = "Customer Profile",
          )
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
    val limited = value.take(160)
    _uiState.update {
      it.copy(
        macRemark = limited,
        macBadge = if (limited.isNotBlank()) VerificationBadgeState.SCANNING else VerificationBadgeState.IDLE,
        macError = null,
        macFeedback = null,
      )
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "profile_mac_remark",
      intent = "Typing MAC Reset Remark in Profile",
      screenName = "Customer Profile",
      typedText = limited,
    )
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
          logTracker?.logAction(
            intent = "Submitted MAC Reset Request",
            screenName = "Customer Profile",
            typedText = state.macRemark,
          )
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
