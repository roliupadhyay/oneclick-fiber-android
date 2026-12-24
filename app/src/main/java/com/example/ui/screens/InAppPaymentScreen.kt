package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebChromeClient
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
import com.example.ui.components.OneClickBackButton
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppPaymentScreen(
  gatewayTitle: String,
  amount: Double,
  htmlFormContent: String? = null,
  checkoutUrl: String? = null,
  onSuccess: (url: String) -> Unit,
  onFailure: (url: String) -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var showCancelDialog by remember { mutableStateOf(false) }
  var loadProgress by remember { mutableIntStateOf(0) }

  BackHandler {
    if (showCancelDialog) {
      showCancelDialog = false
    } else {
      val wv = webViewRef
      if (wv != null && wv.canGoBack()) {
        wv.goBack()
      } else {
        showCancelDialog = true
      }
    }
  }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  Scaffold(
    modifier = modifier.fillMaxSize(),
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = gatewayTitle.ifBlank { "🔒 Secure OneClick Checkout" },
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Amount: ₹${String.format(Locale.US, "%.2f", amount)} • 100% In-App Secure",
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          }
        },
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 8.dp, end = 4.dp)) {
            OneClickBackButton(
              onClick = { showCancelDialog = true },
              modifier = Modifier.testTag("inapp_payment_cancel_button"),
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
    ) {
      AndroidView(
        factory = { ctx ->
          WebView(ctx).apply {
            webViewRef = this
            settings.apply {
              javaScriptEnabled = true
              domStorageEnabled = true
              databaseEnabled = true
              loadsImagesAutomatically = true
              loadWithOverviewMode = true
              useWideViewPort = true
              setSupportMultipleWindows(false)
              javaScriptCanOpenWindowsAutomatically = true
              mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

              val defaultAgent = userAgentString
              if (defaultAgent != null) {
                userAgentString = defaultAgent.replace("; wv", "").replace(Regex("Version/\\d+\\.\\d+"), "")
              }
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
              override fun onProgressChanged(view: WebView?, newProgress: Int) {
                loadProgress = newProgress
              }
            }

            webViewClient = object : WebViewClient() {
              override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                val uri = Uri.parse(url)
                val scheme = uri.scheme?.lowercase(Locale.US) ?: ""
                val path = uri.path?.lowercase(Locale.US) ?: ""

                // 1. Intercept Android intent:// scheme
                if (url.startsWith("intent://", ignoreCase = true)) {
                  try {
                    val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(intent)
                    return true
                  } catch (_: Exception) {
                    val fallbackUrl = runCatching {
                      val parsed = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                      parsed.getStringExtra("browser_fallback_url")
                    }.getOrNull()
                    if (!fallbackUrl.isNullOrBlank() && (fallbackUrl.startsWith("http://") || fallbackUrl.startsWith("https://"))) {
                      view?.loadUrl(fallbackUrl)
                      return true
                    }
                  }
                  return true
                }

                // 2. Intercept native UPI app schemes
                if (scheme in listOf("upi", "tez", "gpay", "phonepe", "paytmmp", "bhim") ||
                    url.startsWith("upi://") || url.startsWith("tez://") || url.startsWith("phonepe://") || url.startsWith("paytmmp://")) {
                  try {
                    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    ctx.startActivity(intent)
                    return true
                  } catch (_: Exception) {
                    // Fallback: stay on screen so user can scan QR or type UPI ID
                  }
                  return true
                }

                // 3. Intercept callback / return handlers (PayU, Easebuzz, Paytm, Zaakpay)
                if (isPaymentSuccessUrl(url, path)) {
                  onSuccess(url)
                  return true
                }
                if (isPaymentFailureUrl(url, path)) {
                  onFailure(url)
                  return true
                }

                // 4. For all regular http/https URLs (bank OTP, netbanking, cards, QR), keep 100% inside this WebView
                if (scheme == "http" || scheme == "https") {
                  return false
                }

                return false
              }
            }

            if (!htmlFormContent.isNullOrBlank()) {
              loadDataWithBaseURL("https://secure.payu.in", htmlFormContent, "text/html", "UTF-8", null)
            } else if (!checkoutUrl.isNullOrBlank()) {
              loadUrl(checkoutUrl)
            }
          }
        },
        modifier = Modifier
          .fillMaxSize()
          .testTag("inapp_payment_webview"),
      )

      if (loadProgress in 1..99) {
        LinearProgressIndicator(
          progress = { loadProgress / 100f },
          modifier = Modifier
            .fillMaxWidth()
            .align(Alignment.TopCenter),
        )
      }
    }
  }

  if (showCancelDialog) {
    AlertDialog(
      onDismissRequest = { showCancelDialog = false },
      title = {
        Text(
          text = "Cancel Payment?",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
      },
      text = {
        Text(
          text = "Are you sure you want to cancel this secure payment of ₹${String.format(Locale.US, "%.2f", amount)}?",
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showCancelDialog = false
            onCancel()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
          modifier = Modifier.testTag("confirm_cancel_payment_button"),
        ) {
          Text("Yes, Cancel")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showCancelDialog = false },
          modifier = Modifier.testTag("keep_paying_button"),
        ) {
          Text("Continue Paying")
        }
      },
    )
  }
}

private fun isPaymentSuccessUrl(url: String, path: String): Boolean {
  val lowerUrl = url.lowercase(Locale.US)
  val lowerPath = path.lowercase(Locale.US)
  if (lowerUrl.contains("status=failure") || lowerUrl.contains("status=failed") ||
      lowerUrl.contains("payment=failure") || lowerUrl.contains("payment=failed") ||
      lowerPath.contains("failure") || lowerPath.contains("cancel")) {
    return false
  }
  return lowerUrl.contains("/api/payu/success") ||
    lowerUrl.contains("/api/payu/callback") ||
    lowerUrl.contains("/api/easebuzz/success") ||
    lowerUrl.contains("/api/easebuzz/callback") ||
    lowerUrl.contains("/api/paytm/success") ||
    lowerUrl.contains("/api/zaakpay/success") ||
    lowerUrl.contains("oneclickfiber://payment-result") ||
    lowerUrl.contains("oneclick://payment-result") ||
    lowerUrl.contains("oneclick://payment") ||
    lowerUrl.contains("status=success") ||
    lowerUrl.contains("payment=success") ||
    (lowerUrl.contains("oneclick") && (lowerUrl.contains("success") || lowerUrl.contains("callback")))
}

private fun isPaymentFailureUrl(url: String, path: String): Boolean {
  val lowerUrl = url.lowercase(Locale.US)
  val lowerPath = path.lowercase(Locale.US)
  return lowerUrl.contains("/api/payu/failure") ||
    lowerUrl.contains("/api/easebuzz/failure") ||
    lowerUrl.contains("/api/paytm/failure") ||
    lowerUrl.contains("/api/zaakpay/failure") ||
    lowerUrl.contains("status=failure") ||
    lowerUrl.contains("status=failed") ||
    lowerUrl.contains("payment=failure") ||
    lowerUrl.contains("payment=failed") ||
    lowerPath.contains("failure") ||
    lowerPath.contains("cancel")
}
