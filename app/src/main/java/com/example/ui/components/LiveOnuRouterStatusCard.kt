package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.OnuRouterStatus
import com.example.data.OnuSignalHealth

private val OnuGreen = Color(0xFF16A34A)
private val OnuGreenBg = Color(0xFFECFDF5)
private val OnuGreenInk = Color(0xFF14532D)
private val OnuGreenBorder = Color(0xFFBBF7D0)

private val OnuAmber = Color(0xFFD97706)
private val OnuAmberBg = Color(0xFFFFFBEB)
private val OnuAmberInk = Color(0xFF78350F)
private val OnuAmberBorder = Color(0xFFFDE68A)

private val OnuRed = Color(0xFFDC2626)
private val OnuRedBg = Color(0xFFFEF2F2)
private val OnuRedInk = Color(0xFF7F1D1D)
private val OnuRedBorder = Color(0xFFFECACA)

private val OnuNeutralAccent = Color(0xFF1D4ED8)
private val OnuNeutralBorder = Color(0xFFCBD5E1)

@Composable
fun LiveOnuRouterStatusCard(
  onuMac: String,
  onuStatus: OnuRouterStatus?,
  isLoading: Boolean,
  errorMessage: String?,
  isBookingTechnician: Boolean = false,
  onRefreshClick: () -> Unit,
  onBookTechnicianClick: (OnuRouterStatus) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val health = onuStatus?.health ?: OnuSignalHealth.UNKNOWN

  val accent: Color
  val badgeBg: Color
  val badgeInk: Color
  val border: Color
  val topGlow: Color

  when (health) {
    OnuSignalHealth.EXCELLENT -> {
      accent = OnuGreen
      badgeBg = OnuGreenBg
      badgeInk = OnuGreenInk
      border = OnuGreenBorder
      topGlow = OnuGreen.copy(alpha = 0.08f)
    }
    OnuSignalHealth.WEAK -> {
      accent = OnuAmber
      badgeBg = OnuAmberBg
      badgeInk = OnuAmberInk
      border = OnuAmberBorder
      topGlow = OnuAmber.copy(alpha = 0.10f)
    }
    OnuSignalHealth.CRITICAL -> {
      accent = OnuRed
      badgeBg = OnuRedBg
      badgeInk = OnuRedInk
      border = OnuRedBorder
      topGlow = OnuRed.copy(alpha = 0.09f)
    }
    OnuSignalHealth.UNKNOWN -> {
      accent = OnuNeutralAccent
      badgeBg = colorScheme.primaryContainer
      badgeInk = colorScheme.onPrimaryContainer
      border = OnuNeutralBorder
      topGlow = OnuNeutralAccent.copy(alpha = 0.05f)
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("live_onu_router_status_card"),
    shape = RoundedCornerShape(24.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.2.dp, border),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(Brush.verticalGradient(listOf(topGlow, colorScheme.surface)))
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header + ONLINE / OFFLINE Status Badge
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(badgeBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector =
              when (health) {
                OnuSignalHealth.CRITICAL -> Icons.Rounded.ErrorOutline
                OnuSignalHealth.WEAK -> Icons.Rounded.WarningAmber
                else -> Icons.Rounded.Router
              },
            contentDescription = stringResource(id = R.string.onu_status_card_title),
            tint = accent,
            modifier = Modifier.size(22.dp),
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.onu_status_card_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(id = R.string.onu_status_card_subtitle, onuMac),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
              ),
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val statusIsOnline = onuStatus?.isOnline == true
        val statusBadgeBg =
          when {
            onuStatus == null -> colorScheme.surfaceVariant
            statusIsOnline -> OnuGreenBg
            else -> OnuRedBg
          }
        val statusBadgeBorder =
          when {
            onuStatus == null -> colorScheme.outline
            statusIsOnline -> OnuGreenBorder
            else -> OnuRedBorder
          }
        val statusBadgeInk =
          when {
            onuStatus == null -> colorScheme.onSurfaceVariant
            statusIsOnline -> OnuGreenInk
            else -> OnuRedInk
          }
        val statusDotColor =
          when {
            onuStatus == null -> colorScheme.onSurfaceVariant
            statusIsOnline -> OnuGreen
            else -> OnuRed
          }

        Surface(
          modifier = Modifier.testTag("onu_status_badge"),
          shape = RoundedCornerShape(999.dp),
          color = statusBadgeBg,
          border = BorderStroke(1.dp, statusBadgeBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Box(
              modifier = Modifier.size(7.dp).clip(CircleShape).background(statusDotColor),
            )
            Text(
              text = onuStatus?.statusBadgeLabel ?: if (isLoading) "LOADING" else "--",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.4.sp,
                ),
              color = statusBadgeInk,
              maxLines = 1,
            )
          }
        }
      }

      // Optical Rx Power Value + Signal Health Indicator
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.onu_status_rx_label),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colorScheme.onSurfaceVariant,
          )
          Text(
            text = onuStatus?.formattedRxPower ?: "-- dBm",
            style =
              MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-0.5).sp,
              ),
            color = if (health == OnuSignalHealth.UNKNOWN) colorScheme.onSurface else accent,
            modifier = Modifier.testTag("onu_status_rx_power"),
          )
        }

        Surface(
          modifier = Modifier.testTag("onu_status_health_pill"),
          shape = RoundedCornerShape(10.dp),
          color = badgeBg,
          border = BorderStroke(1.dp, border),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Icon(
              imageVector =
                when (health) {
                  OnuSignalHealth.EXCELLENT -> Icons.Rounded.CheckCircle
                  OnuSignalHealth.WEAK -> Icons.Rounded.WarningAmber
                  OnuSignalHealth.CRITICAL -> Icons.Rounded.ErrorOutline
                  OnuSignalHealth.UNKNOWN -> Icons.Rounded.Sensors
                },
              contentDescription = null,
              tint = accent,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text =
                onuStatus?.signalIndicatorLabel
                  ?: stringResource(id = R.string.onu_status_checking),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = badgeInk,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      if (isLoading) {
        LinearProgressIndicator(
          modifier =
            Modifier.fillMaxWidth()
              .height(4.dp)
              .clip(RoundedCornerShape(999.dp))
              .testTag("onu_status_loading_bar"),
          color = accent,
          trackColor = badgeBg,
        )
      }

      // OLT & ONU ID Metadata Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OnuMetadataTile(
          label = stringResource(id = R.string.onu_status_olt_label),
          value = onuStatus?.olt?.ifBlank { "--" } ?: "--",
          icon = Icons.Rounded.Hub,
          modifier = Modifier.weight(1f).testTag("onu_status_olt_tile"),
        )
        OnuMetadataTile(
          label = stringResource(id = R.string.onu_status_onu_id_label),
          value = onuStatus?.onuId?.ifBlank { "--" } ?: "--",
          icon = Icons.Rounded.Router,
          modifier = Modifier.weight(1f).testTag("onu_status_onu_id_tile"),
        )
      }

      if (!errorMessage.isNullOrBlank()) {
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("onu_status_error_banner"),
          shape = RoundedCornerShape(12.dp),
          color = OnuRedBg,
          border = BorderStroke(1.dp, OnuRedBorder),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = OnuRed,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = errorMessage,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
              color = OnuRedInk,
            )
          }
        }
      }

      // Critical / Offline 1-tap Book Technician Action
      AnimatedVisibility(
        visible = onuStatus?.needsTechnician == true,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        val currentStatus = onuStatus ?: return@AnimatedVisibility
        Button(
          onClick = { onBookTechnicianClick(currentStatus) },
          enabled = !isBookingTechnician,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = OnuRed,
              contentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 50.dp)
              .testTag("onu_status_book_technician_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Build,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.onu_status_book_technician),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
          )
        }
      }

      // Refresh Signal Button
      OutlinedButton(
        onClick = onRefreshClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.45f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier =
          Modifier.fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("onu_status_refresh_button"),
      ) {
        if (isLoading) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = colorScheme.primary,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.onu_status_refreshing),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
        } else {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.onu_status_refresh_button),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
        }
      }
    }
  }
}

@Composable
private fun OnuMetadataTile(
  label: String,
  value: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Text(
          text = value,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
            ),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
