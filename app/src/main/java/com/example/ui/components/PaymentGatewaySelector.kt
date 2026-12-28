package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewaysConfig
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

/**
 * Pure native Material 3 selector showing ONLY gateways currently enabled (`true`)
 * in Firestore `app_config/payment_gateways`. All `false` gateways are completely hidden.
 */
@Composable
fun PaymentGatewaySelector(
  enabledGateways: List<PaymentGateway>,
  selectedGateway: PaymentGateway?,
  onGatewaySelected: (PaymentGateway) -> Unit,
  title: String = "Select Payment Method",
  gatewayConfig: PaymentGatewaysConfig? = null,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("payment_gateway_selector"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            tint = RoyalBluePrimary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        val badgeColor =
          if (enabledGateways.isNotEmpty()) VerificationSuccessEmerald else VerificationErrorRed
        Surface(
          shape = RoundedCornerShape(50),
          color = badgeColor.copy(alpha = 0.12f),
          modifier = Modifier.testTag("gateway_live_count_badge"),
        ) {
          Text(
            text = "${enabledGateways.size} Live",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
          )
        }
      }

      if (enabledGateways.isEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = VerificationErrorRed.copy(alpha = 0.08f),
          border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth().testTag("no_payment_gateway_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.PauseCircleOutline,
              contentDescription = null,
              tint = VerificationErrorRed,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = "Online payments are temporarily paused. Please try again shortly or contact WhatsApp Support (+91 7208749934).",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurface,
            )
          }
        }
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          enabledGateways.forEach { gateway ->
            val isSelected = gateway == selectedGateway
            val liveSubtitle =
              gatewayConfig?.configFor(gateway)?.modeSummary(gateway.subtitle) ?: gateway.subtitle
            GatewayOptionRow(
              gateway = gateway,
              subtitle = liveSubtitle,
              isSelected = isSelected,
              onClick = { onGatewaySelected(gateway) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GatewayOptionRow(
  gateway: PaymentGateway,
  subtitle: String,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val accentColor = gatewayAccentColor(gateway)
  val borderColor by animateColorAsState(
    targetValue = if (isSelected) accentColor else colorScheme.outline.copy(alpha = 0.45f),
    animationSpec = tween(180),
    label = "gateway_border",
  )
  val bgColor by animateColorAsState(
    targetValue = if (isSelected) accentColor.copy(alpha = 0.09f) else colorScheme.surfaceVariant.copy(alpha = 0.35f),
    animationSpec = tween(180),
    label = "gateway_bg",
  )

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = bgColor,
    border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 52.dp)
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("gateway_option_${gateway.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(36.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(accentColor.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = gatewayIcon(gateway),
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = gateway.displayName,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
              shape = RoundedCornerShape(50),
              color = if (gateway == PaymentGateway.ZAAKPAY) GoldAmber.copy(alpha = 0.2f) else accentColor.copy(alpha = 0.12f),
            ) {
              Text(
                text = gateway.badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (gateway == PaymentGateway.ZAAKPAY) Color(0xFFB45309) else accentColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                maxLines = 1,
              )
            }
          }
          Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Box(
        modifier =
          Modifier.size(22.dp)
            .clip(CircleShape)
            .background(if (isSelected) accentColor else Color.Transparent),
        contentAlignment = Alignment.Center,
      ) {
        if (isSelected) {
          Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = "${gateway.displayName} selected",
            tint = Color.White,
            modifier = Modifier.size(14.dp),
          )
        } else {
          Surface(
            modifier = Modifier.size(20.dp),
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, colorScheme.outline),
            content = {},
          )
        }
      }
    }
  }
}

private fun gatewayIcon(gateway: PaymentGateway): ImageVector =
  when (gateway) {
    PaymentGateway.PAYU -> Icons.Rounded.CreditCard
    PaymentGateway.ZAAKPAY -> Icons.Rounded.FlashOn
    PaymentGateway.PAYTM -> Icons.Rounded.AccountBalanceWallet
    PaymentGateway.EASEBUZZ -> Icons.Rounded.QrCode2
    PaymentGateway.RAZORPAY -> Icons.Rounded.VerifiedUser
    PaymentGateway.UPI_QR -> Icons.Rounded.QrCode2
  }

private fun gatewayAccentColor(gateway: PaymentGateway): Color =
  when (gateway) {
    PaymentGateway.PAYU -> Color(0xFF0F766E)     // Deep Teal
    PaymentGateway.ZAAKPAY -> Color(0xFF1D4ED8)  // Vibrant Blue
    PaymentGateway.PAYTM -> Color(0xFF0284C7)    // Sky Blue
    PaymentGateway.EASEBUZZ -> Color(0xFF7C3AED) // Purple
    PaymentGateway.RAZORPAY -> Color(0xFF1A56DB) // Razorpay Royal Blue
    PaymentGateway.UPI_QR -> Color(0xFF059669)   // UPI Emerald
  }
