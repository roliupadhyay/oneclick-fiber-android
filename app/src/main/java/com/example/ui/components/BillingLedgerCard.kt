package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.BillingLedgerRecord
import com.example.data.PaymentRecord
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.OnGoldAmber
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun BillingLedgerCard(
  ledgerRecords: List<BillingLedgerRecord>,
  isLoading: Boolean = false,
  loadError: String? = null,
  isOffline: Boolean = false,
  showEmptyState: Boolean = false,
  onRetryClick: () -> Unit = {},
  isSubmittingPayment: Boolean = false,
  paymentError: String? = null,
  onPayRemainingBalance: (ledgerId: String, amount: Double, utr: String, method: String) -> Unit,
  onViewInvoiceClick: (PaymentRecord) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (
    ledgerRecords.isEmpty() &&
      !isLoading &&
      loadError.isNullOrBlank() &&
      !isOffline &&
      !showEmptyState
  ) {
    return
  }

  var selectedRecordForPayment by remember { mutableStateOf<BillingLedgerRecord?>(null) }
  var utrInput by remember { mutableStateOf("") }
  var payAmountInput by remember { mutableStateOf("") }
  var localValidationError by remember { mutableStateOf<String?>(null) }

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
    tonalElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("billing_ledger_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.ReceiptLong,
              contentDescription = "Billing ledger icon",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Billing Ledger & Balance Due",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "Live pending balance, due dates & verified white PDF invoices",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (isOffline) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = GoldAmber.copy(alpha = 0.22f),
          border = BorderStroke(1.dp, OnGoldAmber.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("billing_ledger_offline_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.WifiOff,
              contentDescription = "Offline status",
              tint = OnGoldAmber,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "You are offline. Showing last synced billing info.",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = OnGoldAmber,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      if (isLoading && ledgerRecords.isEmpty()) {
        Row(
          modifier =
            Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("billing_ledger_loading"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "Syncing billing ledger…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else if (!loadError.isNullOrBlank() && ledgerRecords.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = VerificationErrorRed.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth().testTag("billing_ledger_error"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = "Billing ledger sync error",
                tint = VerificationErrorRed,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = loadError,
                style = MaterialTheme.typography.bodySmall,
                color = VerificationErrorRed,
              )
            }
            OutlinedButton(
              onClick = onRetryClick,
              modifier = Modifier.heightIn(min = 48.dp).testTag("billing_ledger_retry_button"),
              shape = RoundedCornerShape(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Retry loading billing ledger",
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Retry", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      } else if (ledgerRecords.isEmpty() && showEmptyState) {
        Text(
          text = "No pending balance or active ledger invoices yet.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier =
            Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("billing_ledger_empty"),
        )
      }

      ledgerRecords.forEach { record ->
        val badgeColor =
          when (record.displayStatus) {
            "PAID" -> VerificationSuccessEmerald
            "PENDING VERIFICATION" -> OnGoldAmber
            else -> VerificationErrorRed
          }
        val badgeBg =
          when (record.displayStatus) {
            "PAID" -> VerificationSuccessEmerald.copy(alpha = 0.15f)
            "PENDING VERIFICATION" -> GoldAmber.copy(alpha = 0.22f)
            else -> VerificationErrorRed.copy(alpha = 0.15f)
          }

        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("billing_ledger_item_${record.id}"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = record.displayInvoiceNo,
                style =
                  MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                  ),
                color = MaterialTheme.colorScheme.primary,
              )
              Surface(
                shape = RoundedCornerShape(50),
                color = badgeBg,
                modifier = Modifier.testTag("billing_ledger_status_${record.id}"),
              ) {
                Text(
                  text = record.displayStatus,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = badgeColor,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }

            Text(
              text = record.displayPlanWithBonus,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.testTag("billing_ledger_plan_${record.id}"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column {
                Text(
                  "Total:",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  record.displayTotalAmount,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                )
              }
              Column {
                Text(
                  "Paid:",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  record.displayPaidAmount,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                  color = VerificationSuccessEmerald,
                )
              }
              Column {
                Text(
                  "Balance Due:",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  record.displayBalanceDue,
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                  color =
                    if (record.hasBalanceDue) VerificationErrorRed
                    else VerificationSuccessEmerald,
                  modifier = Modifier.testTag("billing_ledger_balance_${record.id}"),
                )
              }
            }

            if (record.promiseDate.isNotBlank()) {
              Text(
                text = "Due Date: ${record.promiseDate}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onViewInvoiceClick(record.toPaymentRecord()) },
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("view_invoice_button_${record.id}"),
                shape = RoundedCornerShape(10.dp),
              ) {
                Icon(
                  Icons.Rounded.ReceiptLong,
                  contentDescription = "Preview PDF invoice",
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("View PDF", style = MaterialTheme.typography.labelMedium)
              }

              if (record.hasBalanceDue) {
                Button(
                  onClick = {
                    selectedRecordForPayment = record
                    payAmountInput = String.format(java.util.Locale.US, "%.2f", record.balanceDue)
                    utrInput = ""
                    localValidationError = null
                  },
                  modifier =
                    Modifier.weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("pay_balance_button_${record.id}"),
                  shape = RoundedCornerShape(10.dp),
                  colors =
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                  Icon(
                    Icons.Rounded.Payment,
                    contentDescription = "Pay remaining balance",
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    "Pay Balance",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  val activeRecord = selectedRecordForPayment
  if (activeRecord != null) {
    AlertDialog(
      onDismissRequest = {
        if (!isSubmittingPayment) {
          selectedRecordForPayment = null
          localValidationError = null
        }
      },
      title = { Text("Pay Remaining Balance") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Invoice: ${activeRecord.displayInvoiceNo}")
          Text(
            "Balance Due: ${activeRecord.displayBalanceDue}",
            fontWeight = FontWeight.Bold,
            color = VerificationErrorRed,
          )
          OutlinedTextField(
            value = payAmountInput,
            onValueChange = {
              payAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' }
              localValidationError = null
            },
            label = { Text("Payment Amount (₹)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("pay_amount_input"),
          )
          OutlinedTextField(
            value = utrInput,
            onValueChange = {
              utrInput = it.filter(Char::isDigit).take(12)
              localValidationError = null
            },
            label = { Text("12-Digit Bank UTR Number *") },
            placeholder = { Text("e.g. 421589632145") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("pay_utr_input"),
          )
          val displayError = localValidationError ?: paymentError
          if (!displayError.isNullOrBlank()) {
            Text(
              text = displayError,
              color = VerificationErrorRed,
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.testTag("pay_balance_error_text"),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val amt = payAmountInput.toDoubleOrNull() ?: 0.0
            val utrClean = utrInput.trim()
            when {
              amt <= 0.0 -> localValidationError = "Enter a valid payment amount greater than ₹0."
              utrClean.length != 12 || !utrClean.all(Char::isDigit) ->
                localValidationError = "UTR must be exactly 12 numeric digits."
              else -> {
                localValidationError = null
                onPayRemainingBalance(activeRecord.id, amt, utrClean, "UPI / Bank Transfer")
                selectedRecordForPayment = null
              }
            }
          },
          enabled = !isSubmittingPayment,
          modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_pay_balance_button"),
        ) {
          if (isSubmittingPayment) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Text("Submit UTR")
          }
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            selectedRecordForPayment = null
            localValidationError = null
          },
          modifier = Modifier.heightIn(min = 48.dp),
        ) {
          Text("Cancel")
        }
      },
    )
  }
}
