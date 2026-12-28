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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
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
import androidx.compose.material3.TextButton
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
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.plans.FiberPlansUiState
import com.example.ui.plans.RenewalPlanOption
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
  onDropdownPlanSelected: (RenewalPlanOption) -> Unit = {},
  onBrowsePlansClick: () -> Unit = onUnlockPlan,
  onIdentifierInputChange: (String) -> Unit,
  onVerifyDetails: () -> Unit,
  onPayNowClick: () -> Unit,
  onOpenInvoicePdf: (android.content.Context) -> Unit,
  onBookConnectionWithPlan: (Int, PlanDuration) -> Unit,
  onOpenReceiptLookup: (String?) -> Unit,
  onGatewaySelected: (PaymentGateway) -> Unit = {},
  onPaymentOtpChange: (String) -> Unit = {},
  onSendPaymentOtpClick: () -> Unit = {},
  onVerifyPaymentOtpClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler {
    if (uiState.lockedPlan != null && !uiState.isRenewalMode) {
      onUnlockPlan()
    } else {
      onBackClick()
    }
  }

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
  val dropdownOptions = remember(fiberPlans, iptvPlans) {
    RenewalPlanOption.buildAll(fiberPlans, iptvPlans)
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
          OneClickBackButton(
            onClick = {
              if (uiState.lockedPlan != null && !uiState.isRenewalMode) {
                onUnlockPlan()
              } else {
                onBackClick()
              }
            },
            modifier = Modifier.testTag("plans_back_button"),
          )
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
              text =
                when {
                  uiState.isRenewalMode ->
                    "4-Step Verified Recharge • 20 Broadband Plans"
                  uiState.lockedPlan != null ->
                    "Selected Plan • ₹${RenewalPlanOption.formatInr(uiState.lockedPlan.amountInr)}"
                  else ->
                    "Only Internet Fiber & Standalone One IPTV Packs"
                },
              style = MaterialTheme.typography.labelSmall,
              color = RoyalBluePrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (uiState.isRenewalMode) {
            TextButton(
              onClick = onBrowsePlansClick,
              modifier = Modifier.testTag("renew_browse_cards_button"),
            ) {
              Text(
                text = "Browse Plans",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                softWrap = false,
              )
            }
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        if (!uiState.isRenewalMode) {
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

          if (uiState.selectedTab == 0) {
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
          } else {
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
        }

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          // Quick Plan Recharge — Strict 4-Step Flow
          if (uiState.isRenewalMode || uiState.lockedPlan != null) {
            item(key = "renew_plan_checkout_card") {
              val fiberDropdownItems =
                remember(dropdownOptions) { dropdownOptions.filter { !it.isIptv } }
              val selectedDropdownOption =
                remember(uiState.lockedPlan, fiberDropdownItems, dropdownOptions) {
                  val locked = uiState.lockedPlan ?: return@remember null
                  val pool = if (uiState.isRenewalMode) fiberDropdownItems else dropdownOptions
                  pool.firstOrNull { opt ->
                    (opt.planId == locked.planId &&
                      opt.validityDays == locked.validityDays &&
                      opt.isIptv == locked.isIptv) ||
                      (!opt.isIptv &&
                        !locked.isIptv &&
                        opt.speedMbps == locked.speedMbps &&
                        opt.validityDays == locked.validityDays)
                  }
                }
              var planDropdownExpanded by remember { mutableStateOf(false) }

              val isStep1Done = uiState.verifiedCustomer != null
              val isStep2Done = isStep1Done && uiState.lockedPlan != null && (!uiState.isRenewalMode || !uiState.lockedPlan.isIptv)
              val isStep3Done = isStep2Done && uiState.paymentOtpVerified
              val verifiedCustomer = uiState.verifiedCustomer

              Surface(
                shape = MaterialTheme.shapes.large,
                color = colorScheme.surface,
                border = BorderStroke(2.dp, RoyalBluePrimary),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth().testTag("locked_plan_checkout_section"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  // Card header
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      modifier = Modifier.weight(1f).padding(end = 8.dp),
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
                        text = "Quick Plan Recharge",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = RoyalBluePrimary.copy(alpha = 0.12f),
                    ) {
                      Text(
                        text = "${fiberDropdownItems.size} Plans",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = RoyalBluePrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                  }

                  // Stepper progress pills
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    val steps = listOf(
                      Triple("1. Account", isStep1Done, true),
                      Triple("2. Plan", isStep2Done, isStep1Done),
                      Triple("3. OTP", isStep3Done, isStep2Done),
                      Triple("4. Pay", false, isStep3Done),
                    )
                    steps.forEach { (label, done, active) ->
                      val bg = when {
                        done -> VerificationSuccessEmerald.copy(alpha = 0.16f)
                        active -> RoyalBluePrimary.copy(alpha = 0.12f)
                        else -> colorScheme.surfaceVariant.copy(alpha = 0.55f)
                      }
                      val fg = when {
                        done -> VerificationSuccessEmerald
                        active -> RoyalBluePrimary
                        else -> colorScheme.onSurfaceVariant
                      }
                      Surface(
                        shape = RoundedCornerShape(50),
                        color = bg,
                        modifier = Modifier.weight(1f),
                      ) {
                        Text(
                          text = label,
                          style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (done || active) FontWeight.Bold else FontWeight.Medium
                          ),
                          color = fg,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        )
                      }
                    }
                  }

                  HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.25f))

                  // ══════════════════════════════════════════════════
                  // STEP 1 — User ID Verification
                  // ══════════════════════════════════════════════════
                  RechargeStepHeader(
                    stepNumber = 1,
                    title = "Verify User ID or Registered Mobile",
                    isDone = isStep1Done,
                    isUnlocked = true,
                  )

                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    AnimatedVerificationEmblem(
                      state = uiState.verifyBadge,
                      verifyingSecondsLeft =
                        uiState.verifyingSecondsLeft.takeIf { uiState.isVerifyingDetails && it > 0 },
                      idleSubtitle = "Enter User ID or Mobile to verify",
                      scanningSubtitle = "Scanning account details...",
                      successSubtitle = "Account Verified • Select Plan Below",
                      errorSubtitle = "Account not found • Please retry",
                      testTag = "renew_center_verification_emblem",
                    )
                  }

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
                      modifier = Modifier.fillMaxWidth().testTag("verify_error_banner"),
                    ) {
                      Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.ErrorOutline,
                          contentDescription = null,
                          tint = VerificationErrorRed,
                          modifier = Modifier.size(18.dp),
                        )
                        Text(
                          text = uiState.verifyError,
                          style = MaterialTheme.typography.bodySmall,
                          color = VerificationErrorRed,
                        )
                      }
                    }
                  }

                  if (verifiedCustomer == null) {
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
                          Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Customer verified",
                            tint = VerificationSuccessEmerald,
                            modifier = Modifier.size(18.dp),
                          )
                          Text(
                            text = "Customer Verified",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = VerificationSuccessEmerald,
                          )
                        }
                        HorizontalDivider(color = VerificationSuccessEmerald.copy(alpha = 0.3f))
                        Text(
                          text = "Name: ${verifiedCustomer.customerName}",
                          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                          color = colorScheme.onSurface,
                        )
                        Text(
                          text = "User ID: ${verifiedCustomer.userId}",
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                        )
                        Text(
                          text = "Mobile: +91 ${verifiedCustomer.mobile}",
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                        )
                        if (verifiedCustomer.email.isNotBlank()) {
                          Text(
                            text = "Email: ${verifiedCustomer.email}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                          )
                        }
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          Text(
                            text = "Expiry Date:",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurfaceVariant,
                          )
                          Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = RoyalBluePrimary.copy(alpha = 0.12f),
                          ) {
                            Text(
                              text = verifiedCustomer.expiryDate.ifBlank { "Not Available" },
                              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                              color = RoyalBluePrimary,
                              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                          }
                        }
                      }
                    }
                  }

                  HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.25f))

                  // ══════════════════════════════════════════════════
                  // STEP 2 — Broadband Plan Dropdown (Exact 20 Plans)
                  // ══════════════════════════════════════════════════
                  RechargeStepHeader(
                    stepNumber = 2,
                    title = "Select Broadband Plan (20 Plans)",
                    isDone = isStep2Done,
                    isUnlocked = isStep1Done,
                  )

                  if (!isStep1Done) {
                    LockedStepPlaceholder(
                      text = "Complete Step 1 (User ID Verification) to unlock broadband plans.",
                      testTag = "step2_locked_placeholder",
                    )
                  } else {
                    ExposedDropdownMenuBox(
                      expanded = planDropdownExpanded,
                      onExpandedChange = { planDropdownExpanded = !planDropdownExpanded },
                      modifier = Modifier.fillMaxWidth().testTag("renew_plan_dropdown_box"),
                    ) {
                      OutlinedTextField(
                        value = selectedDropdownOption?.anchorText ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Broadband Plan") },
                        placeholder = {
                          Text(
                            text = "Choose from 50 – 500 Mbps (20 Plans)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        },
                        leadingIcon = {
                          Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = RoyalBluePrimary,
                          )
                        },
                        trailingIcon = {
                          ExposedDropdownMenuDefaults.TrailingIcon(expanded = planDropdownExpanded)
                        },
                        singleLine = false,
                        maxLines = 2,
                        isError = uiState.planSelectionError != null,
                        supportingText = uiState.planSelectionError?.let { err -> { Text(err) } },
                        shape = MaterialTheme.shapes.medium,
                        modifier =
                          Modifier.fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                            .testTag("renew_plan_dropdown_field"),
                      )

                      ExposedDropdownMenu(
                        expanded = planDropdownExpanded,
                        onDismissRequest = { planDropdownExpanded = false },
                        modifier = Modifier.background(colorScheme.surface).heightIn(max = 380.dp),
                      ) {
                        Surface(
                          color = RoyalBluePrimary.copy(alpha = 0.1f),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Text(
                            text = "BROADBAND PLANS (50 – 500 Mbps • ${fiberDropdownItems.size} Plans)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = RoyalBluePrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                          )
                        }

                        fiberDropdownItems.forEachIndexed { index, option ->
                          val isOptionSelected = option.key == selectedDropdownOption?.key
                          RenewalPlanDropdownMenuRow(
                            option = option,
                            isSelected = isOptionSelected,
                            accentColor = RoyalBluePrimary,
                            onClick = {
                              onDropdownPlanSelected(option)
                              planDropdownExpanded = false
                            },
                          )
                          if (index < fiberDropdownItems.lastIndex) {
                            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.2f))
                          }
                        }
                      }
                    }

                    if (uiState.lockedPlan != null) {
                      Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RoyalBluePrimary.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth().testTag("selected_plan_summary_box"),
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth().padding(14.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                          Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                          ) {
                            Text(
                              text = uiState.lockedPlan.planName,
                              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                              color = RoyalBluePrimary,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                              text = "${uiState.lockedPlan.validityDays} Days • ${uiState.lockedPlan.subtitle}",
                              style = MaterialTheme.typography.bodySmall,
                              color = colorScheme.onSurfaceVariant,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                          }
                          Text(
                            text = "₹${RenewalPlanOption.formatInr(uiState.lockedPlan.amountInr)}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                          )
                        }
                      }
                    }
                  }

                  HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.25f))

                  // ══════════════════════════════════════════════════
                  // STEP 3 — Payment OTP Verification
                  // ══════════════════════════════════════════════════
                  RechargeStepHeader(
                    stepNumber = 3,
                    title = "Payment OTP Verification",
                    isDone = isStep3Done,
                    isUnlocked = isStep2Done,
                  )

                  if (!isStep2Done || verifiedCustomer == null) {
                    LockedStepPlaceholder(
                      text = "Verify your account and select a broadband plan to unlock OTP verification.",
                      testTag = "step3_locked_placeholder",
                    )
                  } else if (uiState.paymentOtpVerified) {
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                      border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.6f)),
                      modifier = Modifier.fillMaxWidth().testTag("payment_otp_verified_badge"),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.VerifiedUser,
                          contentDescription = "OTP verified",
                          tint = VerificationSuccessEmerald,
                          modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "Mobile OTP Verified",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = VerificationSuccessEmerald,
                          )
                          Text(
                            text = "Authorized for +91 ${verifiedCustomer.mobile} • Payment gateways unlocked",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                          )
                        }
                      }
                    }
                  } else {
                    Surface(
                      shape = MaterialTheme.shapes.medium,
                      color = RoyalBluePrimary.copy(alpha = 0.06f),
                      border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.2f)),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                      ) {
                        Icon(
                          imageVector = Icons.Rounded.Sms,
                          contentDescription = null,
                          tint = RoyalBluePrimary,
                          modifier = Modifier.size(18.dp),
                        )
                        Text(
                          text = "A 6-digit OTP will be sent to your registered mobile +91 ${verifiedCustomer.mobile} before showing payment gateways.",
                          style = MaterialTheme.typography.bodySmall,
                          color = colorScheme.onSurfaceVariant,
                          modifier = Modifier.weight(1f),
                        )
                      }
                    }

                    if (uiState.paymentOtpMessage != null) {
                      Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = VerificationSuccessEmerald.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("payment_otp_info_banner"),
                      ) {
                        Text(
                          text = uiState.paymentOtpMessage,
                          style = MaterialTheme.typography.bodySmall,
                          color = VerificationSuccessEmerald,
                          modifier = Modifier.padding(12.dp),
                        )
                      }
                    }

                    if (uiState.paymentOtpError != null) {
                      Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = VerificationErrorRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("payment_otp_error_banner"),
                      ) {
                        Row(
                          modifier = Modifier.padding(12.dp),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                          Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = VerificationErrorRed,
                            modifier = Modifier.size(18.dp),
                          )
                          Text(
                            text = uiState.paymentOtpError,
                            style = MaterialTheme.typography.bodySmall,
                            color = VerificationErrorRed,
                            modifier = Modifier.weight(1f),
                          )
                        }
                      }
                    }

                    val canSendOrResend =
                      !uiState.isSendingPaymentOtp &&
                        !uiState.isVerifyingPaymentOtp &&
                        uiState.paymentOtpResendSecondsLeft <= 0

                    OutlinedButton(
                      onClick = onSendPaymentOtpClick,
                      enabled = canSendOrResend,
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.dp, if (canSendOrResend) RoyalBluePrimary else colorScheme.outline.copy(alpha = 0.4f)),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBluePrimary),
                      modifier = Modifier.fillMaxWidth().height(48.dp).testTag("recharge_send_otp_button"),
                    ) {
                      if (uiState.isSendingPaymentOtp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = RoyalBluePrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          text = "Sending OTP...",
                          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                      } else {
                        Icon(imageVector = Icons.Rounded.Sms, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          text = when {
                            uiState.paymentOtpResendSecondsLeft > 0 ->
                              "Resend OTP in ${uiState.paymentOtpResendSecondsLeft}s"
                            uiState.paymentOtpSent -> "Resend OTP"
                            else -> "Send OTP to +91 ${verifiedCustomer.mobile}"
                          },
                          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }

                    if (uiState.paymentOtpSent) {
                      OutlinedTextField(
                        value = uiState.paymentOtpCode,
                        onValueChange = { raw ->
                          val digits = raw.filter { it.isDigit() }.take(6)
                          onPaymentOtpChange(digits)
                        },
                        enabled = !uiState.isVerifyingPaymentOtp,
                        label = { Text("Enter 6-Digit OTP") },
                        placeholder = { Text("6-digit verification code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("recharge_otp_input"),
                      )

                      Button(
                        onClick = onVerifyPaymentOtpClick,
                        enabled = !uiState.isVerifyingPaymentOtp && uiState.paymentOtpCode.length == 6,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("recharge_verify_otp_button"),
                      ) {
                        if (uiState.isVerifyingPaymentOtp) {
                          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                          Spacer(modifier = Modifier.width(8.dp))
                          Text(
                            text = "Verifying OTP...",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                          )
                        } else {
                          Icon(imageVector = Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                          Spacer(modifier = Modifier.width(8.dp))
                          Text(
                            text = "Verify OTP & Unlock Payment",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                          )
                        }
                      }
                    }
                  }

                  // ══════════════════════════════════════════════════
                  // STEP 4 — Active Gateways Only (Shown ONLY after OTP verified)
                  // ══════════════════════════════════════════════════
                  if (isStep3Done && uiState.lockedPlan != null) {
                    HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.25f))

                    RechargeStepHeader(
                      stepNumber = 4,
                      title = "Select Active Payment Gateway",
                      isDone = false,
                      isUnlocked = true,
                    )

                    PaymentGatewaySelector(
                      enabledGateways = uiState.enabledGateways,
                      selectedGateway = uiState.selectedGateway,
                      onGatewaySelected = onGatewaySelected,
                      title = "Active Payment Gateways",
                      gatewayConfig = uiState.gatewayConfig,
                    )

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
                          text = "Pay Now (₹${RenewalPlanOption.formatInr(uiState.lockedPlan.amountInr)}) →",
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
            item(key = "plan_checkout_success_banner", contentType = "banner") {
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
            item(key = "plan_checkout_error_banner", contentType = "banner") {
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

          if (!uiState.isRenewalMode && uiState.lockedPlan == null) {
            item(key = "live_payment_gateway_selector") {
              PaymentGatewaySelector(
                enabledGateways = uiState.enabledGateways,
                selectedGateway = uiState.selectedGateway,
                onGatewaySelected = onGatewaySelected,
                title = "Payment Gateway (Live)",
                gatewayConfig = uiState.gatewayConfig,
              )
            }
          }

          val canPay = uiState.selectedGateway != null

          // Render Plan cards only in Browse Plans mode
          if (!uiState.isRenewalMode && uiState.lockedPlan == null) {
            when (uiState.selectedTab.coerceIn(0, 1)) {
              0 -> {
                item(key = "fiber_plans_heading", contentType = "heading") {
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

                items(
                  items = fiberPlans,
                  key = { it.id },
                  contentType = { "fiber_plan_card" },
                ) { plan ->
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
                item(key = "iptv_plans_heading", contentType = "heading") {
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

                items(
                  items = iptvPlans,
                  key = { it.id },
                  contentType = { "iptv_plan_card" },
                ) { plan ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RenewalPlanDropdownMenuRow(
  option: RenewalPlanOption,
  isSelected: Boolean,
  accentColor: Color,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  DropdownMenuItem(
    onClick = onClick,
    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
    modifier =
      Modifier.fillMaxWidth()
        .background(if (isSelected) accentColor.copy(alpha = 0.08f) else Color.Transparent)
        .testTag("renew_plan_option_${option.key}"),
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = option.title,
            style =
              MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
              ),
            color = if (isSelected) accentColor else colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = accentColor.copy(alpha = 0.14f),
          ) {
            Text(
              text = "₹${RenewalPlanOption.formatInr(option.amountInr)}",
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
              color = accentColor,
              maxLines = 1,
              softWrap = false,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = option.detailSubtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (isSelected) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = "Selected plan",
              tint = accentColor,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
    },
  )
}

@Composable
private fun RechargeStepHeader(
  stepNumber: Int,
  title: String,
  isDone: Boolean,
  isUnlocked: Boolean,
) {
  val colorScheme = MaterialTheme.colorScheme
  val badgeColor = when {
    isDone -> VerificationSuccessEmerald
    isUnlocked -> RoyalBluePrimary
    else -> colorScheme.outline
  }
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(50),
      color = badgeColor,
      modifier = Modifier.size(24.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        if (isDone) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "Completed",
            tint = Color.White,
            modifier = Modifier.size(14.dp),
          )
        } else {
          Text(
            text = stepNumber.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
          )
        }
      }
    }
    Text(
      text = "Step $stepNumber: $title",
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
      color = if (isUnlocked || isDone) colorScheme.onSurface else colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun LockedStepPlaceholder(
  text: String,
  testTag: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Lock,
        contentDescription = "Locked",
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
      )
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
