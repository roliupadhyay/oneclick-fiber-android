package com.example.ui.receipt

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PaymentRecord
import com.example.data.PlansAndPaymentsRepository
import com.example.receipt.PdfReceiptGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReceiptUiState(
  val searchQuery: String = "",
  val isLoading: Boolean = false,
  val hasSearched: Boolean = false,
  val results: List<PaymentRecord> = emptyList(),
  val selectedPayment: PaymentRecord? = null,
  val errorMessage: String? = null,
  val isGeneratingPdf: Boolean = false,
  val actionFeedback: String? = null,
)

class ReceiptViewModel(
  private val repository: PlansAndPaymentsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ReceiptUiState())
  val uiState: StateFlow<ReceiptUiState> = _uiState.asStateFlow()

  fun onSearchQueryChange(value: String) {
    _uiState.update { it.copy(searchQuery = value.take(64), errorMessage = null) }
  }

  fun search(prefillQuery: String? = null) {
    val query = (prefillQuery ?: _uiState.value.searchQuery).trim()
    if (prefillQuery != null) {
      _uiState.update { it.copy(searchQuery = query) }
    }
    if (query.isBlank()) {
      _uiState.update {
        it.copy(
          errorMessage = "Enter your User ID, 10-digit mobile number, or Transaction ID.",
          hasSearched = false,
        )
      }
      return
    }

    _uiState.update {
      it.copy(
        isLoading = true,
        errorMessage = null,
        actionFeedback = null,
      )
    }

    viewModelScope.launch {
      val result = repository.searchPayments(query)
      result
        .onSuccess { records ->
          _uiState.update {
            it.copy(
              isLoading = false,
              hasSearched = true,
              results = records,
              selectedPayment = records.firstOrNull(),
              errorMessage = null,
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isLoading = false,
              hasSearched = true,
              results = emptyList(),
              selectedPayment = null,
              errorMessage =
                error.message?.takeIf(String::isNotBlank)
                  ?: "Could not fetch payment records from Firestore.",
            )
          }
        }
    }
  }

  fun selectPayment(payment: PaymentRecord) {
    _uiState.update { it.copy(selectedPayment = payment, actionFeedback = null) }
  }

  fun printSelectedReceipt(activity: Activity) {
    val payment = _uiState.value.selectedPayment ?: return
    _uiState.update { it.copy(isGeneratingPdf = true, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(activity, payment)
        .onSuccess { file ->
          _uiState.update { it.copy(isGeneratingPdf = false) }
          PdfReceiptGenerator.printReceipt(
            activity = activity,
            pdfFile = file,
            jobName = "OneClick_Receipt_${payment.displayReceiptId}",
          )
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isGeneratingPdf = false,
              actionFeedback = error.message ?: "Failed to generate PDF receipt.",
            )
          }
        }
    }
  }

  fun shareSelectedReceipt(context: Context) {
    val payment = _uiState.value.selectedPayment ?: return
    _uiState.update { it.copy(isGeneratingPdf = true, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          val shared =
            PdfReceiptGenerator.sharePdf(
              context = context,
              pdfFile = file,
              title = "OneClick Fiber Receipt - ${payment.displayReceiptId}",
            )
          _uiState.update {
            it.copy(
              isGeneratingPdf = false,
              actionFeedback = if (shared) null else "No app available to share PDF files.",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isGeneratingPdf = false,
              actionFeedback = error.message ?: "Failed to generate PDF receipt.",
            )
          }
        }
    }
  }

  fun openSelectedReceiptPdf(context: Context) {
    val payment = _uiState.value.selectedPayment ?: return
    _uiState.update { it.copy(isGeneratingPdf = true, actionFeedback = null) }
    viewModelScope.launch {
      PdfReceiptGenerator.generateReceiptPdf(context, payment)
        .onSuccess { file ->
          val opened = PdfReceiptGenerator.viewPdf(context, file)
          _uiState.update {
            it.copy(
              isGeneratingPdf = false,
              actionFeedback =
                if (opened) null else "No PDF viewer installed. Use Print or Share / Save PDF.",
            )
          }
        }
        .onFailure { error ->
          _uiState.update {
            it.copy(
              isGeneratingPdf = false,
              actionFeedback = error.message ?: "Failed to generate PDF receipt.",
            )
          }
        }
    }
  }

  fun resetFeedback() {
    _uiState.update { it.copy(actionFeedback = null) }
  }
}
