package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.wifi.WifiSignalReading
import com.example.wifi.WifiSignalTier
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WifiRadarScreen(
  uiState: WifiSignalReading,
  onStartMonitoring: () -> Unit,
  onStopMonitoring: () -> Unit,
  onRefreshNow: () -> Unit,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val colorScheme = MaterialTheme.colorScheme
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    onStartMonitoring()
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START,
        Lifecycle.Event.ON_RESUME -> onStartMonitoring()
        Lifecycle.Event.ON_PAUSE -> onStopMonitoring()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
      onStopMonitoring()
    }
  }

  val locationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
      onRefreshNow()
    }

  val tierColor =
    when (uiState.qualityTier) {
      WifiSignalTier.EXCELLENT -> VerificationSuccessEmerald
      WifiSignalTier.MODERATE -> AmberGold
      WifiSignalTier.WEAK -> VerificationErrorRed
      WifiSignalTier.DISCONNECTED -> colorScheme.onSurfaceVariant
    }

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
                  colorScheme.primary.copy(alpha = 0.08f),
                  colorScheme.background,
                  colorScheme.background,
                )
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 560.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("wifi_radar_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.wifi_radar_screen_title),
              style = MaterialTheme.typography.headlineSmall,
              color = colorScheme.onBackground,
            )
            Text(
              text = stringResource(id = R.string.wifi_radar_screen_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        // Animated Circular Compose Radar Gauge Card
        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.25.dp, tierColor.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth().testTag("wifi_radar_gauge_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            WifiCircularRadarGauge(
              percent = uiState.signalPercent,
              rssiDbm = uiState.rssiDbm,
              isConnected = uiState.isConnected,
              accentColor = tierColor,
            )

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = tierColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, tierColor.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("wifi_radar_advice_card"),
            ) {
              Text(
                text = uiState.adviceText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              )
            }
          }
        }

        // Optional Location Permission prompt so Android reveals SSID cleanly
        if (uiState.needsLocationPermissionForSsid) {
          Surface(
            shape = MaterialTheme.shapes.large,
            color = colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().testTag("wifi_radar_location_prompt"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.LocationOn,
                  contentDescription = null,
                  tint = colorScheme.secondary,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text = stringResource(id = R.string.wifi_radar_grant_location_title),
                  style = MaterialTheme.typography.titleSmall,
                  color = colorScheme.onSurface,
                )
              }
              Text(
                text = stringResource(id = R.string.wifi_radar_grant_location_body),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
              Button(
                onClick = {
                  runCatching {
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                  }
                },
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.secondary,
                    contentColor = colorScheme.onSecondary,
                  ),
                modifier =
                  Modifier.fillMaxWidth()
                    .height(48.dp)
                    .testTag("wifi_radar_grant_location_button"),
              ) {
                Text(
                  text = stringResource(id = R.string.wifi_radar_grant_location_button),
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }

        val displaySsid =
          when {
            !uiState.isConnected -> stringResource(id = R.string.wifi_radar_ssid_unavailable)
            !uiState.ssid.isNullOrBlank() -> uiState.ssid
            uiState.needsLocationPermissionForSsid ->
              stringResource(id = R.string.wifi_radar_ssid_permission_needed)
            uiState.isLocationServiceDisabled ->
              stringResource(id = R.string.wifi_radar_ssid_location_off)
            else -> "Connected Wi-Fi"
          }

        // Live Telemetry 2x2 Grid
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          WifiMetricTile(
            icon = if (uiState.isConnected) Icons.Rounded.Wifi else Icons.Rounded.SignalWifiOff,
            label = stringResource(id = R.string.wifi_radar_ssid_label),
            value = displaySsid,
            accentColor = if (uiState.isConnected) ElectricCyan else colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).testTag("wifi_metric_ssid"),
          )
          WifiMetricTile(
            icon = Icons.Rounded.Router,
            label = stringResource(id = R.string.wifi_radar_band_label),
            value =
              if (uiState.frequencyMhz > 0 && uiState.isConnected) {
                "${uiState.bandLabel} (${uiState.frequencyMhz} MHz)"
              } else {
                uiState.bandLabel
              },
            accentColor =
              if (uiState.frequencyMhz >= 4900) VerificationSuccessEmerald else AmberGold,
            modifier = Modifier.weight(1f).testTag("wifi_metric_band"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          WifiMetricTile(
            icon = Icons.Rounded.Speed,
            label = stringResource(id = R.string.wifi_radar_speed_label),
            value =
              if (uiState.isConnected && uiState.linkSpeedMbps > 0) {
                "${uiState.linkSpeedMbps} Mbps"
              } else {
                "— Mbps"
              },
            accentColor = ElectricCyan,
            modifier = Modifier.weight(1f).testTag("wifi_metric_speed"),
          )
          WifiMetricTile(
            icon = Icons.Rounded.NetworkCheck,
            label = stringResource(id = R.string.wifi_radar_signal_label),
            value =
              if (uiState.isConnected) {
                "${uiState.rssiDbm} dBm (${uiState.signalPercent}%)"
              } else {
                "Offline"
              },
            accentColor = tierColor,
            modifier = Modifier.weight(1f).testTag("wifi_metric_signal"),
          )
        }

        if (!uiState.isConnected || !uiState.isWifiEnabled) {
          OutlinedButton(
            onClick = {
              runCatching {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
              }
            },
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wifi_open_settings_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = stringResource(id = R.string.wifi_radar_open_wifi_settings),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        // Best Router Spot Tips
        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = stringResource(id = R.string.wifi_radar_tips_heading),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
            }
            TipBulletRow(stringResource(id = R.string.wifi_radar_tip_1))
            TipBulletRow(stringResource(id = R.string.wifi_radar_tip_2))
            TipBulletRow(stringResource(id = R.string.wifi_radar_tip_3))
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
private fun WifiCircularRadarGauge(
  percent: Int,
  rssiDbm: Int,
  isConnected: Boolean,
  accentColor: Color,
) {
  val animatedFraction by
    animateFloatAsState(
      targetValue = if (isConnected) (percent / 100f).coerceIn(0f, 1f) else 0f,
      animationSpec = tween(durationMillis = 480),
      label = "wifi_signal_arc",
    )

  val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
  val sweepAngle by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 2800, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "radar_angle",
    )

  val trackColor = MaterialTheme.colorScheme.outline

  Box(
    modifier = Modifier.size(210.dp),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val diameter = size.minDimension
      val strokePx = 14.dp.toPx()
      val inset = strokePx / 2f + 6.dp.toPx()
      val arcSize = Size(diameter - inset * 2, diameter - inset * 2)
      val topLeft = Offset(inset, inset)
      val center = Offset(size.width / 2f, size.height / 2f)
      val radius = arcSize.width / 2f

      // Radar concentric rings
      drawCircle(
        color = accentColor.copy(alpha = 0.14f),
        radius = radius * 0.72f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )
      drawCircle(
        color = accentColor.copy(alpha = 0.12f),
        radius = radius * 0.44f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
      )

      // Live rotating radar sweep beam when connected
      if (isConnected) {
        drawArc(
          brush =
            Brush.sweepGradient(
              0f to Color.Transparent,
              0.75f to accentColor.copy(alpha = 0.18f),
              1f to accentColor.copy(alpha = 0.42f),
              center = center,
            ),
          startAngle = sweepAngle - 75f,
          sweepAngle = 75f,
          useCenter = true,
          topLeft = topLeft,
          size = arcSize,
        )
        val rad = Math.toRadians(sweepAngle.toDouble())
        drawLine(
          color = accentColor.copy(alpha = 0.5f),
          start = center,
          end =
            Offset(
              x = center.x + (radius * 0.9f * cos(rad)).toFloat(),
              y = center.y + (radius * 0.9f * sin(rad)).toFloat(),
            ),
          strokeWidth = 1.5.dp.toPx(),
        )
      }

      // Outer background gauge track (270 degrees)
      drawArc(
        color = trackColor,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

      // Active percentage arc
      if (animatedFraction > 0.01f) {
        drawArc(
          color = accentColor,
          startAngle = 135f,
          sweepAngle = 270f * animatedFraction,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
      }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = if (isConnected) "$percent%" else "OFF",
        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
        color = if (isConnected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = if (isConnected) "$rssiDbm dBm" else "No Wi-Fi",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun WifiMetricTile(
  icon: ImageVector,
  label: String,
  value: String,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun TipBulletRow(text: String) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = "•",
      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.primary,
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
