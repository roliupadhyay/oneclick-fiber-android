package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.example.data.LatencyTier
import com.example.data.PingMeasurementResult
import com.example.data.RouterCommandStatus
import com.example.data.WifiRouterCommandStatus
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun TurboGamingModeCard(
  isGamingModeEnabled: Boolean,
  isSubmittingToggle: Boolean,
  latestGamingCommand: WifiRouterCommandStatus? = null,
  toggleError: String? = null,
  pingResult: PingMeasurementResult = PingMeasurementResult(),
  isMeasuringPing: Boolean = false,
  onToggleGamingMode: (Boolean) -> Unit,
  onMeasurePingClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val activeAccent = if (isGamingModeEnabled) Color(0xFF7C3AED) else RoyalBluePrimary

  val pingBadgeColor =
    when (pingResult.tier) {
      LatencyTier.ULTRA_LOW -> VerificationSuccessEmerald
      LatencyTier.GOOD_WFH -> Color(0xFF0284C7)
      LatencyTier.HIGH -> GoldAmber
      LatencyTier.UNREACHABLE -> VerificationErrorRed
      LatencyTier.IDLE -> colorScheme.onSurfaceVariant
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("turbo_gaming_mode_card"),
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.3.dp, activeAccent.copy(alpha = 0.36f)),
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
          modifier = Modifier.weight(1f).padding(end = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                  Brush.linearGradient(
                    colors =
                      if (isGamingModeEnabled) listOf(Color(0xFF7C3AED), RoyalBluePrimary)
                      else listOf(RoyalBluePrimary, Color(0xFF0284C7))
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.SportsEsports,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.gaming_mode_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.gaming_mode_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        Switch(
          checked = isGamingModeEnabled,
          onCheckedChange = onToggleGamingMode,
          enabled = !isSubmittingToggle,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = Color.White,
              checkedTrackColor = Color(0xFF7C3AED),
            ),
          modifier = Modifier.testTag("turbo_gaming_mode_switch"),
        )
      }

      // Live Mode & Ping Metric Box
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = activeAccent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = activeAccent,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  stringResource(
                    id =
                      if (isGamingModeEnabled) R.string.gaming_mode_toggle_on
                      else R.string.gaming_mode_toggle_off,
                  ),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = activeAccent,
              )
            }

            Surface(
              shape = RoundedCornerShape(50),
              color = pingBadgeColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, pingBadgeColor.copy(alpha = 0.4f)),
              modifier = Modifier.testTag("turbo_gaming_latency_badge"),
            ) {
              Text(
                text = pingResult.badgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace,
                  fontSize = 10.sp,
                ),
                color = pingBadgeColor,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(id = R.string.gaming_mode_ping_label),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
              val pingHeadline =
                when {
                  isMeasuringPing -> "Measuring…"
                  pingResult.avgMs != null -> "${pingResult.avgMs} ms"
                  !pingResult.errorMessage.isNullOrBlank() -> "Offline"
                  else -> "-- ms"
                }
              Text(
                text = pingHeadline,
                style = MaterialTheme.typography.headlineSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontFamily = FontFamily.Monospace,
                ),
                color = pingBadgeColor,
                modifier = Modifier.testTag("turbo_gaming_ping_value"),
              )
              if (pingResult.minMs != null && pingResult.jitterMs != null) {
                Text(
                  text = "Min ${pingResult.minMs} ms • Max ${pingResult.maxMs} ms • Jitter ${pingResult.jitterMs} ms",
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              } else if (!pingResult.errorMessage.isNullOrBlank()) {
                Text(
                  text = pingResult.errorMessage,
                  style = MaterialTheme.typography.labelSmall,
                  color = VerificationErrorRed,
                )
              }
            }

            OutlinedButton(
              onClick = onMeasurePingClick,
              enabled = !isMeasuringPing,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.2.dp, activeAccent.copy(alpha = 0.55f)),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("turbo_gaming_test_ping_button"),
            ) {
              if (isMeasuringPing) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                  color = activeAccent,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(id = R.string.gaming_mode_testing_ping),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.NetworkPing,
                  contentDescription = null,
                  tint = activeAccent,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(id = R.string.gaming_mode_test_ping),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = activeAccent,
                )
              }
            }
          }
        }
      }

      if (latestGamingCommand != null) {
        GamingModeStatusBanner(command = latestGamingCommand)
      }

      if (!toggleError.isNullOrBlank()) {
        Text(
          text = toggleError,
          style = MaterialTheme.typography.bodySmall,
          color = VerificationErrorRed,
        )
      }
    }
  }
}

@Composable
private fun GamingModeStatusBanner(command: WifiRouterCommandStatus) {
  val status = command.normalizedStatus
  val targetLabel = if (command.enabled == true) "Turbo Gaming & WFH ON" else "Standard Mode"
  val (accent, icon, message) =
    when (status) {
      RouterCommandStatus.COMPLETED ->
        Triple(VerificationSuccessEmerald, Icons.Rounded.CheckCircle, "QoS applied: $targetLabel")
      RouterCommandStatus.FAILED ->
        Triple(
          VerificationErrorRed,
          Icons.Rounded.ErrorOutline,
          command.statusMessage.ifBlank { "Unable to update QoS mode on router" },
        )
      else ->
        Triple(
          Color(0xFF7C3AED),
          Icons.Rounded.Schedule,
          "Syncing $targetLabel to router…",
        )
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth().testTag("turbo_gaming_command_status"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.15f)) {
        Text(
          text = command.statusBadgeLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
          color = accent,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}
