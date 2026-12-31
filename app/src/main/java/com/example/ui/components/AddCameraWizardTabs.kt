package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.cctv.ApSetupResult
import com.example.cctv.CameraHotspotItem
import com.example.cctv.CameraStickerQrParser
import com.example.cctv.CctvApHotspotHelper
import com.example.cctv.CctvBrand
import com.example.cctv.CctvLanDiscoveryHelper
import com.example.cctv.CctvQrAndSnapshotHelper
import com.example.cctv.CctvSmartConfigHelper
import com.example.cctv.DiscoveredCctvDevice
import com.example.cctv.LensQrFormat
import com.example.cctv.ParsedCameraSticker
import com.example.data.ConnectedWifiDevice
import com.example.ui.theme.AmberGold
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private tailrec fun Context.findActivityOrNull(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
  }

@Composable
fun LensQrPairingTab(
  ssid: String,
  password: String,
  onSsidChange: (String) -> Unit,
  onPasswordChange: (String) -> Unit,
  qrFormat: LensQrFormat,
  onQrFormatChange: (LensQrFormat) -> Unit,
  autoFilledFromRouter: Boolean,
  onHeardBeepClick: () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var passwordVisible by remember { mutableStateOf(false) }

  // Auto-boost screen brightness to 100% while displaying QR to camera lens (15–20 cm)
  DisposableEffect(context) {
    val window = context.findActivityOrNull()?.window
    val originalBrightness = window?.attributes?.screenBrightness ?: -1f
    if (window != null) {
      val lp = window.attributes
      lp.screenBrightness = 1.0f
      window.attributes = lp
    }
    onDispose {
      if (window != null) {
        val lp = window.attributes
        lp.screenBrightness = originalBrightness
        window.attributes = lp
      }
    }
  }

  val qrPayload = remember(ssid, password, qrFormat) {
    if (ssid.isBlank()) "" else qrFormat.formatPayload(ssid = ssid, password = password)
  }
  val qrBitmap = remember(qrPayload) {
    if (qrPayload.isBlank()) null else CctvQrAndSnapshotHelper.generateQrBitmap(qrPayload, 840)
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = AmberGold.copy(alpha = 0.14f),
      border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.BrightnessHigh,
          contentDescription = null,
          tint = AmberGold,
          modifier = Modifier.size(20.dp),
        )
        Text(
          text = "Screen boosted to 100% brightness. Hold phone 15–20 cm in front of the reset camera lens.",
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
          color = colorScheme.onSurface,
        )
      }
    }

    OutlinedTextField(
      value = ssid,
      onValueChange = onSsidChange,
      label = {
        Text(if (autoFilledFromRouter) "OneClick Wi-Fi SSID (Auto-filled)" else "Home Wi-Fi Name (SSID)")
      },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_lens_qr_ssid_input"),
    )
    OutlinedTextField(
      value = password,
      onValueChange = onPasswordChange,
      label = { Text("Wi-Fi Password") },
      singleLine = true,
      visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
      trailingIcon = {
        IconButton(onClick = { passwordVisible = !passwordVisible }) {
          Icon(
            imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
            contentDescription = if (passwordVisible) "Hide password" else "Show password",
          )
        }
      },
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_lens_qr_password_input"),
    )

    // Switcher for all 3 camera QR formats
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LensQrFormat.entries.forEach { fmt ->
        FilterChip(
          selected = qrFormat == fmt,
          onClick = { onQrFormatChange(fmt) },
          label = { Text(fmt.label, style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_qr_format_${fmt.name.lowercase()}"),
        )
      }
    }

    Text(
      text = qrFormat.subtitle,
      style = MaterialTheme.typography.labelSmall,
      color = colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    // Crisp 280.dp ZXing QR Container
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = Color.White,
      border = BorderStroke(2.dp, colorScheme.outline),
      tonalElevation = 0.dp,
      shadowElevation = 4.dp,
      modifier = Modifier.size(300.dp).testTag("cctv_lens_qr_container"),
    ) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
        if (qrBitmap != null) {
          Image(
            bitmap = qrBitmap.asImageBitmap(),
            contentDescription = "Camera pairing QR code",
            modifier = Modifier.size(280.dp),
          )
        } else {
          Text(
            text = "Enter your Wi-Fi name (SSID) above to generate a 280.dp Lens-Scan QR code.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.DarkGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(20.dp),
          )
        }
      }
    }

    if (qrPayload.isNotBlank()) {
      Text(
        text = qrPayload,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
        color = colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag("cctv_lens_qr_payload_preview"),
      )
    }

    Button(
      onClick = onHeardBeepClick,
      shape = RoundedCornerShape(14.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = VerificationSuccessEmerald,
          contentColor = Color.White,
        ),
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cctv_heard_beep_button"),
    ) {
      Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = "✅ I Heard the Beep — Connect",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
      )
    }
  }
}

@Composable
fun StickerQrScannerTab(
  parsedSticker: ParsedCameraSticker?,
  onCodeScanned: (String) -> Unit,
  onUseScannedSticker: (ParsedCameraSticker) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  var manualStickerText by remember { mutableStateOf("") }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CctvStickerScannerView(
      onCodeScanned = { raw -> onCodeScanned(raw) },
    )

    // Manual paste fallback for damaged stickers or testing
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = manualStickerText,
        onValueChange = { manualStickerText = it },
        label = { Text("Or paste sticker code / SN") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).testTag("cctv_sticker_manual_input"),
      )
      OutlinedButton(
        onClick = {
          if (manualStickerText.isNotBlank()) onCodeScanned(manualStickerText)
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_sticker_parse_button"),
      ) {
        Text("Parse")
      }
    }

    if (parsedSticker != null && parsedSticker.serialNumber.isNotBlank()) {
      Surface(
        shape = RoundedCornerShape(16.dp),
        color = VerificationSuccessEmerald.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("cctv_sticker_result_card"),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "Device Sticker Detected!",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = VerificationSuccessEmerald,
          )
          Text("Brand: ${parsedSticker.brand.displayName}", style = MaterialTheme.typography.bodySmall)
          Text(
            "Serial: ${parsedSticker.serialNumber}",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
          )
          if (parsedSticker.verifyCode.isNotBlank()) {
            Text(
              "Verify Code: ${parsedSticker.verifyCode}",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
          }
          if (parsedSticker.macAddress.isNotBlank()) {
            Text(
              "MAC: ${parsedSticker.macAddress}",
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
          }
          Button(
            onClick = { onUseScannedSticker(parsedSticker) },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("cctv_use_sticker_button"),
          ) {
            Text("Use This Camera / DVR Details")
          }
        }
      }
    } else {
      Text(
        text = "Supports CP Plus, TP-Link Tapo, Hikvision, Dahua, V380, Qubo & DVR box QR stickers.",
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun ApHotspotSetupTab(
  homeSsid: String,
  homePassword: String,
  onHomeSsidChange: (String) -> Unit,
  onHomePasswordChange: (String) -> Unit,
  onProceedToBrandPreset: (CctvBrand) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val colorScheme = MaterialTheme.colorScheme
  var hotspots by remember { mutableStateOf<List<CameraHotspotItem>>(emptyList()) }
  var selectedHotspot by remember { mutableStateOf("") }
  var isConnecting by remember { mutableStateOf(false) }
  var setupResult by remember { mutableStateOf<ApSetupResult?>(null) }
  var hasScannedOnce by remember { mutableStateOf(false) }

  val locationLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        hotspots = CctvApHotspotHelper.scanNearbyCameraHotspots(context)
        hasScannedOnce = true
      }
    }

  fun triggerHotspotScan() {
    val hasPerm =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasPerm) {
      locationLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
    } else {
      hotspots = CctvApHotspotHelper.scanNearbyCameraHotspots(context)
      hasScannedOnce = true
    }
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Reset the camera until it broadcasts its hotspot (Tapo_*, CP_*, IPC_*, MV*, Qubo_*, Cam_*), then push your OneClick Wi-Fi credentials directly.",
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      OutlinedButton(
        onClick = ::triggerHotspotScan,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("cctv_scan_ap_button"),
      ) {
        Icon(Icons.Rounded.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Scan Camera APs")
      }
      OutlinedButton(
        onClick = {
          runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.heightIn(min = 48.dp),
      ) {
        Text("Wi-Fi Settings")
      }
    }

    if (hotspots.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        hotspots.forEach { ap ->
          val selected = selectedHotspot == ap.ssid
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (selected) RoyalBluePrimary.copy(alpha = 0.12f) else colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, if (selected) RoyalBluePrimary else colorScheme.outline),
            modifier = Modifier.fillMaxWidth().clickable { selectedHotspot = ap.ssid },
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(ap.ssid, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Text("${ap.guessedBrand.displayName} • ${ap.rssiDbm} dBm", style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
              }
              if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = RoyalBluePrimary)
              }
            }
          }
        }
      }
    } else if (hasScannedOnce) {
      Text(
        text = "No camera hotspot found nearby yet. Enter it manually below or press the camera Reset button.",
        style = MaterialTheme.typography.labelSmall,
        color = AmberGold,
      )
    }

    OutlinedTextField(
      value = selectedHotspot,
      onValueChange = { selectedHotspot = it },
      label = { Text("Camera Hotspot SSID (e.g. Tapo_C200 / CP_1234 / MV5521)") },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_ap_ssid_input"),
    )
    OutlinedTextField(
      value = homeSsid,
      onValueChange = onHomeSsidChange,
      label = { Text("Your OneClick Wi-Fi Name (SSID)") },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = homePassword,
      onValueChange = onHomePasswordChange,
      label = { Text("Your OneClick Wi-Fi Password") },
      singleLine = true,
      visualTransformation = PasswordVisualTransformation(),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth(),
    )

    Button(
      onClick = {
        if (isConnecting) return@Button
        isConnecting = true
        setupResult = null
        scope.launch {
          setupResult =
            CctvApHotspotHelper.connectAndPushWifiCredentials(
              context = context,
              cameraApSsid = selectedHotspot,
              homeSsid = homeSsid,
              homePassword = homePassword,
            )
          isConnecting = false
        }
      },
      enabled = !isConnecting && selectedHotspot.isNotBlank(),
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cctv_ap_push_button"),
    ) {
      if (isConnecting) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Connecting via WifiNetworkSpecifier…")
      } else {
        Text("Connect & Push Wi-Fi Credentials")
      }
    }

    setupResult?.let { res ->
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (res.pushed) VerificationSuccessEmerald.copy(alpha = 0.12f) else AmberGold.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, if (res.pushed) VerificationSuccessEmerald else AmberGold),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(res.message, style = MaterialTheme.typography.bodySmall)
          OutlinedButton(
            onClick = {
              onProceedToBrandPreset(CctvApHotspotHelper.guessBrandFromHotspotSsid(selectedHotspot))
            },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Continue to Save Stream")
          }
        }
      }
    }
  }
}

@Composable
fun SmartConfigPairingTab(
  homeSsid: String,
  homePassword: String,
  onHomeSsidChange: (String) -> Unit,
  onHomePasswordChange: (String) -> Unit,
  onConnectedClick: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val colorScheme = MaterialTheme.colorScheme
  var activeJob by remember { mutableStateOf<Job?>(null) }
  var progress by remember { mutableFloatStateOf(0f) }
  var statusText by remember {
    mutableStateOf("Ready to broadcast Wi-Fi credentials via UDP SmartConfig or Acoustic Sound Chime.")
  }

  DisposableEffect(Unit) {
    onDispose { activeJob?.cancel() }
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Ideal for V380, Qubo, Tuya, and generic Wi-Fi cameras that support SmartConfig UDP packets or acoustic sound-wave pairing.",
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    OutlinedTextField(
      value = homeSsid,
      onValueChange = onHomeSsidChange,
      label = { Text("Home Wi-Fi Name (2.4 GHz recommended)") },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_smartconfig_ssid_input"),
    )
    OutlinedTextField(
      value = homePassword,
      onValueChange = onHomePasswordChange,
      label = { Text("Wi-Fi Password") },
      singleLine = true,
      visualTransformation = PasswordVisualTransformation(),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_smartconfig_password_input"),
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = {
          activeJob?.cancel()
          progress = 0f
          activeJob =
            scope.launch {
              val res =
                CctvSmartConfigHelper.broadcastSmartConfig(
                  context = context,
                  ssid = homeSsid,
                  password = homePassword,
                  durationMs = 10_000L,
                ) { pct, msg ->
                  progress = pct
                  statusText = msg
                }
              res.onFailure { statusText = it.localizedMessage ?: "SmartConfig failed." }
              activeJob = null
            }
        },
        enabled = activeJob == null && homeSsid.isNotBlank(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("cctv_start_smartconfig_button"),
      ) {
        Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("UDP Broadcast", style = MaterialTheme.typography.labelMedium)
      }

      Button(
        onClick = {
          activeJob?.cancel()
          progress = 0f
          activeJob =
            scope.launch {
              val res =
                CctvSmartConfigHelper.playAcousticChime(
                  ssid = homeSsid,
                  password = homePassword,
                ) { pct, msg ->
                  progress = pct
                  statusText = msg
                }
              res.onFailure { statusText = it.localizedMessage ?: "Sound chime failed." }
              activeJob = null
            }
        },
        enabled = activeJob == null && homeSsid.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED), contentColor = Color.White),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).heightIn(min = 50.dp).testTag("cctv_play_chime_button"),
      ) {
        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Sound Chime", style = MaterialTheme.typography.labelMedium)
      }
    }

    if (activeJob != null) {
      LinearProgressIndicator(
        progress = { progress },
        modifier = Modifier.fillMaxWidth().height(8.dp),
      )
      OutlinedButton(
        onClick = {
          activeJob?.cancel()
          activeJob = null
          statusText = "Broadcast stopped."
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Stop Pairing Broadcast")
      }
    }

    Surface(
      shape = RoundedCornerShape(12.dp),
      color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(
        text = statusText,
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurface,
        modifier = Modifier.padding(12.dp),
      )
    }

    Button(
      onClick = onConnectedClick,
      shape = RoundedCornerShape(14.dp),
      colors =
        ButtonDefaults.buttonColors(
          containerColor = VerificationSuccessEmerald,
          contentColor = Color.White,
        ),
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
      Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(modifier = Modifier.width(8.dp))
      Text("Camera Connected — Auto-Scan & Save")
    }
  }
}

@Composable
fun LanDiscoveryTab(
  connectedRouterHosts: List<ConnectedWifiDevice>,
  onSelectDevice: (DiscoveredCctvDevice) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val colorScheme = MaterialTheme.colorScheme
  var isScanning by remember { mutableStateOf(false) }
  var hasScanned by remember { mutableStateOf(false) }
  var discovered by remember(connectedRouterHosts) {
    mutableStateOf(CctvLanDiscoveryHelper.discoverFromGenieAcsHosts(connectedRouterHosts))
  }

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = "Scans your Wi-Fi subnet via ONVIF WS-Discovery + OneClick router hosts (`GENIEACS_DEVICES`) to detect IP cameras and 4 / 8 / 16-Channel DVRs in 1 tap.",
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    Button(
      onClick = {
        if (isScanning) return@Button
        isScanning = true
        scope.launch {
          discovered =
            CctvLanDiscoveryHelper.discoverOnLan(
              context = context,
              genieAcsHosts = connectedRouterHosts,
            )
          hasScanned = true
          isScanning = false
        }
      },
      enabled = !isScanning,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cctv_lan_scan_button"),
    ) {
      if (isScanning) {
        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Scanning ONVIF & Local Subnet…")
      } else {
        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Auto-Discover Cameras & DVRs")
      }
    }

    if (discovered.isEmpty()) {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(Icons.Rounded.Lan, contentDescription = null, tint = colorScheme.primary)
          Text(
            text =
              if (hasScanned) "No ONVIF/RTSP devices responded yet."
              else "Tap Auto-Discover to scan your Wi-Fi / LAN.",
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
          )
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        discovered.forEach { device ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().clickable { onSelectDevice(device) }.testTag("cctv_discovered_${device.ip}"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.Rounded.Router, contentDescription = null, tint = RoyalBluePrimary)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(
                    text = device.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${device.ip} • ${device.sourceLabel}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Surface(
                shape = RoundedCornerShape(50),
                color = RoyalBluePrimary.copy(alpha = 0.14f),
              ) {
                Text(
                  text = if (device.suggestedChannels > 1) "${device.suggestedChannels}-Ch DVR" else "Select",
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = RoyalBluePrimary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrandPresetUrlTab(
  selectedBrand: CctvBrand,
  onBrandSelected: (CctvBrand) -> Unit,
  cameraName: String,
  onCameraNameChange: (String) -> Unit,
  location: String,
  onLocationChange: (String) -> Unit,
  cameraIp: String,
  onCameraIpChange: (String) -> Unit,
  username: String,
  onUsernameChange: (String) -> Unit,
  password: String,
  onPasswordChange: (String) -> Unit,
  portText: String,
  onPortChange: (String) -> Unit,
  dvrChannelCount: Int,
  onDvrChannelCountChange: (Int) -> Unit,
  customStreamUrl: String,
  onCustomStreamUrlChange: (String) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val channelOptions = listOf(1, 4, 8, 16)

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "Choose Camera / DVR Brand Preset",
      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    )

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      CctvBrand.entries.forEach { brand ->
        FilterChip(
          selected = selectedBrand == brand,
          onClick = { onBrandSelected(brand) },
          label = { Text(brand.displayName, style = MaterialTheme.typography.labelSmall) },
          modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_brand_${brand.name.lowercase()}"),
        )
      }
    }

    OutlinedTextField(
      value = cameraName,
      onValueChange = onCameraNameChange,
      label = { Text("Camera / DVR Name") },
      placeholder = { Text("e.g. Main Gate / Shop DVR") },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_wizard_name_input"),
    )

    OutlinedTextField(
      value = location,
      onValueChange = onLocationChange,
      label = { Text("Location") },
      placeholder = { Text("e.g. Home Entrance / Shop") },
      singleLine = true,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("cctv_wizard_location_input"),
    )

    if (selectedBrand == CctvBrand.CUSTOM) {
      OutlinedTextField(
        value = customStreamUrl,
        onValueChange = onCustomStreamUrlChange,
        label = { Text("Stream URL (RTSP / HLS / HTTP)") },
        placeholder = { Text("rtsp://admin:pass@192.168.1.55:554/stream1") },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("cctv_wizard_custom_url_input"),
      )
    } else {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = cameraIp,
          onValueChange = onCameraIpChange,
          label = { Text("Camera / DVR LAN IP") },
          placeholder = { Text("192.168.1.55") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1.4f).testTag("cctv_wizard_ip_input"),
        )
        OutlinedTextField(
          value = portText,
          onValueChange = { input -> onPortChange(input.filter(Char::isDigit).take(5)) },
          label = { Text("Port") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(0.6f),
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = username,
          onValueChange = onUsernameChange,
          label = { Text("Username") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          value = password,
          onValueChange = onPasswordChange,
          label = { Text("Password / Verify Code") },
          singleLine = true,
          visualTransformation = PasswordVisualTransformation(),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.weight(1f).testTag("cctv_wizard_cam_password_input"),
        )
      }

      if (selectedBrand.supportsMultiChannelDvr) {
        Text(
          text = "Channels (Single Camera or DVR)",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          channelOptions.forEach { count ->
            FilterChip(
              selected = dvrChannelCount == count,
              onClick = { onDvrChannelCountChange(count) },
              label = { Text(if (count == 1) "1 Cam" else "$count-Ch DVR") },
              modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_dvr_ch_$count"),
            )
          }
        }
      }

      val previewUrl =
        if (cameraIp.isNotBlank()) {
          selectedBrand.buildRtspUrl(
            ip = cameraIp,
            username = username,
            password = password,
            port = portText.toIntOrNull() ?: selectedBrand.defaultPort,
            channel = 1,
          )
        } else {
          "rtsp://admin:<pass>@192.168.1.55:${selectedBrand.defaultPort}${selectedBrand.samplePathHint}"
        }
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "Preview Ch 1: $previewUrl",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(10.dp),
        )
      }
    }
  }
}
