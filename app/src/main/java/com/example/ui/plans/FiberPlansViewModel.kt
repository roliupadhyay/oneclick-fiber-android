package com.example.ui.plans

import android.content.Context
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.OtpAuthClient
import com.example.data.ActivityAndServiceRepository
import java.text.NumberFormat
import java.util.Locale
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.data.FiberPlan
import com.example.data.FiberPlanCatalog
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.data.PaymentRecord
import com.example.data.PlanDuration
import com.example.data.PlansAndPaymentsRepository
import com.example.data.TrackingAndInvoiceHelper
import com.example.data.VerifiedCustomerDetails
import com.example.payment.InAppCheckoutSession
import com.example.payment.MultiGatewayCheckoutClient
import com.example.payment.PayUCheckoutClient
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewaysConfig
import com.example.receipt.PdfReceiptGenerator
import com.example.ui.components.VerificationBadgeState
import com.google.firebase.Timestamp
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LockedPlanSelection(
  val planId: String,
  val planName: String,
  val speedMbps: Int,
  val validityDays: Int,
  val amountInr: Int,
  val isIptv: Boolean,
  val subtitle: String = "",
) {
  val summaryLabel: String
    get() = "$planName ($validityDays Days) — ₹$amountInr"
}

data class RenewalPlanOption(
  val key: String,
  val planId: String,
  val title: String,
  val durationLabel: String,
  val detailSubtitle: String,
  val speedMbps: Int,
  val validityDays: Int,
  val amountInr: Int,
  val isIptv: Boolean,
  val badge: String? = null,
) {
  val anchorText: String
    get() =
      if (isIptv) "$title • $durationLabel — ₹${formatInr(amountInr)}"
      else "$speedMbps Mbps • $durationLabel — ₹${formatInr(amountInr)}"

  fun toLockedPlanSelection(): LockedPlanSelection =
    LockedPlanSelection(
      planId = planId,
      planName = title,
      speedMbps = speedMbps,
      validityDays = validityDays,
      amountInr = amountInr,
      isIptv = isIptv,
      subtitle = detailSubtitle,
    )

  companion object {
    fun formatInr(amount: Int): String =
      NumberFormat.getIntegerInstance(Locale("en", "IN")).format(amount)

    fun buildAll(
      fiberPlans: List<FiberPlan>,
      iptvPlans: List<IptvPlan>,
    ): List<RenewalPlanOption> {
      val resolvedFiber = fiberPlans.ifEmpty { FiberPlanCatalog.getCompletePlans() }
      val resolvedIptv = iptvPlans.ifEmpty { IptvPlanCatalog.plans }
      val fiberOptions =
        resolvedFiber.flatMap { plan ->
          plan.rates.map { rate ->
            RenewalPlanOption(
              key = "fiber_${plan.speedMbps}_${rate.duration.days}",
              planId = plan.id,
              title = "${plan.speedMbps} Mbps Unlimited",
              durationLabel = rate.duration.shortLabel,
              detailSubtitle = "${rate.duration.shortLabel} • ${rate.monthlyRateText} • ${rate.savingsBadge}",
              speedMbps = plan.speedMbps,
              validityDays = rate.duration.days,
              amountInr = rate.priceInr,
              isIptv = false,
              badge = if (plan.isPopular) "POPULAR" else null,
            )
          }
        }
      val iptvOptions =
        resolvedIptv.map { pack ->
          val days = if (pack.validityLabel.contains("3")) 90 else 30
          RenewalPlanOption(
            key = "iptv_${pack.id}",
            planId = pack.id,
            title = pack.title,
            durationLabel = pack.validityLabel,
            detailSubtitle = "${pack.validityLabel} • ${pack.subtitle}",
            speedMbps = 0,
            validityDays = days,
            amountInr = pack.priceInr,
            isIptv = true,
            badge = if (pack.isBestValue) "BEST VALUE" else "IPTV",
          )
        }
      return fiberOptions + iptvOptions
    }
  }
}

data class FiberPlansUiState(
  val selectedTab: Int = 0, // 0: Only Internet Plans, 1: One IPTV & OTT
  val selectedDuration: PlanDuration = PlanDuration.DAYS_30,
  val selectedSpeedMbps: Int = 100,
  val plans: List<FiberPlan> = FiberPlanCatalog.getCompletePlans(),
  val iptvPlans: List<IptvPlan> = IptvPlanCatalog.plans,
  val selectedIptvCategory: String = "Live TV HD Channels",
  val isRenewalMode: Boolean = false,
  val lockedPlan: LockedPlanSelection? = null,
  val planSelectionError: String? = null,
  val identifierInput: String = "",
  val identifierError: String? = null,
  val isVerifyingDetails: Boolean = false,
  val verifyingSecondsLeft: Int = 0,
  val verifyBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val verifyError: String? = null,
  val verifiedCustomer: VerifiedCustomerDetails? = null,
  // Step 3 — Payment OTP Verification
  val paymentOtpCode: String = "",
  val isSendingPaymentOtp: Boolean = false,
  val isVerifyingPaymentOtp: Boolean = false,
  val paymentOtpSent: Boolean = false,
  val paymentOtpVerified: Boolean = false,
  val paymentOtpError: String? = null,
  val paymentOtpMessage: String? = null,
  val paymentOtpResendSecondsLeft: Int = 0,
  val payingPlanId: String? = null,
  val checkoutMessage: String? = null,
  val checkoutError: String? = null,
  val lastTxnId: String? = null,
  val lastTrackId: String? = null,
  val lastInvoiceNo: String? = null,
  val lastPaymentRecord: PaymentRecord? = null,
  val isOpeningInvoicePdf: Boolean = false,
  val gatewayConfig: PaymentGatewaysConfig = PaymentGatewaysConfig(),
  val enabledGateways: List<PaymentGateway> = PaymentGatewaysConfig().enabledGateways(),
  val selectedGateway: PaymentGateway? = PaymentGateway.PAYU,
  val inAppCheckoutSession: InAppCheckoutSession? = null,
) {
  val renewalDropdownOptions: List<RenewalPlanOption>
    get() = RenewalPlanOption.buildAll(plans, iptvPlans)
}

class FiberPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val safeHandler = CoroutineExceptionHandler { _, _ -> }
  private val _uiState = MutableStateFlow(FiberPlansUiState())
  val uiState: StateFlow<FiberPlansUiState> = _uiState.asStateFlow()
  private var verifyCountdownJob: Job? = null
  private var otpResendCountdownJob: Job? = null

  fun selectTab(tabIndex: Int) {
    _uiState.update {
      it.copy(
        selectedTab = tabIndex.coerceIn(0, 1),
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun applyGatewayConfig(config: PaymentGatewaysConfig) {
    _uiState.update { state ->
      state.copy(
        gatewayConfig = config,
        enabledGateways = config.enabledGateways(),
        selectedGateway = config.resolveSelectedGateway(state.selectedGateway),
      )
    }
  }

  fun selectGateway(gateway: PaymentGateway) {
    _uiState.update { state ->
      if (gateway in state.enabledGateways) {
        state.copy(selectedGateway = gateway, checkoutError = null)
      } else {
        state
      }
    }
  }

  fun configureMode(
    isRenewal: Boolean,
    prefillIdentifier: String = "",
    preselectDays: Int? = null,
    preselectSpeedMbps: Int? = null,
    preselectPlanId: String? = null,
    initialTab: Int = 0,
  ) {
    _uiState.update { state ->
      val cleanIdentifier = prefillIdentifier.trim()
      val nextIdentifier =
        if (cleanIdentifier.isNotBlank() && state.identifierInput.isBlank()) cleanIdentifier
        else state.identifierInput

      val nextDuration =
        preselectDays?.let { target -> PlanDuration.entries.firstOrNull { it.days == target } }
          ?: state.selectedDuration

      val autoLockedPlan =
        if (isRenewal) {
          val iptvCatalog = state.iptvPlans.ifEmpty { IptvPlanCatalog.plans }
          val matchedIptv =
            preselectPlanId?.let { targetId ->
              iptvCatalog.firstOrNull { it.id.equals(targetId, ignoreCase = true) }
            }
          if (matchedIptv != null) {
            val validityDays = if (matchedIptv.validityLabel.contains("3")) 90 else 30
            LockedPlanSelection(
              planId = matchedIptv.id,
              planName = matchedIptv.title,
              speedMbps = 0,
              validityDays = validityDays,
              amountInr = matchedIptv.priceInr,
              isIptv = true,
              subtitle = "${matchedIptv.validityLabel} • ${matchedIptv.subtitle}",
            )
          } else if (preselectSpeedMbps != null && preselectSpeedMbps > 0) {
            val catalogPlans = state.plans.ifEmpty { FiberPlanCatalog.getCompletePlans() }
            val matchedPlan = catalogPlans.firstOrNull { it.speedMbps == preselectSpeedMbps }
            val targetDays = preselectDays ?: PlanDuration.DAYS_30.days
            val matchedRate =
              matchedPlan?.rates?.firstOrNull { it.duration.days == targetDays }
                ?: matchedPlan?.rates?.firstOrNull()
            if (matchedPlan != null && matchedRate != null) {
              LockedPlanSelection(
                planId = matchedPlan.id,
                planName = matchedPlan.title,
                speedMbps = matchedPlan.speedMbps,
                validityDays = matchedRate.duration.days,
                amountInr = matchedRate.priceInr,
                isIptv = false,
                subtitle = "${matchedRate.duration.label} • ${matchedRate.monthlyRateText} • ${matchedRate.savingsBadge}",
              )
            } else {
              null
            }
          } else {
            null
          }
        } else {
          null
        }

      state.copy(
        selectedTab =
          if (autoLockedPlan?.isIptv == true) 1 else initialTab.coerceIn(0, 1),
        isRenewalMode = isRenewal,
        selectedDuration = nextDuration,
        lockedPlan = autoLockedPlan,
        planSelectionError = null,
        identifierInput = nextIdentifier,
        identifierError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        verifyBadge = VerificationBadgeState.IDLE,
        verifyError = null,
        verifiedCustomer = null,
        paymentOtpCode = "",
        isSendingPaymentOtp = false,
        isVerifyingPaymentOtp = false,
        paymentOtpSent = false,
        paymentOtpVerified = false,
        paymentOtpError = null,
        paymentOtpMessage = null,
        paymentOtpResendSecondsLeft = 0,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    verifyCountdownJob?.cancel()
    otpResendCountdownJob?.cancel()
  }

  fun lockFiberPlanForRenewal(
    plan: FiberPlan,
    duration: PlanDuration,
    prefillIdentifier: String = "",
  ) {
    val rateOption =
      plan.rates.firstOrNull { it.duration == duration } ?: plan.rates.firstOrNull() ?: return
    val locked =
      LockedPlanSelection(
        planId = plan.id,
        planName = plan.title,
        speedMbps = plan.speedMbps,
        validityDays = rateOption.duration.days,
        amountInr = rateOption.priceInr,
        isIptv = false,
        subtitle = "${rateOption.duration.label} • ${rateOption.savingsBadge}",
      )
    applyLockedPlanState(locked, tabIndex = 0, prefillIdentifier = prefillIdentifier)
    logTracker?.updateSelectedPlan(locked.summaryLabel)
    logTracker?.logAction(
      intent = "Locked Fiber Plan for Renewal",
      screenName = "Renew Plan",
      selectedPlan = locked.summaryLabel,
    )
  }

  fun lockIptvPlanForRenewal(
    plan: IptvPlan,
    prefillIdentifier: String = "",
  ) {
    val validityDays = if (plan.validityLabel.contains("3")) 90 else 30
    val locked =
      LockedPlanSelection(
        planId = plan.id,
        planName = plan.title,
        speedMbps = 0,
        validityDays = validityDays,
        amountInr = plan.priceInr,
        isIptv = true,
        subtitle = plan.validityLabel,
      )
    applyLockedPlanState(locked, tabIndex = 1, prefillIdentifier = prefillIdentifier)
    logTracker?.updateSelectedPlan(locked.summaryLabel)
    logTracker?.logAction(
      intent = "Locked IPTV Pack for Activation",
      screenName = "IPTV & OTT",
      selectedPlan = locked.summaryLabel,
    )
  }

  private fun applyLockedPlanState(
    locked: LockedPlanSelection,
    tabIndex: Int,
    prefillIdentifier: String,
  ) {
    verifyCountdownJob?.cancel()
    val cleanIdentifier = prefillIdentifier.trim()
    _uiState.update { state ->
      val nextIdentifier =
        if (state.identifierInput.isNotBlank()) state.identifierInput else cleanIdentifier
      val inputsStillMatchVerified =
        state.verifiedCustomer != null &&
          (state.verifiedCustomer.userId.equals(nextIdentifier, ignoreCase = true) ||
            state.verifiedCustomer.mobile == nextIdentifier)
      state.copy(
        isRenewalMode = true,
        selectedTab = tabIndex,
        lockedPlan = locked,
        planSelectionError = null,
        identifierInput = nextIdentifier,
        identifierError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        verifyBadge =
          if (inputsStillMatchVerified) VerificationBadgeState.SUCCESS
          else VerificationBadgeState.IDLE,
        verifyError = null,
        verifiedCustomer = if (inputsStillMatchVerified) state.verifiedCustomer else null,
        paymentOtpCode = if (inputsStillMatchVerified) state.paymentOtpCode else "",
        paymentOtpSent = if (inputsStillMatchVerified) state.paymentOtpSent else false,
        paymentOtpVerified = if (inputsStillMatchVerified) state.paymentOtpVerified else false,
        paymentOtpError = if (inputsStillMatchVerified) state.paymentOtpError else null,
        paymentOtpMessage = if (inputsStillMatchVerified) state.paymentOtpMessage else null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun selectRenewalPlanFromDropdown(option: RenewalPlanOption) {
    val locked = option.toLockedPlanSelection()
    _uiState.update { state ->
      state.copy(
        isRenewalMode = true,
        selectedTab = if (option.isIptv) 1 else 0,
        selectedDuration =
          if (!option.isIptv) {
            PlanDuration.entries.firstOrNull { it.days == option.validityDays }
              ?: state.selectedDuration
          } else {
            state.selectedDuration
          },
        lockedPlan = locked,
        planSelectionError = null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    logTracker?.updateSelectedPlan(locked.summaryLabel)
    logTracker?.logAction(
      intent = "Selected Plan in Renew Dropdown",
      screenName = "Renew Plan",
      selectedPlan = locked.summaryLabel,
    )
  }

  fun switchToBrowsePlans() {
    verifyCountdownJob?.cancel()
    _uiState.update {
      it.copy(
        isRenewalMode = false,
        lockedPlan = null,
        planSelectionError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun unlockPlanSelection() {
    verifyCountdownJob?.cancel()
    _uiState.update {
      it.copy(
        lockedPlan = null,
        planSelectionError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    logTracker?.logAction(
      intent = "Changed Locked Plan Selection",
      screenName = "Renew Plan",
    )
  }

  fun onIdentifierInputChange(value: String) {
    verifyCountdownJob?.cancel()
    otpResendCountdownJob?.cancel()
    val limited = value.take(64)
    _uiState.update {
      it.copy(
        identifierInput = limited,
        identifierError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        verifyBadge =
          if (limited.isBlank()) VerificationBadgeState.IDLE
          else VerificationBadgeState.SCANNING,
        verifyError = null,
        verifiedCustomer = null,
        paymentOtpCode = "",
        isSendingPaymentOtp = false,
        isVerifyingPaymentOtp = false,
        paymentOtpSent = false,
        paymentOtpVerified = false,
        paymentOtpError = null,
        paymentOtpMessage = null,
        paymentOtpResendSecondsLeft = 0,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    val screenName = if (_uiState.value.lockedPlan?.isIptv == true) "IPTV & OTT" else "Renew Plan"
    val intent =
      if (_uiState.value.lockedPlan?.isIptv == true) "Typing in IPTV Activation"
      else "Typing in Renew Plan"
    logTracker?.scheduleTypingLog(
      fieldKey = "renew_identifier",
      intent = intent,
      screenName = screenName,
      typedText = "Identifier: $limited",
      selectedPlan = _uiState.value.lockedPlan?.summaryLabel,
      userIdOverride = limited.trim().takeIf { it.isNotBlank() },
    )
  }

  fun verifyCustomerDetails() {
    val state = _uiState.value
    if (state.isVerifyingDetails) return

    val cleanInput = state.identifierInput.trim()
    if (cleanInput.isBlank()) {
      _uiState.update {
        it.copy(
          verifyBadge = VerificationBadgeState.ERROR,
          verifyingSecondsLeft = 0,
          identifierError = "Please enter your User ID or Mobile Number.",
          verifyError = "Please enter your User ID or Mobile Number.",
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isVerifyingDetails = true,
        verifyingSecondsLeft = 10,
        verifyBadge = VerificationBadgeState.SCANNING,
        identifierError = null,
        verifyError = null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }

    verifyCountdownJob?.cancel()
    verifyCountdownJob =
      viewModelScope.launch(safeHandler) {
        val result =
          coroutineScope {
            val lookupDeferred = async {
              repository.lookupCustomerForRenewal(identifierInput = cleanInput)
            }
            for (sec in 10 downTo 1) {
              _uiState.update { it.copy(verifyingSecondsLeft = sec) }
              delay(1_000L)
            }
            lookupDeferred.await()
          }

        result
          .onSuccess { customer ->
            val latestPlan = _uiState.value.lockedPlan
            logTracker?.updateIdentity(
              userId = customer.userId,
              customerName = customer.customerName,
              mobile = customer.mobile,
            )
            logTracker?.logAction(
              intent = "Verified Customer Details for Renewal",
              screenName = if (latestPlan?.isIptv == true) "IPTV & OTT" else "Renew Plan",
              typedText = "${customer.customerName} (${customer.userId})",
              selectedPlan = latestPlan?.summaryLabel,
              userIdOverride = customer.userId,
              customerNameOverride = customer.customerName,
              mobileOverride = customer.mobile,
            )
            _uiState.update {
              it.copy(
                isVerifyingDetails = false,
                verifyingSecondsLeft = 0,
                verifyBadge = VerificationBadgeState.SUCCESS,
                verifiedCustomer = customer,
                identifierInput = customer.userId.ifBlank { customer.mobile },
                verifyError = null,
              )
            }
          }
          .onFailure { error ->
            val latestPlan = _uiState.value.lockedPlan
            logTracker?.logAction(
              intent = "Customer Verification Failed in Renew",
              screenName = if (latestPlan?.isIptv == true) "IPTV & OTT" else "Renew Plan",
              typedText = cleanInput,
              selectedPlan = latestPlan?.summaryLabel,
              userIdOverride = cleanInput,
            )
            _uiState.update {
              it.copy(
                isVerifyingDetails = false,
                verifyingSecondsLeft = 0,
                verifyBadge = VerificationBadgeState.ERROR,
                verifiedCustomer = null,
                verifyError =
                  error.localizedMessage
                    ?: "Could not verify your details in OneClick database. Please check and retry.",
              )
            }
          }
      }
  }

  fun selectDuration(duration: PlanDuration) {
    _uiState.update { state ->
      state.copy(
        selectedDuration = duration,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    val planSummary = "Only Internet • ${duration.label}"
    logTracker?.updateSelectedPlan(planSummary)
    logTracker?.logAction(
      intent = "Selected Plan Duration (${duration.label})",
      screenName = if (_uiState.value.isRenewalMode) "Renew Plan" else "Only Internet",
      selectedPlan = planSummary,
    )
  }

  fun selectIptvCategory(category: String) {
    _uiState.update { it.copy(selectedIptvCategory = category) }
    val planSummary = "One IPTV • $category"
    logTracker?.updateSelectedPlan(planSummary)
    logTracker?.logAction(
      intent = "Selected IPTV Category ($category)",
      screenName = "IPTV & OTT",
      selectedPlan = planSummary,
    )
  }

  fun payNowLockedPlan(context: Context) {
    val current = _uiState.value
    val locked = current.lockedPlan
    val customer = current.verifiedCustomer
    if (locked == null) {
      _uiState.update {
        it.copy(
          planSelectionError = "Please select a Fiber Broadband or One IPTV plan first.",
          checkoutError = "Please select a plan from the Select Plan dropdown above first.",
        )
      }
      return
    }
    if (customer == null) {
      _uiState.update {
        it.copy(verifyError = "Please complete Step 1 (User ID Verification) first.")
      }
      return
    }
    if (!current.paymentOtpVerified) {
      _uiState.update {
        it.copy(paymentOtpError = "Please complete Step 3 (Payment OTP Verification) before paying.")
      }
      return
    }
    val activeGateway = current.selectedGateway
    if (activeGateway == null) {
      _uiState.update {
        it.copy(
          checkoutError =
            "Online payments are temporarily paused. Please contact WhatsApp Support (+91 7208749934)."
        )
      }
      return
    }

    val txnId =
      if (locked.isIptv) "OCF-IPTV-${System.currentTimeMillis()}-${(1000..9999).random()}"
      else "OCF-PL-${System.currentTimeMillis()}-${(1000..9999).random()}"
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_RENEW)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()
    val planPackage = "${locked.planName} (${locked.validityDays} Days)"
    val productInfo = "OneClick Fiber $planPackage"

    _uiState.update {
      it.copy(
        payingPlanId = locked.planId,
        checkoutError = null,
        checkoutMessage = null,
        lastTxnId = txnId,
        lastTrackId = trackId,
        lastInvoiceNo = invoiceNo,
      )
    }

    val screenName = if (locked.isIptv) "IPTV & OTT" else "Renew Plan"
    logTracker?.updateSelectedPlan(locked.summaryLabel)
    logTracker?.logAction(
      intent = "Tapped Pay Now ($trackId • ${activeGateway.displayName})",
      screenName = screenName,
      typedText = "${customer.customerName} | ${customer.userId} | +91 ${customer.mobile}",
      selectedPlan = locked.summaryLabel,
      userIdOverride = customer.userId,
      customerNameOverride = customer.customerName,
      mobileOverride = customer.mobile,
    )

    val localRecord = PaymentRecord(
      id = txnId,
      txnId = txnId,
      trackId = trackId,
      invoiceNo = invoiceNo,
      customerName = customer.customerName,
      userId = customer.userId,
      mobile = customer.mobile,
      email = customer.email,
      planName = locked.planName,
      planPackage = planPackage,
      speedMbps = locked.speedMbps,
      validityDays = locked.validityDays,
      amount = locked.amountInr.toDouble(),
      paymentMethod = activeGateway.displayName,
      utr = "",
      status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
    )

    viewModelScope.launch(safeHandler) {
      runCatching {
        repository.recordRenewalPayment(
          txnId = txnId,
          trackId = trackId,
          invoiceNo = invoiceNo,
          customerName = customer.customerName,
          userId = customer.userId,
          mobile = customer.mobile,
          email = customer.email,
          planName = locked.planName,
          planPackage = planPackage,
          speedMbps = locked.speedMbps,
          validityDays = locked.validityDays,
          amount = locked.amountInr.toDouble(),
          paymentMethod = activeGateway.displayName,
          utr = "",
          status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
        )
      }

      if (activeGateway == PaymentGateway.PAYU) {
        PayUCheckoutClient.createPlanAutoSubmitHtml(
          txnId = txnId,
          amount = locked.amountInr,
          productInfo = productInfo,
          customerIdentifier = customer.customerName.ifBlank { customer.userId },
          mobile = customer.mobile,
          email = customer.email.ifBlank { null },
          planId = locked.planId,
          speedMbps = locked.speedMbps,
          validityDays = locked.validityDays,
          isRenewal = true,
          modeConfig = current.gatewayConfig.configFor(activeGateway),
          fallbackKey = current.gatewayConfig.payuMerchantKey,
        )
          .onSuccess { html ->
            _uiState.update {
              it.copy(
                payingPlanId = null,
                lastPaymentRecord = null,
                inAppCheckoutSession = InAppCheckoutSession(
                  title = "🔒 Secure PayU Checkout",
                  amount = locked.amountInr.toDouble(),
                  htmlContent = html,
                  paymentRecord = localRecord,
                  gateway = PaymentGateway.PAYU,
                  baseUrl = "https://secure.payu.in",
                ),
              )
            }
          }
          .onFailure { error ->
            runCatching {
              repository.markPaymentNotProcessed(
                txnId = txnId,
                trackId = trackId,
                invoiceNo = invoiceNo,
                reason = error.message ?: "Unable to initialize PayU checkout",
              )
            }
            _uiState.update {
              it.copy(
                payingPlanId = null,
                checkoutError = error.message ?: "Unable to initialize PayU in-app checkout.",
              )
            }
          }
      } else {
        val result =
          MultiGatewayCheckoutClient.createPlanCheckoutSession(
            gateway = activeGateway,
            config = current.gatewayConfig,
            txnId = txnId,
            amount = locked.amountInr,
            productInfo = productInfo,
            customerIdentifier = customer.customerName.ifBlank { customer.userId },
            mobile = customer.mobile,
            email = customer.email.ifBlank { null },
            planId = locked.planId,
            speedMbps = locked.speedMbps,
            validityDays = locked.validityDays,
            isRenewal = true,
            trackId = trackId,
            invoiceNo = invoiceNo,
          )

        result
          .onSuccess { session ->
            _uiState.update {
              it.copy(
                payingPlanId = null,
                lastPaymentRecord = null,
                inAppCheckoutSession = InAppCheckoutSession(
                  title = "🔒 Secure ${activeGateway.displayName} Checkout",
                  amount = locked.amountInr.toDouble(),
                  htmlContent = session.htmlContent,
                  checkoutUrl = if (session.htmlContent.isNullOrBlank()) session.checkoutUrl else null,
                  paymentRecord = localRecord,
                  gateway = activeGateway,
                  baseUrl = session.baseUrl,
                  razorpayOrderId = session.razorpayOrderId,
                  razorpayVerifyEndpoint = session.razorpayVerifyEndpoint,
                ),
              )
            }
          }
          .onFailure { error ->
            runCatching {
              repository.markPaymentNotProcessed(
                txnId = txnId,
                trackId = trackId,
                invoiceNo = invoiceNo,
                reason = error.message ?: "Unable to initialize ${activeGateway.displayName} checkout",
              )
            }
            _uiState.update {
              it.copy(
                payingPlanId = null,
                checkoutError =
                  error.message?.takeIf(String::isNotBlank)
                    ?: "Unable to connect to ${activeGateway.displayName} checkout service.",
              )
            }
          }
      }
    }
  }

  fun clearInAppCheckoutSession() {
    _uiState.update { it.copy(inAppCheckoutSession = null) }
  }

  fun markRenewalPaid(record: PaymentRecord) {
    _uiState.update {
      it.copy(
        inAppCheckoutSession = null,
        payingPlanId = null,
        lastPaymentRecord = record,
        checkoutError = null,
        checkoutMessage = "Payment Paid (${record.displayInvoiceNo}). UTR: ${record.displayUtr}",
      )
    }
  }

  fun handleCheckoutCancelled(
    session: InAppCheckoutSession,
    reason: String = "User exited / cancelled before payment",
  ) {
    val rec = session.paymentRecord
    _uiState.update {
      it.copy(
        inAppCheckoutSession = null,
        payingPlanId = null,
        lastPaymentRecord = null,
        checkoutMessage = null,
        checkoutError = "Payment Not Processed: $reason.",
      )
    }
    if (rec != null) {
      viewModelScope.launch(safeHandler) {
        repository.markPaymentNotProcessed(
          txnId = rec.txnId,
          trackId = rec.trackId,
          invoiceNo = rec.invoiceNo,
          reason = reason,
        )
      }
    }
  }

  fun handleCheckoutFailed(
    session: InAppCheckoutSession,
    reason: String = "Gateway payment failed",
  ) {
    val rec = session.paymentRecord
    _uiState.update {
      it.copy(
        inAppCheckoutSession = null,
        payingPlanId = null,
        lastPaymentRecord = null,
        checkoutMessage = null,
        checkoutError = "Payment Failed: $reason",
      )
    }
    if (rec != null) {
      viewModelScope.launch(safeHandler) {
        repository.markPaymentFailed(
          txnId = rec.txnId,
          trackId = rec.trackId,
          invoiceNo = rec.invoiceNo,
          reason = reason,
        )
      }
    }
  }

  fun openLastInvoicePdf(context: Context, onReady: ((PaymentRecord, File) -> Unit)? = null) {
    val payment = _uiState.value.lastPaymentRecord ?: return
    if (_uiState.value.isOpeningInvoicePdf) return
    _uiState.update { it.copy(isOpeningInvoicePdf = true) }
    viewModelScope.launch(safeHandler) {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          logTracker?.logAction(
            intent = "Opened A4 PDF Renewal Invoice",
            screenName = "Renew Plan",
            typedText = payment.displayInvoiceNo,
            selectedPlan = payment.planPackage,
            userIdOverride = payment.userId,
            customerNameOverride = payment.customerName,
            mobileOverride = payment.mobile,
          )
          _uiState.update { it.copy(isOpeningInvoicePdf = false) }
          onReady?.invoke(payment, file)
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isOpeningInvoicePdf = false,
              checkoutError = error.localizedMessage ?: "Failed to generate A4 PDF invoice.",
            )
          }
        }
    }
  }

  fun onPaymentOtpChange(value: String) {
    val digits = value.filter(Char::isDigit).take(6)
    _uiState.update {
      it.copy(
        paymentOtpCode = digits,
        paymentOtpError = null,
      )
    }
  }

  fun sendPaymentOtp(context: Context) {
    val state = _uiState.value
    if (state.isSendingPaymentOtp) return
    val customer = state.verifiedCustomer
    if (customer == null) {
      _uiState.update {
        it.copy(verifyError = "Please verify your User ID or Mobile Number in Step 1 first.")
      }
      return
    }
    if (state.lockedPlan == null) {
      _uiState.update {
        it.copy(planSelectionError = "Please select a broadband plan in Step 2 first.")
      }
      return
    }
    if (customer.mobile.filter(Char::isDigit).takeLast(10).length != 10) {
      _uiState.update {
        it.copy(paymentOtpError = "No valid 10-digit registered mobile found on this account.")
      }
      return
    }

    _uiState.update {
      it.copy(
        isSendingPaymentOtp = true,
        paymentOtpError = null,
        paymentOtpMessage = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      OtpAuthClient.sendPaymentOtp(
        context = context,
        mobile = customer.mobile,
        userId = customer.userId,
        customerName = customer.customerName,
        email = customer.email,
        activity = OtpAuthClient.resolveActiveActivity(context),
      )
        .onSuccess { message ->
          logTracker?.logAction(
            intent = "Sent Recharge Payment SMS OTP",
            screenName = "Quick Plan Recharge",
            typedText = com.example.security.PiiRedactor.redact(customer.mobile),
            selectedPlan = state.lockedPlan.summaryLabel,
            userIdOverride = customer.userId,
            customerNameOverride = customer.customerName,
            mobileOverride = customer.mobile,
          )
          _uiState.update {
            it.copy(
              isSendingPaymentOtp = false,
              paymentOtpSent = true,
              paymentOtpVerified = false,
              paymentOtpCode = "",
              paymentOtpError = null,
              paymentOtpMessage = message,
            )
          }
          startPaymentOtpResendCountdown()
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSendingPaymentOtp = false,
              paymentOtpError = error.localizedMessage ?: "Failed to send OTP. Please try again.",
            )
          }
        }
    }
  }

  fun verifyPaymentOtp(context: Context) {
    val state = _uiState.value
    if (state.isVerifyingPaymentOtp) return
    val customer = state.verifiedCustomer ?: return
    val cleanOtp = state.paymentOtpCode.trim()
    if (!OtpAuthClient.isStrictSixDigitOtp(cleanOtp)) {
      _uiState.update {
        it.copy(paymentOtpError = "Please enter the complete 6-digit OTP sent to +91 ${customer.mobile}.")
      }
      return
    }

    _uiState.update {
      it.copy(
        isVerifyingPaymentOtp = true,
        paymentOtpError = null,
        paymentOtpMessage = null,
      )
    }
    viewModelScope.launch(safeHandler) {
      OtpAuthClient.verifyPaymentOtp(
        context = context,
        mobile = customer.mobile,
        userId = customer.userId,
        otp = cleanOtp,
      )
        .onSuccess {
          otpResendCountdownJob?.cancel()
          logTracker?.logAction(
            intent = "Verified Recharge Payment OTP",
            screenName = "Quick Plan Recharge",
            typedText = "OTP Verified",
            selectedPlan = state.lockedPlan?.summaryLabel,
            userIdOverride = customer.userId,
            customerNameOverride = customer.customerName,
            mobileOverride = customer.mobile,
          )
          _uiState.update {
            it.copy(
              isVerifyingPaymentOtp = false,
              paymentOtpVerified = true,
              paymentOtpError = null,
              paymentOtpResendSecondsLeft = 0,
              paymentOtpMessage = "Mobile OTP verified! Select an active payment gateway below.",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isVerifyingPaymentOtp = false,
              paymentOtpVerified = false,
              paymentOtpError = error.localizedMessage ?: "Incorrect or expired OTP. Please try again.",
            )
          }
        }
    }
  }

  private fun startPaymentOtpResendCountdown() {
    otpResendCountdownJob?.cancel()
    otpResendCountdownJob =
      viewModelScope.launch(safeHandler) {
        for (sec in 30 downTo 1) {
          _uiState.update { it.copy(paymentOtpResendSecondsLeft = sec) }
          delay(1_000L)
        }
        _uiState.update { it.copy(paymentOtpResendSecondsLeft = 0) }
      }
  }

  fun clearSession() {
    verifyCountdownJob?.cancel()
    verifyCountdownJob = null
    otpResendCountdownJob?.cancel()
    otpResendCountdownJob = null
    val current = _uiState.value
    _uiState.value =
      FiberPlansUiState(
        plans = current.plans,
        iptvPlans = current.iptvPlans,
        gatewayConfig = current.gatewayConfig,
        enabledGateways = current.enabledGateways,
        selectedGateway = current.selectedGateway,
      )
  }

  override fun onCleared() {
    super.onCleared()
    verifyCountdownJob?.cancel()
    otpResendCountdownJob?.cancel()
  }
}
