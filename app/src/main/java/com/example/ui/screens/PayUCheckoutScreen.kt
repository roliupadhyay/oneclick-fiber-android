package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayUCheckoutScreen(
  amount: Double,
  htmlFormContent: String,
  onSuccess: (url: String) -> Unit,
  onFailure: (url: String) -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onCancel() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "🔒 Secure PayU Checkout",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Amount: ₹${String.format(java.util.Locale.US, "%.2f", amount)} • 100% Secure",
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("payu_cancel_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = "Cancel",
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = colorScheme.surface),
      )
    },
    containerColor = colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.Center,
    ) {
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              loadWithOverviewMode = true
              useWideViewPort = true
              mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
              databaseEnabled = true
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                val uri = Uri.parse(url)
                val scheme = uri.scheme?.lowercase() ?: ""
                val path = uri.path?.lowercase() ?: ""

                // 1. Intercept UPI & non-HTTP schemes
                if (scheme in listOf("upi", "tez", "gpay", "phonepe", "paytmmp", "bhim", "intent") ||
                    url.startsWith("upi://") || url.startsWith("tez://") || url.startsWith("phonepe://")) {
                  try {
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(intent)
                    return true
                  } catch (_: Exception) {
                    // Fallback if UPI app not installed
                  }
                }

                // 2. Intercept success callbacks
                if (url.contains("/api/payu/success") || url.contains("success") || url.contains("status=success") || url.contains("payment=success") || path.contains("success")) {
                  onSuccess(url)
                  return true
                }

                // 3. Intercept failure callbacks
                if (url.contains("/api/payu/failure") || url.contains("failure") || url.contains("status=failure") || path.contains("failure")) {
                  onFailure(url)
                  return true
                }

                return false
              }
            }

            loadDataWithBaseURL("https://secure.payu.in", htmlFormContent, "text/html", "UTF-8", null)
          }
        },
        modifier = Modifier
          .fillMaxSize()
          .testTag("payu_webview"),
      )
    }
  }
}
