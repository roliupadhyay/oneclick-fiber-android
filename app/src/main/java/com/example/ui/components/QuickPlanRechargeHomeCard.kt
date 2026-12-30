package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CustomerAccountSummary
import com.example.payment.PaymentGateway
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VibrantBlue
import java.text.SimpleDateFormat
import java.util.Locale

private val RechargeCardBorder = Color(0xFFBFDBFE)
private val RechargeTintTop = Color(0xFFEFF6FF)
private val RechargeBadgeInk = Color(0xFF1E3A8A)
private val RechargeGatewayBg = Color(0xFFECFDF5)
private val RechargeGatewayBorder = Color(0xFFBBF7D0)
private val RechargeGatewayInk = Color(0xFF14532D)
private val RechargeGatewayDot = Color(0xFF16A34A)

/**
 * Dedicated Home Card A — "Quick Plan Recharge" (4-Step Verified Flow).
 * Kept visually separate from Card B ("Live Fiber Power & Wi-Fi Control").
 * Displays ONLY live active payment gateways where Firestore `app_config` is `true`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickPlanRechargeHomeCard(
  summary: CustomerAccountSummary,
  enabledGateways: List<PaymentGateway>,
  onStartRechargeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val activeGateways =
    remember(enabledGateways) {
      enabledGateways.filter {
        it == PaymentGateway.PAYU ||
          it == PaymentGateway.RAZORPAY ||
          it == PaymentGateway.EASEBUZZ ||
          it == PaymentGateway.UPI_QR
      }
    }
  val expiryLabel =
    remember(summary.expiryDate) {
      summary.expiryDate?.let { date ->
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(date)
      } ?: "--"
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("quick_plan_recharge_home_card"),
    shape = RoundedCornerShape(24.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.2.dp, RechargeCardBorder),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(RechargeTintTop, colorScheme.surface),
            ),
          )
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(
                Brush.linearGradient(listOf(RoyalBluePrimary, VibrantBlue)),
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = stringResource(id = R.string.home_recharge_card_title),
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.home_recharge_card_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(id = R.string.home_recharge_card_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(
          shape = RoundedCornerShape(999.dp),
          color = colorScheme.primaryContainer,
          border = BorderStroke(1.dp, RechargeCardBorder),
        ) {
          Text(
            text = stringResource(id = R.string.home_recharge_card_badge),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
              ),
            color = RechargeBadgeInk,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
      }

      // Current Speed Plan, Expiry Date & Remaining Days Snapshot
      if (summary.userId.isNotBlank() || summary.customerName.isNotBlank() || summary.mobile.isNotBlank() || summary.hasActiveOrPastPlan) {
        val daysLeft = summary.daysRemaining
        val remainingText =
          when {
            daysLeft == null -> "--"
            daysLeft < 0 -> "Expired ${-daysLeft}d ago"
            daysLeft == 0 -> "Expires today"
            daysLeft == 1 -> "1 day left"
            else -> "$daysLeft days left"
          }
        val remainingBg =
          when {
            daysLeft == null -> colorScheme.surfaceVariant
            daysLeft < 0 -> Color(0xFFFEF2F2)
            daysLeft <= 3 -> Color(0xFFFFFBEB)
            else -> RechargeGatewayBg
          }
        val remainingBorder =
          when {
            daysLeft == null -> colorScheme.outline.copy(alpha = 0.7f)
            daysLeft < 0 -> Color(0xFFFECACA)
            daysLeft <= 3 -> Color(0xFFFDE68A)
            else -> RechargeGatewayBorder
          }
        val remainingInk =
          when {
            daysLeft == null -> colorScheme.onSurfaceVariant
            daysLeft < 0 -> Color(0xFF991B1B)
            daysLeft <= 3 -> Color(0xFF92400E)
            else -> RechargeGatewayInk
          }
        val currentPlanLabel =
          summary.activePlanName.ifBlank {
            if (summary.speedMbps > 0) "${summary.speedMbps} Mbps Unlimited" else "Not active yet"
          }

        Surface(
          modifier = Modifier.fillMaxWidth().testTag("quick_recharge_verified_summary"),
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surfaceVariant,
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.8f)),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = RechargeGatewayDot,
                modifier = Modifier.size(18.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text =
                    summary.customerName.ifBlank {
                      summary.userId.ifBlank { summary.mobile }
                    },
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                val subLine =
                  listOfNotNull(
                    summary.userId.takeIf { it.isNotBlank() }?.let { "ID: $it" },
                    summary.mobile.takeIf { it.isNotBlank() },
                  ).joinToString(" • ")
                if (subLine.isNotBlank()) {
                  Text(
                    text = subLine,
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                      ),
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Surface(
                modifier = Modifier.testTag("quick_recharge_days_remaining_badge"),
                shape = RoundedCornerShape(999.dp),
                color = remainingBg,
                border = BorderStroke(1.dp, remainingBorder),
              ) {
                Text(
                  text = remainingText,
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontSize = 10.sp,
                      fontWeight = FontWeight.ExtraBold,
                    ),
                  color = remainingInk,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "CURRENT PLAN",
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = colorScheme.onSurfaceVariant,
                )
                Text(
                  text = currentPlanLabel,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("quick_recharge_current_plan_text"),
                )
              }
              Column(horizontalAlignment = Alignment.End) {
                Text(
                  text = stringResource(id = R.string.home_recharge_expiry_label),
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                  color = colorScheme.onSurfaceVariant,
                )
                Text(
                  text = expiryLabel,
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.ExtraBold,
                      fontFamily = FontFamily.Monospace,
                    ),
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  modifier = Modifier.testTag("quick_recharge_expiry_date_text"),
                )
              }
            }
          }
        }
      }

      // 4-Step Flow Strip
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        RechargeStepPill("1", stringResource(id = R.string.home_recharge_step_1), Modifier.weight(1f))
        RechargeStepPill("2", stringResource(id = R.string.home_recharge_step_2), Modifier.weight(1f))
        RechargeStepPill("3", stringResource(id = R.string.home_recharge_step_3), Modifier.weight(1f))
        RechargeStepPill("4", stringResource(id = R.string.home_recharge_step_4), Modifier.weight(1f))
      }

      // Active Gateways Only (false toggles strictly hidden)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CreditCard,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(id = R.string.home_recharge_active_gateways_label),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colorScheme.onSurfaceVariant,
          )
        }

        if (activeGateways.isEmpty()) {
          Text(
            text = stringResource(id = R.string.home_recharge_no_gateways),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        } else {
          FlowRow(
            modifier = Modifier.fillMaxWidth().testTag("quick_recharge_active_gateways_row"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            activeGateways.forEach { gateway ->
              Surface(
                modifier = Modifier.testTag("home_gateway_chip_${gateway.id}"),
                shape = RoundedCornerShape(999.dp),
                color = RechargeGatewayBg,
                border = BorderStroke(1.dp, RechargeGatewayBorder),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = RechargeGatewayDot,
                    modifier = Modifier.size(12.dp),
                  )
                  Text(
                    text = gateway.shortName,
                    style =
                      MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                      ),
                    color = RechargeGatewayInk,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }

      // Primary 1-Tap CTA opening the exact 4-step recharge flow
      Button(
        onClick = onStartRechargeClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 50.dp)
            .testTag("quick_plan_recharge_cta_button"),
      ) {
        Text(
          text = stringResource(id = R.string.home_recharge_cta_button),
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          color = Color.White,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun RechargeStepPill(
  number: String,
  label: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
    border = BorderStroke(1.dp, RechargeCardBorder.copy(alpha = 0.8f)),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
      Text(
        text = "STEP $number",
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontSize = 8.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.2.sp,
          ),
        color = RechargeBadgeInk,
        maxLines = 1,
      )
      Text(
        text = label,
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
          ),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
