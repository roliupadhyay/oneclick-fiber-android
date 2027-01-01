package com.example.ui.receipt

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.VerifiedCustomerSession
import com.example.data.ActivityAndServiceRepository
import com.example.data.CustomerLogTracker
import com.example.data.PaymentRecord
import com.example.data.PlansAndPaymentsRepository
import android.util.Log
import com.example.payment.ReceiptAlertClient
import com.example.receipt.PdfReceiptGenerator
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReceiptUiState(
  val isLoading: Boolean = false,
  val bills: List<PaymentRecord> = emptyList(),
  val errorMessage: String? = null,
  val generatingBillId: String? = null,
  val actionFeedback: String? = null,
  val lookupQuery: String = "",
  val hasLookedUp: Boolean = false,
  val lookedUpLabel: String? = null,
  val invoiceSearchQuery: String = "",
  val isSearchingInvoice: Boolean = false,
  val activeInvoicePreview: Pair<PaymentRecord, File>? = null,
) {
  val filteredBills: List<PaymentRecord>
    get() {
      val nowMillis = System.currentTimeMillis()
      val activeBills = bills.filterNot { it.isExpiredTestPayment(nowMillis) }
      val q = invoiceSearchQuery.trim()
      if (q.isBlank()) return activeBills
      return activeBills.filter {
        it.displayInvoiceNo.contains(q, ignoreCase = true) ||
          it.receiptNo.contains(q, ignoreCase = true) ||
          it.displayUtr.contains(q, ignoreCase = true) ||
          it.displayTrackId.contains(q, ignoreCase = true)
      }
    }

  val currentBill: PaymentRecord?
    get() = filteredBills.firstOrNull()

  val previousBills: List<PaymentRecord>
    get() = if (filteredBills.size > 1) filteredBills.drop(1) else emptyList()
}

class ReceiptViewModel(
  private val repository: PlansAndPaymentsRepository,
  private val activityRepository: ActivityAndServiceRepository? = null,
  private val logTracker: CustomerLogTracker? = null,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ReceiptUiState())
  val uiState: StateFlow<ReceiptUiState> = _uiState.asStateFlow()

  private var billsListenerJob: Job? = null
  private var boundSessionKey: String? = null
  private var boundSession: VerifiedCustomerSession? = null
  private val safeHandler = CoroutineExceptionHandler { _, throwable ->
    Log.w("ReceiptVM", "Recovered bills listener error: ${com.example.security.PiiRedactor.redact(throwable.message)}")
    _uiState.update { it.copy(isLoading = false, errorMessage = throwable.localizedMessage) }
  }

  /**
   * Starts a live read-only listener strictly filtered to the verified customer session.
   * Never executes any query when logged out.
   */
  fun bindSession(session: VerifiedCustomerSession?) {
    if (session == null) {
      clearSession()
      return
    }
    val sessionKey = "${session.channel.apiKey}:${session.customerId.orEmpty()}:${session.identifier}"
    if (boundSessionKey == sessionKey && billsListenerJob?.isActive == true) {
      return
    }
    boundSessionKey = sessionKey
    boundSession = session
    billsListenerJob?.cancel()
    _uiState.value = ReceiptUiState(isLoading = true)

    billsListenerJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeCustomerBills(
            session = session,
            onError = { err ->
              _uiState.update { it.copy(isLoading = false, errorMessage = err) }
            },
          )
          .catch { error ->
            Log.w("ReceiptVM", "Bills stream error: ${com.example.security.PiiRedactor.redact(error.message)}")
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = error.localizedMessage ?: "Unable to sync bills right now.",
              )
            }
          }
          .collect { records ->
            _uiState.update { state ->
              val wasResetToEmpty = records.isEmpty() && state.bills.isNotEmpty()
              state.copy(
                isLoading = false,
                bills = records,
                errorMessage = null,
                actionFeedback = if (wasResetToEmpty) null else state.actionFeedback,
                activeInvoicePreview = if (wasResetToEmpty) null else state.activeInvoicePreview,
              )
            }
          }
      }
  }

  fun onLookupQueryChange(value: String) {
    _uiState.update { it.copy(lookupQuery = value.take(64), errorMessage = null) }
  }

  fun lookupBillsByQuery() {
    val clean = _uiState.value.lookupQuery.trim()
    if (clean.isBlank()) {
      _uiState.update {
        it.copy(errorMessage = "Please enter your User ID or Mobile Number.")
      }
      return
    }
    boundSessionKey = null
    billsListenerJob?.cancel()
    _uiState.update {
      it.copy(
        isLoading = true,
        hasLookedUp = true,
        lookedUpLabel = clean,
        errorMessage = null,
        bills = emptyList(),
      )
    }
    logTracker?.logAction(
      intent = "Looked up A4 Bills",
      screenName = "Bills & Track",
      typedText = clean,
    )
    billsListenerJob =
      viewModelScope.launch(safeHandler) {
        repository
          .observeBillsByLookup(
            query = clean,
            session = boundSession,
            onError = { err ->
              _uiState.update { it.copy(isLoading = false, errorMessage = err) }
            },
          )
          .catch { error ->
            Log.w("ReceiptVM", "Lookup stream error: ${com.example.security.PiiRedactor.redact(error.message)}")
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = error.localizedMessage ?: "Unable to fetch bills right now.",
              )
            }
          }
          .collect { records ->
            _uiState.update { state ->
              val wasResetToEmpty = records.isEmpty() && state.bills.isNotEmpty()
              state.copy(
                isLoading = false,
                bills = records,
                errorMessage = null,
                actionFeedback = if (wasResetToEmpty) null else state.actionFeedback,
                activeInvoicePreview = if (wasResetToEmpty) null else state.activeInvoicePreview,
              )
            }
          }
      }
  }

  fun clearLookup() {
    billsListenerJob?.cancel()
    billsListenerJob = null
    boundSessionKey = null
    _uiState.value = ReceiptUiState()
  }

  fun clearSession() {
    billsListenerJob?.cancel()
    billsListenerJob = null
    boundSessionKey = null
    boundSession = null
    _uiState.value = ReceiptUiState()
  }

  fun downloadAndPrintBill(
    activity: Activity,
    payment: PaymentRecord,
  ) {
    _uiState.update { it.copy(generatingBillId = payment.id, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(activity, payment)
        .onSuccess { file ->
          logBillDownload(payment)
          _uiState.update { it.copy(generatingBillId = null) }
          PdfReceiptGenerator.printReceipt(
            activity = activity,
            pdfFile = file,
            jobName = "OneClick_Bill_${payment.displayReceiptId}",
          )
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              generatingBillId = null,
              actionFeedback = error.message ?: "Failed to generate PDF bill.",
            )
          }
        }
    }
  }

  fun shareBillPdf(context: Context, payment: PaymentRecord) {
    _uiState.update { it.copy(generatingBillId = payment.id, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          logBillDownload(payment)
          val shared =
            PdfReceiptGenerator.sharePdf(
              context = context,
              pdfFile = file,
              title = "OneClick Fiber Bill - ${payment.displayReceiptId}",
            )
          _uiState.update {
            it.copy(
              generatingBillId = null,
              actionFeedback = if (shared) null else "No app available to share PDF files.",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              generatingBillId = null,
              actionFeedback = error.message ?: "Failed to generate PDF bill.",
            )
          }
        }
    }
  }

  fun openBillPdf(context: Context, payment: PaymentRecord) {
    _uiState.update { it.copy(generatingBillId = payment.id, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          logBillDownload(payment)
          _uiState.update {
            it.copy(
              generatingBillId = null,
              activeInvoicePreview = payment to file,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              generatingBillId = null,
              actionFeedback = error.message ?: "Failed to generate PDF bill.",
            )
          }
        }
    }
  }

  fun dismissInvoicePreview() {
    _uiState.update { it.copy(activeInvoicePreview = null) }
  }

  fun openExternalPdf(context: Context, pdfFile: File) {
    val opened = PdfReceiptGenerator.viewPdf(context, pdfFile)
    if (!opened) {
      _uiState.update {
        it.copy(actionFeedback = "No external PDF viewer installed. Use Download, Print A4, or Share.")
      }
    }
  }

  fun sendWhatsAppReceipt(context: Context, payment: PaymentRecord) {
    val opened = ReceiptAlertClient.openCompanyWhatsAppReceipt(context, payment)
    if (opened) {
      logTracker?.logAction(
        intent = "Shared WhatsApp Receipt Link",
        screenName = "View Bill",
        typedText = payment.displayInvoiceNo,
        selectedPlan = payment.planName.ifBlank { null },
        userIdOverride = payment.userId.ifBlank { null },
        customerNameOverride = payment.customerName.ifBlank { null },
        mobileOverride = payment.mobile.ifBlank { null },
      )
      activityRepository?.let { repo ->
        viewModelScope.launch {
          repo.logActivity(
            type = "WHATSAPP_RECEIPT_SHARED",
            customerName = payment.customerName,
            userId = payment.userId,
            mobile = payment.mobile,
            details = "WhatsApp Receipt ${payment.displayInvoiceNo} (${payment.displayAmountFormatted})",
            status = "Completed",
          )
        }
      }
    }
  }

  fun onInvoiceSearchQueryChange(value: String) {
    _uiState.update { it.copy(invoiceSearchQuery = value.take(48), errorMessage = null, actionFeedback = null) }
  }

  /**
   * Privacy-isolated Invoice Number search:
   * - Filters the customer's own live bills immediately.
   * - If logged in / verified via OTP, performs a Firestore lookup for exact `invoiceNo`
   *   and strictly verifies ownership against the customer's `userId`, `mobile`, or `email`.
   * - Never reveals or returns another customer's invoice.
   */
  fun searchOwnInvoiceByNumber(session: VerifiedCustomerSession?) {
    val cleanQuery = _uiState.value.invoiceSearchQuery.trim()
    if (cleanQuery.isBlank()) {
      _uiState.update { it.copy(errorMessage = null, actionFeedback = null) }
      return
    }
    if (session == null) {
      val matchesLocal = _uiState.value.filteredBills
      if (matchesLocal.isEmpty()) {
        _uiState.update {
          it.copy(
            actionFeedback = "No matching invoice found in your verified account records.",
          )
        }
      }
      return
    }
    _uiState.update { it.copy(isSearchingInvoice = true, errorMessage = null, actionFeedback = null) }
    viewModelScope.launch(safeHandler) {
      repository
        .findOwnInvoiceByNumber(cleanQuery, session)
        .onSuccess { match ->
          if (match != null) {
            _uiState.update { state ->
              val updatedBills =
                if (state.bills.any { it.id == match.id }) state.bills
                else listOf(match) + state.bills
              state.copy(
                isSearchingInvoice = false,
                bills = updatedBills,
                actionFeedback = "Verified invoice ${match.displayInvoiceNo} (UTR: ${match.displayUtr}).",
              )
            }
          } else {
            _uiState.update {
              it.copy(
                isSearchingInvoice = false,
                actionFeedback = "No invoice matching \"$cleanQuery\" was found in your account.",
              )
            }
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isSearchingInvoice = false,
              errorMessage = error.localizedMessage ?: "Unable to search invoices right now.",
            )
          }
        }
    }
  }

  fun downloadPdfToDownloadsFolder(context: Context, payment: PaymentRecord) {
    _uiState.update { it.copy(generatingBillId = payment.id, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          logBillDownload(payment)
          val safeId =
            payment.displayReceiptId
              .replace(Regex("[^a-zA-Z0-9_-]"), "_")
              .ifBlank { "payment" }
          val fileName = "OneClick_Invoice_$safeId.pdf"
          val saved =
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
              PdfReceiptGenerator.savePdfToDownloads(context, file, fileName)
            }
          val feedback =
            if (saved != null) "✅ Saved to Downloads: $fileName"
            else "Failed to save PDF to Downloads folder."
          android.widget.Toast.makeText(
            context,
            if (saved != null) "✅ Saved to Downloads" else feedback,
            if (saved != null) android.widget.Toast.LENGTH_LONG else android.widget.Toast.LENGTH_SHORT,
          ).show()
          _uiState.update { it.copy(generatingBillId = null, actionFeedback = feedback) }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              generatingBillId = null,
              actionFeedback = error.message ?: "Failed to generate PDF bill.",
            )
          }
        }
    }
  }

  fun recordVerifiedPayment(payment: PaymentRecord) {
    _uiState.update { state ->
      val deduped = state.bills.filterNot { it.id == payment.id || (payment.txnId.isNotBlank() && it.txnId == payment.txnId) }
      state.copy(
        isLoading = false,
        bills = listOf(payment) + deduped,
        errorMessage = null,
        actionFeedback = "Payment verified! UTR: ${payment.displayUtr}",
      )
    }
  }

  fun recordVerifiedPaymentAndOpenPdf(context: Context, payment: PaymentRecord) {
    recordVerifiedPayment(payment)
    openBillPdf(context, payment)
  }

  fun resetFeedback() {
    _uiState.update { it.copy(actionFeedback = null) }
  }

  private fun logBillDownload(payment: PaymentRecord) {
    logTracker?.logAction(
      intent = "Viewed / Downloaded Bill PDF",
      screenName = "View Bill",
      typedText = payment.displayReceiptId,
      selectedPlan = payment.planName.ifBlank { null },
      userIdOverride = payment.userId.ifBlank { null },
      customerNameOverride = payment.customerName.ifBlank { null },
      mobileOverride = payment.mobile.ifBlank { null },
    )
    val repo = activityRepository ?: return
    viewModelScope.launch {
      repo.logActivity(
        type = ActivityAndServiceRepository.TYPE_BILL_PDF_DOWNLOAD,
        customerName = payment.customerName,
        userId = payment.userId,
        mobile = payment.mobile,
        details = "Bill PDF ${payment.displayReceiptId} (${payment.displayAmountFormatted})",
        status = "Completed",
      )
    }
  }
}
