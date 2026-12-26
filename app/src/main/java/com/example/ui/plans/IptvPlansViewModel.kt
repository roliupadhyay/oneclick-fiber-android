package com.example.ui.plans

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.data.PaymentRecord
import com.example.data.PlansAndPaymentsRepository
import com.example.data.TrackingAndInvoiceHelper
import com.example.payment.InAppCheckoutSession
import com.example.payment.MultiGatewayCheckoutClient
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewaysConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IptvPlansUiState(
  val plans: List<IptvPlan> = IptvPlanCatalog.plans,
  val selectedCategory: String = "Live TV HD Channels",
  val payingPlanId: String? = null,
  val checkoutMessage: String? = null,
  val checkoutError: String? = null,
  val lastTxnId: String? = null,
  val gatewayConfig: PaymentGatewaysConfig = PaymentGatewaysConfig(),
  val enabledGateways: List<PaymentGateway> = PaymentGatewaysConfig().enabledGateways(),
  val selectedGateway: PaymentGateway? = PaymentGateway.PAYU,
  val inAppCheckoutSession: InAppCheckoutSession? = null,
)

class IptvPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(IptvPlansUiState())
  val uiState: StateFlow<IptvPlansUiState> = _uiState.asStateFlow()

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

  fun selectCategory(category: String) {
    _uiState.update { it.copy(selectedCategory = category) }
  }

  fun startPayUCheckout(context: Context, plan: IptvPlan) {
    val current = _uiState.value
    val activeGateway = current.selectedGateway
    if (activeGateway == null) {
      _uiState.update {
        it.copy(checkoutError = "Online payments are temporarily paused. Please contact WhatsApp Support (+91 7208749934).")
      }
      return
    }
    val price = plan.priceInr
    val txnId = "OCF-IPTV-${System.currentTimeMillis()}-${(1000..9999).random()}"
    val trackId = TrackingAndInvoiceHelper.generateTrackId(TrackingAndInvoiceHelper.PREFIX_RENEW)
    val invoiceNo = TrackingAndInvoiceHelper.generateInvoiceNo()

    _uiState.update {
      it.copy(
        payingPlanId = plan.id,
        checkoutMessage = null,
        checkoutError = null,
        lastTxnId = txnId,
      )
    }

    val validityDays = if (plan.validityLabel.contains("3")) 90 else 30
    val localRecord =
      PaymentRecord(
        id = txnId,
        txnId = txnId,
        trackId = trackId,
        invoiceNo = invoiceNo,
        customerName = "IPTV Subscriber",
        userId = "iptv_user",
        planName = plan.title,
        planPackage = "${plan.title} • ${plan.validityLabel}",
        validityDays = validityDays,
        validityLabel = plan.validityLabel,
        amount = price.toDouble(),
        paymentMode = activeGateway.displayName,
        paymentMethod = activeGateway.displayName,
        utr = "",
        status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
        serviceType = "IPTV Services",
      )

    viewModelScope.launch {
      runCatching {
        repository.recordRenewalPayment(
          txnId = txnId,
          trackId = trackId,
          invoiceNo = invoiceNo,
          customerName = "IPTV Subscriber",
          userId = "iptv_user",
          mobile = "",
          email = "",
          planName = plan.title,
          planPackage = "${plan.title} • ${plan.validityLabel}",
          speedMbps = 0,
          validityDays = validityDays,
          amount = price.toDouble(),
          paymentMethod = activeGateway.displayName,
          utr = "",
          status = PlansAndPaymentsRepository.STATUS_IN_PROCESS,
        )
      }

      val result =
        MultiGatewayCheckoutClient.createPlanCheckoutSession(
          gateway = activeGateway,
          config = current.gatewayConfig,
          txnId = txnId,
          amount = price,
          productInfo = "OneClick IPTV ${plan.title} - ${plan.validityLabel}",
          customerIdentifier = "IPTV Customer",
          mobile = null,
          email = null,
          planId = plan.id,
          speedMbps = 0,
          validityDays = validityDays,
          isRenewal = true,
          trackId = trackId,
          invoiceNo = invoiceNo,
        )

      result
        .onSuccess { session ->
          activityRepository?.let { repo ->
            launch {
              repo.logActivity(
                type = ActivityAndServiceRepository.TYPE_PLAN_RENEWAL,
                customerName = "IPTV Customer",
                userId = "iptv_user",
                mobile = "",
                email = "",
                details = "${plan.title} (${plan.validityLabel}) ₹$price via ${activeGateway.displayName} • TrackID: $trackId • Invoice: $invoiceNo • Txn: $txnId",
                status = "Initiated",
              )
            }
          }
          _uiState.update {
            it.copy(
              payingPlanId = null,
              inAppCheckoutSession = InAppCheckoutSession(
                title = "🔒 Secure ${activeGateway.displayName} Checkout",
                amount = price.toDouble(),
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
        .onFailure { err ->
          _uiState.update {
            it.copy(
              payingPlanId = null,
              checkoutError = err.message ?: "Unable to connect to ${activeGateway.displayName} checkout service.",
            )
          }
        }
    }
  }

  fun clearInAppCheckoutSession() {
    _uiState.update { it.copy(inAppCheckoutSession = null) }
  }
}
