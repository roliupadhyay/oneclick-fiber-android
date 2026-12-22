package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FiberPlan
import com.example.data.OneClickLinks
import com.example.data.PlanDuration
import com.example.ui.plans.FiberPlansUiState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun FiberPlansScreen(
  uiState: FiberPlansUiState,
  onBackClick: () -> Unit,
  onDurationSelected: (PlanDuration) -> Unit,
  onSubscriberIdentifierChange: (String) -> Unit,
  onPayPlanClick: (FiberPlan) -> Unit,
  onOpenReceiptLookup: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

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
      Column(
        modifier = Modifier.widthIn(max = 600.dp).fillMaxSize(),
      ) {
        // Top App Bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("plans_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                stringResource(
                  id = if (uiState.isRenewalMode) R.string.renew_screen_title else R.string.plans_screen_title
                ),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.plans_tax_banner),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Optional/Required User ID or Registered Mobile input for Renew Plan flow
          item {
            Surface(
              shape = MaterialTheme.shapes.large,
              color = colorScheme.surface,
              border =
                BorderStroke(
                  1.dp,
                  if (uiState.isRenewalMode) colorScheme.secondary.copy(alpha = 0.55f)
                  else colorScheme.outline,
                ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector =
                      if (uiState.isRenewalMode) Icons.Rounded.Bolt else Icons.Rounded.PersonOutline,
                    contentDescription = null,
                    tint = if (uiState.isRenewalMode) colorScheme.secondary else colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text =
                      stringResource(
                        id =
                          if (uiState.isRenewalMode) R.string.renew_identifier_title
                          else R.string.plans_identifier_optional_title
                      ),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                  )
                }

                OutlinedTextField(
                  value = uiState.subscriberIdentifier,
                  onValueChange = onSubscriberIdentifierChange,
                  label = { Text(stringResource(id = R.string.field_userid_or_mobile)) },
                  placeholder = { Text(stringResource(id = R.string.field_userid_or_mobile_hint)) },
                  singleLine = true,
                  isError = uiState.identifierError != null,
                  supportingText =
                    uiState.identifierError?.let { err -> { Text(err) } },
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = colorScheme.primary,
                      unfocusedBorderColor = colorScheme.outline,
                      errorBorderColor = VerificationErrorRed,
                      focusedContainerColor = colorScheme.background,
                      unfocusedContainerColor = colorScheme.background,
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("plan_subscriber_input"),
                )
              }
            }
          }

          // Duration selector chips (30, 180, 365, 730 Days)
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = stringResource(id = R.string.plans_duration_heading),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PlanDuration.entries.forEach { duration ->
                  val selected = duration == uiState.selectedDuration
                  FilterChip(
                    selected = selected,
                    onClick = { onDurationSelected(duration) },
                    label = {
                      Text(
                        text =
                          if (duration.badge != null) "${duration.label} • ${duration.badge}"
                          else duration.label,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                      )
                    },
                    shape = RoundedCornerShape(50),
                    colors =
                      FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.primaryContainer,
                        selectedLabelColor = colorScheme.primary,
                        containerColor = colorScheme.surface,
                        labelColor = colorScheme.onSurfaceVariant,
                      ),
                    border =
                      FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colorScheme.outline,
                        selectedBorderColor = colorScheme.primary,
                      ),
                    modifier = Modifier.height(48.dp).testTag("duration_chip_${duration.days}"),
                  )
                }
              }
            }
          }

          // PayU launch status or error banners
          if (uiState.checkoutMessage != null) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("plan_checkout_success_banner"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.CheckCircle,
                      contentDescription = null,
                      tint = VerificationSuccessEmerald,
                      modifier = Modifier.size(20.dp),
                    )
                    Text(
                      text = uiState.checkoutMessage,
                      style = MaterialTheme.typography.bodyMedium,
                      color = colorScheme.onSurface,
                    )
                  }
                  OutlinedButton(
                    onClick = { onOpenReceiptLookup(uiState.lastTxnId) },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, VerificationSuccessEmerald),
                    colors =
                      ButtonDefaults.outlinedButtonColors(
                        contentColor = VerificationSuccessEmerald
                      ),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("plan_view_receipt_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.ReceiptLong,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(id = R.string.receipt_cta_button))
                  }
                }
              }
            }
          }

          if (uiState.checkoutError != null) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = VerificationErrorRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("plan_checkout_error_banner"),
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
                    text = uiState.checkoutError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                  )
                }
              }
            }
          }

          // Fiber Plan Tariff Cards
          items(items = uiState.plans, key = { it.id }) { plan ->
            FiberPlanCard(
              plan = plan,
              isPaying = uiState.payingPlanId == plan.id,
              isAnyPaying = uiState.payingPlanId != null,
              onSelectAndPay = { onPayPlanClick(plan) },
              onAskWhatsAppRate = {
                val msg =
                  "Hello OneClick Internet Support, please share the exact ${plan.speedMbps} Mbps (${plan.durationDays} Days) Fiber plan price."
                val uri =
                  Uri.parse(
                    "https://wa.me/${OneClickLinks.SUPPORT_WHATSAPP_NUMBER}?text=${Uri.encode(msg)}"
                  )
                try {
                  context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: ActivityNotFoundException) {
                  // Ignore safely if no handler is available
                }
              },
            )
          }

          item {
            Spacer(modifier = Modifier.height(12.dp))
          }
        }
      }
    }
  }
}

@Composable
private fun FiberPlanCard(
  plan: FiberPlan,
  isPaying: Boolean,
  isAnyPaying: Boolean,
  onSelectAndPay: () -> Unit,
  onAskWhatsAppRate: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val borderColor =
    if (plan.isPopular && plan.hasPublishedPrice) colorScheme.secondary.copy(alpha = 0.7f)
    else colorScheme.outline

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(if (plan.isPopular) 1.5.dp else 1.dp, borderColor),
    modifier = Modifier.fillMaxWidth().testTag("plan_card_${plan.speedMbps}_${plan.durationDays}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "${plan.speedMbps} Mbps",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
              if (plan.isPopular && plan.hasPublishedPrice) {
                Surface(
                  shape = RoundedCornerShape(50),
                  color = colorScheme.secondary,
                ) {
                  Text(
                    text = stringResource(id = R.string.plan_popular_badge),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
            }
            Text(
              text = "${plan.durationDays} Days • ${plan.dataPolicy}",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        Column(horizontalAlignment = Alignment.End) {
          if (plan.hasPublishedPrice) {
            Text(
              text = "₹${plan.priceInr}",
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.secondary,
            )
            Text(
              text = stringResource(id = R.string.plan_no_extra_gst),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          } else {
            Text(
              text = stringResource(id = R.string.plan_rate_on_request),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        plan.highlights.forEach { bullet ->
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = bullet,
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (plan.hasPublishedPrice) {
        Button(
          onClick = onSelectAndPay,
          enabled = !isAnyPaying,
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .height(50.dp)
              .testTag("pay_plan_button_${plan.speedMbps}_${plan.durationDays}"),
        ) {
          if (isPaying) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = colorScheme.onSecondary,
            )
            Spacer(modifier = Modifier.size(8.dp))
          } else {
            Icon(
              imageVector = Icons.Rounded.Payment,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
          }
          Text(
            text = stringResource(id = R.string.plan_select_pay_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      } else {
        OutlinedButton(
          onClick = onAskWhatsAppRate,
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, VerificationSuccessEmerald.copy(alpha = 0.7f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = VerificationSuccessEmerald.copy(alpha = 0.1f),
              contentColor = VerificationSuccessEmerald,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .height(48.dp)
              .testTag("ask_rate_whatsapp_${plan.speedMbps}_${plan.durationDays}"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Chat,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.plan_ask_whatsapp_rate),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}
