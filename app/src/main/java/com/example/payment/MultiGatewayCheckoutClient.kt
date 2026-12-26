package com.example.payment

import android.content.Context
import android.content.Intent
import android.net.Uri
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

object MultiGatewayCheckoutClient {
  private const val BASE_API = "https://oneclickinternetbroadbandservices.com/api"
  private const val DEFAULT_ZAAKPAY_ENDPOINT = "$BASE_API/zaakpay/create-order"
  private const val DEFAULT_PAYTM_ENDPOINT = "$BASE_API/paytm/create-order"
  private const val DEFAULT_EASEBUZZ_ENDPOINT = "$BASE_API/easebuzz/create-order"

  suspend fun createBookingCheckoutSession(
    gateway: PaymentGateway,
    config: PaymentGatewaysConfig,
    booking: BookingConfirmation,
  ): Result<PayUInitResult> {
    if (!config.isEnabled(gateway)) {
      return Result.failure(
        IllegalStateException("${gateway.displayName} is currently disabled.")
      )
    }

    val modeConfig = config.configFor(gateway)
    return when (gateway) {
      PaymentGateway.PAYU -> PayUCheckoutClient.createCheckoutSession(booking, modeConfig = modeConfig)
      PaymentGateway.RAZORPAY ->
        RazorpayCheckoutClient.createBookingOrderSession(
          config = config,
          booking = booking,
        )
      PaymentGateway.ZAAKPAY ->
        createRedirectSession(
          endpoint = config.zaakpayEndpoint ?: DEFAULT_ZAAKPAY_ENDPOINT,
          gateway = gateway,
          txnId = booking.txnId,
          amount = booking.amount,
          productInfo = "OneClick Fiber New Connection",
          customerName = booking.fullName,
          mobile = booking.mobile,
          email = booking.email,
          udf1 = booking.bookingId,
          udf2 = booking.area,
          udf3 = booking.building,
          udf4 = booking.flatNo,
          udf5 = booking.pin,
          modeConfig = modeConfig,
        )
      PaymentGateway.PAYTM ->
        createRedirectSession(
          endpoint = config.paytmEndpoint ?: DEFAULT_PAYTM_ENDPOINT,
          gateway = gateway,
          txnId = booking.txnId,
          amount = booking.amount,
          productInfo = "OneClick Fiber New Connection",
          customerName = booking.fullName,
          mobile = booking.mobile,
          email = booking.email,
          udf1 = booking.bookingId,
          udf2 = booking.area,
          udf3 = booking.building,
          udf4 = booking.flatNo,
          udf5 = booking.pin,
          modeConfig = modeConfig,
        )
      PaymentGateway.EASEBUZZ -> {
        val remote =
          createRedirectSession(
            endpoint = config.easebuzzEndpoint ?: DEFAULT_EASEBUZZ_ENDPOINT,
            gateway = gateway,
            txnId = booking.txnId,
            amount = booking.amount,
            productInfo = "OneClick Fiber New Connection",
            customerName = booking.fullName,
            mobile = booking.mobile,
            email = booking.email,
            udf1 = booking.bookingId,
            udf2 = booking.area,
            udf3 = booking.building,
            udf4 = booking.flatNo,
            udf5 = booking.pin,
            modeConfig = modeConfig,
          )
        if (remote.isSuccess) remote
        else buildUpiFallbackIfConfigured(
          config = config,
          amount = booking.amount,
          txnId = booking.txnId,
          note = "OneClick Fiber Booking ${booking.bookingId}",
          fallbackError = remote.exceptionOrNull(),
        )
      }
    }
  }

  suspend fun createPlanCheckoutSession(
    gateway: PaymentGateway,
    config: PaymentGatewaysConfig,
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
    trackId: String = "",
    invoiceNo: String = "",
  ): Result<PayUInitResult> {
    if (!config.isEnabled(gateway)) {
      return Result.failure(
        IllegalStateException("${gateway.displayName} is currently disabled.")
      )
    }

    val safeMobile = mobile?.filter(Char::isDigit)?.takeLast(10).orEmpty().ifBlank { "9999999999" }
    val safeName = customerIdentifier.trim().ifBlank { "OneClick Customer" }

    val modeConfig = config.configFor(gateway)
    return when (gateway) {
      PaymentGateway.PAYU ->
        PayUCheckoutClient.createPlanCheckoutSession(
          txnId = txnId,
          amount = amount,
          productInfo = productInfo,
          customerIdentifier = customerIdentifier,
          mobile = mobile,
          email = email,
          planId = planId,
          speedMbps = speedMbps,
          validityDays = validityDays,
          isRenewal = isRenewal,
          modeConfig = modeConfig,
        )
      PaymentGateway.RAZORPAY ->
        RazorpayCheckoutClient.createPlanOrderSession(
          config = config,
          txnId = txnId,
          amountInr = amount,
          productInfo = productInfo,
          customerName = safeName,
          userId = customerIdentifier,
          mobile = safeMobile,
          email = email,
          planId = planId,
          speedMbps = speedMbps,
          validityDays = validityDays,
          isRenewal = isRenewal,
          trackId = trackId,
          invoiceNo = invoiceNo,
        )
      PaymentGateway.ZAAKPAY ->
        createRedirectSession(
          endpoint = config.zaakpayEndpoint ?: DEFAULT_ZAAKPAY_ENDPOINT,
          gateway = gateway,
          txnId = txnId,
          amount = amount,
          productInfo = productInfo,
          customerName = safeName,
          mobile = safeMobile,
          email = email,
          udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN",
          udf2 = customerIdentifier.trim(),
          udf3 = planId,
          udf4 = "$speedMbps",
          udf5 = "$validityDays",
          modeConfig = modeConfig,
        )
      PaymentGateway.PAYTM ->
        createRedirectSession(
          endpoint = config.paytmEndpoint ?: DEFAULT_PAYTM_ENDPOINT,
          gateway = gateway,
          txnId = txnId,
          amount = amount,
          productInfo = productInfo,
          customerName = safeName,
          mobile = safeMobile,
          email = email,
          udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN",
          udf2 = customerIdentifier.trim(),
          udf3 = planId,
          udf4 = "$speedMbps",
          udf5 = "$validityDays",
          modeConfig = modeConfig,
        )
      PaymentGateway.EASEBUZZ -> {
        val remote =
          createRedirectSession(
            endpoint = config.easebuzzEndpoint ?: DEFAULT_EASEBUZZ_ENDPOINT,
            gateway = gateway,
            txnId = txnId,
            amount = amount,
            productInfo = productInfo,
            customerName = safeName,
            mobile = safeMobile,
            email = email,
            udf1 = if (isRenewal) "RENEWAL" else "NEW_PLAN",
            udf2 = customerIdentifier.trim(),
            udf3 = planId,
            udf4 = "$speedMbps",
            udf5 = "$validityDays",
            modeConfig = modeConfig,
          )
        if (remote.isSuccess) remote
        else buildUpiFallbackIfConfigured(
          config = config,
          amount = amount,
          txnId = txnId,
          note = productInfo,
          fallbackError = remote.exceptionOrNull(),
        )
      }
    }
  }

  private fun buildUpiFallbackIfConfigured(
    config: PaymentGatewaysConfig,
    amount: Int,
    txnId: String,
    note: String,
    fallbackError: Throwable?,
  ): Result<PayUInitResult> {
    val upiId = config.upiId?.trim()?.takeIf { it.contains("@") }
    return if (upiId != null) {
      val uri =
        Uri.Builder()
          .scheme("upi")
          .authority("pay")
          .appendQueryParameter("pa", upiId)
          .appendQueryParameter("pn", "OneClick Internet Broadband")
          .appendQueryParameter("tr", txnId)
          .appendQueryParameter("tn", note)
          .appendQueryParameter("am", "$amount.00")
          .appendQueryParameter("cu", "INR")
          .build()
          .toString()
      Result.success(PayUInitResult(checkoutUrl = uri, hash = null, merchantKey = null))
    } else {
      Result.failure(
        fallbackError
          ?: IllegalStateException("Easebuzz / Direct UPI endpoint is unavailable right now.")
      )
    }
  }

  private suspend fun createRedirectSession(
    endpoint: String,
    gateway: PaymentGateway,
    txnId: String,
    amount: Int,
    productInfo: String,
    customerName: String,
    mobile: String,
    email: String?,
    udf1: String,
    udf2: String,
    udf3: String,
    udf4: String,
    udf5: String,
    modeConfig: GatewayModeConfig,
  ): Result<PayUInitResult> =
    withContext(Dispatchers.IO) {
      var connection: HttpURLConnection? = null
      try {
        val resolvedEmail =
          email?.trim()?.takeIf { it.isNotBlank() }
            ?: "${mobile}@oneclickinternetbroadbandservices.com"
        val payload =
          JSONObject().apply {
            put("gateway", gateway.id)
            put("txnid", txnId)
            put("orderId", txnId)
            put("amount", "$amount.00")
            put("productinfo", productInfo)
            put("firstname", customerName)
            put("customerName", customerName)
            put("email", resolvedEmail)
            put("phone", mobile)
            put("mobile", mobile)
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
          }

        connection =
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

        val statusCode = connection.responseCode
        val stream =
          if (statusCode in 200..299) connection.inputStream else connection.errorStream
        val body =
          stream?.let {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText)
          }.orEmpty()

        if (statusCode !in 200..299) {
          val serverMessage =
            runCatching { JSONObject(body).optString("error").ifBlank { null } }.getOrNull()
          return@withContext Result.failure(
            IllegalStateException(
              serverMessage ?: "${gateway.displayName} checkout service returned HTTP $statusCode."
            )
          )
        }

        val json = JSONObject(body)
        val checkoutUrl =
          sequenceOf("paymentUrl", "checkoutUrl", "redirectUrl", "actionUrl", "url")
            .map { json.optString(it).trim() }
            .firstOrNull { it.startsWith("https://") || it.startsWith("upi://") }
            ?: return@withContext Result.failure(
              IllegalStateException("${gateway.displayName} did not return a valid checkout URL.")
            )

        Result.success(
          PayUInitResult(
            checkoutUrl = checkoutUrl,
            hash = json.optString("hash").takeIf { it.isNotBlank() },
            merchantKey = json.optString("merchantKey").ifBlank { json.optString("key") }.takeIf { it.isNotBlank() },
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


}
