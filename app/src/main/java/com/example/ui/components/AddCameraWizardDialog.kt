package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.cctv.CameraPairingMethod
import com.example.cctv.CameraStickerQrParser
import com.example.cctv.CctvBrand
import com.example.cctv.LensQrFormat
import com.example.cctv.ParsedCameraSticker
import com.example.data.ConnectedWifiDevice
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.wifi.WifiRadarHelper

data class CameraWizardSaveRequest(
  val cameraName: String,
  val location: String,
  val streamUrls: List<String>,
  val brand: CctvBrand,
  val serialNumber: String,
  val verifyCode: String,
  val cameraIp: String,
  val pairingMethod: CameraPairingMethod,
  val totalChannels: Int,
)

@Composable
fun AddCameraWizardDialog(
  defaultWifiSsid: String,
  connectedRouterHosts: List<ConnectedWifiDevice>,
  isSaving: Boolean,
  errorMessage: String?,
  existingCameraCount: Int,
  onSaveRequest: (CameraWizardSaveRequest) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val phoneWifiSsid = remember(context) {
    runCatching { WifiRadarHelper.readCurrentWifiState(context).ssid.orEmpty() }.getOrDefault("")
  }
  val resolvedSsid = defaultWifiSsid.ifBlank { phoneWifiSsid }
  val autoFilledFromRouter = defaultWifiSsid.isNotBlank()

  var activeMethod by rememberSaveable { mutableStateOf(CameraPairingMethod.LENS_QR) }
  var wifiSsid by rememberSaveable(resolvedSsid) { mutableStateOf(resolvedSsid) }
  var wifiPassword by rememberSaveable { mutableStateOf("") }
  var qrFormat by rememberSaveable { mutableStateOf(LensQrFormat.WIFI_STANDARD) }

  var parsedSticker by remember { mutableStateOf<ParsedCameraSticker?>(null) }

  var selectedBrand by rememberSaveable { mutableStateOf(CctvBrand.CP_PLUS) }
  var cameraName by rememberSaveable { mutableStateOf("") }
  var location by rememberSaveable { mutableStateOf("Home Entrance") }
  var cameraIp by rememberSaveable { mutableStateOf("") }
  var camUsername by rememberSaveable { mutableStateOf("admin") }
  var camPassword by rememberSaveable { mutableStateOf("") }
  var portText by rememberSaveable { mutableStateOf("554") }
  var dvrChannelCount by rememberSaveable { mutableIntStateOf(1) }
  var customStreamUrl by rememberSaveable { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }

  var wasSaving by remember { mutableStateOf(false) }
  val initialCount = remember { existingCameraCount }
  LaunchedEffect(isSaving) { if (isSaving) wasSaving = true }
  LaunchedEffect(existingCameraCount, isSaving, errorMessage) {
    if (existingCameraCount > initialCount && wasSaving && !isSaving && errorMessage.isNullOrBlank()) {
      onDismiss()
    }
  }

  Dialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().testTag("cctv_add_wizard_dialog"),
      color = colorScheme.background,
    ) {
      Column(
        modifier =
          Modifier.fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
      ) {
        // Header Bar
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(colorScheme.surface)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
            Text(
              text = "Add / Reset Camera & DVR",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = activeMethod.subtitle,
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
          IconButton(
            onClick = { if (!isSaving) onDismiss() },
            modifier = Modifier.testTag("cctv_wizard_close_button"),
          ) {
            Icon(Icons.Rounded.Close, contentDescription = "Close wizard")
          }
        }
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        // 6-Method Scrollable Selector Bar
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(colorScheme.surface)
              .horizontalScroll(rememberScrollState())
              .padding(horizontal = 14.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CameraPairingMethod.entries.forEach { method ->
            FilterChip(
              selected = activeMethod == method,
              onClick = {
                localError = null
                activeMethod = method
              },
              label = {
                Text(
                  text = method.shortTitle,
                  style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (activeMethod == method) FontWeight.Bold else FontWeight.Normal,
                  ),
                )
              },
              modifier =
                Modifier.heightIn(min = 48.dp)
                  .testTag("cctv_method_tab_${method.storageKey}"),
            )
          }
        }
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.45f))

        // Active Method Content
        Column(
          modifier =
            Modifier.weight(1f)
              .verticalScroll(rememberScrollState())
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          when (activeMethod) {
            CameraPairingMethod.LENS_QR ->
              LensQrPairingTab(
                ssid = wifiSsid,
                password = wifiPassword,
                onSsidChange = { wifiSsid = it },
                onPasswordChange = { wifiPassword = it },
                qrFormat = qrFormat,
                onQrFormatChange = { qrFormat = it },
                autoFilledFromRouter = autoFilledFromRouter,
                onHeardBeepClick = {
                  activeMethod = CameraPairingMethod.LAN_DISCOVERY
                },
              )

            CameraPairingMethod.STICKER_QR ->
              StickerQrScannerTab(
                parsedSticker = parsedSticker,
                onCodeScanned = { raw ->
                  parsedSticker = CameraStickerQrParser.parse(raw)
                },
                onUseScannedSticker = { sticker ->
                  selectedBrand = sticker.brand
                  cameraName = sticker.suggestedName
                  if (sticker.verifyCode.isNotBlank()) camPassword = sticker.verifyCode
                  camUsername = sticker.brand.defaultUser.ifBlank { "admin" }
                  portText = sticker.brand.defaultPort.toString()
                  activeMethod = CameraPairingMethod.BRAND_URL
                },
              )

            CameraPairingMethod.AP_HOTSPOT ->
              ApHotspotSetupTab(
                homeSsid = wifiSsid,
                homePassword = wifiPassword,
                onHomeSsidChange = { wifiSsid = it },
                onHomePasswordChange = { wifiPassword = it },
                onProceedToBrandPreset = { brand ->
                  selectedBrand = brand
                  camUsername = brand.defaultUser.ifBlank { "admin" }
                  portText = brand.defaultPort.toString()
                  activeMethod = CameraPairingMethod.BRAND_URL
                },
              )

            CameraPairingMethod.SMART_CONFIG ->
              SmartConfigPairingTab(
                homeSsid = wifiSsid,
                homePassword = wifiPassword,
                onHomeSsidChange = { wifiSsid = it },
                onHomePasswordChange = { wifiPassword = it },
                onConnectedClick = {
                  activeMethod = CameraPairingMethod.LAN_DISCOVERY
                },
              )

            CameraPairingMethod.LAN_DISCOVERY ->
              LanDiscoveryTab(
                connectedRouterHosts = connectedRouterHosts,
                onSelectDevice = { device ->
                  selectedBrand = device.brand
                  cameraName = device.name
                  cameraIp = device.ip
                  portText = device.openPort.toString()
                  dvrChannelCount = device.suggestedChannels
                  camUsername = device.brand.defaultUser.ifBlank { "admin" }
                  activeMethod = CameraPairingMethod.BRAND_URL
                },
              )

            CameraPairingMethod.BRAND_URL ->
              BrandPresetUrlTab(
                selectedBrand = selectedBrand,
                onBrandSelected = { brand ->
                  selectedBrand = brand
                  if (brand != CctvBrand.CUSTOM) {
                    camUsername = brand.defaultUser
                    portText = brand.defaultPort.toString()
                    if (!brand.supportsMultiChannelDvr) dvrChannelCount = 1
                  }
                },
                cameraName = cameraName,
                onCameraNameChange = { cameraName = it },
                location = location,
                onLocationChange = { location = it },
                cameraIp = cameraIp,
                onCameraIpChange = { cameraIp = it },
                username = camUsername,
                onUsernameChange = { camUsername = it },
                password = camPassword,
                onPasswordChange = { camPassword = it },
                portText = portText,
                onPortChange = { portText = it },
                dvrChannelCount = dvrChannelCount,
                onDvrChannelCountChange = { dvrChannelCount = it },
                customStreamUrl = customStreamUrl,
                onCustomStreamUrlChange = { customStreamUrl = it },
              )
          }

          val displayError = localError ?: errorMessage
          if (!displayError.isNullOrBlank()) {
            Text(
              text = displayError,
              style = MaterialTheme.typography.bodySmall,
              color = VerificationErrorRed,
            )
          }
        }

        // Save Footer on Brand/URL tab (with automatic 4G/5G GenieACS port-forward notice)
        if (activeMethod == CameraPairingMethod.BRAND_URL) {
          HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .background(colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = VerificationSuccessEmerald.copy(alpha = 0.1f),
              border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CloudDone,
                  contentDescription = null,
                  tint = VerificationSuccessEmerald,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Auto-opens 4G/5G remote access on your OneClick router (`forward_camera`).",
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onSurface,
                )
              }
            }

            Button(
              onClick = {
                localError = null
                val cleanName = cameraName.trim()
                val cleanLoc = location.trim()
                if (cleanName.length < 2) {
                  localError = "Enter a camera or DVR name (at least 2 characters)."
                  return@Button
                }
                if (cleanLoc.length < 2) {
                  localError = "Enter a location (e.g. Home Gate or Shop)."
                  return@Button
                }

                val urls =
                  if (selectedBrand == CctvBrand.CUSTOM) {
                    val u = customStreamUrl.trim()
                    if (u.length < 10) {
                      localError = "Enter a valid RTSP, HLS (.m3u8), or HTTP stream URL."
                      return@Button
                    }
                    listOf(u)
                  } else {
                    val ip = cameraIp.trim()
                    if (ip.isBlank()) {
                      localError = "Enter the camera/DVR LAN IP (e.g. 192.168.1.55) or use Tab 5 Auto-Scan."
                      return@Button
                    }
                    val port = portText.toIntOrNull() ?: selectedBrand.defaultPort
                    val chCount = if (selectedBrand.supportsMultiChannelDvr) dvrChannelCount else 1
                    (1..chCount).map { ch ->
                      selectedBrand.buildRtspUrl(
                        ip = ip,
                        username = camUsername,
                        password = camPassword,
                        port = port,
                        channel = ch,
                      )
                    }
                  }

                onSaveRequest(
                  CameraWizardSaveRequest(
                    cameraName = cleanName,
                    location = cleanLoc,
                    streamUrls = urls,
                    brand = selectedBrand,
                    serialNumber = parsedSticker?.serialNumber.orEmpty(),
                    verifyCode = parsedSticker?.verifyCode.orEmpty(),
                    cameraIp = cameraIp.trim(),
                    pairingMethod = activeMethod,
                    totalChannels = urls.size,
                  )
                )
              },
              enabled = !isSaving,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = RoyalBluePrimary,
                  contentColor = Color.White,
                ),
              modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cctv_wizard_save_button"),
            ) {
              if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Saving & Enabling 4G/5G Access…")
              } else {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text =
                    if (selectedBrand.supportsMultiChannelDvr && dvrChannelCount > 1) {
                      "Save $dvrChannelCount-Ch DVR & Enable 4G/5G"
                    } else {
                      "Save Camera & Enable 4G/5G"
                    },
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
              }
            }
          }
        }
      }
    }
  }
}
