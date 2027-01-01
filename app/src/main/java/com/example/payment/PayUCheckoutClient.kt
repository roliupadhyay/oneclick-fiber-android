package com.example.payment

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import com.example.data.BookingConfirmation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class PayUInitResult(
  val checkoutUrl: String,
  val hash: String?,
  val merchantKey: String?,
  val htmlContent: String? = null,
  val baseUrl: String? = null,
  val razorpayOrderId: String? = null,
  val razorpayKeyId: String? = null,
  val razorpayVerifyEndpoint: String? = null,
)

object PayUCheckoutClient {
  const val PRIMARY_PAYU_HASH_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/payu-hash"
  const val CREATE_HASH_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/payu/create-hash"
  const val VERIFY_PAYMENT_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/payu/verify"
  const val PAYU_PAYMENT_URL = "https://secure.payu.in/_payment"
  private const val SUCCESS_URL = "https://oneclickinternetbroadbandservices.com/api/payu/success"
  private const val FAILURE_URL = "https://oneclickinternetbroadbandservices.com/api/payu/failure"
  private const val PRODUCT_INFO = "OneClick Fiber New Connection"

  suspend fun createCheckoutSession(
    booking: BookingConfirmation,
    modeConfig: GatewayModeConfig = GatewayModeConfig(enabled = true),
    fallbackKey: String? = null,
  ): Result<PayUInitResult> {
    return createGenericCheckoutSession(
      txnId = booking.txnId,
      amount = booking.amount,
      productInfo = PRODUCT_INFO,
      fullName = booking.fullName,
      mobile = booking.mobile,
      email = booking.email,
      udf1 = booking.bookingId,
      udf2 = booking.area,
      udf3 = booking.building,
      udf4 = booking.flatNo,
      udf5 = booking.pin,
      modeConfig = modeConfig,
      fallbackKey = fallbackKey,
    )
  }

  suspend fun createPlanCheckoutSession(
    txnId: String,
    amount: Int,
    productInfo: String,
    customerIdentifier: String,
    mobile: String?,
    email: String?,
    planId: String,
    speedMbps: Int,
    validityDays: Int,
    isRenewal: Boolean,
    modeConfig: GatewayModeConfig = GatewayModeConfig(enabled = true),
    fallbackKey: String? = null,
  ): Result<PayUInitResult> {
    val safeMobile = mobile?.filter(Char::isDigit)?.takeLast(10).orEmpty()
    val safeName = customerIdentifier.trim().ifBlank { "OneClick Customer" }
    return createGenericCheckoutSession(
      txnId = txnId,
      amount = amount,
      productInfo = productInfo,
      fullName = safeName,
      mobile = safeMobile.ifBlank { "9999999999" },
      email = email,
      udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN",
      udf2 = customerIdentifier.trim(),
      udf3 = planId,
      udf4 = "$speedMbps",
      udf5 = "$validityDays",
      modeConfig = modeConfig,
      fallbackKey = fallbackKey,
    )
  }

  suspend fun createPlanAutoSubmitHtml(
    txnId: String,
    amount: Int,
    productInfo: String,
    customerIdentifier: String,
    mobile: String?,
    email: String?,
    planId: String,
    speedMbps: Int,
    validityDays: Int,
    isRenewal: Boolean,
    modeConfig: GatewayModeConfig = GatewayModeConfig(enabled = true),
    fallbackKey: String? = null,
  ): Result<String> {
    val safeMobile = mobile?.filter(Char::isDigit)?.takeLast(10).orEmpty()
    val safeName = customerIdentifier.trim().ifBlank { "OneClick Customer" }
    val resolvedEmail = email?.trim()?.takeIf { it.isNotBlank() } ?: "$safeMobile@oneclickinternetbroadbandservices.com"
    val udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN"
    val udf2 = customerIdentifier.trim()
    val udf3 = planId
    val udf4 = "$speedMbps"
    val udf5 = "android_app"

    return createGenericCheckoutSession(
      txnId = txnId,
      amount = amount,
      productInfo = productInfo,
      fullName = safeName,
      mobile = safeMobile.ifBlank { "9999999999" },
      email = resolvedEmail,
      udf1 = udf1,
      udf2 = udf2,
      udf3 = udf3,
      udf4 = udf4,
      udf5 = udf5,
      modeConfig = modeConfig,
      fallbackKey = fallbackKey,
    ).map { session ->
      session.htmlContent ?: buildAutoSubmitHtml(
        actionUrl = PAYU_PAYMENT_URL,
        txnId = txnId,
        amount = amount,
        productInfo = productInfo,
        fullName = safeName,
        mobile = safeMobile.ifBlank { "9999999999" },
        email = resolvedEmail,
        udf1 = udf1,
        udf2 = udf2,
        udf3 = udf3,
        udf4 = udf4,
        udf5 = udf5,
        key = session.merchantKey,
        hash = session.hash,
        enforcePayMethod = modeConfig.payUEnforcePayMethod(),
      )
    }
  }

  private suspend fun createGenericCheckoutSession(
    txnId: String,
    amount: Int,
    productInfo: String,
    fullName: String,
    mobile: String,
    email: String?,
    udf1: String,
    udf2: String,
    udf3: String,
    udf4: String,
    udf5: String,
    modeConfig: GatewayModeConfig,
    fallbackKey: String? = null,
  ): Result<PayUInitResult> =
    withContext(Dispatchers.IO) {
      val resolvedEmail =
        email?.trim()?.takeIf { it.isNotBlank() }
          ?: "${mobile}@oneclickinternetbroadbandservices.com"
      val enforcePayMethod = modeConfig.payUEnforcePayMethod()
      val requestJson =
        JSONObject().apply {
          put("txnid", txnId)
          put("amount", "$amount.00")
          put("productinfo", productInfo)
          put("firstname", fullName)
          put("email", resolvedEmail)
          put("phone", mobile)
          put("mobile", mobile)
          put("surl", SUCCESS_URL)
          put("furl", FAILURE_URL)
          put("udf1", udf1)
          put("udf2", udf2)
          put("udf3", udf3)
          put("udf4", udf4)
          put("udf5", udf5)
          put("upi", modeConfig.upi)
          put("debitCard", modeConfig.debitCard)
          put("creditCard", modeConfig.creditCard)
          put("netBanking", modeConfig.netBanking)
          put("payLater", modeConfig.payLater)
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
          if (!enforcePayMethod.isNullOrBlank()) {
            put("enforce_paymethod", enforcePayMethod)
          }
        }

      // Try PRIMARY_PAYU_HASH_ENDPOINT first (/api/payu-hash), fallback to CREATE_HASH_ENDPOINT (/api/payu/create-hash)
      val endpointsToTry = listOf(PRIMARY_PAYU_HASH_ENDPOINT, CREATE_HASH_ENDPOINT)
      var lastError: Exception? = null
      var responseJson: JSONObject? = null

      for (endpoint in endpointsToTry) {
        var connection: HttpURLConnection? = null
        try {
          connection =
            (URL(endpoint).openConnection() as HttpURLConnection).apply {
              requestMethod = "POST"
              connectTimeout = 12_000
              readTimeout = 16_000
              doOutput = true
              setRequestProperty("Content-Type", "application/json; charset=UTF-8")
              setRequestProperty("Accept", "application/json")
            }

          OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(requestJson.toString())
            writer.flush()
          }

          val statusCode = connection.responseCode
          val stream =
            if (statusCode in 200..299) connection.inputStream else connection.errorStream
          val responseBody =
            stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }
              .orEmpty()

          if (statusCode in 200..299 && responseBody.isNotBlank()) {
            responseJson = JSONObject(responseBody)
            break
          } else {
            val serverMessage =
              runCatching { JSONObject(responseBody).optString("error").ifBlank { null } }.getOrNull()
            lastError = IllegalStateException(serverMessage ?: "Service $endpoint returned HTTP $statusCode.")
          }
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (e: Exception) {
          lastError = e
        } finally {
          connection?.disconnect()
        }
      }

      if (responseJson == null) {
        return@withContext Result.failure(
          lastError ?: IllegalStateException("Could not reach PayU hash service.")
        )
      }

      val json = responseJson
      val directUrl =
        sequenceOf("paymentUrl", "checkoutUrl", "redirectUrl", "url")
          .map { json.optString(it).trim() }
          .firstOrNull { it.startsWith("https://") }

      val hash = json.optString("hash").ifBlank { json.optString("paymentHash") }.takeIf { it.isNotBlank() }
      val key =
        sequenceOf(
          json.optString("key"),
          json.optString("merchantKey"),
          json.optString("merchant_key"),
          json.optString("payuKey"),
          json.optString("payu_key"),
          fallbackKey.orEmpty(),
        )
          .map { it.trim() }
          .firstOrNull { it.isNotBlank() }

      val actionUrl =
        json.optString("actionUrl").trim().takeIf { it.startsWith("https://") } ?: PAYU_PAYMENT_URL

      val finalCheckoutUrl =
        directUrl
          ?: buildPayUCheckoutUrl(
            actionUrl = actionUrl,
            txnId = txnId,
            amount = amount,
            productInfo = productInfo,
            fullName = fullName,
            mobile = mobile,
            email = resolvedEmail,
            udf1 = udf1,
            udf2 = udf2,
            udf3 = udf3,
            udf4 = udf4,
            udf5 = udf5,
            key = key,
            hash = hash,
            enforcePayMethod = enforcePayMethod,
          )

      val autoSubmitHtml =
        buildAutoSubmitHtml(
          actionUrl = actionUrl,
          txnId = txnId,
          amount = amount,
          productInfo = productInfo,
          fullName = fullName,
          mobile = mobile,
          email = resolvedEmail,
          udf1 = udf1,
          udf2 = udf2,
          udf3 = udf3,
          udf4 = udf4,
          udf5 = udf5,
          key = key,
          hash = hash,
          enforcePayMethod = enforcePayMethod,
        )

      Result.success(
        PayUInitResult(
          checkoutUrl = finalCheckoutUrl,
          hash = hash,
          merchantKey = key,
          htmlContent = autoSubmitHtml,
          baseUrl = "https://secure.payu.in",
        )
      )
    }

  private fun buildPayUCheckoutUrl(
    actionUrl: String,
    txnId: String,
    amount: Int,
    productInfo: String,
    fullName: String,
    mobile: String,
    email: String,
    udf1: String,
    udf2: String,
    udf3: String,
    udf4: String,
    udf5: String,
    key: String?,
    hash: String?,
    enforcePayMethod: String?,
  ): String {
    val params =
      linkedMapOf(
        "key" to key,
        "txnid" to txnId,
        "amount" to "$amount.00",
        "productinfo" to productInfo,
        "firstname" to fullName,
        "email" to email,
        "phone" to mobile,
        "surl" to SUCCESS_URL,
        "furl" to FAILURE_URL,
        "udf1" to udf1,
        "udf2" to udf2,
        "udf3" to udf3,
        "udf4" to udf4,
        "udf5" to udf5,
        "hash" to hash,
        "enforce_paymethod" to enforcePayMethod,
      )
    val query =
      params.entries
        .mapNotNull { (k, v) ->
          v?.takeIf { it.isNotBlank() }?.let {
            "${encode(k)}=${encode(it)}"
          }
        }
        .joinToString("&")
    val separator = if (actionUrl.contains("?")) "&" else "?"
    return "$actionUrl$separator$query"
  }

  private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

  fun buildAutoSubmitHtml(
    actionUrl: String,
    txnId: String,
    amount: Int,
    productInfo: String,
    fullName: String,
    mobile: String,
    email: String?,
    udf1: String,
    udf2: String,
    udf3: String,
    udf4: String,
    udf5: String,
    key: String?,
    hash: String?,
    enforcePayMethod: String?,
  ): String {
    val resolvedEmail = email?.trim()?.takeIf { it.isNotBlank() } ?: "$mobile@oneclickinternetbroadbandservices.com"
    val params = linkedMapOf(
      "key" to key,
      "txnid" to txnId,
      "amount" to "$amount.00",
      "productinfo" to productInfo,
      "firstname" to fullName,
      "email" to resolvedEmail,
      "phone" to mobile,
      "surl" to SUCCESS_URL,
      "furl" to FAILURE_URL,
      "udf1" to udf1,
      "udf2" to udf2,
      "udf3" to udf3,
      "udf4" to udf4,
      "udf5" to udf5,
      "hash" to hash,
      "enforce_paymethod" to enforcePayMethod,
    )
    val formInputs = StringBuilder()
    for ((k, v) in params) {
      if (!v.isNullOrBlank()) {
        val escaped = v.replace("\"", "&quot;")
        formInputs.append("<input type=\"hidden\" name=\"$k\" value=\"$escaped\" />\n")
      }
    }
    return """
      <html>
      <body onload="document.forms['payuForm'].submit();">
        <div style="display:flex;flex-direction:column;justify-content:center;align-items:center;height:100vh;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;background:#F8FAFC;color:#0F172A;">
          <div style="text-align:center;padding:24px;background:#FFFFFF;border-radius:16px;box-shadow:0 4px 12px rgba(0,0,0,0.08);max-width:320px;width:100%;">
            <div style="font-size:36px;margin-bottom:12px;">🔒</div>
            <h3 style="margin:0 0 8px 0;font-size:18px;color:#0F172A;">Secure PayU Checkout</h3>
            <p style="margin:0 0 16px 0;color:#475569;font-size:13px;">Preparing encrypted payment session for ₹$amount.00…</p>
            <div style="width:32px;height:32px;border:3px solid #E2E8F0;border-top:3px solid #0284C7;border-radius:50%;animation:spin 1s linear infinite;margin:0 auto;"></div>
          </div>
        </div>
        <style>@keyframes spin { 0% { transform: rotate(0deg); } 100% { transform: rotate(360deg); } }</style>
        <form id="payuForm" action="$actionUrl" method="POST">
          $formInputs
        </form>
      </body>
      </html>
    """.trimIndent()
  }

  /**
   * Verifies a PayU return callback directly with the OneClick backend server before trusting
   * any status or UTR returned through an Android deep link.
   */
  suspend fun verifyPaymentWithServer(
    payload: PayUReturnPayload,
    verifyEndpoint: String = VERIFY_PAYMENT_ENDPOINT,
  ): Result<Boolean> =
    withContext(Dispatchers.IO) {
      if (!verifyEndpoint.startsWith("https://")) {
        return@withContext Result.failure(
          IllegalArgumentException("PayU verify endpoint must use HTTPS.")
        )
      }
      if (payload.txnId.isBlank() && payload.mihpayid.isBlank()) {
        return@withContext Result.failure(
          IllegalArgumentException("Missing PayU transaction reference.")
        )
      }
      val requestJson =
        JSONObject().apply {
          put("txnid", payload.txnId)
          put("mihpayid", payload.mihpayid)
          put("bank_ref_num", payload.bankRefNum)
          put("utr", payload.utr)
          put("status", payload.status)
          put("amount", payload.amount)
          put("invoiceNo", payload.invoiceNo)
          put("trackId", payload.trackId)
        }
      var connection: HttpURLConnection? = null
      try {
        connection =
          (URL(verifyEndpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 10_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
          }
        OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
          writer.write(requestJson.toString())
          writer.flush()
        }
        val statusCode = connection.responseCode
        val stream =
          if (statusCode in 200..299) connection.inputStream else connection.errorStream
        val body =
          stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }
            .orEmpty()
        if (statusCode !in 200..299 || body.isBlank()) {
          return@withContext Result.failure(
            IllegalStateException("PayU server verification returned HTTP $statusCode.")
          )
        }
        val json = JSONObject(body)
        val isVerified =
          json.optBoolean("verified", false) ||
            json.optBoolean("success", false) &&
              json.optString("status").equals("Paid", ignoreCase = true) ||
            json.optString("status").equals("success", ignoreCase = true) ||
            json.optString("status").equals("paid", ignoreCase = true)
        Result.success(isVerified)
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }
}
