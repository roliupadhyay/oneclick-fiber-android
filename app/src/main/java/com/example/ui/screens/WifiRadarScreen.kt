package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.MeshExtenderRequestResult
import com.example.ui.components.OneClickBackButton
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.ui.wifi.WifiDeadZoneUiState
import com.example.wifi.RoomSignalStatus
import com.example.wifi.RoomWifiScanResult
import com.example.wifi.WifiScanRoom
import com.example.wifi.WifiSignalTier
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiRadarScreen(
  uiState: WifiDeadZoneUiState,
  customerUserId: String = "",
  customerName: String = "",
  customerMobile: String = "",
  onStartMonitoring: () -> Unit,
  onStopMonitoring: () -> Unit,
  onRefreshNow: () -> Unit,
  onScanRoomClick: (WifiScanRoom) -> Unit = {},
  onClearRoomScansClick: () -> Unit = {},
  onRequestMeshExtenderClick: (userId: String, customerName: String, mobile: String) -> Unit = { _, _, _ -> },
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val signal = uiState.signal
  val colorScheme = MaterialTheme.colorScheme
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var guestName by rememberSaveable(customerName) { mutableStateOf(customerName) }
  var guestMobile by rememberSaveable(customerMobile) { mutableStateOf(customerMobile) }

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
    when (signal.qualityTier) {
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
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("wifi_radar_back_button"),
          )

          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.wifi_radar_screen_title),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
            )
            Text(
              text = stringResource(id = R.string.wifi_radar_screen_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        // Animated Circular Compose Radar Gauge Card (RSSI, Signal %, Link Speed & Band)
        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.25.dp, tierColor.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth().testTag("wifi_radar_gauge_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            WifiCircularRadarGauge(
              percent = signal.signalPercent,
              rssiDbm = signal.rssiDbm,
              linkSpeedMbps = signal.linkSpeedMbps,
              shortBandLabel = signal.shortBandLabel,
              isConnected = signal.isConnected,
              accentColor = tierColor,
            )

            // Inline Gauge Chips for Link Speed (Mbps) & Frequency Band (2.4 / 5 GHz)
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              GaugeStatChip(
                label =
                  if (signal.isConnected && signal.linkSpeedMbps > 0) {
                    "${signal.linkSpeedMbps} Mbps"
                  } else {
                    "-- Mbps"
                  },
                accentColor = ElectricCyan,
              )
              GaugeStatChip(
                label = signal.shortBandLabel,
                accentColor =
                  if (signal.frequencyMhz >= 4900) VerificationSuccessEmerald else AmberGold,
              )
              GaugeStatChip(
                label = if (signal.isConnected) "${signal.rssiDbm} dBm" else "Offline",
                accentColor = tierColor,
              )
            }

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = tierColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, tierColor.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("wifi_radar_advice_card"),
            ) {
              Text(
                text = signal.adviceText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              )
            }
          }
        }

        // Fine Location Permission prompt so Android WifiManager returns full SSID + signal info cleanly
        if (!signal.hasLocationPermission || signal.needsLocationPermissionForSsid) {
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
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
                    .heightIn(min = 48.dp)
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

        // Room-by-Room Wi-Fi Coverage Report Card
        RoomCoverageReportCard(
          uiState = uiState,
          onScanRoomClick = onScanRoomClick,
          onClearScansClick = onClearRoomScansClick,
        )

        // Mesh Extender Recommendation Card whenever any room has weak signal (< -72 dBm or < 50%)
        AnimatedVisibility(visible = uiState.hasWeakRooms) {
          MeshExtenderRecommendationCard(
            weakRooms = uiState.weakRoomScans,
            customerUserId = customerUserId,
            guestName = guestName,
            onGuestNameChange = { guestName = it },
            guestMobile = guestMobile,
            onGuestMobileChange = { input ->
              guestMobile = input.filter(Char::isDigit).take(10)
            },
            isSubmitting = uiState.isSubmittingMeshRequest,
            requestResult = uiState.meshRequestResult,
            requestError = uiState.meshRequestError,
            onRequestMeshClick = {
              onRequestMeshExtenderClick(
                customerUserId,
                guestName.trim(),
                guestMobile.trim(),
              )
            },
          )
        }

        val displaySsid =
          when {
            !signal.isConnected -> stringResource(id = R.string.wifi_radar_ssid_unavailable)
            !signal.ssid.isNullOrBlank() -> signal.ssid
            signal.needsLocationPermissionForSsid ->
              stringResource(id = R.string.wifi_radar_ssid_permission_needed)
            signal.isLocationServiceDisabled ->
              stringResource(id = R.string.wifi_radar_ssid_location_off)
            else -> "Connected Wi-Fi"
          }

        // Live Telemetry 2x2 Grid
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          WifiMetricTile(
            icon = if (signal.isConnected) Icons.Rounded.Wifi else Icons.Rounded.SignalWifiOff,
            label = stringResource(id = R.string.wifi_radar_ssid_label),
            value = displaySsid,
            accentColor = if (signal.isConnected) ElectricCyan else colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).testTag("wifi_metric_ssid"),
          )
          WifiMetricTile(
            icon = Icons.Rounded.Router,
            label = stringResource(id = R.string.wifi_radar_band_label),
            value =
              if (signal.frequencyMhz > 0 && signal.isConnected) {
                "${signal.bandLabel} (${signal.frequencyMhz} MHz)"
              } else {
                signal.bandLabel
              },
            accentColor =
              if (signal.frequencyMhz >= 4900) VerificationSuccessEmerald else AmberGold,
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
              if (signal.isConnected && signal.linkSpeedMbps > 0) {
                "${signal.linkSpeedMbps} Mbps"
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
              if (signal.isConnected) {
                "${signal.rssiDbm} dBm (${signal.signalPercent}%)"
              } else {
                "Offline"
              },
            accentColor = tierColor,
            modifier = Modifier.weight(1f).testTag("wifi_metric_signal"),
          )
        }

        if (!signal.isConnected || !signal.isWifiEnabled) {
          OutlinedButton(
            onClick = {
              runCatching {
                context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
              }
            },
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("wifi_open_settings_button"),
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
private fun RoomCoverageReportCard(
  uiState: WifiDeadZoneUiState,
  onScanRoomClick: (WifiScanRoom) -> Unit,
  onClearScansClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val scannedCount = uiState.orderedScannedRooms.size
  val weakCount = uiState.weakRoomScans.size

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.25.dp, RoyalBluePrimary.copy(alpha = 0.32f)),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("wifi_coverage_report_card"),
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
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                  Brush.linearGradient(colors = listOf(RoyalBluePrimary, Color(0xFF7C3AED)))
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.MyLocation,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.wifi_deadzone_scanner_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.wifi_deadzone_scanner_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (!uiState.scanNotice.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = AmberGold.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = uiState.scanNotice,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colorScheme.onSurface,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      if (scannedCount > 0) {
        val summaryAccent =
          if (weakCount > 0) VerificationErrorRed else VerificationSuccessEmerald
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = summaryAccent.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, summaryAccent.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("wifi_coverage_summary_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (weakCount > 0) {
                  "$scannedCount/${WifiScanRoom.entries.size} rooms scanned • $weakCount dead-zone(s)"
                } else {
                  "$scannedCount/${WifiScanRoom.entries.size} rooms scanned • Strong coverage"
                },
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              color = summaryAccent,
              modifier = Modifier.weight(1f),
            )
            TextButton(
              onClick = onClearScansClick,
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("wifi_clear_scans_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = stringResource(id = R.string.wifi_deadzone_clear_scans),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              )
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        WifiScanRoom.entries.forEach { room ->
          val scan = uiState.roomScans[room]
          RoomScanRow(
            room = room,
            scan = scan,
            onScanClick = { onScanRoomClick(room) },
          )
        }
      }
    }
  }
}

@Composable
private fun RoomScanRow(
  room: WifiScanRoom,
  scan: RoomWifiScanResult?,
  onScanClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val statusColor =
    when (scan?.status) {
      RoomSignalStatus.STRONG -> VerificationSuccessEmerald
      RoomSignalStatus.FAIR -> AmberGold
      RoomSignalStatus.WEAK_DEAD_ZONE -> VerificationErrorRed
      null -> colorScheme.onSurfaceVariant
    }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color =
      if (scan?.isWeakOrDeadZone == true) VerificationErrorRed.copy(alpha = 0.06f)
      else colorScheme.surfaceVariant.copy(alpha = 0.4f),
    border =
      BorderStroke(
        1.dp,
        if (scan != null) statusColor.copy(alpha = 0.45f)
        else colorScheme.outline.copy(alpha = 0.5f),
      ),
    modifier = Modifier.fillMaxWidth().testTag("wifi_room_row_${room.name.lowercase()}"),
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
            Modifier.size(10.dp)
              .clip(CircleShape)
              .background(statusColor)
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = room.displayName,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            if (scan != null) {
              Surface(
                shape = RoundedCornerShape(50),
                color = statusColor.copy(alpha = 0.16f),
              ) {
                Text(
                  text = scan.status.label,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                  ),
                  color = statusColor,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text =
              if (scan != null) {
                "${scan.rssiDbm} dBm (${scan.signalPercent}%) • ${scan.shortBand} • ${scan.linkSpeedMbps} Mbps"
              } else {
                "Not scanned yet — walk here & tap Scan Room"
              },
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      OutlinedButton(
        onClick = onScanClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.55f)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier =
          Modifier.heightIn(min = 48.dp)
            .testTag("wifi_scan_room_${room.name.lowercase()}"),
      ) {
        Text(
          text =
            stringResource(
              id =
                if (scan == null) R.string.wifi_deadzone_scan_room_cta
                else R.string.wifi_deadzone_rescan_room_cta,
            ),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = RoyalBluePrimary,
        )
      }
    }
  }
}

@Composable
private fun MeshExtenderRecommendationCard(
  weakRooms: List<RoomWifiScanResult>,
  customerUserId: String,
  guestName: String,
  onGuestNameChange: (String) -> Unit,
  guestMobile: String,
  onGuestMobileChange: (String) -> Unit,
  isSubmitting: Boolean,
  requestResult: MeshExtenderRequestResult?,
  requestError: String?,
  onRequestMeshClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val hasAccountIdentity = customerUserId.isNotBlank() && guestMobile.length == 10

  Surface(
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.5.dp, VerificationErrorRed.copy(alpha = 0.55f)),
    tonalElevation = 3.dp,
    shadowElevation = 4.dp,
    modifier = Modifier.fillMaxWidth().testTag("wifi_mesh_recommendation_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(42.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(
                Brush.linearGradient(colors = listOf(VerificationErrorRed, Color(0xFFEA580C)))
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.RocketLaunch,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.wifi_mesh_rec_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.wifi_mesh_rec_subtitle, weakRooms.size),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(14.dp),
        color = VerificationErrorRed.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "WEAK ROOMS DETECTED (< -72 dBm or < 50%)",
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.5.sp,
            ),
            color = VerificationErrorRed,
          )
          weakRooms.forEach { scan ->
            Text(
              text = "• ${scan.reportDetailText}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = colorScheme.onSurface,
            )
          }
        }
      }

      if (requestResult != null) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = VerificationSuccessEmerald.copy(alpha = 0.12f),
          border = BorderStroke(1.2.dp, VerificationSuccessEmerald.copy(alpha = 0.5f)),
          modifier = Modifier.fillMaxWidth().testTag("wifi_mesh_request_success_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = stringResource(id = R.string.wifi_mesh_requested_title),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = VerificationSuccessEmerald,
              )
              Text(
                text = stringResource(id = R.string.wifi_mesh_requested_body, requestResult.trackId),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurface,
              )
            }
          }
        }
      } else {
        if (!hasAccountIdentity) {
          HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.4f))
          OutlinedTextField(
            value = guestName,
            onValueChange = onGuestNameChange,
            label = { Text(stringResource(id = R.string.field_full_name)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("wifi_mesh_guest_name_input"),
          )
          OutlinedTextField(
            value = guestMobile,
            onValueChange = onGuestMobileChange,
            label = { Text(stringResource(id = R.string.dashboard_mobile)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("wifi_mesh_guest_mobile_input"),
          )
        }

        if (!requestError.isNullOrBlank()) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              tint = VerificationErrorRed,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = requestError,
              style = MaterialTheme.typography.bodySmall,
              color = VerificationErrorRed,
            )
          }
        }

        Button(
          onClick = onRequestMeshClick,
          enabled = !isSubmitting,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalBluePrimary,
              contentColor = Color.White,
            ),
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 50.dp)
              .testTag("wifi_request_mesh_button"),
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = Color.White,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.wifi_mesh_requesting_button),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.RocketLaunch,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(id = R.string.wifi_mesh_request_button),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GaugeStatChip(
  label: String,
  accentColor: Color,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = accentColor.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
      ),
      color = accentColor,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun WifiCircularRadarGauge(
  percent: Int,
  rssiDbm: Int,
  linkSpeedMbps: Int,
  shortBandLabel: String,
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

      drawArc(
        color = trackColor,
        startAngle = 135f,
        sweepAngle = 270f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
      )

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
      if (isConnected) {
        Text(
          text =
            if (linkSpeedMbps > 0) "$shortBandLabel • ${linkSpeedMbps} Mbps"
            else shortBandLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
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
