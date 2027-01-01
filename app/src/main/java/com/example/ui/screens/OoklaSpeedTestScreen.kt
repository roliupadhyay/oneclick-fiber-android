package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.OneClickBackButton
import com.example.wifi.RouterGatewayHelper

private const val OOKLA_SPEEDTEST_URL = "https://www.speedtest.net/"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OoklaSpeedTestScreen(
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var hasError by remember { mutableStateOf(false) }

  val webView =
    remember(context) {
      WebView(context).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          databaseEnabled = true
          loadWithOverviewMode = true
          useWideViewPort = true
          builtInZoomControls = false
          displayZoomControls = false
          allowFileAccess = false
          allowContentAccess = false
          @Suppress("DEPRECATION")
          allowFileAccessFromFileURLs = false
          @Suppress("DEPRECATION")
          allowUniversalAccessFromFileURLs = false
          mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
          setSupportMultipleWindows(false)
        }
        webChromeClient =
          object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
              loadProgress = newProgress.coerceIn(0, 100)
              isLoading = newProgress < 100
            }
          }
        webViewClient =
          object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
              isLoading = true
              hasError = false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
              isLoading = false
              loadProgress = 100
            }

            override fun onReceivedError(
              view: WebView?,
              request: WebResourceRequest?,
              error: WebResourceError?,
            ) {
              if (request?.isForMainFrame == true) {
                isLoading = false
                hasError = true
              }
            }

            override fun shouldOverrideUrlLoading(
              view: WebView?,
              request: WebResourceRequest?,
            ): Boolean {
              val targetUrl = request?.url?.toString() ?: return true
              // Strictly keep Speedtest navigation HTTPS-only on Ookla/Speedtest domains inside the app.
              return !RouterGatewayHelper.isAllowedSpeedtestUrl(targetUrl)
            }
          }
        loadUrl(OOKLA_SPEEDTEST_URL)
      }
    }

  DisposableEffect(webView) {
    onDispose {
      webView.stopLoading()
      webView.destroy()
    }
  }

  BackHandler {
    if (webView.canGoBack()) {
      webView.goBack()
    } else {
      onBackClick()
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("ookla_speedtest_screen"),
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
      Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
        // Top Header Bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("speedtest_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.speedtest_screen_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.speedtest_screen_subtitle),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = {
              hasError = false
              isLoading = true
              webView.loadUrl(OOKLA_SPEEDTEST_URL)
            },
            modifier = Modifier.testTag("speedtest_reload_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(id = R.string.speedtest_reload_desc),
              tint = colorScheme.onBackground,
            )
          }
        }

        AnimatedVisibility(visible = isLoading) {
          LinearProgressIndicator(
            progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            color = colorScheme.primary,
            trackColor = colorScheme.surfaceVariant,
          )
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.65f))

        // Compact accuracy tip strip
        Surface(
          color = colorScheme.primaryContainer.copy(alpha = 0.35f),
          border = BorderStroke(0.5.dp, colorScheme.primary.copy(alpha = 0.25f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(id = R.string.speedtest_tip_banner),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurface,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Main In-App WebView area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize().testTag("speedtest_webview"),
          )

          if (hasError) {
            Box(
              modifier = Modifier.fillMaxSize().background(colorScheme.background).padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(22.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(40.dp),
                  )
                  Text(
                    text = "Unable to load Ookla Speedtest",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = "Please verify your internet or Wi-Fi connection and tap Retry.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Button(
                    onClick = {
                      hasError = false
                      isLoading = true
                      webView.loadUrl(OOKLA_SPEEDTEST_URL)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                    modifier = Modifier.testTag("speedtest_retry_button"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Refresh,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Retry Speed Test")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
