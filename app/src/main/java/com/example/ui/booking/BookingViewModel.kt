package com.example.ui.booking

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.BookingConfirmation
import com.example.data.BookingDraft
import com.example.data.BookingRepository
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerLogTracker
import com.example.data.KalyanEastData
import com.example.data.KycDocumentTypes
import com.example.data.PartialLeadDraft
import com.example.data.PaymentRecord
import com.example.data.PlansAndPaymentsRepository
import com.example.location.LocationHelper
import com.example.payment.InAppCheckoutSession
import com.example.payment.MultiGatewayCheckoutClient
import com.example.payment.PayUCheckoutClient
import com.example.payment.PayUReturnPayload
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewaysConfig
import com.example.payment.toPaymentRecord
import com.example.ui.components.VerificationBadgeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class BookingUiState(
  val leadId: String = newLeadId(),
  val fullName: String = "",
  val mobile: String = "",
  val whatsapp: String = "",
  val sameAsMobile: Boolean = true,
  val email: String = "",
  val area: String = "",
  val detectedArea: String? = null,
  val buildingQuery: String = "",
  val flatNo: String = "",
  val availableBuildings: List<String> = KalyanEastData.BUILDINGS,
  val googleMapsUrl: String? = null,
  val latitude: Double? = null,
  val longitude: Double? = null,
  val gpsAddressSummary: String? = null,
  val isDetectingGps: Boolean = false,
  val gpsError: String? = null,
  // KYC document fields
  val documentType: String = "",
  val showAtInstallation: Boolean = false,
  val kycFileUri: Uri? = null,
  val kycFileName: String? = null,
  val kycFileMimeType: String? = null,
  val kycFileSizeBytes: Long? = null,
  val kycDocumentTypeError: String? = null,
  val kycUploadError: String? = null,
  val isUploadingKyc: Boolean = false,
  // Partial lead sync indicator
  val hasSyncedPartialLead: Boolean = false,
  // Submission state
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
  val gatewayConfig: PaymentGatewaysConfig = PaymentGatewaysConfig(),
  val enabledGateways: List<PaymentGateway> = PaymentGatewaysConfig().enabledGateways(),
  val selectedGateway: PaymentGateway? = PaymentGateway.PAYU,
  val inAppCheckoutSession: InAppCheckoutSession? = null,
  val referralCode: String = "",
) {
  companion object {
    fun newLeadId(): String = "lead_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
  }
}

class BookingViewModel(
  private val repository: BookingRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
  private val logTracker: CustomerLogTracker? = null,
  private val plansAndPaymentsRepository: PlansAndPaymentsRepository? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BookingUiState())
  val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

  private var silentLocationChecked = false

  fun applyGatewayConfig(config: PaymentGatewaysConfig) {
    _uiState.update { state ->
      val enabled = config.enabledGateways()
      state.copy(
        gatewayConfig = config,
        enabledGateways = enabled,
        selectedGateway = config.resolveSelectedGateway(state.selectedGateway),
      )
    }
  }

  fun selectGateway(gateway: PaymentGateway) {
    _uiState.update { state ->
      if (gateway in state.enabledGateways) {
        state.copy(selectedGateway = gateway, submitError = null)
      } else {
        state
      }
    }
  }

  fun onReferralCodeChange(value: String) {
    val sanitized = CustomerAccountSummary.sanitizeReferralCode(value)
    _uiState.update { it.copy(referralCode = sanitized, submitError = null) }
  }

  fun prefillReferralCode(rawCode: String?) {
    val sanitized = CustomerAccountSummary.sanitizeReferralCode(rawCode)
    if (sanitized.length >= 3) {
      _uiState.update { it.copy(referralCode = sanitized) }
    }
  }

  fun onFullNameChange(value: String) {
    _uiState.update { it.copy(fullName = value, fullNameError = null, submitError = null) }
    logTracker?.updateIdentity(customerName = value)
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_full_name",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "Name: $value",
      selectedPlan = "New Fiber Connection @ ₹300/-",
      customerNameOverride = value,
    )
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
    if (digitsOnly.isNotEmpty()) {
      logTracker?.updateIdentity(mobile = digitsOnly)
    }
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_mobile",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "Mobile: $digitsOnly",
      selectedPlan = "New Fiber Connection @ ₹300/-",
      mobileOverride = digitsOnly,
    )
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
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_whatsapp",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "WhatsApp: $digitsOnly",
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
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
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_email",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "Email: $value",
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
  }

  fun onAreaSelected(area: String) {
    _uiState.update { it.copy(area = area, areaError = null, submitError = null) }
    val state = _uiState.value
    logTracker?.updateLocation(
      area = area,
      building = state.buildingQuery,
      googleMapsUrl = state.googleMapsUrl,
    )
    logTracker?.logAction(
      intent = "Selected Area in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = area,
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
  }

  fun onBuildingQueryChange(value: String) {
    _uiState.update { it.copy(buildingQuery = value, buildingError = null, submitError = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_building",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "Address/Building: $value",
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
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
    val state = _uiState.value
    logTracker?.updateLocation(
      area = state.area,
      building = building,
      googleMapsUrl = state.googleMapsUrl,
    )
    logTracker?.logAction(
      intent = "Selected Building in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = building,
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
  }

  fun onFlatNoChange(value: String) {
    _uiState.update { it.copy(flatNo = value, flatNoError = null, submitError = null) }
    logTracker?.scheduleTypingLog(
      fieldKey = "booking_flat_no",
      intent = "Typing in New Connection ₹300",
      screenName = "Book @ ₹300/-",
      typedText = "Flat/Shop No: $value",
      selectedPlan = "New Fiber Connection @ ₹300/-",
    )
  }

  fun onDocumentTypeSelected(docType: String) {
    _uiState.update {
      it.copy(documentType = docType, kycDocumentTypeError = null, submitError = null)
    }
  }

  fun onShowAtInstallationToggle(enabled: Boolean) {
    _uiState.update { state ->
      state.copy(
        showAtInstallation = enabled,
        kycUploadError = null,
        kycFileUri = if (enabled) null else state.kycFileUri,
        kycFileName = if (enabled) null else state.kycFileName,
        kycFileMimeType = if (enabled) null else state.kycFileMimeType,
        kycFileSizeBytes = if (enabled) null else state.kycFileSizeBytes,
      )
    }
  }

  fun onKycDocumentPicked(context: Context, uri: Uri) {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri)
    var displayName = "kyc_document"
    var sizeBytes: Long? = null

    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
          displayName = cursor.getString(nameIdx)
        }
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
          sizeBytes = cursor.getLong(sizeIdx)
        }
      }
    }

    if (sizeBytes != null && sizeBytes!! > KycDocumentTypes.MAX_FILE_SIZE_BYTES) {
      _uiState.update {
        it.copy(
          kycUploadError = "Selected file is larger than 10 MB. Choose a smaller image/PDF or enable Show at Installation."
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        kycFileUri = uri,
        kycFileName = displayName,
        kycFileMimeType = mimeType,
        kycFileSizeBytes = sizeBytes,
        showAtInstallation = false,
        kycUploadError = null,
      )
    }
  }

  fun onClearKycFile() {
    _uiState.update {
      it.copy(
        kycFileUri = null,
        kycFileName = null,
        kycFileMimeType = null,
        kycFileSizeBytes = null,
        kycUploadError = null,
      )
    }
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
              detectedArea = detected.matchedArea,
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
          val latestState = _uiState.value
          logTracker?.updateLocation(
            area = detected.matchedArea ?: latestState.area,
            building = detected.detectedBuilding ?: latestState.buildingQuery,
            googleMapsUrl = detected.googleMapsUrl,
          )
          logTracker?.logAction(
            intent = "GPS Detected in New Connection ₹300",
            screenName = "Book @ ₹300/-",
            typedText = detected.matchedArea ?: detected.addressSummary.orEmpty(),
            selectedPlan = "New Fiber Connection @ ₹300/-",
          )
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

  /**
   * Called after a 1.5s Compose debounce whenever the user types on the booking screen.
   * Silently checks already-permitted last known GPS location once and upserts to `partial_leads`
   * and `customer_activities` in `(default)` Firestore DB.
   */
  fun syncPartialLead(context: Context) {
    val current = _uiState.value
    if (current.isSubmitting || current.confirmation != null) return
    if (current.fullName.trim().isEmpty()) return

    viewModelScope.launch {
      var mapsUrl = current.googleMapsUrl
      var lat = current.latitude
      var lng = current.longitude
      var detectedArea = current.detectedArea

      if (mapsUrl == null && !silentLocationChecked) {
        silentLocationChecked = true
        val silent = LocationHelper.tryGetLastKnownLocation(context)
        if (silent != null) {
          mapsUrl = silent.googleMapsUrl
          lat = silent.latitude
          lng = silent.longitude
          detectedArea = silent.matchedArea
          _uiState.update { state ->
            state.copy(
              googleMapsUrl = state.googleMapsUrl ?: silent.googleMapsUrl,
              latitude = state.latitude ?: silent.latitude,
              longitude = state.longitude ?: silent.longitude,
              gpsAddressSummary = state.gpsAddressSummary ?: silent.addressSummary,
              detectedArea = state.detectedArea ?: silent.matchedArea,
              area = state.area.ifBlank { silent.matchedArea.orEmpty() },
            )
          }
        }
      }

      val latest = _uiState.value
      if (latest.fullName.trim().isEmpty() || latest.confirmation != null) return@launch

      val effectiveWhatsapp = if (latest.sameAsMobile) latest.mobile else latest.whatsapp
      val draft =
        PartialLeadDraft(
          leadId = latest.leadId,
          name = latest.fullName.trim(),
          mobile = latest.mobile,
          whatsapp = effectiveWhatsapp,
          email = latest.email.trim(),
          area = latest.area,
          detectedArea = detectedArea ?: latest.detectedArea,
          building = latest.buildingQuery.trim(),
          flatNo = latest.flatNo.trim(),
          googleMapsUrl = mapsUrl ?: latest.googleMapsUrl,
          latitude = lat ?: latest.latitude,
          longitude = lng ?: latest.longitude,
          documentType = latest.documentType,
          showAtInstallation = latest.showAtInstallation,
        )

      val result = repository.upsertPartialLead(draft, isFirstSync = !latest.hasSyncedPartialLead)
      if (result.isSuccess) {
        _uiState.update { it.copy(hasSyncedPartialLead = true) }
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
      when {
        trimmedEmail.isEmpty() -> "Enter your email address for receipt & updates."
        !BookingRepository.EMAIL_REGEX.matches(trimmedEmail) || trimmedEmail.length > 120 ->
          "Enter a valid email address."
        else -> null
      }

    val areaErr = if (state.area.isBlank()) "Select your Kalyan East area (421306)." else null
    val buildingErr =
      if (state.buildingQuery.trim().length < 2) "Select or enter your building/society name."
      else null
    val flatErr =
      if (state.flatNo.trim().isEmpty()) "Enter your flat, room, or shop number." else null
    val kycTypeErr =
      if (state.documentType !in KycDocumentTypes.OPTIONS) "Select a KYC document type." else null

    val hasErrors =
      listOf(fullNameErr, mobileErr, whatsappErr, emailErr, areaErr, buildingErr, flatErr, kycTypeErr)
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
          kycDocumentTypeError = kycTypeErr,
          mobileBadge =
            if (mobileErr != null) VerificationBadgeState.ERROR else VerificationBadgeState.SUCCESS,
          whatsappBadge =
            if (whatsappErr != null) VerificationBadgeState.ERROR
            else VerificationBadgeState.SUCCESS,
          emailBadge =
            if (emailErr != null) VerificationBadgeState.ERROR else VerificationBadgeState.SUCCESS,
          submitBadge = VerificationBadgeState.ERROR,
          submitError = "Please fix the highlighted fields before proceeding.",
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isSubmitting = true,
        isUploadingKyc = state.kycFileUri != null && !state.showAtInstallation,
        kycUploadError = null,
        submitError = null,
        mobileBadge = VerificationBadgeState.SUCCESS,
        whatsappBadge = VerificationBadgeState.SUCCESS,
        emailBadge = VerificationBadgeState.SUCCESS,
        submitBadge = VerificationBadgeState.SUCCESS,
      )
    }

    viewModelScope.launch {
      // Strictly play Yellow Smiley in glowing emerald badge for 1.5s before saving & opening PayU
      delay(1_500L)

      val effectiveShowAtInstall = state.showAtInstallation || state.kycFileUri == null
      val resolvedDocumentUrl: String =
        if (!effectiveShowAtInstall && state.kycFileUri != null) {
          val uploadResult =
            repository.uploadKycDocument(
              leadId = state.leadId,
              fileUri = state.kycFileUri,
              fileName = state.kycFileName ?: "kyc_document",
              mimeType = state.kycFileMimeType,
            )
          val uploadedUrl = uploadResult.getOrNull()
          if (uploadedUrl == null) {
            val uploadErr = uploadResult.exceptionOrNull()
            _uiState.update {
              it.copy(
                isSubmitting = false,
                isUploadingKyc = false,
                submitBadge = VerificationBadgeState.ERROR,
                kycUploadError =
                  uploadErr?.localizedMessage
                    ?: "KYC upload failed. Retry or enable 'Show at Installation' to proceed.",
                submitError = "Could not upload KYC document. You can retry or select 'Show at Installation'.",
              )
            }
            return@launch
          }
          uploadedUrl
        } else {
          KycDocumentTypes.SHOW_AT_INSTALLATION
        }

      _uiState.update { it.copy(isUploadingKyc = false) }

      val draft =
        BookingDraft(
          leadId = state.leadId,
          fullName = state.fullName.trim(),
          mobile = state.mobile,
          whatsapp = effectiveWhatsapp,
          email = trimmedEmail,
          area = state.area,
          building = state.buildingQuery.trim(),
          flatNo = state.flatNo.trim(),
          googleMapsUrl = state.googleMapsUrl,
          latitude = state.latitude,
          longitude = state.longitude,
          documentType = state.documentType,
          documentUrl = resolvedDocumentUrl,
          showAtInstallation = effectiveShowAtInstall,
          referralCode = state.referralCode,
        )

      val saveResult = repository.createBooking(draft)
      saveResult
        .onSuccess { savedBooking ->
          logTracker?.logAction(
            intent = "Submitted New Connection Booking ₹300",
            screenName = "Book @ ₹300/-",
            typedText = savedBooking.bookingId,
            selectedPlan = "New Fiber Connection @ ₹300/-",
            customerNameOverride = savedBooking.fullName,
            mobileOverride = savedBooking.mobile,
          )
          activityRepository?.let { activityRepo ->
            launch {
              activityRepo.logActivity(
                type = ActivityAndServiceRepository.TYPE_BOOKING_300,
                customerName = savedBooking.fullName,
                mobile = savedBooking.mobile,
                email = savedBooking.email.orEmpty(),
                details =
                  "₹300 booking ${savedBooking.bookingId} • ${savedBooking.area} • KYC: ${savedBooking.documentType} (${if (effectiveShowAtInstall) "Show at Installation" else "Uploaded"})",
                status = savedBooking.status,
              )
            }
          }
          val activeGateway = _uiState.value.selectedGateway
          var inAppSessionToLaunch: InAppCheckoutSession? = null
          val updatedConfirmation =
            if (activeGateway == null) {
              savedBooking.copy(
                checkoutUrlLaunched = null,
                checkoutError = "Online payments are temporarily paused. Your booking is saved — contact WhatsApp Support (+91 7208749934).",
              )
            } else {
              val checkoutResult =
                MultiGatewayCheckoutClient.createBookingCheckoutSession(
                  gateway = activeGateway,
                  config = _uiState.value.gatewayConfig,
                  booking = savedBooking,
                )
              checkoutResult.fold(
                onSuccess = { session ->
                  val inProcessBooking =
                    savedBooking.copy(
                      status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
                      paymentMethod = activeGateway.displayName,
                      utr = "",
                      checkoutError = null,
                    )
                  launch {
                    recordBookingPaymentInProcess(inProcessBooking, activeGateway)
                  }
                  inAppSessionToLaunch = InAppCheckoutSession(
                    title = "🔒 Secure ${activeGateway.displayName} Checkout",
                    amount = inProcessBooking.amount.toDouble(),
                    htmlContent = session.htmlContent,
                    checkoutUrl = if (session.htmlContent.isNullOrBlank()) session.checkoutUrl else null,
                    isBooking = true,
                    paymentRecord = inProcessBooking.toPaymentRecord(
                      statusOverride = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
                      utrOverride = "",
                      paymentModeOverride = activeGateway.displayName,
                    ),
                    gateway = activeGateway,
                    baseUrl = session.baseUrl,
                    razorpayOrderId = session.razorpayOrderId,
                    razorpayVerifyEndpoint = session.razorpayVerifyEndpoint,
                  )
                  inProcessBooking
                },
                onFailure = { error ->
                  savedBooking.copy(
                    checkoutUrlLaunched = null,
                    checkoutError =
                      error.localizedMessage
                        ?: "Could not reach ${activeGateway.displayName} checkout service right now. Your booking is saved.",
                  )
                },
              )
            }

          _uiState.update {
            it.copy(
              isSubmitting = false,
              submitError = null,
              confirmation = updatedConfirmation,
              inAppCheckoutSession = inAppSessionToLaunch,
            )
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
    val activeGateway = _uiState.value.selectedGateway ?: return

    _uiState.update { it.copy(isRetryingPayment = true) }
    viewModelScope.launch {
      val checkoutResult =
        MultiGatewayCheckoutClient.createBookingCheckoutSession(
          gateway = activeGateway,
          config = _uiState.value.gatewayConfig,
          booking = existing,
        )
      var inAppSessionToLaunch: InAppCheckoutSession? = null
      val updated =
        checkoutResult.fold(
          onSuccess = { session ->
            val inProcessBooking =
              existing.copy(
                status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
                paymentMethod = activeGateway.displayName,
                utr = "",
                checkoutError = null,
              )
            launch {
              recordBookingPaymentInProcess(inProcessBooking, activeGateway)
            }
            inAppSessionToLaunch = InAppCheckoutSession(
              title = "🔒 Secure ${activeGateway.displayName} Checkout",
              amount = inProcessBooking.amount.toDouble(),
              htmlContent = session.htmlContent,
              checkoutUrl = if (session.htmlContent.isNullOrBlank()) session.checkoutUrl else null,
              isBooking = true,
              paymentRecord = inProcessBooking.toPaymentRecord(
                statusOverride = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
                utrOverride = "",
                paymentModeOverride = activeGateway.displayName,
              ),
              gateway = activeGateway,
              baseUrl = session.baseUrl,
              razorpayOrderId = session.razorpayOrderId,
              razorpayVerifyEndpoint = session.razorpayVerifyEndpoint,
            )
            inProcessBooking
          },
          onFailure = { error ->
            existing.copy(
              checkoutError =
                error.localizedMessage
                  ?: "Could not reach ${activeGateway.displayName} checkout service right now. Please try again.",
            )
          },
        )
      _uiState.update {
        it.copy(
          isRetryingPayment = false,
          confirmation = updated,
          inAppCheckoutSession = inAppSessionToLaunch,
        )
      }
    }
  }

  private suspend fun recordBookingPaymentInProcess(
    booking: BookingConfirmation,
    gateway: PaymentGateway,
  ) {
    runCatching {
      repository.markBookingPaymentInProcess(
        bookingId = booking.bookingId,
        paymentMode = gateway.displayName,
        trackId = booking.trackId,
        invoiceNo = booking.invoiceNo,
      )
    }
    plansAndPaymentsRepository?.let { paymentsRepo ->
      runCatching {
        paymentsRepo.recordRenewalPayment(
          txnId = booking.txnId,
          trackId = booking.trackId,
          invoiceNo = booking.invoiceNo,
          customerName = booking.fullName,
          userId = booking.mobile,
          mobile = booking.mobile,
          email = booking.email.orEmpty(),
          planName = "New Fiber Connection Booking (₹${booking.amount}/-)",
          planPackage = "Fiber Connection • ₹${booking.amount}",
          speedMbps = 0,
          validityDays = 0,
          amount = booking.amount.toDouble(),
          paymentMethod = gateway.displayName,
          utr = "",
          billType = "New Connection Booking",
          status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
          statusNote = "Checkout opened — awaiting gateway completion",
        )
      }
    }
  }

  fun clearInAppCheckoutSession() {
    _uiState.update { it.copy(inAppCheckoutSession = null) }
  }

  fun handleCheckoutCancelled(
    session: InAppCheckoutSession,
    reason: String = "User exited / cancelled before payment",
  ) {
    val existing = _uiState.value.confirmation
    val updatedConfirmation =
      existing?.copy(
        status = PlansAndPaymentsRepository.STATUS_NOT_PROCESSED,
        utr = "",
        checkoutError = "Payment Not Processed — cancelled before completion. Tap below to retry anytime.",
      )
    _uiState.update {
      it.copy(
        inAppCheckoutSession = null,
        isRetryingPayment = false,
        confirmation = updatedConfirmation ?: it.confirmation,
      )
    }
    viewModelScope.launch {
      if (existing != null) {
        repository.markBookingPaymentNotProcessed(
          bookingId = existing.bookingId,
          reason = reason,
        )
      }
      val rec = session.paymentRecord
      plansAndPaymentsRepository?.markPaymentNotProcessed(
        txnId = rec?.txnId ?: existing?.txnId.orEmpty(),
        trackId = rec?.trackId ?: existing?.trackId.orEmpty(),
        invoiceNo = rec?.invoiceNo ?: existing?.invoiceNo.orEmpty(),
        reason = reason,
      )
    }
  }

  fun handleCheckoutFailed(
    session: InAppCheckoutSession,
    reason: String = "Gateway payment failed",
  ) {
    val existing = _uiState.value.confirmation
    val updatedConfirmation =
      existing?.copy(
        status = PlansAndPaymentsRepository.STATUS_FAILED,
        utr = "",
        checkoutError = "Payment Failed — $reason. Tap below to retry.",
      )
    _uiState.update {
      it.copy(
        inAppCheckoutSession = null,
        isRetryingPayment = false,
        confirmation = updatedConfirmation ?: it.confirmation,
      )
    }
    viewModelScope.launch {
      if (existing != null) {
        repository.markBookingPaymentFailed(
          bookingId = existing.bookingId,
          reason = reason,
        )
      }
      val rec = session.paymentRecord
      plansAndPaymentsRepository?.markPaymentFailed(
        txnId = rec?.txnId ?: existing?.txnId.orEmpty(),
        trackId = rec?.trackId ?: existing?.trackId.orEmpty(),
        invoiceNo = rec?.invoiceNo ?: existing?.invoiceNo.orEmpty(),
        reason = reason,
      )
    }
  }

  fun markConfirmationPaid(
    payload: PayUReturnPayload?,
    fallbackRecord: PaymentRecord?,
  ): PaymentRecord? {
    if (payload == null || !PlansAndPaymentsRepository.hasVerifiedGatewayProof(payload)) {
      return null
    }
    val existing = _uiState.value.confirmation ?: return fallbackRecord?.copy(status = "PAID")
    val resolvedUtr =
      payload.utr.takeIf { it.isNotBlank() }
        ?: payload.bankRefNum.takeIf { it.isNotBlank() }
        ?: payload.razorpayPaymentId.takeIf { it.isNotBlank() }
        ?: payload.mihpayid.takeIf { it.isNotBlank() }
        ?: fallbackRecord?.utr?.takeIf { it.isNotBlank() }
        ?: return null
    val resolvedMode =
      payload.paymentMode.takeIf { it.isNotBlank() }
        ?: fallbackRecord?.paymentMode?.takeIf { it.isNotBlank() }
        ?: existing.paymentMethod
    val resolvedInvoiceNo =
      payload.invoiceNo.takeIf { it.isNotBlank() }
        ?: fallbackRecord?.invoiceNo?.takeIf { it.isNotBlank() }
        ?: existing.invoiceNo
    val resolvedTrackId =
      payload.trackId.takeIf { it.isNotBlank() }
        ?: fallbackRecord?.trackId?.takeIf { it.isNotBlank() }
        ?: existing.trackId

    val updatedConfirmation =
      existing.copy(
        status = "PAID",
        utr = resolvedUtr,
        paymentMethod = resolvedMode,
        invoiceNo = resolvedInvoiceNo,
        trackId = resolvedTrackId,
        checkoutError = null,
      )
    _uiState.update { it.copy(confirmation = updatedConfirmation) }

    viewModelScope.launch {
      repository.markBookingPaymentPaid(
        bookingId = updatedConfirmation.bookingId,
        txnId = payload.txnId.takeIf { it.isNotBlank() } ?: updatedConfirmation.txnId,
        utr = resolvedUtr,
        paymentMode = resolvedMode,
        invoiceNo = resolvedInvoiceNo,
        trackId = resolvedTrackId,
      )
    }

    return updatedConfirmation.toPaymentRecord(
      statusOverride = "PAID",
      utrOverride = resolvedUtr,
      paymentModeOverride = resolvedMode,
      trackIdOverride = resolvedTrackId,
      invoiceNoOverride = resolvedInvoiceNo,
    )
  }

  fun resetForm(preserveReferralCode: Boolean = false) {
    silentLocationChecked = false
    val currentConfig = _uiState.value.gatewayConfig
    val savedRef = if (preserveReferralCode) _uiState.value.referralCode else ""
    _uiState.value =
      BookingUiState(
        leadId = BookingUiState.newLeadId(),
        gatewayConfig = currentConfig,
        enabledGateways = currentConfig.enabledGateways(),
        selectedGateway = currentConfig.resolveSelectedGateway(_uiState.value.selectedGateway),
        referralCode = savedRef,
      )
  }
}
