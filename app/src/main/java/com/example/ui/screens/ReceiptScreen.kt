package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.PaymentRecord
import com.example.ui.receipt.ReceiptUiState
import com.example.ui.theme.ReceiptHeaderNavy
import com.example.ui.theme.ReceiptInkDark
import com.example.ui.theme.ReceiptInkMuted
import com.example.ui.theme.ReceiptPaidBg
import com.example.ui.theme.ReceiptPaidInk
import com.example.ui.theme.ReceiptPaperBorder
import com.example.ui.theme.ReceiptPaperSubtle
import com.example.ui.theme.ReceiptPaperWhite
import com.example.ui.theme.VerificationErrorRed
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReceiptScreen(
  uiState: ReceiptUiState,
  onBackClick: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchSubmit: () -> Unit,
  onSelectPayment: (PaymentRecord) -> Unit,
  onPrintClick: (Activity) -> Unit,
  onShareClick: (Context) -> Unit,
  onOpenPdfClick: (Context) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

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
          // Search box
          item {
            Surface(
              shape = MaterialTheme.shapes.large,
              color = colorScheme.surface,
              border = BorderStroke(1.dp, colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                OutlinedTextField(
                  value = uiState.searchQuery,
                  onValueChange = onSearchQueryChange,
                  label = { Text(stringResource(id = R.string.receipt_search_label)) },
                  placeholder = { Text(stringResource(id = R.string.receipt_search_hint)) },
                  leadingIcon = {
                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                  },
                  singleLine = true,
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = colorScheme.primary,
                      unfocusedBorderColor = colorScheme.outline,
                      focusedContainerColor = colorScheme.background,
                      unfocusedContainerColor = colorScheme.background,
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("receipt_search_input"),
                )

                Button(
                  onClick = onSearchSubmit,
                  enabled = !uiState.isLoading,
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.primary,
                      contentColor = colorScheme.onPrimary,
                    ),
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("receipt_search_button"),
                ) {
                  if (uiState.isLoading) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Search,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                  }
                  Text(
                    text = stringResource(id = R.string.receipt_search_button),
                    style = MaterialTheme.typography.labelLarge,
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

          val selected = uiState.selectedPayment
          if (selected != null) {
            // White-background high-contrast receipt preview matching generated PDF
            item {
              WhitePaperReceiptPreview(
                payment = selected,
                dateFormatter = dateFormatter,
              )
            }

            // Print / Share / Open PDF actions
            item {
              Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Button(
                    onClick = {
                      context.findActivity()?.let { activity -> onPrintClick(activity) }
                    },
                    enabled = !uiState.isGeneratingPdf,
                    shape = MaterialTheme.shapes.medium,
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = colorScheme.secondary,
                        contentColor = colorScheme.onSecondary,
                      ),
                    modifier = Modifier.weight(1f).height(50.dp).testTag("receipt_print_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Print,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                      text = stringResource(id = R.string.receipt_print_button),
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }

                  OutlinedButton(
                    onClick = { onShareClick(context) },
                    enabled = !uiState.isGeneratingPdf,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.25.dp, colorScheme.primary),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                    modifier = Modifier.weight(1f).height(50.dp).testTag("receipt_share_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Share,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                      text = stringResource(id = R.string.receipt_share_button),
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                OutlinedButton(
                  onClick = { onOpenPdfClick(context) },
                  enabled = !uiState.isGeneratingPdf,
                  shape = MaterialTheme.shapes.medium,
                  border = BorderStroke(1.dp, colorScheme.outline),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("receipt_open_pdf_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(8.dp))
                  Text(stringResource(id = R.string.receipt_open_pdf_button))
                }
              }
            }

            if (uiState.results.size > 1) {
              item {
                Text(
                  text = stringResource(id = R.string.receipt_history_heading),
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                )
              }
              items(items = uiState.results, key = { it.id.ifBlank { it.displayReceiptId } }) { item ->
                val isSelected = item.id == selected.id
                Surface(
                  shape = MaterialTheme.shapes.medium,
                  color = if (isSelected) colorScheme.primaryContainer else colorScheme.surface,
                  border =
                    BorderStroke(
                      1.dp,
                      if (isSelected) colorScheme.primary else colorScheme.outline,
                    ),
                  modifier =
                    Modifier.fillMaxWidth()
                      .clickable { onSelectPayment(item) }
                      .testTag("receipt_history_row_${item.displayReceiptId}"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = item.displayPlanAndValidity,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        text = item.displayReceiptId,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colorScheme.onSurfaceVariant,
                      )
                    }
                    Text(
                      text = item.displayAmountFormatted,
                      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.secondary,
                    )
                  }
                }
              }
            }
          } else if (!uiState.isLoading) {
            item {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth().testTag("receipt_empty_state"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ReceiptLong,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(40.dp),
                  )
                  Text(
                    text = stringResource(id = R.string.receipt_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = stringResource(id = R.string.receipt_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun WhitePaperReceiptPreview(
  payment: PaymentRecord,
  dateFormatter: SimpleDateFormat,
) {
  val dateText =
    remember(payment.paidAt) {
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "Not recorded"
    }
  val statusText = payment.status.ifBlank { "VERIFIED" }.uppercase(Locale.getDefault())

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = ReceiptPaperWhite,
    border = BorderStroke(1.dp, ReceiptPaperBorder),
    shadowElevation = 6.dp,
    modifier = Modifier.fillMaxWidth().testTag("white_paper_receipt_preview"),
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = ReceiptHeaderNavy,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "ONECLICK INTERNET BROADBAND SERVICES",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = ReceiptPaperWhite,
          )
          Text(
            text = "Kalyan East • PIN 421306  |  +91 7208749934",
            style = MaterialTheme.typography.labelSmall,
            color = ReceiptPaperBorder,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "PAYMENT RECEIPT",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = ReceiptInkDark,
        )
        Surface(shape = RoundedCornerShape(50), color = ReceiptPaidBg) {
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = ReceiptPaidInk,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth(),
      ) {
        val rows =
          listOf(
            "Receipt / Txn ID" to payment.displayReceiptId.ifBlank { "—" },
            "Date" to dateText,
            "Customer Name" to payment.customerName.ifBlank { "—" },
            "User ID" to payment.userId.ifBlank { "—" },
            "Mobile" to if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—",
            "Plan & Validity" to payment.displayPlanAndValidity,
            "Payment Mode" to payment.paymentMode.ifBlank { "PayU / Online" },
            "Tax Note" to "Final Price • No Extra GST",
          )
        rows.forEachIndexed { idx, (label, value) ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .background(if (idx % 2 == 0) ReceiptPaperSubtle else ReceiptPaperWhite)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.bodySmall,
              color = ReceiptInkMuted,
              modifier = Modifier.weight(0.4f),
            )
            Text(
              text = value,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
              color = ReceiptInkDark,
              textAlign = TextAlign.End,
              modifier = Modifier.weight(0.6f),
            )
          }
          if (idx < rows.lastIndex) {
            HorizontalDivider(color = ReceiptPaperBorder.copy(alpha = 0.7f))
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = ReceiptPaperSubtle,
        border = BorderStroke(1.25.dp, ReceiptHeaderNavy),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "TOTAL PAID",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = ReceiptHeaderNavy,
            )
            Text(
              text = "No Extra GST",
              style = MaterialTheme.typography.labelSmall,
              color = ReceiptInkMuted,
            )
          }
          Text(
            text = payment.displayAmountFormatted,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = ReceiptHeaderNavy,
          )
        }
      }
    }
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
