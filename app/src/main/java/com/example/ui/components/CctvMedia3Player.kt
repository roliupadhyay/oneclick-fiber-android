package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.LayoutInflater
import android.view.TextureView
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.rtsp.RtspMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.CctvStreamType
import com.example.ui.theme.VerificationErrorRed
import java.util.Locale

class CctvPlayerController {
  internal var captureAction: (() -> Bitmap?)? = null

  fun captureSnapshot(): Bitmap? = runCatching { captureAction?.invoke() }.getOrNull()
}

@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled", "InflateParams")
@Composable
fun CctvMedia3Player(
  streamUrl: String,
  streamType: CctvStreamType,
  isMuted: Boolean,
  reloadToken: Int = 0,
  controller: CctvPlayerController? = null,
  onPlaybackStateChanged: (isLive: Boolean) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lowerUrl = streamUrl.trim().lowercase()
  val useExoPlayer =
    streamType == CctvStreamType.RTSP ||
      streamType == CctvStreamType.HLS ||
      lowerUrl.endsWith(".mp4") ||
      lowerUrl.endsWith(".mkv") ||
      lowerUrl.endsWith(".webm")

  var isBuffering by remember(streamUrl, reloadToken) { mutableStateOf(true) }
  var streamError by remember(streamUrl, reloadToken) { mutableStateOf<String?>(null) }

  Box(modifier = modifier.background(Color(0xFF060910)), contentAlignment = Alignment.Center) {
    if (useExoPlayer) {
      val exoPlayer = remember(context, streamUrl, reloadToken) {
        val loadControl =
          DefaultLoadControl.Builder()
            .setBufferDurationsMs(
              /* minBufferMs = */ 1_000,
              /* maxBufferMs = */ 4_000,
              /* bufferForPlaybackMs = */ 400,
              /* bufferForPlaybackAfterRebufferMs = */ 800,
            )
            .build()

        ExoPlayer.Builder(context)
          .setLoadControl(loadControl)
          .build()
          .apply {
            volume = if (isMuted) 0f else 1f
            playWhenReady = true
            val mediaItem = MediaItem.fromUri(Uri.parse(streamUrl.trim()))
            val mediaSource =
              when (streamType) {
                CctvStreamType.RTSP ->
                  RtspMediaSource.Factory()
                    .setForceUseRtpTcp(true)
                    .setTimeoutMs(8_000L)
                    .createMediaSource(mediaItem)
                CctvStreamType.HLS ->
                  HlsMediaSource.Factory(
                    DefaultHttpDataSource.Factory()
                      .setAllowCrossProtocolRedirects(true)
                      .setConnectTimeoutMs(8_000)
                      .setReadTimeoutMs(8_000)
                  ).createMediaSource(mediaItem)
                else -> DefaultMediaSourceFactory(context).createMediaSource(mediaItem)
              }
            setMediaSource(mediaSource)
            prepare()
          }
      }

      LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
      }

      DisposableEffect(exoPlayer) {
        val listener =
          object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
              when (playbackState) {
                Player.STATE_READY -> {
                  isBuffering = false
                  streamError = null
                  onPlaybackStateChanged(true)
                }
                Player.STATE_BUFFERING -> {
                  isBuffering = true
                }
                Player.STATE_ENDED -> {
                  isBuffering = false
                  onPlaybackStateChanged(false)
                }
                else -> Unit
              }
            }

            override fun onPlayerError(error: PlaybackException) {
              isBuffering = false
              streamError =
                if (streamType == CctvStreamType.RTSP) {
                  "Camera offline or unreachable. Verify Wi-Fi / 4G remote port."
                } else {
                  "Live stream unavailable. Check stream URL or retry."
                }
              onPlaybackStateChanged(false)
            }
          }
        exoPlayer.addListener(listener)
        onDispose {
          exoPlayer.removeListener(listener)
          controller?.captureAction = null
          runCatching { exoPlayer.release() }
        }
      }

      AndroidView(
        factory = { ctx ->
          val view =
            LayoutInflater.from(ctx)
              .inflate(R.layout.media3_texture_player_view, null, false) as PlayerView
          view.player = exoPlayer
          controller?.captureAction = {
            (view.videoSurfaceView as? TextureView)?.bitmap
          }
          view
        },
        update = { view ->
          if (view.player != exoPlayer) {
            view.player = exoPlayer
          }
          controller?.captureAction = {
            (view.videoSurfaceView as? TextureView)?.bitmap
          }
        },
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      val allowedHost = remember(streamUrl) { runCatching { Uri.parse(streamUrl).host }.getOrNull() }
      var webViewRef by remember { mutableStateOf<WebView?>(null) }

      DisposableEffect(streamUrl, reloadToken) {
        onDispose {
          controller?.captureAction = null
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
                  return allowedHost != null &&
                    targetHost != null &&
                    !targetHost.equals(allowedHost, ignoreCase = true)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                  isBuffering = false
                  onPlaybackStateChanged(true)
                }

                override fun onReceivedError(
                  view: WebView?,
                  request: WebResourceRequest?,
                  error: WebResourceError?,
                ) {
                  if (request?.isForMainFrame == true) {
                    isBuffering = false
                    streamError = "Camera feed unreachable. Check stream URL."
                    onPlaybackStateChanged(false)
                  }
                }
              }
            controller?.captureAction = {
              runCatching {
                val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bmp)
                draw(canvas)
                bmp
              }.getOrNull()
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
        strokeWidth = 2.dp,
        modifier = Modifier.size(26.dp),
      )
    }

    if (streamError != null) {
      Column(
        modifier = Modifier.padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.ErrorOutline,
          contentDescription = null,
          tint = VerificationErrorRed,
          modifier = Modifier.size(22.dp),
        )
        Text(
          text = streamError.orEmpty(),
          style = MaterialTheme.typography.labelSmall,
          color = Color.White.copy(alpha = 0.9f),
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}
