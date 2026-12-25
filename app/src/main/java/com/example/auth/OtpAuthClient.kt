package com.example.auth

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

enum class OtpChannel(val apiKey: String, val label: String, val shortLabel: String) {
  WHATSAPP("whatsapp", "WhatsApp OTP", "WhatsApp"),
  SMS("sms", "SMS OTP (MSG91)", "SMS OTP"),
  EMAIL("email", "Email OTP", "Email OTP"),
}

data class OtpSendResult(
  val requestId: String,
  val channel: OtpChannel,
  val identifier: String,
  val message: String,
)

data class VerifiedCustomerSession(
  val channel: OtpChannel,
  val identifier: String,
  val customerId: String?,
  val token: String?,
  val sessionId: String = "",
)

/**
 * Native Kotlin HTTP client integrating all 3 OTP channels
 * (WhatsApp OTP, SMS OTP via MSG91 Widget, and Email OTP).
 * Never accepts hardcoded mock OTP codes.
 */
object OtpAuthClient {
  const val MSG91_WIDGET_ID = "366c69424836343433313337"
  private const val SEND_OTP_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/otp/send"
  private const val VERIFY_OTP_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/otp/verify"
  private const val MSG91_WIDGET_SEND_URL = "https://control.msg91.com/api/v5/widget/sendOtp"
  private const val MSG91_WIDGET_VERIFY_URL = "https://control.msg91.com/api/v5/widget/verifyOtp"

  suspend fun sendOtp(channel: OtpChannel, rawIdentifier: String): Result<OtpSendResult> =
    withContext(Dispatchers.IO) {
      val normalizedIdentifier =
        when (channel) {
          OtpChannel.WHATSAPP, OtpChannel.SMS -> "91${rawIdentifier.filter(Char::isDigit)}"
          OtpChannel.EMAIL -> rawIdentifier.trim().lowercase()
        }

      // 1. Primary: backend OTP API supporting WhatsApp, SMS (MSG91), and Email OTP
      val backendResult =
        postJson(
          url = SEND_OTP_ENDPOINT,
          body =
            JSONObject().apply {
              put("channel", channel.apiKey)
              put("identifier", normalizedIdentifier)
              put("phone", if (channel != OtpChannel.EMAIL) normalizedIdentifier else JSONObject.NULL)
              put("email", if (channel == OtpChannel.EMAIL) normalizedIdentifier else JSONObject.NULL)
              put("widgetId", MSG91_WIDGET_ID)
            },
        )

      if (backendResult.isSuccess) {
        val json = backendResult.getOrThrow()
        val reqId =
          json.optString("reqId")
            .ifBlank { json.optString("requestId") }
            .ifBlank { json.optString("message") }
        val msg = json.optString("message").ifBlank { "OTP sent via ${channel.label}." }
        return@withContext Result.success(
          OtpSendResult(
            requestId = reqId,
            channel = channel,
            identifier = rawIdentifier.trim(),
            message = msg,
          )
        )
      }

      // 2. Direct MSG91 Widget fallback for SMS / Email / WhatsApp
      val msg91Body =
        JSONObject().apply {
          put("widgetId", MSG91_WIDGET_ID)
          put("identifier", normalizedIdentifier)
          when (channel) {
            OtpChannel.WHATSAPP -> put("channel", "whatsapp")
            OtpChannel.SMS -> put("channel", "sms")
            OtpChannel.EMAIL -> put("channel", "email")
          }
        }
      val widgetResult = postJson(url = MSG91_WIDGET_SEND_URL, body = msg91Body)
      widgetResult.fold(
        onSuccess = { json ->
          val type = json.optString("type").lowercase()
          if (type == "error") {
            Result.failure(
              IllegalStateException(
                json.optString("message").ifBlank { "Unable to send ${channel.label}." }
              )
            )
          } else {
            val reqId = json.optString("message").ifBlank { json.optString("reqId") }
            Result.success(
              OtpSendResult(
                requestId = reqId,
                channel = channel,
                identifier = rawIdentifier.trim(),
                message = "OTP sent via ${channel.label} (4–6 digits).",
              )
            )
          }
        },
        onFailure = { error ->
          Result.failure(
            IllegalStateException(
              error.localizedMessage
                ?: backendResult.exceptionOrNull()?.localizedMessage
                ?: "Failed to send ${channel.label}. Please check your connection."
            )
          )
        },
      )
    }

  suspend fun verifyOtp(
    channel: OtpChannel,
    rawIdentifier: String,
    otp: String,
    requestId: String?,
  ): Result<VerifiedCustomerSession> =
    withContext(Dispatchers.IO) {
      val cleanOtp = otp.filter(Char::isDigit)
      if (cleanOtp.length !in 4..6) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter the complete 4 to 6-digit OTP.")
        )
      }

      val normalizedIdentifier =
        when (channel) {
          OtpChannel.WHATSAPP, OtpChannel.SMS -> "91${rawIdentifier.filter(Char::isDigit)}"
          OtpChannel.EMAIL -> rawIdentifier.trim().lowercase()
        }

      // 1. Primary: backend OTP verify endpoint
      val backendResult =
        postJson(
          url = VERIFY_OTP_ENDPOINT,
          body =
            JSONObject().apply {
              put("channel", channel.apiKey)
              put("identifier", normalizedIdentifier)
              put("otp", cleanOtp)
              if (!requestId.isNullOrBlank()) put("reqId", requestId)
              put("widgetId", MSG91_WIDGET_ID)
            },
        )

      if (backendResult.isSuccess) {
        val json = backendResult.getOrThrow()
        val verified =
          json.optBoolean("verified", true) && json.optString("type").lowercase() != "error"
        if (!verified) {
          return@withContext Result.failure(
            IllegalStateException(json.optString("message").ifBlank { "Invalid OTP. Please try again." })
          )
        }
        return@withContext Result.success(
          VerifiedCustomerSession(
            channel = channel,
            identifier = rawIdentifier.trim(),
            customerId = json.optString("customerId").ifBlank { null },
            token = json.optString("token").ifBlank { json.optString("accessToken").ifBlank { null } },
          )
        )
      }

      // 2. Direct MSG91 Widget verify endpoint
      val msg91Result =
        postJson(
          url = MSG91_WIDGET_VERIFY_URL,
          body =
            JSONObject().apply {
              put("widgetId", MSG91_WIDGET_ID)
              put("reqId", requestId.orEmpty())
              put("otp", cleanOtp)
              put("identifier", normalizedIdentifier)
            },
        )

      msg91Result.fold(
        onSuccess = { json ->
          val type = json.optString("type").lowercase()
          if (type == "error") {
            Result.failure(
              IllegalStateException(
                json.optString("message").ifBlank { "Invalid OTP. Please try again." }
              )
            )
          } else {
            Result.success(
              VerifiedCustomerSession(
                channel = channel,
                identifier = rawIdentifier.trim(),
                customerId = json.optString("customerId").ifBlank { null },
                token = json.optString("message").ifBlank { null },
              )
            )
          }
        },
        onFailure = { error ->
          Result.failure(
            IllegalStateException(
              error.localizedMessage
                ?: backendResult.exceptionOrNull()?.localizedMessage
                ?: "Invalid or expired OTP. Please try again."
            )
          )
        },
      )
    }

  private fun postJson(url: String, body: JSONObject): Result<JSONObject> {
    var connection: HttpURLConnection? = null
    return try {
      connection =
        (URL(url).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 12_000
          readTimeout = 18_000
          doOutput = true
          setRequestProperty("Content-Type", "application/json; charset=UTF-8")
          setRequestProperty("Accept", "application/json")
        }

      OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(body.toString())
        writer.flush()
      }

      val statusCode = connection.responseCode
      val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
      val text =
        stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }
          .orEmpty()

      if (statusCode !in 200..299) {
        val message =
          runCatching { JSONObject(text).optString("message").ifBlank { JSONObject(text).optString("error") } }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        return Result.failure(
          IllegalStateException(message ?: "OTP service returned HTTP $statusCode.")
        )
      }

      Result.success(if (text.isBlank()) JSONObject() else JSONObject(text))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      connection?.disconnect()
    }
  }
}
