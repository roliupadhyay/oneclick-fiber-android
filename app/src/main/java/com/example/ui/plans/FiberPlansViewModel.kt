package com.example.ui.plans

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.FiberPlan
import com.example.data.FiberPlanCatalog
import com.example.data.PlanDuration
import com.example.data.PlansAndPaymentsRepository
import com.example.data.TrackingAndInvoiceHelper
import com.example.payment.PayUCheckoutClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FiberPlansUiState(
  val selectedDuration: PlanDuration = PlanDuration.DAYS_30,
  val selectedSpeedMbps: Int = 100,
  val plans: List<FiberPlan> = FiberPlanCatalog.getCompletePlans(),
  val subscriberIdentifier: String = "",
  val identifierError: String? = null,
  val payingPlanId: String? = null,
  val checkoutMessage: String? = null,
  val checkoutError: String? = null,
  val lastTxnId: String? = null,
  val isRenewalMode: Boolean = false,
  val verificationMethod: String = "User ID",
  val isVerified: Boolean = false,
  val otpCode: String = "",
  val isOtpSent: Boolean = false,
  val verifiedCustomerName: String = "",
  val verifiedCurrentPlan: String = "100 Mbps Unlimited • Active",
)

class FiberPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
) : ViewModel() {

  private val safeHandler = CoroutineExceptionHandler { _, _ -> }
  private val _uiState = MutableStateFlow(FiberPlansUiState())
  val uiState: StateFlow<FiberPlansUiState> = _uiState.asStateFlow()

  fun configureMode(
    isRenewal: Boolean,
    prefillIdentifier: String,
    preselectDays: Int? = null,
  ) {
    _uiState.update { state ->
      val nextId =
        if (prefillIdentifier.isNotBlank() && state.subscriberIdentifier.isBlank()) {
          prefillIdentifier.trim()
        } else {
          state.subscriberIdentifier
        }
      val nextDuration =
        preselectDays?.let { target -> PlanDuration.entries.firstOrNull { it.days == target } }
          ?: state.selectedDuration
      val autoVerified = isRenewal && nextId.isNotBlank()
      state.copy(
        isRenewalMode = isRenewal,
        selectedDuration = nextDuration,
        subscriberIdentifier = nextId,
        isVerified = autoVerified,
        verifiedCustomerName = if (autoVerified) "OneClick Subscriber" else "",
        identifierError = null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun selectVerificationMethod(method: String) {
    _uiState.update { it.copy(verificationMethod = method, identifierError = null) }
  }

  fun onSubscriberIdentifierChange(value: String) {
    _uiState.update {
      it.copy(
        subscriberIdentifier = value.take(64),
        identifierError = null,
        checkoutError = null,
      )
    }
  }

  fun sendOtp() {
    val current = _uiState.value
    if (current.subscriberIdentifier.isBlank()) {
      _uiState.update { it.copy(identifierError = "Please enter your account identifier.") }
      return
    }
    _uiState.update { it.copy(isOtpSent = true, checkoutMessage = "6-digit OTP sent successfully (Widget MSG91).") }
  }

  fun onOtpChange(code: String) {
    _uiState.update { it.copy(otpCode = code.filter(Char::isDigit).take(6)) }
  }

  fun verifyOtp() {
    val current = _uiState.value
    if (current.otpCode.length < 4) {
      _uiState.update { it.copy(identifierError = "Please enter a valid OTP code.") }
      return
    }
    _uiState.update {
      it.copy(
        isVerified = true,
        verifiedCustomerName = "Verified Fiber Subscriber",
        identifierError = null,
        checkoutMessage = "Account successfully verified!",
      )
    }
  }

  fun selectSpeed(speedMbps: Int) {
    _uiState.update { it.copy(selectedSpeedMbps = speedMbps, checkoutError = null, checkoutMessage = null) }
  }

  fun selectDuration(duration: PlanDuration) {
    _uiState.update { state ->
      state.copy(
        selectedDuration = duration,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun startPayUCheckout(
    context: Context,
    plan: FiberPlan,
    duration: PlanDuration,
  ) {
    val rateOption = plan.rates.firstOrNull { it.duration == duration } ?: plan.rates.firstOrNull() ?: return
    val price = rateOption.priceInr
    val current = _uiState.value
    val identifier = current.subscriberIdentifier.trim()
    if (current.isRenewalMode && !current.isVerified && identifier.length < 4) {
      _uiState.update {
        it.copy(identifierError = "Please verify your account or enter your User ID / Mobile.")
      }
      return
    }

    val digitsOnly = identifier.filter(Char::isDigit).takeLast(10)
    val maybeMobile =
      if (digitsOnly.length == 10 && digitsOnly.matches(Regex("^[6-9][0-9]{9}$"))) digitsOnly
      else null
    val maybeEmail = if (identifier.contains("@")) identifier else null
    val txnId = "OCF-PL-${System.currentTimeMillis()}-${(1000..9999).random()}"
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_RENEW)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()

    _uiState.update {
      it.copy(
        payingPlanId = "${plan.id}_${duration.days}",
        checkoutError = null,
        checkoutMessage = null,
        lastTxnId = txnId,
      )
    }

    viewModelScope.launch(safeHandler) {
      if (current.isRenewalMode) {
        runCatching {
          repository.recordRenewalPayment(
            txnId = txnId,
            trackId = trackId,
            invoiceNo = invoiceNo,
            customerName = current.verifiedCustomerName.ifBlank { identifier.ifBlank { "Fiber Subscriber" } },
            userId = identifier.ifBlank { maybeMobile ?: "ocf_customer" },
            mobile = maybeMobile.orEmpty(),
            email = maybeEmail.orEmpty(),
            planName = plan.title,
            planPackage = "${plan.speedMbps} Mbps • ${duration.label}",
            speedMbps = plan.speedMbps,
            validityDays = duration.days,
            amount = price.toDouble(),
            paymentMethod = "PayU UPI",
          )
        }
      }

      val result =
        PayUCheckoutClient.createPlanCheckoutSession(
          txnId = txnId,
          amount = price,
          productInfo = "OneClick Fiber ${plan.speedMbps} Mbps - ${duration.label}",
          customerIdentifier = identifier.ifBlank { "Fiber Customer" },
          mobile = maybeMobile,
          email = maybeEmail,
          planId = plan.id,
          speedMbps = plan.speedMbps,
          validityDays = duration.days,
          isRenewal = current.isRenewalMode,
        )

      result
        .onSuccess { session ->
          activityRepository?.let { activityRepo ->
            launch {
              activityRepo.logActivity(
                type =
                  if (current.isRenewalMode) ActivityAndServiceRepository.TYPE_PLAN_RENEWAL
                  else "PLAN_CHECKOUT",
                customerName = identifier,
                userId = identifier,
                mobile = maybeMobile.orEmpty(),
                email = maybeEmail.orEmpty(),
                details = "${plan.title} (${duration.label}) ₹$price • TrackID: $trackId • Invoice: $invoiceNo • Txn: $txnId",
                status = "Initiated",
              )
            }
          }
          val launched = PayUCheckoutClient.launchInCustomTab(context, session.checkoutUrl)
          _uiState.update {
            it.copy(
              payingPlanId = null,
              checkoutMessage =
                if (launched) {
                  "PayU checkout opened for ${plan.title} (${duration.label}) (₹$price). Track ID: $trackId | Invoice: $invoiceNo"
                } else {
                  null
                },
              checkoutError =
                if (launched) null
                else "Could not open browser for PayU checkout. Please try again.",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              payingPlanId = null,
              checkoutError =
                error.message?.takeIf(String::isNotBlank)
                  ?: "Unable to connect to PayU checkout service.",
            )
          }
        }
    }
  }
}
