package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.ReceiptLong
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.IptvPlan
import com.example.data.IptvPlanCatalog
import com.example.payment.PaymentGateway
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.plans.IptvPlansUiState
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IptvPlansScreen(
  uiState: IptvPlansUiState,
  onBackClick: () -> Unit,
  onCategorySelected: (String) -> Unit,
  onPayPlanClick: (IptvPlan) -> Unit,
  onBookConnectionClick: (IptvPlan) -> Unit,
  onOpenReceiptLookup: (String?) -> Unit,
  onGatewaySelected: (PaymentGateway) -> Unit = {},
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
            onClick = onBackClick,
            modifier = Modifier.testTag("iptv_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "One IPTV & OTT Live Packs",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "HD & SD Channels • Android TV & Fire Stick Supported",
              style = MaterialTheme.typography.labelSmall,
              color = RoyalBluePrimary,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        // Top Channel Category Strip
        val selectedIdx = IptvPlanCatalog.categories.indexOf(uiState.selectedCategory).coerceAtLeast(0)
        ScrollableTabRow(
          selectedTabIndex = selectedIdx,
          edgePadding = 16.dp,
          containerColor = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          IptvPlanCatalog.categories.forEach { category ->
            val isSelected = uiState.selectedCategory == category
            Tab(
              selected = isSelected,
              onClick = { onCategorySelected(category) },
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
          // Checkout status or error banners
          if (uiState.checkoutMessage != null) {
            item(key = "iptv_checkout_success_banner", contentType = "banner") {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("iptv_checkout_success_banner"),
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
                  OutlinedButton(
                    onClick = { onOpenReceiptLookup(uiState.lastTxnId) },
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, VerificationSuccessEmerald),
                    colors =
                      ButtonDefaults.outlinedButtonColors(
                        contentColor = VerificationSuccessEmerald
                      ),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.ReceiptLong,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                      text = stringResource(id = R.string.receipt_cta_button),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }

          if (uiState.checkoutError != null) {
            item(key = "iptv_checkout_error_banner", contentType = "banner") {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = VerificationErrorRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("iptv_checkout_error_banner"),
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

          item(key = "iptv_gateway_selector") {
            PaymentGatewaySelector(
              enabledGateways = uiState.enabledGateways,
              selectedGateway = uiState.selectedGateway,
              onGatewaySelected = onGatewaySelected,
              title = "Payment Gateway (Live)",
              gatewayConfig = uiState.gatewayConfig,
            )
          }

          val canPay = uiState.selectedGateway != null

          // Render the Exact 5 IPTV Plan Cards
          items(
            items = uiState.plans,
            key = { it.id },
            contentType = { "iptv_plan_card" },
          ) { plan ->
            IptvPlanCard(
              plan = plan,
              isPaying = uiState.payingPlanId == plan.id,
              canPay = canPay,
              onPayClick = { onPayPlanClick(plan) },
              onBookConnectionClick = { onBookConnectionClick(plan) },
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
      // Colored Header Banner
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
        // Perks List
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

        // Full-width Action Buttons for zero text clipping across all screen widths
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          // Primary Orange Activate IPTV Button
          Button(
            onClick = onPayClick,
            enabled = !isPaying && canPay,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEA580C)),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("iptv_pay_${plan.id}"),
          ) {
            if (isPaying) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = Color.White,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Payment,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = "Activate IPTV ₹${plan.priceInr} →",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          // Secondary Book Connection Button
          OutlinedButton(
            onClick = onBookConnectionClick,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.5.dp, plan.headerColor),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = plan.headerColor),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("iptv_book_${plan.id}"),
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
