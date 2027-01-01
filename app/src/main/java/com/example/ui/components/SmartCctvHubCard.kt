package com.example.ui.components

import android.annotation.SuppressLint
import android.net.Uri
import java.util.Locale
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.CctvCamera
import com.example.data.CctvStreamType
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun SmartCctvHubCard(
  cameras: List<CctvCamera>,
  isSavingCamera: Boolean = false,
  cctvError: String? = null,
  onAddCamera: (cameraName: String, location: String, streamUrl: String) -> Unit,
  onDeleteCamera: (cameraId: String) -> Unit,
  onClearCctvError: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  var isAddDialogOpen by rememberSaveable { mutableStateOf(false) }
  var activeLiveGridCameraId by rememberSaveable { mutableStateOf<String?>(null) }
  var fullscreenCamera by remember { mutableStateOf<CctvCamera?>(null) }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("smart_cctv_hub_card"),
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.2.dp, Color(0xFF0284C7).copy(alpha = 0.3f)),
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
                  Brush.linearGradient(colors = listOf(Color(0xFF0284C7), RoyalBluePrimary))
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.cctv_hub_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.cctv_hub_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        Button(
          onClick = {
            onClearCctvError()
            isAddDialogOpen = true
          },
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_add_camera_button"),
        ) {
          Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = stringResource(id = R.string.cctv_add_button),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          )
        }
      }

      if (!cctvError.isNullOrBlank() && !isAddDialogOpen) {
        Text(
          text = cctvError,
          style = MaterialTheme.typography.bodySmall,
          color = VerificationErrorRed,
        )
      }

      if (cameras.isEmpty()) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = colorScheme.surfaceVariant.copy(alpha = 0.55f),
          border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
          modifier = Modifier.fillMaxWidth().testTag("cctv_empty_state"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Videocam,
              contentDescription = null,
              tint = Color(0xFF0284C7),
              modifier = Modifier.size(28.dp),
            )
            Text(
              text = stringResource(id = R.string.cctv_empty_title),
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.cctv_empty_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        // Clean 2-column grid of Home & Shop CCTV Cameras
        Column(
          modifier = Modifier.fillMaxWidth().testTag("cctv_camera_grid"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          cameras.chunked(2).forEach { rowCameras ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              rowCameras.forEach { camera ->
                CctvGridTile(
                  camera = camera,
                  isInlinePlaying = activeLiveGridCameraId == camera.id,
                  onToggleInlinePlay = {
                    activeLiveGridCameraId =
                      if (activeLiveGridCameraId == camera.id) null else camera.id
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
    }
  }

  if (isAddDialogOpen) {
    AddCctvCameraDialog(
      isSaving = isSavingCamera,
      errorMessage = cctvError,
      onSave = { name, location, url ->
        onAddCamera(name, location, url)
      },
      onDismiss = {
        isAddDialogOpen = false
        onClearCctvError()
      },
      onSaveCompleteAutoClose = cameras.size,
    )
  }

  fullscreenCamera?.let { selectedCam ->
    CctvFullscreenPlayerDialog(
      initialCamera = selectedCam,
      allCameras = cameras,
      onDismiss = { fullscreenCamera = null },
    )
  }
}

@Composable
private fun CctvGridTile(
  camera: CctvCamera,
  isInlinePlaying: Boolean,
  onToggleInlinePlay: () -> Unit,
  onOpenFullscreen: () -> Unit,
  onDeleteClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
    border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
    modifier = modifier.testTag("cctv_tile_${camera.id}"),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .aspectRatio(16f / 10f)
            .background(Color(0xFF0F172A))
            .clickable(onClick = onToggleInlinePlay),
        contentAlignment = Alignment.Center,
      ) {
        if (isInlinePlaying) {
          EmbeddedCctvStreamPlayer(
            streamUrl = camera.streamUrl,
            streamType = camera.streamType,
            reloadToken = 0,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = Color.White.copy(alpha = 0.16f),
              modifier = Modifier.size(36.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = stringResource(id = R.string.cctv_watch_live_button),
                  tint = Color.White,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
            Text(
              text = stringResource(id = R.string.cctv_watch_live_button),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
            )
          }
        }

        // Top stream badge + fullscreen button
        Row(
          modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color =
              if (isInlinePlaying) VerificationSuccessEmerald
              else Color.Black.copy(alpha = 0.62f),
          ) {
            Text(
              text = if (isInlinePlaying) "● LIVE" else camera.streamType.badge,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
              ),
              color = Color.White,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }

          IconButton(
            onClick = onOpenFullscreen,
            modifier = Modifier.testTag("cctv_fullscreen_${camera.id}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Fullscreen,
              contentDescription = "Expand camera view",
              tint = Color.White,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = camera.cameraName,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.LocationOn,
              contentDescription = null,
              tint = Color(0xFF0284C7),
              modifier = Modifier.size(12.dp),
            )
            Text(
              text = camera.location,
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        IconButton(
          onClick = onDeleteClick,
          modifier = Modifier.testTag("cctv_delete_${camera.id}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(id = R.string.cctv_delete_desc),
            tint = VerificationErrorRed,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AddCctvCameraDialog(
  isSaving: Boolean,
  errorMessage: String?,
  onSave: (cameraName: String, location: String, streamUrl: String) -> Unit,
  onDismiss: () -> Unit,
  onSaveCompleteAutoClose: Int,
) {
  var cameraName by rememberSaveable { mutableStateOf("") }
  var location by rememberSaveable { mutableStateOf("") }
  var streamUrl by rememberSaveable { mutableStateOf("") }
  var wasSaving by remember { mutableStateOf(false) }

  // Close dialog automatically when camera count increases after save
  val initialCount = remember { onSaveCompleteAutoClose }
  androidx.compose.runtime.LaunchedEffect(isSaving) {
    if (isSaving) {
      wasSaving = true
    }
  }
  androidx.compose.runtime.LaunchedEffect(onSaveCompleteAutoClose, isSaving, errorMessage) {
    if (onSaveCompleteAutoClose > initialCount && wasSaving && !isSaving && errorMessage.isNullOrBlank()) {
      onDismiss()
    }
  }

  AlertDialog(
    onDismissRequest = { if (!isSaving) onDismiss() },
    title = {
      Text(
        text = stringResource(id = R.string.cctv_dialog_add_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        OutlinedTextField(
          value = cameraName,
          onValueChange = { cameraName = it },
          label = { Text(stringResource(id = R.string.cctv_field_name)) },
          placeholder = { Text(stringResource(id = R.string.cctv_field_name_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("cctv_input_name"),
        )
        OutlinedTextField(
          value = location,
          onValueChange = { location = it },
          label = { Text(stringResource(id = R.string.cctv_field_location)) },
          placeholder = { Text(stringResource(id = R.string.cctv_field_location_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("cctv_input_location"),
        )
        OutlinedTextField(
          value = streamUrl,
          onValueChange = { streamUrl = it },
          label = { Text(stringResource(id = R.string.cctv_field_url)) },
          placeholder = { Text(stringResource(id = R.string.cctv_field_url_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("cctv_input_url"),
        )
        if (!errorMessage.isNullOrBlank()) {
          Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodySmall,
            color = VerificationErrorRed,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(cameraName, location, streamUrl) },
        enabled = !isSaving,
        modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_save_button"),
      ) {
        if (isSaving) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = Color.White,
          )
          Spacer(modifier = Modifier.width(6.dp))
        }
        Text(stringResource(id = R.string.cctv_save_button))
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isSaving,
      ) {
        Text(stringResource(id = R.string.wifi_dialog_cancel))
      }
    },
  )
}

@Composable
private fun CctvFullscreenPlayerDialog(
  initialCamera: CctvCamera,
  allCameras: List<CctvCamera>,
  onDismiss: () -> Unit,
) {
  var activeCamera by remember(initialCamera.id) { mutableStateOf(initialCamera) }
  var reloadCounter by remember { mutableIntStateOf(0) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().testTag("cctv_fullscreen_player"),
      color = Color(0xFF090D16),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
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
              text = "${activeCamera.location} • ${activeCamera.streamType.badge}",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White.copy(alpha = 0.72f),
              maxLines = 1,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = { reloadCounter++ }) {
              Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "Reload live stream",
                tint = Color.White,
              )
            }
            IconButton(onClick = onDismiss) {
              Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(id = R.string.policy_dialog_close),
                tint = Color.White,
              )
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
                      if (selected) VerificationSuccessEmerald.copy(alpha = 0.2f)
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

        Box(
          modifier = Modifier.fillMaxWidth().weight(1f).padding(12.dp).clip(RoundedCornerShape(16.dp)),
          contentAlignment = Alignment.Center,
        ) {
          EmbeddedCctvStreamPlayer(
            streamUrl = activeCamera.streamUrl,
            streamType = activeCamera.streamType,
            reloadToken = reloadCounter,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbeddedCctvStreamPlayer(
  streamUrl: String,
  streamType: CctvStreamType,
  reloadToken: Int,
  modifier: Modifier = Modifier,
) {
  var isBuffering by remember(streamUrl, reloadToken) { mutableStateOf(true) }
  var streamError by remember(streamUrl, reloadToken) { mutableStateOf<String?>(null) }

  Box(modifier = modifier.background(Color.Black), contentAlignment = Alignment.Center) {
    if (streamType == CctvStreamType.RTSP) {
      var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
      DisposableEffect(streamUrl, reloadToken) {
        onDispose {
          runCatching { videoViewRef?.stopPlayback() }
        }
      }
      AndroidView(
        factory = { ctx ->
          VideoView(ctx).apply {
            videoViewRef = this
            setOnPreparedListener { mp ->
              mp.isLooping = true
              isBuffering = false
              streamError = null
              start()
            }
            setOnErrorListener { _, _, _ ->
              isBuffering = false
              streamError = "Unable to connect to RTSP stream. Verify Wi-Fi and camera power."
              true
            }
            setVideoURI(Uri.parse(streamUrl))
          }
        },
        update = { view ->
          val tagKey = "$streamUrl#$reloadToken"
          if (view.tag != tagKey) {
            view.tag = tagKey
            isBuffering = true
            streamError = null
            runCatching {
              view.setVideoURI(Uri.parse(streamUrl))
              view.start()
            }.onFailure {
              isBuffering = false
              streamError = "Unable to start RTSP stream."
            }
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      val allowedHost = remember(streamUrl) { runCatching { Uri.parse(streamUrl).host }.getOrNull() }
      var webViewRef by remember { mutableStateOf<WebView?>(null) }
      DisposableEffect(streamUrl, reloadToken) {
        onDispose {
          runCatching { webViewRef?.destroy() }
        }
      }
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            webViewRef = this
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false
            settings.setSupportMultipleWindows(false)
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.cacheMode = WebSettings.LOAD_NO_CACHE
            webChromeClient = WebChromeClient()
            webViewClient =
              object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                  view: WebView?,
                  request: WebResourceRequest?,
                ): Boolean {
                  val targetUri = request?.url ?: return true
                  val scheme = targetUri.scheme?.lowercase(Locale.US).orEmpty()
                  if (scheme != "http" && scheme != "https") return true
                  val targetHost = targetUri.host
                  return allowedHost != null && targetHost != null && !targetHost.equals(allowedHost, ignoreCase = true)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  isBuffering = false
                }

                override fun onReceivedError(
                  view: WebView?,
                  request: WebResourceRequest?,
                  error: WebResourceError?,
                ) {
                  if (request?.isForMainFrame == true) {
                    isBuffering = false
                    streamError = "Camera feed unreachable. Check stream URL or HTTPS/RTSP settings."
                  }
                }
              }
            loadUrl(streamUrl)
          }
        },
        update = { view ->
          val tagKey = "$streamUrl#$reloadToken"
          if (view.tag != tagKey) {
            view.tag = tagKey
            isBuffering = true
            streamError = null
            view.loadUrl(streamUrl)
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    }

    if (isBuffering && streamError == null) {
      CircularProgressIndicator(
        color = Color.White,
        strokeWidth = 2.5.dp,
        modifier = Modifier.size(28.dp),
      )
    }

    if (streamError != null) {
      Column(
        modifier = Modifier.padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = VerificationErrorRed,
          modifier = Modifier.size(24.dp),
        )
        Text(
          text = streamError.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = Color.White,
        )
      }
    }
  }
}
