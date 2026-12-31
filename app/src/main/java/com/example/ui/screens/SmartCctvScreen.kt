package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.cctv.CctvQrAndSnapshotHelper
import com.example.data.CctvCamera
import com.example.data.ConnectedWifiDevice
import com.example.data.WifiRouterCommandStatus
import com.example.ui.components.AddCameraWizardDialog
import com.example.ui.components.CameraWizardSaveRequest
import com.example.ui.components.CctvMedia3Player
import com.example.ui.components.CctvPlayerController
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import kotlinx.coroutines.launch

/**
 * Clean Dashboard / Home entry card that opens the dedicated separate Smart CCTV & DVR screen.
 */
@Composable
fun SmartCctvEntryCard(
  cameraCount: Int,
  remoteReadyCount: Int,
  onOpenCctvScreenClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = modifier.fillMaxWidth().testTag("dashboard_cctv_entry_card"),
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.25.dp, Color(0xFF0284C7).copy(alpha = 0.36f)),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(Brush.linearGradient(listOf(Color(0xFF0284C7), RoyalBluePrimary))),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Videocam,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(24.dp),
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "📹 Smart CCTV & DVR",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text =
              if (cameraCount > 0) {
                "$cameraCount live feed(s) • 2×2 Wall • 6-Method Setup • 4G/5G Ready ($remoteReadyCount)"
              } else {
                "Multi-camera 2×2 wall • QR, Sticker, AP, SmartConfig, ONVIF & DVR"
              },
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = onOpenCctvScreenClick,
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = Color(0xFF0284C7),
            contentColor = Color.White,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_smart_cctv_screen_button"),
      ) {
        Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (cameraCount > 0) "Open Live Camera Wall ($cameraCount)" else "Open Smart CCTV & DVR",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}

/**
 * Dedicated, separate Smart CCTV & DVR Live Wall screen (`← Back` TopAppBar).
 * Plays all saved cameras & DVR channels simultaneously in a 2-column Media3 ExoPlayer grid
 * with full-screen tap, audio toggle, snapshot capture, and the 6-method pairing wizard.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCctvScreen(
  cameras: List<CctvCamera>,
  forwardCommands: List<WifiRouterCommandStatus> = emptyList(),
  defaultWifiSsid: String = "",
  connectedRouterHosts: List<ConnectedWifiDevice> = emptyList(),
  isSavingCamera: Boolean = false,
  cctvError: String? = null,
  onSaveFromWizard: (CameraWizardSaveRequest) -> Unit,
  onDeleteCamera: (cameraId: String) -> Unit,
  onClearCctvError: () -> Unit = {},
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  var isWizardOpen by rememberSaveable { mutableStateOf(false) }
  var fullscreenCamera by remember { mutableStateOf<CctvCamera?>(null) }
  var globalReloadToken by remember { mutableIntStateOf(0) }
  val muteStateMap = remember { mutableStateMapOf<String, Boolean>() }
  val liveStateMap = remember { mutableStateMapOf<String, Boolean>() }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("smart_cctv_screen"),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colorScheme.surfaceVariant,
          contentColor = colorScheme.onSurface,
        )
      }
    },
    topBar = {
      TopAppBar(
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colorScheme.surface,
            titleContentColor = colorScheme.onSurface,
          ),
        navigationIcon = {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("smart_cctv_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Back",
            )
          }
        },
        title = {
          Column {
            Text(
              text = "📹 Smart CCTV & DVR",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${cameras.size} camera feed(s) • 4G/5G & Wi-Fi Live Wall",
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        },
        actions = {
          IconButton(
            onClick = { globalReloadToken++ },
            modifier = Modifier.testTag("cctv_reload_all_button"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Reload all feeds")
          }
          IconButton(
            onClick = {
              onClearCctvError()
              isWizardOpen = true
            },
            modifier = Modifier.testTag("cctv_topbar_add_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add camera or DVR")
          }
        },
      )
    },
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 14.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Quick status + Add Camera/DVR CTA bar
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = colorScheme.surface,
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CloudDone,
                contentDescription = null,
                tint = VerificationSuccessEmerald,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Auto 4G/5G Remote Access Active",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
            }
            Text(
              text = "${forwardCommands.size} port-forward rule(s) synced via OneClick router",
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
            )
          }

          Button(
            onClick = {
              onClearCctvError()
              isWizardOpen = true
            },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_open_wizard_button"),
          ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add / Reset", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
          }
        }
      }

      if (!cctvError.isNullOrBlank() && !isWizardOpen) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = VerificationErrorRed.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = cctvError,
            style = MaterialTheme.typography.bodySmall,
            color = VerificationErrorRed,
            modifier = Modifier.padding(12.dp),
          )
        }
      }

      if (cameras.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(22.dp),
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth().testTag("smart_cctv_empty_state"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(64.dp)
                  .clip(CircleShape)
                  .background(Color(0xFF0284C7).copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Rounded.Videocam,
                contentDescription = null,
                tint = Color(0xFF0284C7),
                modifier = Modifier.size(34.dp),
              )
            }
            Text(
              text = "No Cameras or DVRs Added Yet",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              textAlign = TextAlign.Center,
            )
            Text(
              text = "Pair any Wi-Fi camera or 4/8/16-Ch DVR using Lens QR, Sticker QR, AP Hotspot, SmartConfig, ONVIF Auto-Scan, or Brand Presets — no external camera app needed.",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
              onClick = {
                onClearCctvError()
                isWizardOpen = true
              },
              shape = RoundedCornerShape(14.dp),
              modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("cctv_empty_add_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null)
              Spacer(modifier = Modifier.width(6.dp))
              Text("Launch 6-Method Setup Wizard")
            }
          }
        }
      } else {
        // Simultaneous 2-column live wall (2x2 grid view)
        Column(
          modifier = Modifier.fillMaxWidth().testTag("smart_cctv_live_grid"),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          cameras.chunked(2).forEach { rowCameras ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              rowCameras.forEach { camera ->
                val isMuted = muteStateMap[camera.id] ?: true
                val isLive = liveStateMap[camera.id] ?: false
                val forwardCmd =
                  forwardCommands.firstOrNull {
                    it.cameraIp.isNotBlank() && it.cameraIp == camera.resolvedCameraIp
                  }
                LiveWallCameraTile(
                  camera = camera,
                  isMuted = isMuted,
                  isLive = isLive,
                  forwardCommand = forwardCmd,
                  reloadToken = globalReloadToken,
                  onToggleMute = { muteStateMap[camera.id] = !isMuted },
                  onLiveStateChanged = { live -> liveStateMap[camera.id] = live },
                  onSnapshotCaptured = { message ->
                    scope.launch {
                      snackbarHostState.currentSnackbarData?.dismiss()
                      snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
                    }
                  },
                  onOpenFullscreen = { fullscreenCamera = camera },
                  onDeleteClick = { onDeleteCamera(camera.id) },
                  modifier = Modifier.weight(1f),
                )
              }
              if (rowCameras.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  if (isWizardOpen) {
    AddCameraWizardDialog(
      defaultWifiSsid = defaultWifiSsid,
      connectedRouterHosts = connectedRouterHosts,
      isSaving = isSavingCamera,
      errorMessage = cctvError,
      existingCameraCount = cameras.size,
      onSaveRequest = onSaveFromWizard,
      onDismiss = {
        isWizardOpen = false
        onClearCctvError()
      },
    )
  }

  fullscreenCamera?.let { selected ->
    CctvWallFullscreenDialog(
      initialCamera = selected,
      allCameras = cameras,
      onSnapshotMessage = { msg ->
        scope.launch {
          snackbarHostState.currentSnackbarData?.dismiss()
          snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
        }
      },
      onDismiss = { fullscreenCamera = null },
    )
  }
}

@Composable
private fun LiveWallCameraTile(
  camera: CctvCamera,
  isMuted: Boolean,
  isLive: Boolean,
  forwardCommand: WifiRouterCommandStatus?,
  reloadToken: Int,
  onToggleMute: () -> Unit,
  onLiveStateChanged: (Boolean) -> Unit,
  onSnapshotCaptured: (String) -> Unit,
  onOpenFullscreen: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val playerController = remember(camera.id) { CctvPlayerController() }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colorScheme.surface,
    border =
      BorderStroke(
        1.dp,
        if (isLive) VerificationSuccessEmerald.copy(alpha = 0.5f) else colorScheme.outline.copy(alpha = 0.7f),
      ),
    modifier = modifier.testTag("live_wall_tile_${camera.id}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(4f / 3f)
            .background(Color(0xFF060910))
            .clickable(onClick = onOpenFullscreen),
      ) {
        CctvMedia3Player(
          streamUrl = camera.streamUrl,
          streamType = camera.streamType,
          isMuted = isMuted,
          reloadToken = reloadToken,
          controller = playerController,
          onPlaybackStateChanged = onLiveStateChanged,
          modifier = Modifier.fillMaxSize(),
        )

        // Top badges (LIVE / Channel + Fullscreen)
        Row(
          modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Surface(
              shape = RoundedCornerShape(50),
              color = if (isLive) VerificationSuccessEmerald else Color.Black.copy(alpha = 0.65f),
            ) {
              Text(
                text = if (isLive) "● LIVE" else camera.channelBadge,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  fontFamily = FontFamily.Monospace,
                ),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
            if (forwardCommand != null || camera.remoteAccessEnabled) {
              Surface(
                shape = RoundedCornerShape(50),
                color = RoyalBluePrimary.copy(alpha = 0.85f),
              ) {
                Text(
                  text =
                    when (forwardCommand?.status?.lowercase()) {
                      "completed" -> "4G/5G READY"
                      "pending" -> "4G/5G SYNC"
                      else -> "4G/5G"
                    },
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                  ),
                  color = Color.White,
                  modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
              }
            }
          }

          IconButton(
            onClick = onOpenFullscreen,
            modifier = Modifier.testTag("live_wall_fullscreen_${camera.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Fullscreen,
              contentDescription = "Fullscreen view",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      // Tile info row
      Column(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = camera.cameraName,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
          Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(12.dp))
          Text(
            text = if (camera.brand.isNotBlank()) "${camera.brand} • ${camera.location}" else camera.location,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Audio toggle, Snapshot capture, Delete (48.dp touch targets preserved)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onToggleMute,
          modifier = Modifier.testTag("live_wall_audio_${camera.id}"),
        ) {
          Icon(
            imageVector =
              if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
              else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = if (isMuted) "Unmute camera audio" else "Mute camera audio",
            tint = if (isMuted) colorScheme.onSurfaceVariant else ElectricCyan,
            modifier = Modifier.size(18.dp),
          )
        }

        IconButton(
          onClick = {
            val bmp = playerController.captureSnapshot()
            if (bmp != null) {
              CctvQrAndSnapshotHelper.saveSnapshotBitmap(context, bmp, camera.cameraName)
                .onSuccess { msg -> onSnapshotCaptured(msg) }
                .onFailure { onSnapshotCaptured("Snapshot failed: ${it.localizedMessage ?: "error"}") }
            } else {
              onSnapshotCaptured("Wait for live video frame before taking a snapshot.")
            }
          },
          modifier = Modifier.testTag("live_wall_snapshot_${camera.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = "Capture snapshot",
            tint = colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
        }

        IconButton(
          onClick = onDeleteClick,
          modifier = Modifier.testTag("live_wall_delete_${camera.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = "Remove camera",
            tint = VerificationErrorRed,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CctvWallFullscreenDialog(
  initialCamera: CctvCamera,
  allCameras: List<CctvCamera>,
  onSnapshotMessage: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  var activeCamera by remember(initialCamera.id) { mutableStateOf(initialCamera) }
  var isMuted by remember { mutableStateOf(false) }
  var reloadCounter by remember { mutableIntStateOf(0) }
  val controller = remember(activeCamera.id) { CctvPlayerController() }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().testTag("cctv_wall_fullscreen_dialog"),
      color = Color(0xFF060910),
    ) {
      Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = activeCamera.cameraName,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${activeCamera.location} • ${activeCamera.channelBadge}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.72f),
            )
          }
          Row {
            IconButton(onClick = { isMuted = !isMuted }) {
              Icon(
                imageVector =
                  if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff
                  else Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = if (isMuted) "Unmute" else "Mute",
                tint = Color.White,
              )
            }
            IconButton(
              onClick = {
                val bmp = controller.captureSnapshot()
                if (bmp != null) {
                  CctvQrAndSnapshotHelper.saveSnapshotBitmap(context, bmp, activeCamera.cameraName)
                    .onSuccess(onSnapshotMessage)
                    .onFailure { onSnapshotMessage("Snapshot failed.") }
                } else {
                  onSnapshotMessage("Wait for live video frame before taking a snapshot.")
                }
              }
            ) {
              Icon(Icons.Rounded.CameraAlt, contentDescription = "Capture snapshot", tint = Color.White)
            }
            IconButton(onClick = { reloadCounter++ }) {
              Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color.White)
            }
            IconButton(onClick = onDismiss) {
              Icon(Icons.Rounded.Close, contentDescription = "Close fullscreen", tint = Color.White)
            }
          }
        }

        if (allCameras.size > 1) {
          LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(allCameras, key = { it.id }) { cam ->
              val selected = cam.id == activeCamera.id
              OutlinedButton(
                onClick = { activeCamera = cam },
                shape = RoundedCornerShape(50),
                border =
                  BorderStroke(
                    1.dp,
                    if (selected) VerificationSuccessEmerald else Color.White.copy(alpha = 0.3f),
                  ),
                colors =
                  ButtonDefaults.outlinedButtonColors(
                    containerColor =
                      if (selected) VerificationSuccessEmerald.copy(alpha = 0.22f)
                      else Color.Transparent,
                    contentColor = Color.White,
                  ),
                modifier = Modifier.heightIn(min = 48.dp),
              ) {
                Text(cam.cameraName, style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

        Box(
          modifier = Modifier.fillMaxWidth().weight(1f).padding(10.dp).clip(RoundedCornerShape(16.dp)),
          contentAlignment = Alignment.Center,
        ) {
          CctvMedia3Player(
            streamUrl = activeCamera.streamUrl,
            streamType = activeCamera.streamType,
            isMuted = isMuted,
            reloadToken = reloadCounter,
            controller = controller,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}
