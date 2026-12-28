package com.example.payment

import com.example.data.BookingConfirmation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class RazorpayVerifyResult(
  val verified: Boolean,
  val paymentId: String,
  val orderId: String,
  val utr: String,
  val paymentMethod: String,
  val status: String,
  val invoiceNo: String? = null,
  val trackId: String? = null,
)

/**
 * Integrates live Razorpay Standard Checkout in-app via server endpoints:
 * - Order creation: `POST /api/razorpay-order` (uses server-side `RAZORPAY_KEY_ID` & `RAZORPAY_KEY_SECRET`)
 * - Signature verification: `POST /api/razorpay-verify` (must succeed before recording PAID)
 *
 * No secret keys ever touch the Android client.
 */
object RazorpayCheckoutClient {
  const val BASE_API = "https://oneclickinternetbroadbandservices.com/api"
  const val MERCHANT_ORIGIN = "https://oneclickinternetbroadbandservices.com"
  const val DEFAULT_ORDER_ENDPOINT = "$BASE_API/razorpay-order"
  const val DEFAULT_VERIFY_ENDPOINT = "$BASE_API/razorpay-verify"
  const val RETURN_CALLBACK_URI = "oneclick://payment-result"

  private const val MERCHANT_DISPLAY_NAME = "OneClick Internet Broadband Services"
  private const val THEME_COLOR = "#1A56DB"

  suspend fun createBookingOrderSession(
    config: PaymentGatewaysConfig,
    booking: BookingConfirmation,
  ): Result<PayUInitResult> {
    val modeConfig = config.configFor(PaymentGateway.RAZORPAY)
    return createOrderSession(
      orderEndpoint = config.razorpayEndpoint ?: DEFAULT_ORDER_ENDPOINT,
      verifyEndpoint = config.razorpayVerifyEndpoint ?: DEFAULT_VERIFY_ENDPOINT,
      fallbackKeyId = config.razorpayKeyId,
      txnId = booking.txnId,
      amountInr = booking.amount,
      productInfo = "OneClick Fiber New Connection",
      customerName = booking.fullName,
      userId = booking.mobile,
      mobile = booking.mobile,
      email = booking.email,
      trackId = booking.trackId,
      invoiceNo = booking.invoiceNo,
      udf1 = booking.bookingId,
      udf2 = booking.area,
      udf3 = booking.building,
      udf4 = booking.flatNo,
      udf5 = booking.pin,
      isNewConnection = true,
      modeConfig = modeConfig,
    )
  }

  suspend fun createPlanOrderSession(
    config: PaymentGatewaysConfig,
    txnId: String,
    amountInr: Int,
    productInfo: String,
    customerName: String,
    userId: String,
    mobile: String?,
    email: String?,
    planId: String,
    speedMbps: Int,
    validityDays: Int,
    isRenewal: Boolean,
    trackId: String = "",
    invoiceNo: String = "",
  ): Result<PayUInitResult> {
    val modeConfig = config.configFor(PaymentGateway.RAZORPAY)
    val safeMobile = mobile?.filter(Char::isDigit)?.takeLast(10).orEmpty().ifBlank { "9999999999" }
    val safeName = customerName.trim().ifBlank { "OneClick Customer" }
    return createOrderSession(
      orderEndpoint = config.razorpayEndpoint ?: DEFAULT_ORDER_ENDPOINT,
      verifyEndpoint = config.razorpayVerifyEndpoint ?: DEFAULT_VERIFY_ENDPOINT,
      fallbackKeyId = config.razorpayKeyId,
      txnId = txnId,
      amountInr = amountInr,
      productInfo = productInfo,
      customerName = safeName,
      userId = userId.trim(),
      mobile = safeMobile,
      email = email,
      trackId = trackId,
      invoiceNo = invoiceNo,
      udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN",
      udf2 = userId.trim().ifBlank { safeName },
      udf3 = planId,
      udf4 = "$speedMbps",
      udf5 = "$validityDays",
      isNewConnection = false,
      modeConfig = modeConfig,
    )
  }

  suspend fun createOrderSession(
    orderEndpoint: String = DEFAULT_ORDER_ENDPOINT,
    verifyEndpoint: String = DEFAULT_VERIFY_ENDPOINT,
    fallbackKeyId: String? = null,
    txnId: String,
    amountInr: Int,
    productInfo: String,
    customerName: String,
    userId: String,
    mobile: String,
    email: String?,
    trackId: String = "",
    invoiceNo: String = "",
    udf1: String = "",
    udf2: String = "",
    udf3: String = "",
    udf4: String = "",
    udf5: String = "",
    isNewConnection: Boolean = false,
    modeConfig: GatewayModeConfig = GatewayModeConfig(enabled = true),
  ): Result<PayUInitResult> =
    withContext(Dispatchers.IO) {
      if (!isHttpsUrl(orderEndpoint) || !isHttpsUrl(verifyEndpoint)) {
        return@withContext Result.failure(
          IllegalArgumentException("Razorpay endpoints must use HTTPS.")
        )
      }
      if (amountInr <= 0) {
        return@withContext Result.failure(
          IllegalArgumentException("Payment amount must be greater than ₹0.")
        )
      }

      val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
      val resolvedEmail =
        email?.trim()?.takeIf { it.isNotBlank() }
          ?: if (cleanMobile.isNotBlank()) "$cleanMobile@oneclickinternetbroadbandservices.com"
          else "support@oneclickinternetbroadbandservices.com"

      val amountPaise = amountInr.toLong() * 100L
      val notesJson =
        JSONObject().apply {
          put("txnid", txnId)
          if (trackId.isNotBlank()) put("trackId", trackId)
          if (invoiceNo.isNotBlank()) put("invoiceNo", invoiceNo)
          if (userId.isNotBlank()) put("userId", userId)
          put("customerName", customerName)
          put("mobile", cleanMobile)
          put("productinfo", productInfo)
          put("udf1", udf1)
          put("udf2", udf2)
          put("udf3", udf3)
          put("udf4", udf4)
          put("udf5", udf5)
          put("source", "android_customer")
        }

      val requestJson =
        JSONObject().apply {
          put("amount", amountInr)
          put("amountInPaise", amountPaise)
          put("amountPaise", amountPaise)
          put("currency", "INR")
          put("receipt", invoiceNo.ifBlank { txnId }.take(40))
          put("txnid", txnId)
          put("orderId", txnId)
          put("trackId", trackId)
          put("invoiceNo", invoiceNo)
          put("description", productInfo)
          put("productinfo", productInfo)
          put("customerName", customerName)
          put("firstname", customerName)
          put("userId", userId)
          put("mobile", cleanMobile)
          put("phone", cleanMobile)
          put("email", resolvedEmail)
          put("isNewConnection", isNewConnection)
          put("notes", notesJson)
          put(
            "modes",
            JSONObject().apply {
              put("upi", modeConfig.upi)
              put("debitCard", modeConfig.debitCard)
              put("creditCard", modeConfig.creditCard)
              put("netBanking", modeConfig.netBanking)
              put("payLater", modeConfig.payLater)
            },
          )
        }

      var connection: HttpURLConnection? = null
      try {
        connection = postJson(orderEndpoint, requestJson)
        val statusCode = connection.responseCode
        val body = readResponseBody(connection, statusCode)

        if (statusCode !in 200..299) {
          val serverMessage = extractServerError(body)
          return@withContext Result.failure(
            IllegalStateException(
              serverMessage ?: "Razorpay order service returned HTTP $statusCode."
            )
          )
        }

        val json = JSONObject(body)
        val dataObj = json.optJSONObject("data")
        val nestedOrder = json.optJSONObject("order") ?: dataObj?.optJSONObject("order")
        val hostedUrl =
          sequenceOf("paymentUrl", "checkoutUrl", "redirectUrl", "short_url", "url")
            .flatMap { key ->
              sequenceOf(
                json.optString(key).trim(),
                dataObj?.optString(key)?.trim().orEmpty(),
              )
            }
            .firstOrNull { it.startsWith("https://") }

        val orderId =
          sequenceOf(
            json.optString("orderId"),
            json.optString("order_id"),
            json.optString("razorpayOrderId"),
            json.optString("razorpay_order_id"),
            dataObj?.optString("orderId").orEmpty(),
            dataObj?.optString("order_id").orEmpty(),
            dataObj?.optString("razorpayOrderId").orEmpty(),
            dataObj?.optString("razorpay_order_id").orEmpty(),
            nestedOrder?.optString("id").orEmpty(),
            dataObj?.optString("id").orEmpty(),
            json.optString("id"),
          )
            .map { it.trim() }
            .firstOrNull { it.startsWith("order_") }
            .orEmpty()

        val keyId =
          sequenceOf(
            json.optString("keyId"),
            json.optString("key_id"),
            json.optString("key"),
            json.optString("razorpayKeyId"),
            dataObj?.optString("keyId").orEmpty(),
            dataObj?.optString("key_id").orEmpty(),
            dataObj?.optString("key").orEmpty(),
            dataObj?.optString("razorpayKeyId").orEmpty(),
            fallbackKeyId.orEmpty(),
          )
            .map { it.trim() }
            .firstOrNull { it.startsWith("rzp_") }
            .orEmpty()

        if (hostedUrl != null && (orderId.isBlank() || keyId.isBlank())) {
          return@withContext Result.success(
            PayUInitResult(
              checkoutUrl = hostedUrl,
              hash = null,
              merchantKey = keyId.ifBlank { null },
              baseUrl = MERCHANT_ORIGIN,
              razorpayOrderId = orderId.ifBlank { null },
              razorpayKeyId = keyId.ifBlank { null },
              razorpayVerifyEndpoint = verifyEndpoint,
            )
          )
        }

        if (orderId.isBlank()) {
          return@withContext Result.failure(
            IllegalStateException("Razorpay server did not return a valid order_id.")
          )
        }
        if (keyId.isBlank()) {
          return@withContext Result.failure(
            IllegalStateException("Razorpay key ID is missing from server response.")
          )
        }

        val rawServerAmount =
          json.optLong("amountPaise", 0L).takeIf { it > 0L }
            ?: json.optLong("amount_paise", 0L).takeIf { it > 0L }
            ?: dataObj?.optLong("amountPaise", 0L)?.takeIf { it > 0L }
            ?: dataObj?.optLong("amount_paise", 0L)?.takeIf { it > 0L }
            ?: nestedOrder?.optLong("amount", 0L)?.takeIf { it > 0L }
            ?: dataObj?.optLong("amount", 0L)?.takeIf { it > 0L }
            ?: json.optLong("amount", 0L)
        val resolvedAmountPaise =
          if (rawServerAmount >= amountPaise) rawServerAmount else amountPaise
        val currency =
          json.optString("currency").trim()
            .ifBlank { dataObj?.optString("currency")?.trim().orEmpty() }
            .ifBlank { "INR" }

        val checkoutHtml =
          buildCheckoutHtml(
            keyId = keyId,
            orderId = orderId,
            amountPaise = resolvedAmountPaise,
            amountInr = amountInr,
            currency = currency,
            productInfo = productInfo,
            customerName = customerName,
            email = resolvedEmail,
            mobile = cleanMobile,
            txnId = txnId,
            trackId = trackId,
            invoiceNo = invoiceNo,
            userId = userId,
            udf1 = udf1,
            udf2 = udf2,
            udf3 = udf3,
            udf4 = udf4,
            udf5 = udf5,
            modeConfig = modeConfig,
          )

        Result.success(
          PayUInitResult(
            checkoutUrl = MERCHANT_ORIGIN,
            hash = null,
            merchantKey = keyId,
            htmlContent = checkoutHtml,
            baseUrl = MERCHANT_ORIGIN,
            razorpayOrderId = orderId,
            razorpayKeyId = keyId,
            razorpayVerifyEndpoint = verifyEndpoint,
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }

  suspend fun verifyPaymentSignature(
    verifyEndpoint: String = DEFAULT_VERIFY_ENDPOINT,
    payload: PayUReturnPayload,
    fallbackOrderId: String? = null,
  ): Result<RazorpayVerifyResult> =
    withContext(Dispatchers.IO) {
      if (!isHttpsUrl(verifyEndpoint)) {
        return@withContext Result.failure(
          IllegalArgumentException("Razorpay verification endpoint must use HTTPS.")
        )
      }

      val orderId = payload.razorpayOrderId.ifBlank { fallbackOrderId.orEmpty() }.trim()
      val paymentId = payload.razorpayPaymentId.ifBlank { payload.utr }.trim()
      val signature = payload.razorpaySignature.trim()

      if (orderId.isBlank() || paymentId.isBlank() || signature.isBlank()) {
        return@withContext Result.failure(
          IllegalStateException("Missing Razorpay payment signature details for verification.")
        )
      }

      val requestJson =
        JSONObject().apply {
          put("razorpay_order_id", orderId)
          put("razorpay_payment_id", paymentId)
          put("razorpay_signature", signature)
          put("orderId", orderId)
          put("paymentId", paymentId)
          put("txnid", payload.txnId)
          put("trackId", payload.trackId)
          put("invoiceNo", payload.invoiceNo)
          put("amount", payload.amount)
          put("customerName", payload.customerName)
          put("userId", payload.userId)
          put("mobile", payload.mobile)
          put("email", payload.email)
          put("planName", payload.planName)
          put("paymentMode", payload.paymentMode.ifBlank { "Razorpay" })
          put("isNewConnection", payload.isNewConnection)
          put("source", "android_customer")
        }

      var connection: HttpURLConnection? = null
      try {
        connection = postJson(verifyEndpoint, requestJson)
        val statusCode = connection.responseCode
        val body = readResponseBody(connection, statusCode)

        if (statusCode !in 200..299) {
          val serverMessage = extractServerError(body)
          return@withContext Result.failure(
            IllegalStateException(
              serverMessage ?: "Razorpay signature verification failed (HTTP $statusCode)."
            )
          )
        }

        val json = if (body.isNotBlank()) JSONObject(body) else JSONObject()
        val verifiedFlag =
          when {
            json.has("verified") -> json.optBoolean("verified", false)
            json.has("success") -> json.optBoolean("success", false)
            json.has("valid") -> json.optBoolean("valid", false)
            else -> json.optString("status").lowercase() in setOf("ok", "paid", "success", "verified", "captured")
          }

        if (!verifiedFlag) {
          val message =
            extractServerError(body)
              ?: "Razorpay signature could not be verified by the server."
          return@withContext Result.failure(IllegalStateException(message))
        }

        val acquirerData = json.optJSONObject("acquirer_data") ?: json.optJSONObject("acquirerData")
        val resolvedUtr =
          sequenceOf(
            json.optString("utr"),
            json.optString("bankUtr"),
            json.optString("bank_ref_num"),
            json.optString("rrn"),
            acquirerData?.optString("rrn").orEmpty(),
            acquirerData?.optString("bank_transaction_id").orEmpty(),
            json.optString("razorpay_payment_id"),
            paymentId,
          )
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            ?: paymentId

        val rawMethod =
          sequenceOf(
            json.optString("paymentMode"),
            json.optString("paymentMethod"),
            json.optString("method"),
          )
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val resolvedMode =
          when {
            rawMethod.contains("razorpay", ignoreCase = true) -> rawMethod
            rawMethod.isNotBlank() -> "Razorpay (${rawMethod.uppercase()})"
            payload.paymentMode.contains("razorpay", ignoreCase = true) -> payload.paymentMode
            else -> "Razorpay"
          }

        Result.success(
          RazorpayVerifyResult(
            verified = true,
            paymentId = json.optString("razorpay_payment_id").trim().ifBlank { paymentId },
            orderId = json.optString("razorpay_order_id").trim().ifBlank { orderId },
            utr = resolvedUtr,
            paymentMethod = resolvedMode,
            status = "Paid",
            invoiceNo = json.optString("invoiceNo").trim().ifBlank { null },
            trackId = json.optString("trackId").trim().ifBlank { null },
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }

  /**
   * Builds a strictly escaped, self-contained HTML page that opens Razorpay Standard Checkout
   * 100% inside the Android WebView and returns signed results via `oneclick://payment-result`.
   */
  fun buildCheckoutHtml(
    keyId: String,
    orderId: String,
    amountPaise: Long,
    amountInr: Int,
    currency: String,
    productInfo: String,
    customerName: String,
    email: String,
    mobile: String,
    txnId: String,
    trackId: String,
    invoiceNo: String,
    userId: String,
    udf1: String,
    udf2: String,
    udf3: String,
    udf4: String,
    udf5: String,
    modeConfig: GatewayModeConfig,
  ): String {
    val notesJson =
      JSONObject().apply {
        put("txnid", txnId)
        if (trackId.isNotBlank()) put("trackId", trackId)
        if (invoiceNo.isNotBlank()) put("invoiceNo", invoiceNo)
        if (userId.isNotBlank()) put("userId", userId)
        put("udf1", udf1)
        put("udf2", udf2)
        put("udf3", udf3)
        put("udf4", udf4)
        put("udf5", udf5)
      }

    val prefillJson =
      JSONObject().apply {
        put("name", customerName)
        put("email", email)
        if (mobile.isNotBlank()) put("contact", mobile)
      }

    val methodJson =
      JSONObject().apply {
        put("upi", modeConfig.upi)
        put("card", modeConfig.debitCard || modeConfig.creditCard)
        put("netbanking", modeConfig.netBanking)
        put("paylater", modeConfig.payLater)
      }

    val optionsJson =
      JSONObject().apply {
        put("key", keyId)
        put("amount", amountPaise)
        put("currency", currency)
        put("name", MERCHANT_DISPLAY_NAME)
        put("description", productInfo)
        put("order_id", orderId)
        put("prefill", prefillJson)
        put("notes", notesJson)
        put("method", methodJson)
        put("theme", JSONObject().put("color", THEME_COLOR))
      }

    val metaJson =
      JSONObject().apply {
        put("txnid", txnId)
        put("trackId", trackId)
        put("invoiceNo", invoiceNo)
        put("amount", amountInr.toString())
        put("firstname", customerName)
        put("userId", userId)
        put("phone", mobile)
        put("email", email)
        put("productinfo", productInfo)
        put("udf1", udf1)
        put("udf2", udf2)
        put("udf3", udf3)
        put("udf4", udf4)
        put("udf5", udf5)
      }

    val safeOptions = escapeForInlineScript(optionsJson.toString())
    val safeMeta = escapeForInlineScript(metaJson.toString())
    val safeCallbackBase = escapeForInlineScript(JSONObject.quote(RETURN_CALLBACK_URI))

    return """
      <!DOCTYPE html>
      <html>
      <head>
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
        <script src="https://checkout.razorpay.com/v1/checkout.js"></script>
        <style>
          html, body {
            width: 100%;
            height: 100%;
            margin: 0;
            padding: 0;
            background: #F8FAFC;
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
            color: #0F172A;
          }
          .loader-container {
            display: flex;
            flex-direction: column;
            justify-content: center;
            align-items: center;
            width: 100%;
            height: 100%;
            padding: 20px;
            box-sizing: border-box;
          }
          .card {
            text-align: center;
            padding: 28px 24px;
            background: #FFFFFF;
            border-radius: 16px;
            box-shadow: 0 4px 20px rgba(15, 23, 42, 0.08);
            max-width: 380px;
            width: 100%;
            box-sizing: border-box;
          }
          .spinner {
            width: 36px;
            height: 36px;
            border: 3px solid #DBEAFE;
            border-top: 3px solid #1A56DB;
            border-radius: 50%;
            animation: spin 0.9s linear infinite;
            margin: 16px auto 0 auto;
          }
          .retry {
            margin-top: 18px;
            padding: 12px 24px;
            border: none;
            border-radius: 10px;
            background: #1A56DB;
            color: #FFFFFF;
            font-size: 14px;
            font-weight: 700;
            display: none;
            cursor: pointer;
          }
          @keyframes spin { 0% { transform: rotate(0deg); } 100% { transform: rotate(360deg); } }
        </style>
      </head>
      <body>
        <div id="loaderWrapper" class="loader-container">
          <div class="card">
            <div style="font-size:32px;margin-bottom:8px;">🔒</div>
            <h3 style="margin:0 0 6px 0;font-size:17px;font-weight:700;">Razorpay Live Checkout</h3>
            <p id="statusText" style="margin:0;color:#475569;font-size:13px;line-height:1.5;">Opening encrypted checkout for ₹$amountInr.00…</p>
            <div id="spinner" class="spinner"></div>
            <button id="retryBtn" class="retry" onclick="triggerCheckout()">Retry Checkout</button>
          </div>
        </div>
        <script>
          (function() {
            var options = $safeOptions;
            var meta = $safeMeta;
            var callbackBase = $safeCallbackBase;
            var finished = false;
            var attempts = 0;
            var maxAttempts = 50;

            function buildUrl(status, extra) {
              var params = new URLSearchParams();
              params.set('gateway', 'razorpay');
              params.set('status', status);
              params.set('mode', 'Razorpay');
              Object.keys(meta).forEach(function(k) {
                if (meta[k]) params.set(k, meta[k]);
              });
              if (extra) {
                Object.keys(extra).forEach(function(k) {
                  if (extra[k]) params.set(k, extra[k]);
                });
              }
              return callbackBase + '?' + params.toString();
            }

            function doOpen() {
              try {
                options.handler = function(response) {
                  finished = true;
                  var statusEl = document.getElementById('statusText');
                  if (statusEl) statusEl.textContent = 'Verifying payment securely…';
                  window.location.href = buildUrl('success', {
                    razorpay_payment_id: response.razorpay_payment_id || '',
                    razorpay_order_id: response.razorpay_order_id || '',
                    razorpay_signature: response.razorpay_signature || '',
                    utr: response.razorpay_payment_id || ''
                  });
                };
                options.modal = {
                  ondismiss: function() {
                    if (!finished) {
                      window.location.href = buildUrl('cancel', { error: 'Checkout closed by user.' });
                    }
                  },
                  escape: true,
                  backdropclose: false
                };
                var rzp = new Razorpay(options);
                rzp.on('payment.failed', function(resp) {
                  finished = true;
                  var errDesc = (resp && resp.error && resp.error.description) ? resp.error.description : 'Payment failed.';
                  window.location.href = buildUrl('failure', { error: errDesc });
                });
                rzp.open();
                var statusEl = document.getElementById('statusText');
                if (statusEl) statusEl.textContent = 'Secure checkout ready. Complete payment above.';
                var spinnerEl = document.getElementById('spinner');
                if (spinnerEl) spinnerEl.style.display = 'none';
              } catch (e) {
                var statusEl = document.getElementById('statusText');
                if (statusEl) statusEl.textContent = 'Could not open Razorpay Checkout. Please tap Retry.';
                var spinnerEl = document.getElementById('spinner');
                if (spinnerEl) spinnerEl.style.display = 'none';
                var retryBtn = document.getElementById('retryBtn');
                if (retryBtn) retryBtn.style.display = 'inline-block';
              }
            }

            window.triggerCheckout = function() {
              attempts = 0;
              var statusEl = document.getElementById('statusText');
              if (statusEl) statusEl.textContent = 'Opening encrypted checkout for ₹$amountInr.00…';
              var spinnerEl = document.getElementById('spinner');
              if (spinnerEl) spinnerEl.style.display = 'block';
              var retryBtn = document.getElementById('retryBtn');
              if (retryBtn) retryBtn.style.display = 'none';
              pollAndOpen();
            };

            function pollAndOpen() {
              if (typeof Razorpay !== 'undefined') {
                doOpen();
              } else if (attempts < maxAttempts) {
                attempts++;
                setTimeout(pollAndOpen, 100);
              } else {
                var statusEl = document.getElementById('statusText');
                if (statusEl) statusEl.textContent = 'Unable to load Razorpay Checkout. Check your internet connection and tap Retry.';
                var spinnerEl = document.getElementById('spinner');
                if (spinnerEl) spinnerEl.style.display = 'none';
                var retryBtn = document.getElementById('retryBtn');
                if (retryBtn) retryBtn.style.display = 'inline-block';
              }
            }

            if (document.readyState === 'complete' || document.readyState === 'interactive') {
              pollAndOpen();
            } else {
              window.addEventListener('load', pollAndOpen);
            }
          })();
        </script>
      </body>
      </html>
    """.trimIndent()
  }

  private fun postJson(endpoint: String, payload: JSONObject): HttpURLConnection {
    val connection =
      (URL(endpoint).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 15_000
        readTimeout = 20_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        setRequestProperty("Accept", "application/json")
      }
    OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
      writer.write(payload.toString())
      writer.flush()
    }
    return connection
  }

  private fun readResponseBody(connection: HttpURLConnection, statusCode: Int): String {
    val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
    return stream?.let {
      BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText)
    }.orEmpty()
  }

  private fun extractServerError(body: String): String? =
    runCatching {
      val obj = JSONObject(body)
      obj.optString("error").ifBlank { obj.optString("message") }.ifBlank { null }
    }.getOrNull()

  private fun isHttpsUrl(url: String): Boolean = url.trim().startsWith("https://", ignoreCase = true)

  internal fun escapeForInlineScript(rawJson: String): String =
    rawJson
      .replace("<", "\\u003c")
      .replace(">", "\\u003e")
      .replace("&", "\\u0026")
      .replace("\u2028", "\\u2028")
      .replace("\u2029", "\\u2029")
}
