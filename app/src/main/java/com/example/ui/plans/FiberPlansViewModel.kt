package com.example.ui.plans

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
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

data class FiberPlansUiState(
  val selectedTab: Int = 0, // 0: Only Internet Plans, 1: One IPTV & OTT
  val selectedDuration: PlanDuration = PlanDuration.DAYS_30,
  val selectedSpeedMbps: Int = 100,
  val plans: List<FiberPlan> = FiberPlanCatalog.getCompletePlans(),
  val iptvPlans: List<IptvPlan> = IptvPlanCatalog.plans,
  val selectedIptvCategory: String = "Live TV HD Channels",
  val isRenewalMode: Boolean = false,
  val lockedPlan: LockedPlanSelection? = null,
  val identifierInput: String = "",
  val identifierError: String? = null,
  val isVerifyingDetails: Boolean = false,
  val verifyingSecondsLeft: Int = 0,
  val verifyBadge: VerificationBadgeState = VerificationBadgeState.IDLE,
  val verifyError: String? = null,
  val verifiedCustomer: VerifiedCustomerDetails? = null,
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
)

class FiberPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val safeHandler = CoroutineExceptionHandler { _, _ -> }
  private val _uiState = MutableStateFlow(FiberPlansUiState())
  val uiState: StateFlow<FiberPlansUiState> = _uiState.asStateFlow()
  private var verifyCountdownJob: Job? = null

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
        if (isRenewal && preselectSpeedMbps != null && preselectDays != null) {
          val catalogPlans = state.plans.ifEmpty { FiberPlanCatalog.getCompletePlans() }
          val matchedPlan = catalogPlans.firstOrNull { it.speedMbps == preselectSpeedMbps }
          val matchedRate =
            matchedPlan?.rates?.firstOrNull { it.duration.days == preselectDays }
              ?: matchedPlan?.rates?.firstOrNull()
          if (matchedPlan != null && matchedRate != null) {
            LockedPlanSelection(
              planId = matchedPlan.id,
              planName = matchedPlan.title,
              speedMbps = matchedPlan.speedMbps,
              validityDays = matchedRate.duration.days,
              amountInr = matchedRate.priceInr,
              isIptv = false,
              subtitle = "${matchedRate.duration.label} • No Extra GST",
            )
          } else {
            null
          }
        } else {
          null
        }

      state.copy(
        selectedTab = initialTab.coerceIn(0, 1),
        isRenewalMode = isRenewal,
        selectedDuration = nextDuration,
        lockedPlan = autoLockedPlan,
        identifierInput = nextIdentifier,
        identifierError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        verifyBadge = VerificationBadgeState.IDLE,
        verifyError = null,
        verifiedCustomer = null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
    verifyCountdownJob?.cancel()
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
        identifierInput = nextIdentifier,
        identifierError = null,
        isVerifyingDetails = false,
        verifyingSecondsLeft = 0,
        verifyBadge =
          if (inputsStillMatchVerified) VerificationBadgeState.SUCCESS
          else VerificationBadgeState.IDLE,
        verifyError = null,
        verifiedCustomer = if (inputsStillMatchVerified) state.verifiedCustomer else null,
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
            logTracker?.updateIdentity(
              userId = customer.userId,
              customerName = customer.customerName,
              mobile = customer.mobile,
            )
            logTracker?.logAction(
              intent = "Verified Customer Details for Renewal",
              screenName = if (state.lockedPlan?.isIptv == true) "IPTV & OTT" else "Renew Plan",
              typedText = "${customer.customerName} (${customer.userId})",
              selectedPlan = state.lockedPlan?.summaryLabel,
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
            logTracker?.logAction(
              intent = "Customer Verification Failed in Renew",
              screenName = if (state.lockedPlan?.isIptv == true) "IPTV & OTT" else "Renew Plan",
              typedText = cleanInput,
              selectedPlan = state.lockedPlan?.summaryLabel,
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
        it.copy(checkoutError = "Please select one plan first to lock your renewal amount.")
      }
      return
    }
    if (customer == null) {
      _uiState.update {
        it.copy(verifyError = "Please tap Verify Details to confirm your Full Name, Email & Plan before paying.")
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
      status = "SUCCESS",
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
        )
          .onSuccess { html ->
            _uiState.update {
              it.copy(
                payingPlanId = null,
                lastPaymentRecord = localRecord,
                inAppCheckoutSession = InAppCheckoutSession(
                  title = "🔒 Secure PayU Checkout",
                  amount = locked.amountInr.toDouble(),
                  htmlContent = html,
                  paymentRecord = localRecord,
                ),
              )
            }
          }
          .onFailure { error ->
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
          )

        result
          .onSuccess { session ->
            _uiState.update {
              it.copy(
                payingPlanId = null,
                lastPaymentRecord = localRecord,
                inAppCheckoutSession = InAppCheckoutSession(
                  title = "🔒 Secure ${activeGateway.displayName} Checkout",
                  amount = locked.amountInr.toDouble(),
                  checkoutUrl = session.checkoutUrl,
                  paymentRecord = localRecord,
                ),
              )
            }
          }
          .onFailure { error ->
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

  fun openLastInvoicePdf(context: Context) {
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
          val opened = PdfReceiptGenerator.viewPdf(context, file)
          _uiState.update {
            it.copy(
              isOpeningInvoicePdf = false,
              checkoutError =
                if (opened) null else "No PDF viewer app installed on this device.",
            )
          }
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

  override fun onCleared() {
    super.onCleared()
    verifyCountdownJob?.cancel()
  }
}
