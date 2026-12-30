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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tv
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ConnectedWifiDevice
import com.example.data.OpticalPowerReading
import com.example.data.RouterCommandStatus
import com.example.data.WifiRouterCommandStatus
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import java.util.Locale

/**
 * Customer Home Dashboard card backed by Firestore `olt_status_v2/GENIEACS_DEVICES`
 * (`devicesJson`) and `router_commands`. Displays live connected Wi-Fi clients (`name`, `ip`, `mac`)
 * with total device count plus 1-tap "🔄 Refresh Devices" and "🔒 Change Wi-Fi Name & Password".
 */
@Composable
fun ConnectedWifiDevicesCard(
  devices: List<ConnectedWifiDevice>,
  totalDeviceCount: Int,
  hasMatchedRouter: Boolean,
  lastUpdatedAt: java.util.Date? = null,
  latestRefreshCommand: WifiRouterCommandStatus? = null,
  isSubmittingRefresh: Boolean = false,
  refreshError: String? = null,
  onRefreshDevicesClick: () -> Unit = {},
  onChangeWifiClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val effectiveCount = maxOf(devices.size, totalDeviceCount)

  Surface(
    modifier = modifier.fillMaxWidth().testTag("whos_on_wifi_card"),
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 2.dp,
    border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.25f)),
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
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
          Text(
            text = stringResource(id = R.string.whos_on_wifi_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.whos_on_wifi_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }

        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (effectiveCount > 0) VerificationSuccessEmerald.copy(alpha = 0.14f)
            else colorScheme.surfaceVariant,
          border =
            BorderStroke(
              1.dp,
              if (effectiveCount > 0) VerificationSuccessEmerald.copy(alpha = 0.45f)
              else colorScheme.outline.copy(alpha = 0.6f),
            ),
          modifier = Modifier.testTag("whos_on_wifi_count_badge"),
        ) {
          Text(
            text = stringResource(id = R.string.whos_on_wifi_count_badge, effectiveCount),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
              ),
            color = if (effectiveCount > 0) VerificationSuccessEmerald else colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      if (lastUpdatedAt != null) {
        Text(
          text = "Synced ${OpticalPowerReading.formatUpdatedTimestamp(lastUpdatedAt)}",
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      if (devices.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.surfaceVariant.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth().testTag("whos_on_wifi_empty_state"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Router,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
            Text(
              text =
                stringResource(
                  id =
                    if (hasMatchedRouter) R.string.whos_on_wifi_empty_synced
                    else R.string.whos_on_wifi_empty_pending,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth().testTag("whos_on_wifi_device_list"),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            devices.forEachIndexed { index, device ->
              ConnectedDeviceRow(device = device)
              if (index < devices.lastIndex) {
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.45f))
              }
            }
          }
        }
      }

      if (latestRefreshCommand != null) {
        RefreshRouterStatusBanner(
          command = latestRefreshCommand,
          modifier = Modifier.testTag("whos_on_wifi_refresh_status"),
        )
      }

      if (!refreshError.isNullOrBlank()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = VerificationErrorRed.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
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
              text = refreshError,
              style = MaterialTheme.typography.bodySmall,
              color = VerificationErrorRed,
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onRefreshDevicesClick,
          enabled = !isSubmittingRefresh,
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.2.dp, colorScheme.primary.copy(alpha = 0.5f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("refresh_wifi_devices_button"),
        ) {
          if (isSubmittingRefresh) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.whos_on_wifi_refreshing),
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
              text = stringResource(id = R.string.whos_on_wifi_refresh_button),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Button(
          onClick = onChangeWifiClick,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
            ),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 48.dp)
              .testTag("whos_on_wifi_change_password_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.whos_on_wifi_change_password_button),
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
private fun ConnectedDeviceRow(device: ConnectedWifiDevice) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(CircleShape)
          .background(colorScheme.primaryContainer.copy(alpha = 0.7f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = iconForDevice(device),
        contentDescription = device.displayName,
        tint = colorScheme.primary,
        modifier = Modifier.size(18.dp),
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = device.displayName,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        if (device.interfaceType.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = colorScheme.primary.copy(alpha = 0.1f),
          ) {
            Text(
              text = device.interfaceType.uppercase(Locale.US),
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
              color = colorScheme.primary,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }

      Text(
        text = "IP: ${device.displayIp}  •  MAC: ${device.displayMac}",
        style =
          MaterialTheme.typography.labelSmall.copy(
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
          ),
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RefreshRouterStatusBanner(
  command: WifiRouterCommandStatus,
  modifier: Modifier = Modifier,
) {
  val status = command.normalizedStatus
  val (bgColor, borderColor, accentColor, icon, headline) =
    when (status) {
      RouterCommandStatus.COMPLETED ->
        RefreshBannerStyle(
          bgColor = VerificationSuccessEmerald.copy(alpha = 0.1f),
          borderColor = VerificationSuccessEmerald.copy(alpha = 0.4f),
          accentColor = VerificationSuccessEmerald,
          icon = Icons.Rounded.CheckCircle,
          headline = stringResource(id = R.string.whos_on_wifi_refresh_completed),
        )
      RouterCommandStatus.FAILED ->
        RefreshBannerStyle(
          bgColor = VerificationErrorRed.copy(alpha = 0.1f),
          borderColor = VerificationErrorRed.copy(alpha = 0.4f),
          accentColor = VerificationErrorRed,
          icon = Icons.Rounded.ErrorOutline,
          headline =
            command.statusMessage.ifBlank {
              stringResource(id = R.string.whos_on_wifi_refresh_failed)
            },
        )
      else ->
        RefreshBannerStyle(
          bgColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
          borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
          accentColor = MaterialTheme.colorScheme.primary,
          icon = Icons.Rounded.Schedule,
          headline = stringResource(id = R.string.whos_on_wifi_refresh_pending),
        )
    }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = bgColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = headline,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.14f),
      ) {
        Text(
          text = command.statusBadgeLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
          color = accentColor,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}

private data class RefreshBannerStyle(
  val bgColor: Color,
  val borderColor: Color,
  val accentColor: Color,
  val icon: ImageVector,
  val headline: String,
)

private fun iconForDevice(device: ConnectedWifiDevice): ImageVector {
  val lower = device.displayName.lowercase(Locale.US)
  return when {
    "tv" in lower || "fire" in lower || "androidtv" in lower || "samsung" in lower && "tv" in lower ->
      Icons.Rounded.Tv
    "macbook" in lower || "laptop" in lower || "desktop" in lower || "pc" in lower || "windows" in lower ->
      Icons.Rounded.Laptop
    "iphone" in lower || "galaxy" in lower || "redmi" in lower || "oneplus" in lower || "pixel" in lower || "vivo" in lower || "oppo" in lower || "realme" in lower || "phone" in lower ->
      Icons.Rounded.PhoneAndroid
    else -> Icons.Rounded.Devices
  }
}
