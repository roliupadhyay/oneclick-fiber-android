package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.components.OneClickBackButton
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.wifi.RouterBrand
import com.example.wifi.RouterGatewayHelper

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterPasswordChangerScreen(
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  val initialDetection = remember(context) { RouterGatewayHelper.detectGateway(context) }
  var detectedInfo by remember { mutableStateOf(initialDetection) }
  var selectedBrand by remember {
    mutableStateOf(
      if (initialDetection.detectedIp == RouterGatewayHelper.FALLBACK_IP_SECONDARY) {
        RouterBrand.TP_LINK
      } else {
        RouterBrand.SYROTECH_NETLINK
      }
    )
  }
  var activeGatewayIp by remember {
    mutableStateOf(
      RouterGatewayHelper.resolveSafeGatewayIp(
        preferredIp = initialDetection.detectedIp,
        fallbackBrand = RouterBrand.SYROTECH_NETLINK,
      )
    )
  }
  var isUsingDetectedIp by remember { mutableStateOf(initialDetection.detectedIp != null) }
  var isGuideExpanded by remember { mutableStateOf(true) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var isLoading by remember { mutableStateOf(true) }
  var hasError by remember { mutableStateOf(false) }
  var reloadCounter by remember { mutableIntStateOf(0) }

  // Hold latest allowed IP for WebViewClient closure without recreating the WebView.
  val latestGatewayIpRef = remember { mutableStateOf(activeGatewayIp) }
  latestGatewayIpRef.value = activeGatewayIp

  val adminUrl = remember(activeGatewayIp) { RouterGatewayHelper.buildAdminUrl(activeGatewayIp) }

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
          loadWithOverviewMode = true
          useWideViewPort = true
          builtInZoomControls = true
          displayZoomControls = false
          allowFileAccess = false
          allowContentAccess = false
          @Suppress("DEPRECATION")
          allowFileAccessFromFileURLs = false
          @Suppress("DEPRECATION")
          allowUniversalAccessFromFileURLs = false
          mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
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
              // Strictly keep navigation pinned to the active private RFC1918 router IP.
              return !RouterGatewayHelper.isAllowedRouterNavigationUrl(
                url = targetUrl,
                expectedGatewayIp = latestGatewayIpRef.value,
              )
            }
          }
      }
    }

  LaunchedEffect(adminUrl, reloadCounter) {
    hasError = false
    isLoading = true
    webView.loadUrl(adminUrl)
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

  fun rescanGateway() {
    val refreshed = RouterGatewayHelper.detectGateway(context)
    detectedInfo = refreshed
    if (refreshed.detectedIp != null) {
      activeGatewayIp = refreshed.detectedIp
      isUsingDetectedIp = true
      if (refreshed.detectedIp == RouterGatewayHelper.FALLBACK_IP_SECONDARY) {
        selectedBrand = RouterBrand.TP_LINK
      }
    } else {
      isUsingDetectedIp = false
      activeGatewayIp =
        RouterGatewayHelper.resolveSafeGatewayIp(
          preferredIp = null,
          fallbackBrand = selectedBrand,
        )
    }
    reloadCounter++
  }

  Scaffold(
    modifier = modifier.fillMaxSize().testTag("router_password_screen"),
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
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("router_pwd_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.router_pwd_screen_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.router_pwd_screen_subtitle),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          IconButton(
            onClick = ::rescanGateway,
            modifier = Modifier.testTag("router_pwd_rescan_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.WifiFind,
              contentDescription = stringResource(id = R.string.router_pwd_rescan_desc),
              tint = colorScheme.primary,
            )
          }
          IconButton(
            onClick = { reloadCounter++ },
            modifier = Modifier.testTag("router_pwd_reload_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = stringResource(id = R.string.router_pwd_reload_desc),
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

        // Gateway IP bar + quick fallback chips (192.168.1.1 / 192.168.0.1)
        Surface(
          color = colorScheme.surface,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Router,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = adminUrl,
                style =
                  MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Surface(
                shape = RoundedCornerShape(50),
                color =
                  if (isUsingDetectedIp) VerificationSuccessEmerald.copy(alpha = 0.16f)
                  else colorScheme.secondaryContainer.copy(alpha = 0.6f),
              ) {
                Text(
                  text =
                    stringResource(
                      id =
                        if (isUsingDetectedIp) R.string.router_pwd_detected_badge
                        else R.string.router_pwd_fallback_badge
                    ),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color =
                    if (isUsingDetectedIp) VerificationSuccessEmerald
                    else colorScheme.onSecondaryContainer,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Quick IP:",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
              listOf(
                RouterGatewayHelper.FALLBACK_IP_PRIMARY,
                RouterGatewayHelper.FALLBACK_IP_SECONDARY,
              ).forEach { ip ->
                val isSelected = activeGatewayIp == ip
                FilterChip(
                  selected = isSelected,
                  onClick = {
                    activeGatewayIp = ip
                    isUsingDetectedIp = (ip == detectedInfo.detectedIp)
                  },
                  label = {
                    Text(
                      text = ip,
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontFamily = FontFamily.Monospace,
                          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                  },
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = colorScheme.primary.copy(alpha = 0.18f),
                      selectedLabelColor = colorScheme.primary,
                    ),
                  modifier = Modifier.testTag("router_ip_chip_${ip.replace('.', '_')}"),
                )
              }
            }
          }
        }

        // Collapsible "Select Your Router Brand" + 3-Step Guide Card
        Surface(
          shape = RoundedCornerShape(0.dp),
          color = colorScheme.surfaceVariant.copy(alpha = 0.6f),
          border = BorderStroke(0.5.dp, colorScheme.outline.copy(alpha = 0.55f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .clickable { isGuideExpanded = !isGuideExpanded }
                  .padding(horizontal = 14.dp, vertical = 10.dp)
                  .testTag("router_guide_toggle"),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text =
                  "${stringResource(id = R.string.router_pwd_brand_heading)}: ${selectedBrand.shortLabel}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Icon(
                imageVector =
                  if (isGuideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (isGuideExpanded) "Collapse guide" else "Expand guide",
                tint = colorScheme.onSurfaceVariant,
              )
            }

            AnimatedVisibility(visible = isGuideExpanded) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  RouterBrand.entries.forEach { brand ->
                    val isSelected = selectedBrand == brand
                    FilterChip(
                      selected = isSelected,
                      onClick = {
                        selectedBrand = brand
                        // If no live gateway IP was auto-detected, jump straight to that brand's default IP.
                        if (detectedInfo.detectedIp == null) {
                          activeGatewayIp = brand.defaultIp
                          isUsingDetectedIp = false
                        }
                      },
                      label = {
                        Text(
                          text = brand.displayName,
                          style = MaterialTheme.typography.labelSmall,
                          maxLines = 1,
                        )
                      },
                      colors =
                        FilterChipDefaults.filterChipColors(
                          selectedContainerColor = colorScheme.primary,
                          selectedLabelColor = colorScheme.onPrimary,
                        ),
                      modifier = Modifier.testTag("router_brand_chip_${brand.name.lowercase()}"),
                    )
                  }
                }

                // Exact 3-Step Guide + Default Login Hint
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = colorScheme.background,
                  border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Text(
                      text = "${stringResource(id = R.string.router_pwd_steps_heading)} (${selectedBrand.shortLabel})",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                      color = colorScheme.primary,
                    )
                    selectedBrand.steps.forEach { step ->
                      Text(
                        text = step,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurface,
                      )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text =
                        "${stringResource(id = R.string.router_pwd_default_login_label)} ${selectedBrand.defaultLoginHint}",
                      style =
                        MaterialTheme.typography.labelSmall.copy(
                          fontWeight = FontWeight.SemiBold,
                        ),
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }
        }

        // In-App Router Login WebView
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AndroidView(
            factory = { webView },
            modifier = Modifier.fillMaxSize().testTag("router_admin_webview"),
          )

          if (hasError) {
            Box(
              modifier = Modifier.fillMaxSize().background(colorScheme.background).padding(20.dp),
              contentAlignment = Alignment.Center,
            ) {
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(20.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = colorScheme.error,
                    modifier = Modifier.size(38.dp),
                  )
                  Text(
                    text = "Router page $activeGatewayIp did not respond",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                  )
                  Text(
                    text = stringResource(id = R.string.router_pwd_offline_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    OutlinedButton(
                      onClick = {
                        activeGatewayIp = RouterGatewayHelper.FALLBACK_IP_PRIMARY
                        isUsingDetectedIp = false
                      },
                      modifier = Modifier.weight(1f).testTag("router_fallback_1_1_btn"),
                    ) {
                      Text("Try 192.168.1.1", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                      onClick = {
                        activeGatewayIp = RouterGatewayHelper.FALLBACK_IP_SECONDARY
                        isUsingDetectedIp = false
                      },
                      modifier = Modifier.weight(1f).testTag("router_fallback_0_1_btn"),
                    ) {
                      Text("Try 192.168.0.1", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  Button(
                    onClick = ::rescanGateway,
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().testTag("router_rescan_retry_btn"),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Refresh,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Re-detect Wi-Fi & Retry")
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
