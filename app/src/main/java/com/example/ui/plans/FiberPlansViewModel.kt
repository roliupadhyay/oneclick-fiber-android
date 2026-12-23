package com.example.ui.plans

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.FiberPlan
import com.example.data.FiberPlanCatalog
import com.example.data.PlanDuration
import com.example.data.PlansAndPaymentsRepository
import com.example.payment.PayUCheckoutClient
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FiberPlansUiState(
  val selectedDuration: PlanDuration = PlanDuration.DAYS_30,
  val plans: List<FiberPlan> = FiberPlanCatalog.baselinePlansForDuration(PlanDuration.DAYS_30),
  val subscriberIdentifier: String = "",
  val identifierError: String? = null,
  val payingPlanId: String? = null,
  val checkoutMessage: String? = null,
  val checkoutError: String? = null,
  val lastTxnId: String? = null,
  val isRenewalMode: Boolean = false,
)

class FiberPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
) : ViewModel() {

  private var remotePlans: List<FiberPlan> = emptyList()
  private val safeHandler = CoroutineExceptionHandler { _, _ -> }

  private val _uiState = MutableStateFlow(FiberPlansUiState())
  val uiState: StateFlow<FiberPlansUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch(safeHandler) {
      repository
        .observeRemotePlans()
        .catch { emit(emptyList()) }
        .collect { incoming ->
          remotePlans = incoming
          _uiState.update { state ->
            state.copy(
              plans = FiberPlanCatalog.mergeWithRemote(state.selectedDuration, remotePlans)
            )
          }
        }
    }
  }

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
      state.copy(
        isRenewalMode = isRenewal,
        selectedDuration = nextDuration,
        plans = FiberPlanCatalog.mergeWithRemote(nextDuration, remotePlans),
        subscriberIdentifier = nextId,
        identifierError = null,
        checkoutError = null,
        checkoutMessage = null,
      )
    }
  }

  fun selectDuration(duration: PlanDuration) {
    _uiState.update { state ->
      state.copy(
        selectedDuration = duration,
        plans = FiberPlanCatalog.mergeWithRemote(duration, remotePlans),
        checkoutError = null,
        checkoutMessage = null,
      )
    }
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

  fun startPayUCheckout(
    context: Context,
    plan: FiberPlan,
  ) {
    val price = plan.priceInr ?: return
    val current = _uiState.value
    val identifier = current.subscriberIdentifier.trim()
    if (current.isRenewalMode && identifier.length < 4) {
      _uiState.update {
        it.copy(identifierError = "Enter your User ID or 10-digit registered mobile number.")
      }
      return
    }

    val digitsOnly = identifier.filter(Char::isDigit).takeLast(10)
    val maybeMobile =
      if (digitsOnly.length == 10 && digitsOnly.matches(Regex("^[6-9][0-9]{9}$"))) digitsOnly
      else null
    val maybeEmail = if (identifier.contains("@")) identifier else null
    val txnId = "OCF-PL-${System.currentTimeMillis()}-${(1000..9999).random()}"

    _uiState.update {
      it.copy(
        payingPlanId = plan.id,
        checkoutError = null,
        checkoutMessage = null,
        lastTxnId = txnId,
      )
    }

    viewModelScope.launch {
      val result =
        PayUCheckoutClient.createPlanCheckoutSession(
          txnId = txnId,
          amount = price,
          productInfo = plan.productInfo,
          customerIdentifier = identifier.ifBlank { "Fiber Customer" },
          mobile = maybeMobile,
          email = maybeEmail,
          planId = plan.id,
          speedMbps = plan.speedMbps,
          validityDays = plan.durationDays,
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
                details = "${plan.title} (${plan.durationDays}d) ₹$price • Txn: $txnId",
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
                  "PayU checkout opened for ${plan.title} (₹$price). Ref: $txnId"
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
