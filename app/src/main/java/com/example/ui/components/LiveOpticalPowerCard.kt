package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OpticalPowerReading
import com.example.data.OpticalSignalHealth
import com.example.data.WifiRouterCommandStatus

// Semantic optical power zone palette (high contrast on light M3 surfaces)
private val SignalGreen = Color(0xFF16A34A)
private val SignalGreenBg = Color(0xFFECFDF5)
private val SignalGreenInk = Color(0xFF14532D)
private val SignalGreenBorder = Color(0xFFBBF7D0)

private val SignalYellow = Color(0xFFEAB308)
private val SignalYellowAccent = Color(0xFFD97706)
private val SignalYellowBg = Color(0xFFFFFBEB)
private val SignalYellowInk = Color(0xFF78350F)
private val SignalYellowBorder = Color(0xFFFDE68A)

private val SignalRed = Color(0xFFDC2626)
private val SignalRedBg = Color(0xFFFEF2F2)
private val SignalRedInk = Color(0xFF7F1D1D)
private val SignalRedBorder = Color(0xFFFECACA)

private val SignalUnknownAccent = Color(0xFF1D4ED8)
private val SignalUnknownBg = Color(0xFFF8FAFC)
private val SignalUnknownBorder = Color(0xFFE2E8F0)

private data class OpticalPalette(
  val accent: Color,
  val badgeBg: Color,
  val badgeInk: Color,
  val border: Color,
  val topGlow: Color,
)

@Composable
private fun paletteForHealth(health: OpticalSignalHealth): OpticalPalette {
  return when (health) {
    OpticalSignalHealth.OPTIMAL ->
      OpticalPalette(
        accent = SignalGreen,
        badgeBg = SignalGreenBg,
        badgeInk = SignalGreenInk,
        border = SignalGreenBorder,
        topGlow = SignalGreen.copy(alpha = 0.07f),
      )
    OpticalSignalHealth.WARNING ->
      OpticalPalette(
        accent = SignalYellowAccent,
        badgeBg = SignalYellowBg,
        badgeInk = SignalYellowInk,
        border = SignalYellowBorder,
        topGlow = SignalYellow.copy(alpha = 0.10f),
      )
    OpticalSignalHealth.CRITICAL ->
      OpticalPalette(
        accent = SignalRed,
        badgeBg = SignalRedBg,
        badgeInk = SignalRedInk,
        border = SignalRedBorder,
        topGlow = SignalRed.copy(alpha = 0.09f),
      )
    OpticalSignalHealth.UNKNOWN ->
      OpticalPalette(
        accent = SignalUnknownAccent,
        badgeBg = MaterialTheme.colorScheme.primaryContainer,
        badgeInk = MaterialTheme.colorScheme.onPrimaryContainer,
        border = SignalUnknownBorder,
        topGlow = SignalUnknownAccent.copy(alpha = 0.04f),
      )
  }
}

@Composable
fun LiveOpticalPowerCard(
  reading: OpticalPowerReading,
  isSyncing: Boolean = false,
  isBookingTechnician: Boolean = false,
  onBookTechnicianClick: (OpticalPowerReading) -> Unit = {},
  latestWifiCommand: WifiRouterCommandStatus? = null,
  onChangeWifiClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val health = reading.health
  val palette = paletteForHealth(health)

  val infiniteTransition = rememberInfiniteTransition(label = "optical_live_pulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "optical_pulse_alpha",
    )

  Surface(
    modifier = modifier.fillMaxWidth().testTag("live_optical_power_card"),
    shape = RoundedCornerShape(24.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.2.dp, palette.border),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(palette.topGlow, colorScheme.surface),
            ),
          )
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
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
              .background(palette.badgeBg),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector =
              when (health) {
                OpticalSignalHealth.CRITICAL -> Icons.Rounded.ErrorOutline
                OpticalSignalHealth.WARNING -> Icons.Rounded.WarningAmber
                else -> Icons.Rounded.Sensors
              },
            contentDescription = stringResource(id = R.string.optical_power_title),
            tint = palette.accent,
            modifier = Modifier.size(22.dp),
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.optical_power_title),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(id = R.string.optical_power_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Surface(
          modifier = Modifier.testTag("optical_power_status_badge"),
          shape = RoundedCornerShape(999.dp),
          color = palette.badgeBg,
          border = BorderStroke(1.dp, palette.border),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
          ) {
            Box(
              modifier =
                Modifier.size(7.dp)
                  .alpha(if (reading.hasTelemetry || isSyncing) pulseAlpha else 0.45f)
                  .clip(CircleShape)
                  .background(palette.accent),
            )
            Text(
              text = reading.statusBadgeLabel,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.3.sp,
                ),
              color = palette.badgeInk,
              maxLines = 1,
            )
          }
        }
      }

      // Hero Rx Power Reading
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.optical_power_rx_label),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = colorScheme.onSurfaceVariant,
          )
          Text(
            text = reading.formattedRxPower,
            style =
              MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-0.5).sp,
              ),
            color = if (health == OpticalSignalHealth.UNKNOWN) colorScheme.onSurface else palette.accent,
            modifier = Modifier.testTag("optical_power_rx_value"),
          )
        }

        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = stringResource(id = R.string.optical_power_pon_label),
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = palette.badgeBg,
            border = BorderStroke(1.dp, palette.border),
          ) {
            Text(
              text = reading.displayPonStatus,
              style =
                MaterialTheme.typography.labelMedium.copy(
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace,
                ),
              color = palette.badgeInk,
              maxLines = 1,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }

      // Visual dBm Spectrum Meter
      OpticalDbmMeterBar(
        reading = reading,
        indicatorColor = palette.accent,
      )

      // Telemetry Details Grid (zero OLT/ACS IP exposure)
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            label = stringResource(id = R.string.optical_power_tx_label),
            value = reading.formattedTxPower,
            modifier = Modifier.weight(1f).testTag("optical_power_tx_value"),
          )
          TelemetryTile(
            label = stringResource(id = R.string.optical_power_updated_label),
            value =
              reading.powerUpdatedAt?.let { OpticalPowerReading.formatUpdatedTimestamp(it) }
                ?: if (isSyncing) "Syncing…" else "--",
            modifier = Modifier.weight(1f).testTag("optical_power_updated_value"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            label = "PON Port",
            value = reading.pon.ifBlank { "--" },
            modifier = Modifier.weight(1f).testTag("optical_power_pon_port_value"),
          )
          TelemetryTile(
            label = "ONU ID",
            value = reading.onuId.ifBlank { "--" },
            modifier = Modifier.weight(1f).testTag("optical_power_onu_id_value"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TelemetryTile(
            label = if (reading.ontSerial.isNotBlank()) stringResource(id = R.string.optical_power_serial_label) else "ONT Serial / MAC",
            value = reading.ontSerial.ifBlank { reading.onuMac.ifBlank { "--" } },
            leadingIcon = Icons.Rounded.Router,
            modifier = Modifier.weight(1f).testTag("optical_power_serial_value"),
          )
          TelemetryTile(
            label = stringResource(id = R.string.optical_power_wifi_label),
            value = reading.wifiSsid.ifBlank { "--" },
            leadingIcon = Icons.Rounded.Wifi,
            modifier = Modifier.weight(1f).testTag("optical_power_wifi_ssid_value"),
          )
        }
      }

      // Contextual Status Message
      val statusNoteText =
        when {
          reading.isLos || health == OpticalSignalHealth.CRITICAL ->
            stringResource(id = R.string.optical_power_critical_note)
          reading.isOverpowered ->
            stringResource(id = R.string.optical_power_overpowered_note)
          health == OpticalSignalHealth.WARNING ->
            stringResource(id = R.string.optical_power_warning_note)
          health == OpticalSignalHealth.OPTIMAL ->
            stringResource(id = R.string.optical_power_healthy_note)
          else ->
            stringResource(id = R.string.optical_power_empty_note)
        }

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (health == OpticalSignalHealth.UNKNOWN) SignalUnknownBg else palette.badgeBg,
        border = BorderStroke(1.dp, palette.border),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector =
              when (health) {
                OpticalSignalHealth.OPTIMAL -> Icons.Rounded.CheckCircle
                OpticalSignalHealth.WARNING -> Icons.Rounded.WarningAmber
                OpticalSignalHealth.CRITICAL -> Icons.Rounded.ErrorOutline
                OpticalSignalHealth.UNKNOWN -> Icons.Rounded.Sensors
              },
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = statusNoteText,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = if (health == OpticalSignalHealth.UNKNOWN) colorScheme.onSurfaceVariant else palette.badgeInk,
          )
        }
      }

      // 1-Tap Raise Fiber Cut Ticket Button (shown whenever signal drops or goes LOS)
      AnimatedVisibility(
        visible = reading.needsTechnician,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        Button(
          onClick = { onBookTechnicianClick(reading) },
          enabled = !isBookingTechnician,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor =
                if (health == OpticalSignalHealth.CRITICAL) SignalRed else SignalYellowAccent,
              contentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 50.dp)
              .testTag("optical_power_raise_ticket_button"),
        ) {
          if (isBookingTechnician) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = Color.White,
              strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.optical_power_raising_ticket),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Build,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.optical_power_raise_ticket),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            )
          }
        }
      }

      // Remote Wi-Fi Settings (strictly Firestore-backed, zero OLT/ACS IP exposure)
      HorizontalDivider(
        color = colorScheme.outline.copy(alpha = 0.6f),
        thickness = 1.dp,
      )

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = stringResource(id = R.string.wifi_control_section_title),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = colorScheme.onSurface,
        )

        if (latestWifiCommand != null) {
          WifiCommandStatusBanner(
            command = latestWifiCommand,
            modifier = Modifier.testTag("wifi_control_live_status_banner"),
          )
        }

        OutlinedButton(
          onClick = onChangeWifiClick,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.45f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("change_wifi_settings_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Wifi,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.wifi_control_button),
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
private fun OpticalDbmMeterBar(
  reading: OpticalPowerReading,
  indicatorColor: Color,
) {
  val meterCd = stringResource(id = R.string.optical_power_meter_cd, reading.formattedRxPower)
  val rawFraction = reading.meterFraction
  val animatedFraction by
    animateFloatAsState(
      targetValue = rawFraction ?: 0.5f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessLow,
        ),
      label = "optical_meter_needle",
    )

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .semantics { contentDescription = meterCd }
        .testTag("optical_power_meter_bar"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(30.dp),
    ) {
      val trackHeight = 12.dp.toPx()
      val trackTop = (size.height - trackHeight) / 2f
      val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
      val width = size.width

      // Total span: -32.0 to -8.0 dBm (24.0 dBm)
      // Red: -32.0 to -27.5 (4.5 dBm = 18.75%)
      // Yellow: -27.5 to -24.0 (3.5 dBm = 14.58%)
      // Green: -24.0 to -8.0 (16.0 dBm = 66.67%)
      val redEnd = width * (4.5f / 24.0f)
      val yellowEnd = width * (8.0f / 24.0f)

      val alphaScale = if (rawFraction != null) 1f else 0.35f

      // Draw full smooth gradient spectrum for crisp optical aesthetic
      drawRoundRect(
        brush =
          Brush.horizontalGradient(
            0.0f to SignalRed.copy(alpha = alphaScale),
            (redEnd / width) to SignalRed.copy(alpha = alphaScale),
            ((redEnd + 2.dp.toPx()) / width).coerceAtMost(1f) to SignalYellow.copy(alpha = alphaScale),
            (yellowEnd / width) to SignalYellow.copy(alpha = alphaScale),
            ((yellowEnd + 2.dp.toPx()) / width).coerceAtMost(1f) to SignalGreen.copy(alpha = alphaScale),
            1.0f to SignalGreen.copy(alpha = alphaScale),
          ),
        topLeft = Offset(0f, trackTop),
        size = Size(width, trackHeight),
        cornerRadius = corner,
      )

      // Threshold tick dividers at -27.5 and -24.0 dBm
      val dividerStroke = 2.dp.toPx()
      drawLine(
        color = Color.White.copy(alpha = 0.92f),
        start = Offset(redEnd, trackTop),
        end = Offset(redEnd, trackTop + trackHeight),
        strokeWidth = dividerStroke,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.92f),
        start = Offset(yellowEnd, trackTop),
        end = Offset(yellowEnd, trackTop + trackHeight),
        strokeWidth = dividerStroke,
      )

      // Live animated needle marker when Rx power or LOS is present
      if (rawFraction != null) {
        val outerRadius = 11.dp.toPx()
        val markerX =
          (animatedFraction * width).coerceIn(outerRadius, width - outerRadius)
        val centerY = size.height / 2f

        // Halo ring
        drawCircle(
          color = indicatorColor.copy(alpha = 0.22f),
          radius = outerRadius + 3.dp.toPx(),
          center = Offset(markerX, centerY),
        )
        // Outer white ring
        drawCircle(
          color = Color.White,
          radius = outerRadius,
          center = Offset(markerX, centerY),
        )
        // Colored border
        drawCircle(
          color = indicatorColor,
          radius = outerRadius,
          center = Offset(markerX, centerY),
          style = Stroke(width = 3.dp.toPx()),
        )
        // Inner core dot
        drawCircle(
          color = indicatorColor,
          radius = 4.2.dp.toPx(),
          center = Offset(markerX, centerY),
        )
      }
    }

    // Numeric Scale Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      ScaleTickLabel("LOS / <-27.5", SignalRedInk)
      ScaleTickLabel("-24.1", SignalYellowInk)
      ScaleTickLabel("-24 dBm", SignalGreenInk)
      ScaleTickLabel("-8 dBm", SignalGreenInk)
    }

    // Zone Legend Row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ZoneLegendDot(
        color = SignalGreen,
        text = stringResource(id = R.string.optical_power_zone_green),
        modifier = Modifier.weight(1f),
      )
      ZoneLegendDot(
        color = SignalYellowAccent,
        text = stringResource(id = R.string.optical_power_zone_yellow),
        modifier = Modifier.weight(1f),
      )
      ZoneLegendDot(
        color = SignalRed,
        text = stringResource(id = R.string.optical_power_zone_red),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun ScaleTickLabel(text: String, color: Color) {
  Text(
    text = text,
    style =
      MaterialTheme.typography.labelSmall.copy(
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
      ),
    color = color.copy(alpha = 0.85f),
    maxLines = 1,
  )
}

@Composable
private fun ZoneLegendDot(
  color: Color,
  text: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Box(
        modifier = Modifier.size(6.dp).clip(CircleShape).background(color),
      )
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun TelemetryTile(
  label: String,
  value: String,
  leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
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
      if (leadingIcon != null) {
        Icon(
          imageVector = leadingIcon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(16.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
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
