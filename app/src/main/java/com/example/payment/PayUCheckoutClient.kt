package com.example.payment

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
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
)

object PayUCheckoutClient {
  const val CREATE_HASH_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/payu/create-hash"
  const val PAYU_PAYMENT_URL = "https://secure.payu.in/_payment"
  private const val SUCCESS_URL = "https://oneclickinternetbroadbandservices.com/api/payu/success"
  private const val FAILURE_URL = "https://oneclickinternetbroadbandservices.com/api/payu/failure"
  private const val PRODUCT_INFO = "OneClick Fiber New Connection"

  suspend fun createCheckoutSession(booking: BookingConfirmation): Result<PayUInitResult> =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        val requestJson =
          JSONObject().apply {
            put("txnid", booking.txnId)
            put("amount", "${booking.amount}.00")
            put("productinfo", PRODUCT_INFO)
            put("firstname", booking.fullName)
            put("email", booking.email ?: "${booking.mobile}@oneclickinternetbroadbandservices.com")
            put("phone", booking.mobile)
            put("surl", SUCCESS_URL)
            put("furl", FAILURE_URL)
            put("udf1", booking.bookingId)
            put("udf2", booking.area)
            put("udf3", booking.building)
            put("udf4", booking.flatNo)
            put("udf5", booking.pin)
          }

        connection =
          (URL(CREATE_HASH_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 20_000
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

        if (statusCode !in 200..299) {
          val serverMessage =
            runCatching { JSONObject(responseBody).optString("error").ifBlank { null } }.getOrNull()
          return@withContext Result.failure(
            IllegalStateException(
              serverMessage ?: "PayU hash service returned HTTP $statusCode."
            )
          )
        }

        val json = JSONObject(responseBody)
        val directUrl =
          sequenceOf("paymentUrl", "checkoutUrl", "redirectUrl", "url")
            .map { json.optString(it).trim() }
            .firstOrNull { it.startsWith("https://") }

        val hash = json.optString("hash").takeIf { it.isNotBlank() }
        val key =
          json.optString("key").ifBlank { json.optString("merchantKey") }.takeIf { it.isNotBlank() }
        val actionUrl =
          json.optString("actionUrl").trim().takeIf { it.startsWith("https://") } ?: PAYU_PAYMENT_URL

        val finalCheckoutUrl =
          directUrl
            ?: buildPayUCheckoutUrl(
              actionUrl = actionUrl,
              booking = booking,
              key = key,
              hash = hash,
            )

        Result.success(
          PayUInitResult(
            checkoutUrl = finalCheckoutUrl,
            hash = hash,
            merchantKey = key,
          )
        )
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }

  private fun buildPayUCheckoutUrl(
    actionUrl: String,
    booking: BookingConfirmation,
    key: String?,
    hash: String?,
  ): String {
    val email = booking.email ?: "${booking.mobile}@oneclickinternetbroadbandservices.com"
    val params =
      linkedMapOf(
        "key" to key,
        "txnid" to booking.txnId,
        "amount" to "${booking.amount}.00",
        "productinfo" to PRODUCT_INFO,
        "firstname" to booking.fullName,
        "email" to email,
        "phone" to booking.mobile,
        "surl" to SUCCESS_URL,
        "furl" to FAILURE_URL,
        "udf1" to booking.bookingId,
        "udf2" to booking.area,
        "udf3" to booking.building,
        "udf4" to booking.flatNo,
        "udf5" to booking.pin,
        "hash" to hash,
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

  fun launchInCustomTab(context: Context, checkoutUrl: String): Boolean {
    return try {
      val uri = Uri.parse(checkoutUrl)
      val obsidianColor = Color.parseColor("#090D16")
      val colorParams =
        CustomTabColorSchemeParams.Builder()
          .setToolbarColor(obsidianColor)
          .setNavigationBarColor(obsidianColor)
          .build()

      val customTabsIntent =
        CustomTabsIntent.Builder()
          .setDefaultColorSchemeParams(colorParams)
          .setShowTitle(true)
          .setUrlBarHidingEnabled(false)
          .build()

      customTabsIntent.launchUrl(context, uri)
      true
    } catch (_: Exception) {
      runCatching {
        val fallback =
          Intent(Intent.ACTION_VIEW, Uri.parse(checkoutUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        context.startActivity(fallback)
        true
      }.getOrDefault(false)
    }
  }
}
