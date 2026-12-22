package com.example.ui.dashboard

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountRepository
import com.example.data.CustomerAccountSummary
import com.example.data.PlanHealthStatus
import com.example.data.PlansAndPaymentsRepository
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CustomerDashboardUiState(
  val isLoadingSummary: Boolean = false,
  val summary: CustomerAccountSummary = CustomerAccountSummary(),
)

class CustomerDashboardViewModel(application: Application) : AndroidViewModel(application) {

  private val firestoreDb = FirebaseProvider.firestoreOrNull(application)
  private val accountRepository =
    CustomerAccountRepository(
      firestore = firestoreDb,
      plansAndPaymentsRepository = PlansAndPaymentsRepository(firestoreDb),
    )

  private val prefs =
    application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private val _uiState = MutableStateFlow(CustomerDashboardUiState())
  val uiState: StateFlow<CustomerDashboardUiState> = _uiState.asStateFlow()

  private var summaryJob: Job? = null
  private var boundKey: String? = null

  fun bindSession(session: VerifiedCustomerSession?) {
    if (session == null) {
      clearSession()
      return
    }
    val key = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundKey == key && summaryJob?.isActive == true) return
    boundKey = key
    summaryJob?.cancel()
    _uiState.update { it.copy(isLoadingSummary = true) }

    summaryJob =
      viewModelScope.launch {
        accountRepository.observeAccountSummary(session).collect { summary ->
          _uiState.value = CustomerDashboardUiState(isLoadingSummary = false, summary = summary)
          maybeSendExpiryReminder(summary)
        }
      }
  }

  fun clearSession() {
    summaryJob?.cancel()
    summaryJob = null
    boundKey = null
    _uiState.value = CustomerDashboardUiState()
  }

  private fun maybeSendExpiryReminder(summary: CustomerAccountSummary) {
    val daysLeft = summary.daysRemaining ?: return
    val expiryMillis = summary.expiryDate?.time ?: return
    if (summary.status != PlanHealthStatus.EXPIRING_SOON && summary.status != PlanHealthStatus.EXPIRED) {
      return
    }

    val dedupKey = "${summary.userId.ifBlank { summary.mobile }}_$expiryMillis"
    val lastNotified = prefs.getString(KEY_LAST_EXPIRY_ALERT, null)
    if (lastNotified == dedupKey) return

    prefs.edit().putString(KEY_LAST_EXPIRY_ALERT, dedupKey).apply()
    val body =
      when {
        daysLeft < 0 ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan has expired. Tap to renew instantly via PayU."
        daysLeft == 0 ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan expires today! Renew now to stay connected."
        else ->
          "Your ${summary.activePlanName.ifBlank { "OneClick Fiber" }} plan expires in $daysLeft day(s). Renew anytime with 1 tap."
      }
    NotificationHelper.showHighPriorityAlert(
      context = getApplication(),
      title = "OneClick Fiber Plan Reminder",
      body = body,
      notificationKey = "expiry_$dedupKey",
    )
  }

  companion object {
    private const val PREFS_NAME = "oneclick_dashboard_alerts"
    private const val KEY_LAST_EXPIRY_ALERT = "last_expiry_alert_key"
  }
}
