package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FiberPlan
import com.example.data.FiberPlanCatalog
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.data.PlanDuration
import com.example.data.PlanRateOption
import com.example.payment.PaymentGateway
import com.example.ui.components.AnimatedVerificationEmblem
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.plans.FiberPlansUiState
import com.example.ui.plans.LockedPlanSelection
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FiberPlansScreen(
  uiState: FiberPlansUiState,
  onBackClick: () -> Unit,
  onTabSelected: (Int) -> Unit,
  onDurationSelected: (PlanDuration) -> Unit,
  onIptvCategorySelected: (String) -> Unit,
  onLockFiberPlan: (FiberPlan, PlanDuration) -> Unit,
  onLockIptvPlan: (IptvPlan) -> Unit,
  onUnlockPlan: () -> Unit,
  onIdentifierInputChange: (String) -> Unit,
  onVerifyDetails: () -> Unit,
  onPayNowClick: () -> Unit,
  onOpenInvoicePdf: (android.content.Context) -> Unit,
  onBookConnectionWithPlan: (Int, PlanDuration) -> Unit,
  onOpenReceiptLookup: (String?) -> Unit,
  onGatewaySelected: (PaymentGateway) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val durations = PlanDuration.entries.toTypedArray()
  val selectedCardDurations = remember { mutableStateMapOf<String, PlanDuration>() }

  val fiberPlans = remember(uiState.plans) {
    if (uiState.plans.isNotEmpty()) uiState.plans else FiberPlanCatalog.getCompletePlans()
  }
  val iptvPlans = remember(uiState.iptvPlans) {
    if (uiState.iptvPlans.isNotEmpty()) uiState.iptvPlans else IptvPlanCatalog.plans
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              RoyalBluePrimary.copy(alpha = 0.08f),
              colorScheme.background,
              colorScheme.background,
            )
          )
        )
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.widthIn(max = 680.dp).fillMaxSize(),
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
              text = stringResource(
                id = if (uiState.isRenewalMode) R.string.renew_screen_title else R.string.plans_screen_title
              ),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = if (uiState.lockedPlan != null) "Locked Plan Checkout • ₹${uiState.lockedPlan.amountInr}" else "Only Internet Fiber & Standalone One IPTV Packs",
              style = MaterialTheme.typography.labelSmall,
              color = RoyalBluePrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        // Plans Screen — Strictly 2 Dedicated Category Tabs (Only Internet Plans | One IPTV & OTT)
        TabRow(
          selectedTabIndex = uiState.selectedTab.coerceIn(0, 1),
          containerColor = colorScheme.surface,
          contentColor = RoyalBluePrimary,
          modifier = Modifier.fillMaxWidth().testTag("plans_category_tab_row"),
        ) {
          Tab(
            selected = uiState.selectedTab == 0,
            onClick = { onTabSelected(0) },
            text = {
              Text(
                text = "Only Internet Plans",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (uiState.selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("tab_only_internet"),
          )
          Tab(
            selected = uiState.selectedTab == 1,
            onClick = { onTabSelected(1) },
            text = {
              Text(
                text = "One IPTV & OTT",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (uiState.selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            },
            modifier = Modifier.testTag("tab_iptv_ott"),
          )
        }

        if (uiState.selectedTab == 0 && uiState.lockedPlan == null) {
          ScrollableTabRow(
            selectedTabIndex = durations.indexOf(uiState.selectedDuration).coerceAtLeast(0),
            edgePadding = 16.dp,
            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            durations.forEach { duration ->
              val isSelected = uiState.selectedDuration == duration
              Tab(
                selected = isSelected,
                onClick = {
                  onDurationSelected(duration)
                  fiberPlans.forEach { p -> selectedCardDurations[p.id] = duration }
                },
                text = {
                  Text(
                    text = duration.label,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                  )
                },
              )
            }
          }
        } else if (uiState.selectedTab == 1 && uiState.lockedPlan == null) {
          val selectedIdx = IptvPlanCatalog.categories.indexOf(uiState.selectedIptvCategory).coerceAtLeast(0)
          ScrollableTabRow(
            selectedTabIndex = selectedIdx,
            edgePadding = 16.dp,
            containerColor = colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            IptvPlanCatalog.categories.forEach { category ->
              val isSelected = uiState.selectedIptvCategory == category
              Tab(
                selected = isSelected,
                onClick = { onIptvCategorySelected(category) },
                text = {
                  Text(
                    text = category,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                  )
                },
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          // Strict Single-Plan Lock & Verification Flow
          if (uiState.lockedPlan != null) {
            item {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(2.dp, RoyalBluePrimary),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth().testTag("locked_plan_checkout_section"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = RoyalBluePrimary,
                        modifier = Modifier.size(20.dp),
                      )
                      Text(
                        text = "Locked Plan & Checkout",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface,
                      )
                    }
                    OutlinedButton(
                      onClick = onUnlockPlan,
                      shape = RoundedCornerShape(12.dp),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.height(36.dp).testTag("change_locked_plan_button"),
                    ) {
                      Icon(imageVector = Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.size(4.dp))
                      Text(text = "Change Plan", style = MaterialTheme.typography.labelMedium)
                    }
                  }

                  // Locked Plan Summary Box
                  Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = RoyalBluePrimary.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = uiState.lockedPlan.planName,
                          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                          color = RoyalBluePrimary,
                        )
                        Text(
                          text = uiState.lockedPlan.subtitle,
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                        )
                      }
                      Text(
                        text = "₹${uiState.lockedPlan.amountInr}",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = colorScheme.onSurface,
                      )
                    }
                  }

                  HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.3f))

                  // Centered 92.dp × 92.dp animated Scan / 10s Verifying / Sad / Smile Lock Emblem
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    AnimatedVerificationEmblem(
                      state = uiState.verifyBadge,
                      verifyingSecondsLeft =
                        uiState.verifyingSecondsLeft.takeIf { uiState.isVerifyingDetails && it > 0 },
                      idleSubtitle = "Enter User ID or Mobile to scan",
                      scanningSubtitle = "Scanning account details...",
                      successSubtitle = "Account Verified • Ready to Pay",
                      errorSubtitle = "Account not found • Please retry",
                      testTag = "renew_center_verification_emblem",
                    )
                  }

                  Text(
                    text = "Step 1: Enter User ID or Mobile Number",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                  )

                  OutlinedTextField(
                    value = uiState.identifierInput,
                    onValueChange = onIdentifierInputChange,
                    enabled = !uiState.isVerifyingDetails,
                    label = { Text("Enter User ID or Mobile Number") },
                    placeholder = { Text(stringResource(id = R.string.field_userid_or_mobile_hint)) },
                    singleLine = true,
                    isError = uiState.identifierError != null,
                    supportingText = uiState.identifierError?.let { err -> { Text(err) } },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag("renew_identifier_input"),
                  )

                  if (uiState.verifyError != null) {
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color = VerificationErrorRed.copy(alpha = 0.12f),
                      border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Icon(imageVector = Icons.Rounded.ErrorOutline, contentDescription = null, tint = VerificationErrorRed, modifier = Modifier.size(18.dp))
                        Text(text = uiState.verifyError, style = MaterialTheme.typography.bodySmall, color = VerificationErrorRed)
                      }
                    }
                  }

                  if (uiState.verifiedCustomer == null) {
                    Button(
                      onClick = onVerifyDetails,
                      enabled = !uiState.isVerifyingDetails,
                      shape = MaterialTheme.shapes.medium,
                      colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_details_button"),
                    ) {
                      if (uiState.isVerifyingDetails) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          text =
                            if (uiState.verifyingSecondsLeft > 0)
                              "Verifying... ${uiState.verifyingSecondsLeft}s"
                            else "Verifying...",
                          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                      } else {
                        Text(text = "Check Account →", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                      }
                    }
                  } else {
                    // Customer & Plan Confirmation Box (MyJio style)
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                      border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.6f)),
                      modifier = Modifier.fillMaxWidth().testTag("customer_confirmation_box"),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = VerificationSuccessEmerald, modifier = Modifier.size(18.dp))
                          Text(
                            text = "Customer Verified Successfully",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = VerificationSuccessEmerald,
                          )
                        }
                        HorizontalDivider(color = VerificationSuccessEmerald.copy(alpha = 0.3f))
                        Text(
                          text = "Full Name: ${uiState.verifiedCustomer.customerName}",
                          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                          color = colorScheme.onSurface,
                        )
                        if (uiState.verifiedCustomer.email.isNotBlank()) {
                          Text(
                            text = "Registered Email: ${uiState.verifiedCustomer.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                          )
                        }
                        Text(
                          text = "User ID & Mobile: ${uiState.verifiedCustomer.userId} • +91 ${uiState.verifiedCustomer.mobile}",
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                        )
                        Text(
                          text = "Locked Plan: ${uiState.lockedPlan.summaryLabel}",
                          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                          color = RoyalBluePrimary,
                        )
                      }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                      onClick = onPayNowClick,
                      enabled = uiState.payingPlanId == null && uiState.selectedGateway != null,
                      shape = MaterialTheme.shapes.medium,
                      colors = ButtonDefaults.buttonColors(containerColor = VerificationSuccessEmerald),
                      modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pay_now_locked_button"),
                    ) {
                      if (uiState.payingPlanId != null) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                      } else {
                        Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                          text = "⚡ Pay Now (₹${uiState.lockedPlan.amountInr}) →",
                          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                }
              }
            }
          }

          // Checkout status or error banners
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
                      modifier = Modifier.weight(1f),
                    )
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedButton(
                      onClick = { onOpenInvoicePdf(context) },
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.dp, VerificationSuccessEmerald),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = VerificationSuccessEmerald),
                      modifier = Modifier.weight(1f).height(48.dp).testTag("download_a4_pdf_button"),
                    ) {
                      Icon(imageVector = Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.size(6.dp))
                      Text(text = "A4 PDF Invoice", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                      onClick = { onOpenReceiptLookup(uiState.lastTxnId) },
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.dp, VerificationSuccessEmerald),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = VerificationSuccessEmerald),
                      modifier = Modifier.weight(1f).height(48.dp).testTag("plan_view_receipt_button"),
                    ) {
                      Icon(imageVector = Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.size(6.dp))
                      Text(text = "View Bills", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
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
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
          }

          item(key = "live_payment_gateway_selector") {
            PaymentGatewaySelector(
              enabledGateways = uiState.enabledGateways,
              selectedGateway = uiState.selectedGateway,
              onGatewaySelected = onGatewaySelected,
              title = "Payment Gateway (Live)",
              gatewayConfig = uiState.gatewayConfig,
            )
          }

          val canPay = uiState.selectedGateway != null

          // Render Plans list only if no plan is locked yet
          if (uiState.lockedPlan == null) {
            when (uiState.selectedTab.coerceIn(0, 1)) {
              0 -> {
                item {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(imageVector = Icons.Rounded.Speed, contentDescription = null, tint = RoyalBluePrimary, modifier = Modifier.size(22.dp))
                    Text(
                      text = "Only Internet • Pure FTTH Fiber Plans",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                      modifier = Modifier.weight(1f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                items(fiberPlans, key = { it.id }) { plan ->
                  val currentSelectedDuration = selectedCardDurations[plan.id] ?: uiState.selectedDuration
                  val selectedRateOption = plan.rates.firstOrNull { it.duration == currentSelectedDuration }
                    ?: plan.rates.firstOrNull()
                    ?: PlanRateOption(PlanDuration.DAYS_30, 500, "Net Price", "₹500/mo")

                  FiberPlanCard(
                    plan = plan,
                    selectedDuration = currentSelectedDuration,
                    selectedRateOption = selectedRateOption,
                    isPaying = false,
                    canPay = canPay,
                    onDurationRowClick = { dur -> selectedCardDurations[plan.id] = dur },
                    onRenewPayClick = { dur -> onLockFiberPlan(plan, dur) },
                    onBookConnectionClick = { dur -> onBookConnectionWithPlan(plan.speedMbps, dur) },
                  )
                }
              }

              else -> {
                item {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(imageVector = Icons.Rounded.Tv, contentDescription = null, tint = RoyalBluePrimary, modifier = Modifier.size(22.dp))
                    Text(
                      text = "Standalone One IPTV & OTT Packs",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                      modifier = Modifier.weight(1f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                items(iptvPlans, key = { it.id }) { plan ->
                  IptvPlanCard(
                    plan = plan,
                    isPaying = false,
                    canPay = canPay,
                    onPayClick = { onLockIptvPlan(plan) },
                    onBookConnectionClick = { onBookConnectionWithPlan(0, PlanDuration.DAYS_30) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FiberPlanCard(
  plan: FiberPlan,
  selectedDuration: PlanDuration,
  selectedRateOption: PlanRateOption,
  isPaying: Boolean,
  canPay: Boolean = true,
  onDurationRowClick: (PlanDuration) -> Unit,
  onRenewPayClick: (PlanDuration) -> Unit,
  onBookConnectionClick: (PlanDuration) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(
      width = if (plan.isPopular) 2.dp else 1.dp,
      color = if (plan.isPopular) plan.headerColor else colorScheme.outline.copy(alpha = 0.4f)
    ),
    shadowElevation = if (plan.isPopular) 6.dp else 2.dp,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(plan.headerColor)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "${plan.speedMbps} Mbps",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (plan.isPopular) {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = Color.White.copy(alpha = 0.25f),
                  modifier = Modifier.align(Alignment.CenterVertically),
                ) {
                  Text(
                    text = "POPULAR",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = plan.subtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White.copy(alpha = 0.9f),
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "₹${selectedRateOption.priceInr}",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
              maxLines = 1,
            )
            Text(
              text = selectedRateOption.monthlyRateText,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White.copy(alpha = 0.9f),
              maxLines = 1,
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          plan.perks.forEach { perk ->
            Text(
              text = perk,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.3f))

        Text(
          text = "Select Duration & Tariff:",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          plan.rates.forEach { rateOpt ->
            val isRowSelected = rateOpt.duration == selectedDuration
            Surface(
              shape = MaterialTheme.shapes.medium,
              color = if (isRowSelected) plan.headerColor.copy(alpha = 0.12f) else colorScheme.surfaceVariant.copy(alpha = 0.4f),
              border = BorderStroke(
                width = if (isRowSelected) 1.5.dp else 1.dp,
                color = if (isRowSelected) plan.headerColor else colorScheme.outline.copy(alpha = 0.3f)
              ),
              modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable { onDurationRowClick(rateOpt.duration) },
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(20.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(if (isRowSelected) plan.headerColor else colorScheme.outline.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (isRowSelected) {
                      Icon(imageVector = Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                  }

                  Column {
                    Text(
                      text = rateOpt.duration.label,
                      style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (isRowSelected) FontWeight.Bold else FontWeight.Medium
                      ),
                      color = colorScheme.onSurface,
                    )
                    Text(
                      text = rateOpt.savingsBadge,
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (rateOpt.savingsBadge.contains("Save") || rateOpt.savingsBadge.contains("Best")) colorScheme.primary else colorScheme.onSurfaceVariant
                      ),
                    )
                  }
                }

                Column(horizontalAlignment = Alignment.End) {
                  Text(
                    text = "₹${rateOpt.priceInr}",
                    style = MaterialTheme.typography.titleMedium.copy(
                      fontWeight = FontWeight.Bold,
                      color = if (isRowSelected) plan.headerColor else colorScheme.onSurface
                    ),
                  )
                  Text(
                    text = rateOpt.monthlyRateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onRenewPayClick(selectedDuration) },
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = plan.headerColor),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("renew_pay_${plan.speedMbps}_${selectedDuration.days}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Renew / Pay ₹${(plan.rates.firstOrNull { it.duration == selectedDuration } ?: plan.rates.first()).priceInr} →",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          OutlinedButton(
            onClick = { onBookConnectionClick(selectedDuration) },
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, plan.headerColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = plan.headerColor),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("book_connection_${plan.speedMbps}_${selectedDuration.days}"),
          ) {
            Text(
              text = "Book Connection @ ₹300 →",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IptvPlanCard(
  plan: IptvPlan,
  isPaying: Boolean,
  canPay: Boolean = true,
  onPayClick: () -> Unit,
  onBookConnectionClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(
      width = if (plan.isBestValue) 2.dp else 1.dp,
      color = if (plan.isBestValue) GoldAmber else colorScheme.outline.copy(alpha = 0.4f)
    ),
    shadowElevation = if (plan.isBestValue) 6.dp else 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("iptv_card_${plan.id}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(plan.headerColor)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            if (plan.isBestValue) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = GoldAmber,
                modifier = Modifier.padding(bottom = 4.dp),
              ) {
                Text(
                  text = "BEST VALUE",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                  color = Color.Black,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }
            Text(
              text = plan.title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = plan.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.9f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "₹${plan.priceInr}",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = Color.White,
              maxLines = 1,
            )
            Text(
              text = plan.validityLabel,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
              maxLines = 1,
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          plan.perks.forEach { perk ->
            Text(
              text = perk,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.3f))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onPayClick,
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("iptv_pay_${plan.id}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Activate IPTV ₹${plan.priceInr} →",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          OutlinedButton(
            onClick = onBookConnectionClick,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, plan.headerColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = plan.headerColor),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("iptv_book_${plan.id}"),
          ) {
            Text(
              text = "Book Connection @ ₹300 →",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
