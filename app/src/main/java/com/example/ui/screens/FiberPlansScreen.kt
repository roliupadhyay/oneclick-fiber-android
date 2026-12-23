package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ComboPlan
import com.example.data.ComboPlanCatalog
import com.example.data.FiberPlan
import com.example.data.FiberPlanCatalog
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.data.PlanDuration
import com.example.data.PlanRateOption
import com.example.payment.PaymentGateway
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.plans.FiberPlansUiState
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiberPlansScreen(
  uiState: FiberPlansUiState,
  onBackClick: () -> Unit,
  onTabSelected: (Int) -> Unit,
  onDurationSelected: (PlanDuration) -> Unit,
  onIptvCategorySelected: (String) -> Unit,
  onSubscriberIdentifierChange: (String) -> Unit,
  onPayPlanClick: (FiberPlan, PlanDuration) -> Unit,
  onPayIptvClick: (IptvPlan) -> Unit,
  onPayComboClick: (ComboPlan) -> Unit,
  onBookConnectionWithPlan: (Int, PlanDuration) -> Unit,
  onOpenReceiptLookup: (String?) -> Unit,
  onVerificationMethodSelected: (String) -> Unit = {},
  onSendOtp: () -> Unit = {},
  onOtpChange: (String) -> Unit = {},
  onVerifyOtp: () -> Unit = {},
  onGatewaySelected: (PaymentGateway) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val verificationMethods = listOf(
    "User ID",
    "Mobile Number (SMS OTP)",
    "WhatsApp Number (WhatsApp OTP)",
    "Email Address (Email OTP)",
  )

  val durations = PlanDuration.entries.toTypedArray()
  val selectedCardDurations = remember { mutableStateMapOf<String, PlanDuration>() }

  val fiberPlans = remember(uiState.plans) {
    if (uiState.plans.isNotEmpty()) uiState.plans else FiberPlanCatalog.getCompletePlans()
  }
  val iptvPlans = remember(uiState.iptvPlans) {
    if (uiState.iptvPlans.isNotEmpty()) uiState.iptvPlans else IptvPlanCatalog.plans
  }
  val comboPlans = remember(uiState.comboPlans) {
    if (uiState.comboPlans.isNotEmpty()) uiState.comboPlans else ComboPlanCatalog.comboPlans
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
              text = "Official Tariff Cards • 100% True Fiber & Bundles • All-Inclusive",
              style = MaterialTheme.typography.labelSmall,
              color = RoyalBluePrimary,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        // Plans Screen — 3 Dedicated Category Tabs (Only Internet | IPTV & OTT | Fiber + IPTV Combo)
        TabRow(
          selectedTabIndex = uiState.selectedTab,
          containerColor = colorScheme.surface,
          contentColor = RoyalBluePrimary,
          modifier = Modifier.fillMaxWidth().testTag("plans_category_tab_row"),
        ) {
          Tab(
            selected = uiState.selectedTab == 0,
            onClick = { onTabSelected(0) },
            text = {
              Text(
                text = "Only Internet",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (uiState.selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
              )
            },
            modifier = Modifier.testTag("tab_only_internet"),
          )
          Tab(
            selected = uiState.selectedTab == 1,
            onClick = { onTabSelected(1) },
            text = {
              Text(
                text = "IPTV & OTT",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (uiState.selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
              )
            },
            modifier = Modifier.testTag("tab_iptv_ott"),
          )
          Tab(
            selected = uiState.selectedTab == 2,
            onClick = { onTabSelected(2) },
            text = {
              Text(
                text = "Combo Plans",
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (uiState.selectedTab == 2) FontWeight.Bold else FontWeight.Medium
                ),
                maxLines = 1,
              )
            },
            modifier = Modifier.testTag("tab_combo_plans"),
          )
        }

        // Sub-headers or secondary category strips depending on active tab
        if (uiState.selectedTab == 0) {
          // Duration Pills for Only Internet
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
        } else if (uiState.selectedTab == 1) {
          // Category Pills for IPTV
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

          // Live Channel Ticker Strip
          Surface(
            color = RoyalBluePrimary,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Tv,
                contentDescription = null,
                tint = GoldAmber,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = IptvPlanCatalog.channelTicker,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          // Renewal Verification Box (if in Renewal Mode)
          if (uiState.isRenewalMode) {
            item {
              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(18.dp),
                  verticalArrangement = Arrangement.spacedBy(14.dp),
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
                      text = "Step 1: Customer Account Verification",
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                    )
                  }

                  if (uiState.isVerified) {
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                      border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.5f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = VerificationSuccessEmerald,
                            modifier = Modifier.size(18.dp),
                          )
                          Text(
                            text = "Verified: ${uiState.verifiedCustomerName}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = VerificationSuccessEmerald,
                          )
                        }
                        Text(
                          text = "User ID: ${uiState.subscriberIdentifier.ifBlank { "OCF-MEMBER" }} • Current Plan: ${uiState.verifiedCurrentPlan}",
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  } else {
                    var methodExpanded by remember { mutableStateOf(false) }
                    ExposedDropdownMenuBox(
                      expanded = methodExpanded,
                      onExpandedChange = { methodExpanded = !methodExpanded },
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      OutlinedTextField(
                        value = uiState.verificationMethod,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Verify Via Method") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = methodExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                      )
                      ExposedDropdownMenu(
                        expanded = methodExpanded,
                        onDismissRequest = { methodExpanded = false },
                      ) {
                        verificationMethods.forEach { method ->
                          DropdownMenuItem(
                            text = { Text(method) },
                            onClick = {
                              onVerificationMethodSelected(method)
                              methodExpanded = false
                            },
                          )
                        }
                      }
                    }

                    OutlinedTextField(
                      value = uiState.subscriberIdentifier,
                      onValueChange = onSubscriberIdentifierChange,
                      label = { Text(stringResource(id = R.string.field_userid_or_mobile)) },
                      placeholder = { Text(stringResource(id = R.string.field_userid_or_mobile_hint)) },
                      singleLine = true,
                      isError = uiState.identifierError != null,
                      supportingText = uiState.identifierError?.let { err -> { Text(err) } },
                      shape = MaterialTheme.shapes.medium,
                      modifier = Modifier.fillMaxWidth().testTag("plan_subscriber_input"),
                    )

                    if (uiState.verificationMethod != "User ID") {
                      if (!uiState.isOtpSent) {
                        Button(
                          onClick = onSendOtp,
                          shape = MaterialTheme.shapes.medium,
                          colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
                          modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                          Text("Send OTP (MSG91 Widget 366c69424836343433313337)")
                        }
                      } else {
                        OutlinedTextField(
                          value = uiState.otpCode,
                          onValueChange = onOtpChange,
                          label = { Text("Enter 4–6 Digit OTP") },
                          placeholder = { Text("4–6 digit code") },
                          singleLine = true,
                          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                          shape = MaterialTheme.shapes.medium,
                          modifier = Modifier.fillMaxWidth().testTag("renew_otp_input"),
                        )
                        Button(
                          onClick = onVerifyOtp,
                          shape = MaterialTheme.shapes.medium,
                          colors = ButtonDefaults.buttonColors(containerColor = VerificationSuccessEmerald),
                          modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                          Text("Verify OTP & Proceed")
                        }
                      }
                    } else {
                      Button(
                        onClick = { onVerificationMethodSelected("User ID") },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                      ) {
                        Text("Verify User ID & Continue")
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
                    )
                  }
                  OutlinedButton(
                    onClick = { onOpenReceiptLookup(uiState.lastTxnId) },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, VerificationSuccessEmerald),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = VerificationSuccessEmerald),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("plan_view_receipt_button"),
                  ) {
                    Icon(imageVector = Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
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

          // Render Plans based on Active Tab
          when (uiState.selectedTab) {
            0 -> {
              // Tab 1: Only Internet (Pure FTTH Fiber Plans)
              item {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(imageVector = Icons.Rounded.Speed, contentDescription = null, tint = RoyalBluePrimary, modifier = Modifier.size(22.dp))
                  Text(
                    text = "Pure FTTH High-Speed Fiber Internet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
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
                  isPaying = uiState.payingPlanId == "${plan.id}_${currentSelectedDuration.days}",
                  canPay = canPay,
                  onDurationRowClick = { dur -> selectedCardDurations[plan.id] = dur },
                  onRenewPayClick = { dur -> onPayPlanClick(plan, dur) },
                  onBookConnectionClick = { dur -> onBookConnectionWithPlan(plan.speedMbps, dur) },
                )
              }
            }

            1 -> {
              // Tab 2: IPTV & OTT (Standalone One IPTV & OTT Packs)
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
                  )
                }
              }

              items(iptvPlans, key = { it.id }) { plan ->
                IptvPlanCard(
                  plan = plan,
                  isPaying = uiState.payingPlanId == plan.id,
                  canPay = canPay,
                  onPayClick = { onPayIptvClick(plan) },
                  onBookConnectionClick = { onBookConnectionWithPlan(100, PlanDuration.DAYS_30) },
                )
              }
            }

            else -> {
              // Tab 3: Combo Plans (Fiber Internet + One IPTV Bundle Plans)
              item {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(imageVector = Icons.Rounded.Bolt, contentDescription = null, tint = RoyalBluePrimary, modifier = Modifier.size(22.dp))
                  Text(
                    text = "High-Speed Fiber + One IPTV Bundles",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                  )
                }
              }

              items(comboPlans, key = { it.id }) { combo ->
                ComboPlanCard(
                  combo = combo,
                  isPaying = uiState.payingPlanId == combo.id,
                  canPay = canPay,
                  onRenewComboClick = { onPayComboClick(combo) },
                  onBookComboClick = { onBookConnectionWithPlan(combo.speedMbps, PlanDuration.DAYS_30) },
                )
              }
            }
          }
        }
      }
    }
  }
}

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
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "${plan.speedMbps} Mbps",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
              )
              if (plan.isPopular) {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = Color.White.copy(alpha = 0.25f),
                ) {
                  Text(
                    text = "MOST POPULAR",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = plan.subtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = Color.White.copy(alpha = 0.9f),
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "₹${selectedRateOption.priceInr}",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
            )
            Text(
              text = selectedRateOption.monthlyRateText,
              style = MaterialTheme.typography.labelMedium,
              color = Color.White.copy(alpha = 0.9f),
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = { onRenewPayClick(selectedDuration) },
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = plan.headerColor),
            modifier = Modifier.weight(1f).height(48.dp).testTag("renew_pay_${plan.speedMbps}_${selectedDuration.days}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Renew / Pay ₹${selectedRateOption.priceInr}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
              )
            }
          }

          OutlinedButton(
            onClick = { onBookConnectionClick(selectedDuration) },
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, plan.headerColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = plan.headerColor),
            modifier = Modifier.weight(1f).height(48.dp).testTag("book_connection_${plan.speedMbps}_${selectedDuration.days}"),
          ) {
            Text(
              text = "Book @ ₹300 →",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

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
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = plan.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (plan.isBestValue) {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = GoldAmber,
                ) {
                  Text(
                    text = "BEST VALUE",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = plan.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.9f),
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "₹${plan.priceInr}",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = Color.White,
            )
            Text(
              text = plan.validityLabel,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onPayClick,
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
            modifier = Modifier.weight(1f).height(48.dp).testTag("iptv_pay_${plan.id}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Pay / Renew ₹${plan.priceInr} →",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
            modifier = Modifier.weight(1f).height(48.dp).testTag("iptv_book_${plan.id}"),
          ) {
            Text(
              text = "Book @ ₹300 →",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ComboPlanCard(
  combo: ComboPlan,
  isPaying: Boolean,
  canPay: Boolean = true,
  onRenewComboClick: () -> Unit,
  onBookComboClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(
      width = if (combo.isPopular) 2.dp else 1.dp,
      color = if (combo.isPopular) combo.headerColor else colorScheme.outline.copy(alpha = 0.4f)
    ),
    shadowElevation = if (combo.isPopular) 6.dp else 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("combo_card_${combo.speedMbps}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .background(combo.headerColor)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = combo.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (combo.isPopular) {
                Surface(
                  shape = RoundedCornerShape(16.dp),
                  color = GoldAmber,
                ) {
                  Text(
                    text = "BEST COMBO",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.Black,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = combo.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = Color.White.copy(alpha = 0.9f),
            )
          }

          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "₹${combo.priceInr}",
              style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = Color.White,
            )
            Text(
              text = combo.validityLabel,
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.9f),
            )
          }
        }
      }

      Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          combo.perks.forEach { perk ->
            Text(
              text = perk,
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.3f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onRenewComboClick,
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = combo.headerColor),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("combo_pay_${combo.id}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
              Icon(imageVector = Icons.Rounded.Payment, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Renew Combo ₹${combo.priceInr}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          OutlinedButton(
            onClick = onBookComboClick,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, combo.headerColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = combo.headerColor),
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("combo_book_${combo.id}"),
          ) {
            Text(
              text = "Book Combo @ ₹300",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
