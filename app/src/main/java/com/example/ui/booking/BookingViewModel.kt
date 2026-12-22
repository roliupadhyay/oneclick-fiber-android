package com.example.ui.booking

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.BookingConfirmation
import com.example.data.BookingDraft
import com.example.data.BookingRepository
import com.example.data.KalyanEastData
import com.example.location.LocationHelper
import com.example.payment.PayUCheckoutClient
import com.example.ui.components.VerificationBadgeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BookingUiState(
  val fullName: String = "",
  val mobile: String = "",
  val whatsapp: String = "",
  val sameAsMobile: Boolean = true,
  val email: String = "",
  val area: String = "",
  val buildingQuery: String = "",
  val flatNo: String = "",
  val availableBuildings: List<String> = KalyanEastData.BUILDINGS,
  val googleMapsUrl: String? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val gpsAddressSummary: String? = null,
  val isDetectingGps: Boolean = false,
  val gpsError: String? = null,
  val isSubmitting: Boolean = false,
  val isRetryingPayment: Boolean = false,
  val submitError: String? = null,
  val fullNameError: String? = null,
  val mobileError: String? = null,
  val whatsappError: String? = null,
  val emailError: String? = null,
  val areaError: String? = null,
  val buildingError: String? = null,
  val flatNoError: String? = null,
  val mobileBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val whatsappBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val emailBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val submitBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val confirmation: BookingConfirmation? = null,
)

class BookingViewModel(
  private val repository: BookingRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BookingUiState())
  val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

  fun onFullNameChange(value: String) {
    _uiState.update { it.copy(fullName = value, fullNameError = null, submitError = null) }
  }

  fun onMobileFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.mobileError != null -> VerificationBadgeState.ERROR
          state.mobileBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.mobile.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(mobileBadge = next)
    }
  }

  fun onWhatsappFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.whatsappError != null -> VerificationBadgeState.ERROR
          state.whatsappBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.whatsapp.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(whatsappBadge = next)
    }
  }

  fun onEmailFocusChange(focused: Boolean) {
    _uiState.update { state ->
      val next =
        when {
          state.emailError != null -> VerificationBadgeState.ERROR
          state.emailBadge == VerificationBadgeState.SUCCESS -> VerificationBadgeState.SUCCESS
          focused || state.email.isNotEmpty() -> VerificationBadgeState.SCANNING
          else -> VerificationBadgeState.IDLE
        }
      state.copy(emailBadge = next)
    }
  }

  fun onMobileChange(value: String) {
    val digitsOnly = value.filter(Char::isDigit).take(10)
    val badge =
      when {
        digitsOnly.length == 10 && BookingRepository.INDIAN_MOBILE_REGEX.matches(digitsOnly) ->
          VerificationBadgeState.SUCCESS
        digitsOnly.length == 10 -> VerificationBadgeState.ERROR
        digitsOnly.isNotEmpty() -> VerificationBadgeState.SCANNING
        else -> VerificationBadgeState.IDLE
      }
    _uiState.update { state ->
      state.copy(
        mobile = digitsOnly,
        whatsapp = if (state.sameAsMobile) digitsOnly else state.whatsapp,
        mobileBadge = badge,
        whatsappBadge = if (state.sameAsMobile) badge else state.whatsappBadge,
        mobileError = null,
        whatsappError = if (state.sameAsMobile) null else state.whatsappError,
        submitBadge = VerificationBadgeState.IDLE,
        submitError = null,
      )
    }
  }

  fun onWhatsappChange(value: String) {
    val digitsOnly = value.filter(Char::isDigit).take(10)
    val badge =
      when {
        digitsOnly.length == 10 && BookingRepository.INDIAN_MOBILE_REGEX.matches(digitsOnly) ->
          VerificationBadgeState.SUCCESS
        digitsOnly.length == 10 -> VerificationBadgeState.ERROR
        digitsOnly.isNotEmpty() -> VerificationBadgeState.SCANNING
        else -> VerificationBadgeState.IDLE
      }
    _uiState.update {
      it.copy(
        whatsapp = digitsOnly,
        sameAsMobile = digitsOnly == it.mobile && digitsOnly.isNotEmpty(),
        whatsappBadge = badge,
        whatsappError = null,
        submitBadge = VerificationBadgeState.IDLE,
        submitError = null,
      )
    }
  }

  fun onSameAsMobileToggle(enabled: Boolean) {
    _uiState.update { state ->
      state.copy(
        sameAsMobile = enabled,
        whatsapp = if (enabled) state.mobile else state.whatsapp,
        whatsappBadge = if (enabled) state.mobileBadge else state.whatsappBadge,
        whatsappError = if (enabled) null else state.whatsappError,
      )
    }
  }

  fun onEmailChange(value: String) {
    val trimmed = value.trim()
    val badge =
      when {
        trimmed.isEmpty() -> VerificationBadgeState.IDLE
        trimmed.length <= 120 && BookingRepository.EMAIL_REGEX.matches(trimmed) ->
          VerificationBadgeState.SUCCESS
        else -> VerificationBadgeState.SCANNING
      }
    _uiState.update {
      it.copy(
        email = value,
        emailBadge = badge,
        emailError = null,
        submitBadge = VerificationBadgeState.IDLE,
        submitError = null,
      )
    }
  }

  fun onAreaSelected(area: String) {
    _uiState.update { it.copy(area = area, areaError = null, submitError = null) }
  }

  fun onBuildingQueryChange(value: String) {
    _uiState.update { it.copy(buildingQuery = value, buildingError = null, submitError = null) }
  }

  fun onBuildingSelected(building: String) {
    _uiState.update { state ->
      val updatedBuildings =
        if (state.availableBuildings.any { it.equals(building, ignoreCase = true) }) {
          state.availableBuildings
        } else {
          listOf(building) + state.availableBuildings
        }
      state.copy(
        buildingQuery = building,
        availableBuildings = updatedBuildings,
        buildingError = null,
        submitError = null,
      )
    }
  }

  fun onFlatNoChange(value: String) {
    _uiState.update { it.copy(flatNo = value, flatNoError = null, submitError = null) }
  }

  fun onGpsPermissionDenied() {
    _uiState.update {
      it.copy(
        isDetectingGps = false,
        gpsError = "Location permission denied. You can still select your area and building manually.",
      )
    }
  }

  fun detectLocation(context: Context) {
    if (_uiState.value.isDetectingGps) return
    _uiState.update { it.copy(isDetectingGps = true, gpsError = null) }

    viewModelScope.launch {
      val result = LocationHelper.detectCurrentLocation(context)
      result
        .onSuccess { detected ->
          _uiState.update { state ->
            val buildingName = detected.detectedBuilding?.trim()?.takeIf { it.length >= 2 }
            val updatedBuildings =
              if (
                buildingName != null &&
                  state.availableBuildings.none { it.equals(buildingName, ignoreCase = true) }
              ) {
                listOf(buildingName) + state.availableBuildings
              } else {
                state.availableBuildings
              }

            state.copy(
              isDetectingGps = false,
              gpsError = null,
              googleMapsUrl = detected.googleMapsUrl,
              latitude = detected.latitude,
              longitude = detected.longitude,
              gpsAddressSummary = detected.addressSummary,
              area = detected.matchedArea ?: state.area,
              areaError = if (detected.matchedArea != null) null else state.areaError,
              buildingQuery =
                if (state.buildingQuery.isBlank() && buildingName != null) buildingName
                else state.buildingQuery,
              buildingError =
                if (state.buildingQuery.isBlank() && buildingName != null) null
                else state.buildingError,
              availableBuildings = updatedBuildings,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isDetectingGps = false,
              gpsError =
                error.localizedMessage
                  ?: "Could not detect GPS location. Please choose your area manually.",
            )
          }
        }
    }
  }

  fun submitBookingAndPay(context: Context) {
    val state = _uiState.value
    if (state.isSubmitting) return

    val fullNameErr =
      when {
        state.fullName.trim().length < 2 -> "Enter your full name (at least 2 characters)."
        state.fullName.trim().length > 100 -> "Name must be 100 characters or fewer."
        else -> null
      }
    val mobileErr =
      if (!BookingRepository.INDIAN_MOBILE_REGEX.matches(state.mobile)) {
        "Enter a valid 10-digit Indian mobile number."
      } else null

    val effectiveWhatsapp = if (state.sameAsMobile) state.mobile else state.whatsapp
    val whatsappErr =
      if (!BookingRepository.INDIAN_MOBILE_REGEX.matches(effectiveWhatsapp)) {
        "Enter a valid 10-digit WhatsApp number."
      } else null

    val trimmedEmail = state.email.trim()
    val emailErr =
      if (
        trimmedEmail.isNotEmpty() &&
          (!BookingRepository.EMAIL_REGEX.matches(trimmedEmail) || trimmedEmail.length > 120)
      ) {
        "Enter a valid email address or leave blank."
      } else null

    val areaErr = if (state.area.isBlank()) "Select your Kalyan East area (421306)." else null
    val buildingErr =
      if (state.buildingQuery.trim().length < 2) "Select or enter your building/society name."
      else null
    val flatErr =
      if (state.flatNo.trim().isEmpty()) "Enter your flat, room, or shop number." else null

    val hasErrors =
      listOf(fullNameErr, mobileErr, whatsappErr, emailErr, areaErr, buildingErr, flatErr)
        .any { it != null }

    if (hasErrors) {
      _uiState.update {
        it.copy(
          fullNameError = fullNameErr,
          mobileError = mobileErr,
          whatsappError = whatsappErr,
          emailError = emailErr,
          areaError = areaErr,
          buildingError = buildingErr,
          flatNoError = flatErr,
          mobileBadge =
            if (mobileErr != null) VerificationBadgeState.ERROR else VerificationBadgeState.SUCCESS,
          whatsappBadge =
            if (whatsappErr != null) VerificationBadgeState.ERROR
            else VerificationBadgeState.SUCCESS,
          emailBadge =
            when {
              emailErr != null -> VerificationBadgeState.ERROR
              trimmedEmail.isNotEmpty() -> VerificationBadgeState.SUCCESS
              else -> VerificationBadgeState.IDLE
            },
          submitBadge = VerificationBadgeState.ERROR,
          submitError = "Please fix the highlighted fields before proceeding.",
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isSubmitting = true,
        submitError = null,
        mobileBadge = VerificationBadgeState.SUCCESS,
        whatsappBadge = VerificationBadgeState.SUCCESS,
        emailBadge =
          if (trimmedEmail.isNotEmpty()) VerificationBadgeState.SUCCESS
          else VerificationBadgeState.IDLE,
        submitBadge = VerificationBadgeState.SUCCESS,
      )
    }

    val draft =
      BookingDraft(
        fullName = state.fullName.trim(),
        mobile = state.mobile,
        whatsapp = effectiveWhatsapp,
        email = trimmedEmail.ifBlank { null },
        area = state.area,
        building = state.buildingQuery.trim(),
        flatNo = state.flatNo.trim(),
        googleMapsUrl = state.googleMapsUrl,
        latitude = state.latitude,
        longitude = state.longitude,
      )

    viewModelScope.launch {
      // Strictly play Yellow Smiley in glowing emerald badge for 1.5s before saving & opening PayU
      delay(1_500L)
      val saveResult = repository.createBooking(draft)
      saveResult
        .onSuccess { savedBooking ->
          activityRepository?.let { activityRepo ->
            launch {
              activityRepo.logActivity(
                type = ActivityAndServiceRepository.TYPE_BOOKING_300,
                customerName = savedBooking.fullName,
                mobile = savedBooking.mobile,
                email = savedBooking.email.orEmpty(),
                details = "₹300 booking ${savedBooking.bookingId} (${savedBooking.area})",
                status = savedBooking.status,
              )
            }
          }
          val payUResult = PayUCheckoutClient.createCheckoutSession(savedBooking)
          val updatedConfirmation =
            payUResult.fold(
              onSuccess = { session ->
                val launched = PayUCheckoutClient.launchInCustomTab(context, session.checkoutUrl)
                savedBooking.copy(
                  checkoutUrlLaunched = if (launched) session.checkoutUrl else null,
                  checkoutError =
                    if (launched) null
                    else "No browser available to open PayU checkout. Please tap Retry.",
                )
              },
              onFailure = { error ->
                savedBooking.copy(
                  checkoutUrlLaunched = null,
                  checkoutError =
                    error.localizedMessage
                      ?: "Could not reach PayU checkout service right now. Your booking is saved.",
                )
              },
            )

          _uiState.update {
            it.copy(isSubmitting = false, submitError = null, confirmation = updatedConfirmation)
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSubmitting = false,
              submitBadge = VerificationBadgeState.ERROR,
              submitError =
                error.localizedMessage ?: "Failed to save booking. Please check your connection.",
            )
          }
        }
    }
  }

  fun retryPayUCheckout(context: Context) {
    val existing = _uiState.value.confirmation ?: return
    if (_uiState.value.isRetryingPayment) return

    _uiState.update { it.copy(isRetryingPayment = true) }
    viewModelScope.launch {
      val payUResult = PayUCheckoutClient.createCheckoutSession(existing)
      val updated =
        payUResult.fold(
          onSuccess = { session ->
            val launched = PayUCheckoutClient.launchInCustomTab(context, session.checkoutUrl)
            existing.copy(
              checkoutUrlLaunched = if (launched) session.checkoutUrl else null,
              checkoutError =
                if (launched) null else "Unable to open browser for PayU checkout.",
            )
          },
          onFailure = { error ->
            existing.copy(
              checkoutError =
                error.localizedMessage
                  ?: "Could not reach PayU checkout service right now. Please try again.",
            )
          },
        )
      _uiState.update { it.copy(isRetryingPayment = false, confirmation = updated) }
    }
  }

  fun resetForm() {
    _uiState.value = BookingUiState()
  }
}
