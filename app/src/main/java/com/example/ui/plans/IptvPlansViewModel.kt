package com.example.ui.plans

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityAndServiceRepository
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.data.PlansAndPaymentsRepository
import com.example.data.TrackingAndInvoiceHelper
import com.example.payment.PayUCheckoutClient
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
)

class IptvPlansViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
) : ViewModel() {
  private val _uiState = MutableStateFlow(IptvPlansUiState())
  val uiState: StateFlow<IptvPlansUiState> = _uiState.asStateFlow()

  fun selectCategory(category: String) {
    _uiState.update { it.copy(selectedCategory = category) }
  }

  fun startPayUCheckout(context: Context, plan: IptvPlan) {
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
          planPackage = "${plan.title} - ${plan.validityLabel}",
          speedMbps = 100,
          validityDays = if (plan.validityLabel.contains("3")) 90 else 30,
          amount = price.toDouble(),
          paymentMethod = "PayU UPI",
        )
      }

      val result =
        PayUCheckoutClient.createPlanCheckoutSession(
          txnId = txnId,
          amount = price,
          productInfo = "OneClick IPTV ${plan.title} - ${plan.validityLabel}",
          customerIdentifier = "IPTV Customer",
          mobile = null,
          email = null,
          planId = plan.id,
          speedMbps = 100,
          validityDays = if (plan.validityLabel.contains("3")) 90 else 30,
          isRenewal = true,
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
                details = "${plan.title} (${plan.validityLabel}) ₹$price • TrackID: $trackId • Invoice: $invoiceNo • Txn: $txnId",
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
                  "PayU checkout opened for ${plan.title} (₹$price). Track ID: $trackId | Invoice: $invoiceNo"
                } else {
                  null
                },
              checkoutError =
                if (launched) null
                else "Could not open browser for PayU checkout.",
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              payingPlanId = null,
              checkoutError = err.message ?: "Unable to connect to PayU checkout service.",
            )
          }
        }
    }
  }
}
