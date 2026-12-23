package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.PaymentRecord
import com.example.ui.receipt.ReceiptUiState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReceiptScreen(
  session: VerifiedCustomerSession,
  uiState: ReceiptUiState,
  onBackClick: () -> Unit,
  onPrintClick: (Activity, PaymentRecord) -> Unit,
  onDownloadPdfClick: (Context, PaymentRecord) -> Unit,
  onShareClick: (Context, PaymentRecord) -> Unit,
  onOpenPdfClick: (Context, PaymentRecord) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

  val accountLabel =
    buildString {
      if (session.channel == OtpChannel.EMAIL) append(session.identifier)
      else append("+91 ${session.identifier}")
      if (!session.customerId.isNullOrBlank()) {
        append(" • ID: ${session.customerId}")
      }
    }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  colorScheme.primary.copy(alpha = 0.08f),
                  colorScheme.background,
                  colorScheme.background,
                )
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("receipt_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.receipt_screen_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.receipt_screen_subtitle),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // Verified logged-in customer pill (no random public lookup anywhere)
          item {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = VerificationSuccessEmerald.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().testTag("verified_bill_account_banner"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.VerifiedUser,
                  contentDescription = null,
                  tint = VerificationSuccessEmerald,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = accountLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "Verified via ${session.channel.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = VerificationSuccessEmerald,
                  )
                }
              }
            }
          }

          if (uiState.errorMessage != null) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = VerificationErrorRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = VerificationErrorRed,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                  )
                }
              }
            }
          }

          if (uiState.actionFeedback != null) {
            item {
              Text(
                text = uiState.actionFeedback,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.secondary,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
            }
          }

          if (uiState.isLoading) {
            item {
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(color = colorScheme.primary)
              }
            }
          } else if (uiState.currentBill == null) {
            item {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth().testTag("bills_empty_state"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp),
                  )
                  Text(
                    text = stringResource(id = R.string.bills_empty_title),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = stringResource(id = R.string.bills_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          } else {
            val currentBill = uiState.currentBill
            if (currentBill != null) {
            item {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ReceiptLong,
                  contentDescription = null,
                  tint = colorScheme.secondary,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = stringResource(id = R.string.bills_current_heading),
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onBackground,
                )
              }
            }

            item {
              BillCard(
                payment = currentBill,
                isLatest = true,
                dateFormatter = dateFormatter,
                isGenerating = uiState.generatingBillId == currentBill.id,
                anyGenerating = uiState.generatingBillId != null,
                onDownloadPdfClick = { onDownloadPdfClick(context, currentBill) },
                onPrintClick = { context.findActivity()?.let { activity -> onPrintClick(activity, currentBill) } },
                onShareClick = { onShareClick(context, currentBill) },
                onOpenPdfClick = { onOpenPdfClick(context, currentBill) },
              )
            }

            if (uiState.previousBills.isNotEmpty()) {
              item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = stringResource(id = R.string.bills_previous_heading),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onBackground,
                  )
                }
              }

              items(
                items = uiState.previousBills,
                key = { it.id.ifBlank { it.displayReceiptId } },
                ) { pastBill ->
                  BillCard(
                    payment = pastBill,
                    isLatest = false,
                    dateFormatter = dateFormatter,
                    isGenerating = uiState.generatingBillId == pastBill.id,
                    anyGenerating = uiState.generatingBillId != null,
                    onDownloadPdfClick = { onDownloadPdfClick(context, pastBill) },
                    onPrintClick = { context.findActivity()?.let { activity -> onPrintClick(activity, pastBill) } },
                    onShareClick = { onShareClick(context, pastBill) },
                    onOpenPdfClick = { onOpenPdfClick(context, pastBill) },
                  )
                }
              }
            }
          }

          item { Spacer(modifier = Modifier.height(12.dp)) }
        }
      }
    }
  }
}

@Composable
private fun BillCard(
  payment: PaymentRecord,
  isLatest: Boolean,
  dateFormatter: SimpleDateFormat,
  isGenerating: Boolean,
  anyGenerating: Boolean,
  onDownloadPdfClick: () -> Unit,
  onPrintClick: () -> Unit,
  onShareClick: () -> Unit,
  onOpenPdfClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val borderColor = if (isLatest) colorScheme.secondary.copy(alpha = 0.7f) else colorScheme.outline
  val dateText =
    remember(payment.paidAt) {
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "—"
    }
  val statusText = payment.displayStatusLabel
  val isPending = payment.isPendingStatus
  val statusColor = if (isPending) colorScheme.secondary else VerificationSuccessEmerald

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(if (isLatest) 1.5.dp else 1.dp, borderColor),
    modifier =
      Modifier.fillMaxWidth()
        .testTag(if (isLatest) "current_bill_card" else "past_bill_card_${payment.displayReceiptId}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color =
              if (isLatest) colorScheme.secondary.copy(alpha = 0.16f)
              else colorScheme.primaryContainer,
          ) {
            Text(
              text = if (isLatest) "CURRENT BILL" else "PAST BILL",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = if (isLatest) colorScheme.secondary else colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }

          if (payment.isExtraBill) {
            Surface(
              shape = RoundedCornerShape(50),
              color = colorScheme.primary.copy(alpha = 0.18f),
            ) {
              Text(
                text = "EXTRA BILL",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              )
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(50),
          color = statusColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = statusColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BillDetailRow(
          label = stringResource(id = R.string.bills_receipt_id_label),
          value = payment.displayReceiptId.ifBlank { "—" },
          monospace = true,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = stringResource(id = R.string.bills_billing_date_label),
          value = dateText,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = if (payment.isExtraBill) "Item / Charge" else stringResource(id = R.string.bills_plan_label),
          value = payment.displayItemDescription,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = "Validity",
          value = payment.displayValidity,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = "Payment Mode",
          value = payment.displayPaymentMode,
        )
        if (payment.address.isNotBlank()) {
          HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
          BillDetailRow(
            label = "Address",
            value = payment.address,
          )
        }
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = stringResource(id = R.string.bills_amount_paid_label),
          value = payment.displayAmountFormatted,
          valueColor = if (isLatest) colorScheme.secondary else colorScheme.primary,
          emphasize = true,
        )
      }

      // Side-by-side ⬇️ Download PDF and 🖨️ Print Invoice buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onDownloadPdfClick,
          enabled = !anyGenerating,
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
            ),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("download_pdf_button"),
        ) {
          if (isGenerating) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.size(6.dp))
          }
          Text(
            text = "⬇️ Download PDF",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Button(
          onClick = onPrintClick,
          enabled = !anyGenerating,
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = if (isLatest) colorScheme.secondary else colorScheme.primaryContainer,
              contentColor = if (isLatest) colorScheme.onSecondary else colorScheme.onPrimaryContainer,
            ),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("print_invoice_button"),
        ) {
          Text(
            text = "🖨️ Print Invoice",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
      ) {
        OutlinedIconButton(
          onClick = onShareClick,
          enabled = !anyGenerating,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.size(40.dp).testTag("share_bill_pdf_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Share,
            contentDescription = stringResource(id = R.string.bills_share_pdf_description),
            tint = colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
        }
        Spacer(modifier = Modifier.size(8.dp))
        OutlinedIconButton(
          onClick = onOpenPdfClick,
          enabled = !anyGenerating,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.size(40.dp).testTag("open_bill_pdf_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.OpenInNew,
            contentDescription = stringResource(id = R.string.bills_open_pdf_description),
            tint = colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun BillDetailRow(
  label: String,
  value: String,
  monospace: Boolean = false,
  emphasize: Boolean = false,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.45f),
    )
    Text(
      text = value,
      style =
        when {
          emphasize -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
          monospace -> MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
          else -> MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
        },
      color = valueColor,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.55f),
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
