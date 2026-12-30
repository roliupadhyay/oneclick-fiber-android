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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.TestPaymentCleanup
import com.example.payment.ReceiptAlertClient
import com.example.ui.components.OneClickBackButton
import com.example.ui.receipt.ReceiptUiState
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.ui.tracker.InstallationTrackerUiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReceiptScreen(
  session: VerifiedCustomerSession?,
  uiState: ReceiptUiState,
  onBackClick: () -> Unit,
  onPrintClick: (Activity, PaymentRecord) -> Unit,
  onDownloadPdfClick: (Context, PaymentRecord) -> Unit,
  onShareClick: (Context, PaymentRecord) -> Unit,
  onOpenPdfClick: (Context, PaymentRecord) -> Unit,
  onWhatsAppReceiptClick: (Context, PaymentRecord) -> Unit = { ctx, bill ->
    ReceiptAlertClient.openWhatsAppReceipt(ctx, bill)
  },
  selectedSubTab: Int = 0,
  onSubTabSelected: (Int) -> Unit = {},
  onLookupQueryChange: (String) -> Unit = {},
  onLookupBillsClick: () -> Unit = {},
  onClearLookupClick: () -> Unit = {},
  onInvoiceSearchQueryChange: (String) -> Unit = {},
  onInvoiceSearchSubmit: () -> Unit = {},
  onLoginClick: () -> Unit = {},
  trackerUiState: InstallationTrackerUiState = InstallationTrackerUiState(),
  onTrackerQueryChange: (String) -> Unit = {},
  onTrackerSearchClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

  val accountLabel =
    session?.let { s ->
      buildString {
        if (s.channel == OtpChannel.EMAIL) append(s.identifier)
        else append("+91 ${s.identifier}")
        if (!s.customerId.isNullOrBlank()) {
          append(" • ID: ${s.customerId}")
        }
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
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("receipt_back_button"),
          )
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

        // Top Toggle Pills: 🧾 My A4 Bills | 📍 Live Track ID
        Surface(
          shape = RoundedCornerShape(50),
          color = colorScheme.surfaceVariant.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            BillsTogglePill(
              label = stringResource(id = R.string.bills_tab_invoices),
              selected = selectedSubTab == 0,
              onClick = { onSubTabSelected(0) },
              modifier = Modifier.weight(1f).testTag("bills_tab_invoices"),
            )
            BillsTogglePill(
              label = stringResource(id = R.string.bills_tab_tracker),
              selected = selectedSubTab == 1,
              onClick = { onSubTabSelected(1) },
              modifier = Modifier.weight(1f).testTag("bills_tab_tracker"),
            )
          }
        }

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        if (selectedSubTab == 1) {
          // 📍 Live Track ID View
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            item(key = "tracker_search_card", contentType = "search_card") {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth().testTag("bills_tracker_search_card"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  OutlinedTextField(
                    value = trackerUiState.searchQuery,
                    onValueChange = onTrackerQueryChange,
                    label = { Text(stringResource(id = R.string.tracker_search_label)) },
                    placeholder = { Text(stringResource(id = R.string.tracker_search_hint)) },
                    singleLine = true,
                    isError = trackerUiState.errorMessage != null,
                    supportingText =
                      trackerUiState.errorMessage?.let { msg ->
                        { Text(msg, color = VerificationErrorRed) }
                      },
                    shape = MaterialTheme.shapes.medium,
                    colors =
                      OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colorScheme.primary,
                        unfocusedBorderColor = colorScheme.outline,
                        errorBorderColor = VerificationErrorRed,
                        focusedContainerColor = colorScheme.background,
                        unfocusedContainerColor = colorScheme.background,
                      ),
                    modifier = Modifier.fillMaxWidth().testTag("bills_tracker_input"),
                  )

                  Button(
                    onClick = onTrackerSearchClick,
                    enabled = !trackerUiState.isLoading,
                    shape = MaterialTheme.shapes.medium,
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary,
                      ),
                    modifier =
                      Modifier.fillMaxWidth().height(50.dp).testTag("bills_tracker_button"),
                  ) {
                    if (trackerUiState.isLoading) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.onPrimary,
                      )
                    } else {
                      Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                      text = stringResource(id = R.string.tracker_search_button),
                      style = MaterialTheme.typography.labelLarge,
                    )
                  }
                }
              }
            }

            when {
              trackerUiState.isLoading -> {
                item(key = "tracker_loading", contentType = "loading") {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    CircularProgressIndicator(color = colorScheme.primary)
                  }
                }
              }

              trackerUiState.unifiedItems.isEmpty() -> {
                item(key = "tracker_empty", contentType = "empty_state") {
                  Surface(
                    shape = MaterialTheme.shapes.large,
                    color = colorScheme.surface,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().testTag("bills_tracker_empty_card"),
                  ) {
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(24.dp),
                      horizontalAlignment = Alignment.CenterHorizontally,
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Router,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                      )
                      Text(
                        text =
                          if (trackerUiState.hasSearched) stringResource(id = R.string.tracker_empty_title)
                          else stringResource(id = R.string.bills_tab_tracker),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                      )
                      Text(
                        text =
                          if (trackerUiState.hasSearched) stringResource(id = R.string.tracker_empty_subtitle)
                          else stringResource(id = R.string.tracker_prompt_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                      )
                    }
                  }
                }
              }

              else -> {
                items(
                  items = trackerUiState.unifiedItems,
                  key = { it.uniqueKey },
                  contentType = { "tracked_item" },
                ) { trackedItem ->
                  TrackedRequestCard(item = trackedItem, dateFormatter = dateFormatter)
                }
              }
            }

            item(key = "tracker_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
          }
        } else {
          // 🧾 My A4 Bills View
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            if (session != null && accountLabel != null) {
              item(key = "bills_verified_banner", contentType = "banner") {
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
            } else if (!uiState.hasLookedUp) {
              item(key = "bills_guest_lookup", contentType = "lookup_card") {
                Surface(
                  shape = MaterialTheme.shapes.large,
                  color = colorScheme.surface,
                  border = BorderStroke(1.dp, colorScheme.outline),
                  modifier = Modifier.fillMaxWidth().testTag("bills_guest_lookup_card"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Text(
                      text = stringResource(id = R.string.bills_lookup_title),
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                    )
                    Text(
                      text = stringResource(id = R.string.bills_lookup_subtitle),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                      value = uiState.lookupQuery,
                      onValueChange = onLookupQueryChange,
                      label = { Text(stringResource(id = R.string.field_userid_or_mobile_hint)) },
                      placeholder = { Text(stringResource(id = R.string.field_userid_or_mobile_hint)) },
                      singleLine = true,
                      isError = uiState.errorMessage != null,
                      shape = MaterialTheme.shapes.medium,
                      colors =
                        OutlinedTextFieldDefaults.colors(
                          focusedBorderColor = colorScheme.primary,
                          unfocusedBorderColor = colorScheme.outline,
                          errorBorderColor = VerificationErrorRed,
                          focusedContainerColor = colorScheme.background,
                          unfocusedContainerColor = colorScheme.background,
                        ),
                      modifier = Modifier.fillMaxWidth().testTag("bills_lookup_input"),
                    )
                    Button(
                      onClick = onLookupBillsClick,
                      enabled = !uiState.isLoading,
                      shape = MaterialTheme.shapes.medium,
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bills_lookup_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.size(8.dp))
                      Text(stringResource(id = R.string.bills_lookup_button))
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      HorizontalDivider(modifier = Modifier.weight(1f), color = colorScheme.outline)
                      Text(
                        text = stringResource(id = R.string.bills_lookup_or),
                        style = MaterialTheme.typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                      )
                      HorizontalDivider(modifier = Modifier.weight(1f), color = colorScheme.outline)
                    }
                    OutlinedButton(
                      onClick = onLoginClick,
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.dp, colorScheme.primary),
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bills_login_otp_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.size(8.dp))
                      Text(stringResource(id = R.string.bills_lookup_otp_button))
                    }
                  }
                }
              }
            } else {
              item(key = "bills_active_lookup_banner", contentType = "banner") {
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                  border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                  modifier = Modifier.fillMaxWidth().testTag("bills_lookup_active_banner"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text =
                        stringResource(
                          id = R.string.bills_lookup_active_label,
                          uiState.lookedUpLabel.orEmpty(),
                        ),
                      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                      color = colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    TextButton(
                      onClick = onClearLookupClick,
                      modifier = Modifier.testTag("bills_lookup_change_button"),
                    ) {
                      Text(stringResource(id = R.string.bills_lookup_change))
                    }
                  }
                }
              }
            }

            if (session != null || uiState.hasLookedUp) {
              item(key = "bills_invoice_search", contentType = "search_field") {
                OutlinedTextField(
                  value = uiState.invoiceSearchQuery,
                  onValueChange = onInvoiceSearchQueryChange,
                  label = { Text("Search Your Invoice No. / UTR") },
                  placeholder = { Text("OCF-INV-YYYYMMDD-XXXXXX") },
                  singleLine = true,
                  trailingIcon = {
                    if (uiState.isSearchingInvoice) {
                      CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                      )
                    } else {
                      IconButton(
                        onClick = onInvoiceSearchSubmit,
                        modifier = Modifier.testTag("invoice_search_button"),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Search,
                          contentDescription = "Search my invoices",
                          tint = colorScheme.primary,
                        )
                      }
                    }
                  },
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = colorScheme.primary,
                      unfocusedBorderColor = colorScheme.outline,
                      focusedContainerColor = colorScheme.surface,
                      unfocusedContainerColor = colorScheme.surface,
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("invoice_search_input"),
                )
              }
            }

            if (uiState.errorMessage != null) {
              item(key = "bills_error_banner", contentType = "banner") {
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
              item(key = "bills_feedback_banner", contentType = "feedback") {
                Text(
                  text = uiState.actionFeedback,
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.secondary,
                  modifier = Modifier.padding(horizontal = 4.dp),
                )
              }
            }

            if (uiState.isLoading) {
              item(key = "bills_loading", contentType = "loading") {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(color = colorScheme.primary)
                }
              }
            } else if (session != null || uiState.hasLookedUp) {
              val currentBill = uiState.currentBill
              if (currentBill == null) {
                item(key = "bills_empty_state", contentType = "empty_state") {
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
                item(key = "bills_current_heading", contentType = "heading") {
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

                item(
                  key = "bills_current_${currentBill.id.ifBlank { currentBill.displayReceiptId }}",
                  contentType = "bill_card",
                ) {
                  BillCard(
                    payment = currentBill,
                    isLatest = true,
                    dateFormatter = dateFormatter,
                    isGenerating = uiState.generatingBillId == currentBill.id,
                    anyGenerating = uiState.generatingBillId != null,
                    onDownloadPdfClick = { onDownloadPdfClick(context, currentBill) },
                    onPrintClick = {
                      context.findActivity()?.let { activity -> onPrintClick(activity, currentBill) }
                    },
                    onShareClick = { onShareClick(context, currentBill) },
                    onOpenPdfClick = { onOpenPdfClick(context, currentBill) },
                    onWhatsAppReceiptClick = { onWhatsAppReceiptClick(context, currentBill) },
                  )
                }

                if (uiState.previousBills.isNotEmpty()) {
                  item(key = "bills_previous_heading", contentType = "heading") {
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

                  itemsIndexed(
                    items = uiState.previousBills,
                    key = { index, bill ->
                      bill.id.takeIf(String::isNotBlank) ?: "${bill.displayReceiptId}_$index"
                    },
                    contentType = { _, _ -> "bill_card" },
                  ) { _, pastBill ->
                    BillCard(
                      payment = pastBill,
                      isLatest = false,
                      dateFormatter = dateFormatter,
                      isGenerating = uiState.generatingBillId == pastBill.id,
                      anyGenerating = uiState.generatingBillId != null,
                      onDownloadPdfClick = { onDownloadPdfClick(context, pastBill) },
                      onPrintClick = {
                        context.findActivity()?.let { activity -> onPrintClick(activity, pastBill) }
                      },
                      onShareClick = { onShareClick(context, pastBill) },
                      onOpenPdfClick = { onOpenPdfClick(context, pastBill) },
                      onWhatsAppReceiptClick = { onWhatsAppReceiptClick(context, pastBill) },
                    )
                  }
                }
              }
            }

            item(key = "bills_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
          }
        }
      }
    }
  }
}

@Composable
private fun BillsTogglePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(50),
    color = if (selected) colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge.copy(
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        ),
        color = if (selected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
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
  onWhatsAppReceiptClick: () -> Unit = {},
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
        .clickable(enabled = !anyGenerating, onClick = onOpenPdfClick)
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
                text = "ADD-ON BILL",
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

      if (payment.isStrictTestTransaction) {
        Surface(
          shape = RoundedCornerShape(50),
          color = GoldAmber.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
          modifier = Modifier.testTag("test_payment_auto_delete_badge"),
        ) {
          Text(
            text = TestPaymentCleanup.AUTO_DELETE_BADGE_LABEL,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = androidx.compose.ui.graphics.Color(0xFFB45309),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            maxLines = 1,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BillDetailRow(
          label = stringResource(id = R.string.bills_invoice_no_label),
          value = payment.displayInvoiceNo,
          monospace = true,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = "Track ID",
          value = payment.displayTrackId,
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
          label = stringResource(id = R.string.bills_gateway_label),
          value = payment.displayPaymentMode,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = "Bank UTR Number",
          value = payment.displayUtr,
          monospace = true,
          valueColor = colorScheme.primary,
        )
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
        BillDetailRow(
          label = stringResource(id = R.string.bills_amount_paid_label),
          value = payment.displayAmountFormatted,
          valueColor = if (isLatest) colorScheme.secondary else colorScheme.primary,
          emphasize = true,
        )
      }

      // Primary action: Open full A4 Corporate Invoice Preview Screen first
      Button(
        onClick = onOpenPdfClick,
        enabled = !anyGenerating,
        shape = MaterialTheme.shapes.medium,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
          ),
        modifier =
          Modifier.fillMaxWidth()
            .height(48.dp)
            .testTag("open_bill_pdf_button"),
      ) {
        if (isGenerating) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.size(8.dp))
        } else {
          Icon(
            imageVector = Icons.Rounded.ReceiptLong,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
        }
        Text(
          text = "View Full A4 Invoice",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Secondary side-by-side Save PDF & Share PDF buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onDownloadPdfClick,
          enabled = !anyGenerating,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.6f)),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("download_pdf_button"),
        ) {
          Text(
            text = "⬇️ Save PDF",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = onShareClick,
          enabled = !anyGenerating,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.6f)),
          modifier =
            Modifier.weight(1f)
              .height(48.dp)
              .testTag("share_bill_pdf_button"),
        ) {
          Text(
            text = "📤 Share PDF",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedIconButton(
          onClick = onPrintClick,
          enabled = !anyGenerating,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.testTag("print_invoice_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Print,
            contentDescription = "Print A4 Invoice",
            tint = colorScheme.onSurface,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      if (!isPending) {
        OutlinedButton(
          onClick = onWhatsAppReceiptClick,
          enabled = !anyGenerating,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, VerificationSuccessEmerald.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = VerificationSuccessEmerald),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("whatsapp_receipt_button"),
        ) {
          Text(
            text = "📲 WhatsApp Receipt",
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
