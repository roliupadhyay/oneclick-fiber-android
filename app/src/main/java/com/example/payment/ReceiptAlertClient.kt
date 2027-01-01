package com.example.payment

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.example.data.BookingConfirmation
import com.example.data.OneClickLinks
import com.example.data.PaymentRecord
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Triggers automatic MSG91 SMS + WhatsApp receipt alerts via
 * `https://oneclickinternetbroadbandservices.com/api/send-receipt-alert`
 * and provides 1-tap WhatsApp sharing with the direct A4 Invoice link
 * (`https://oneclickinternetbroadbandservices.com/?invoiceId={invoiceNo}`).
 */
object ReceiptAlertClient {
  const val SEND_RECEIPT_ALERT_ENDPOINT =
    "https://oneclickinternetbroadbandservices.com/api/send-receipt-alert"
  const val INVOICE_LINK_BASE = "https://oneclickinternetbroadbandservices.com/?invoiceId="
  const val COMPANY_WHATSAPP_NUMBER = "917208749934"
  const val COMPANY_WHATSAPP_DISPLAY = "7208749934"
  private const val TAG = "ReceiptAlertClient"

  private val sentReceiptKeys: MutableSet<String> = ConcurrentHashMap.newKeySet()

  fun buildInvoiceUrl(invoiceNo: String): String {
    val cleanInvoiceNo = invoiceNo.trim()
    if (cleanInvoiceNo.isBlank()) return OneClickLinks.WEBSITE_URL
    val encoded = URLEncoder.encode(cleanInvoiceNo, Charsets.UTF_8.name())
    return "$INVOICE_LINK_BASE$encoded"
  }

  fun buildReceiptAlertPayload(
    payment: PaymentRecord,
    eventType: String = "PAYMENT_PAID",
  ): JSONObject {
    val cleanInvoiceNo = payment.displayInvoiceNo
    val cleanMobile = payment.mobile.filter(Char::isDigit).takeLast(10)
    val cleanPhone = if (cleanMobile.length == 10) "91$cleanMobile" else ""
    return JSONObject().apply {
      put("invoiceNo", cleanInvoiceNo)
      put("invoiceId", cleanInvoiceNo)
      put("invoiceUrl", buildInvoiceUrl(cleanInvoiceNo))
      put("txnId", payment.displayTxnId)
      put("trackId", payment.displayTrackId)
      put("utr", payment.displayUtr)
      put("customerName", payment.customerName.trim().ifBlank { "OneClick Subscriber" })
      put("userId", payment.userId.trim())
      put("mobile", cleanMobile)
      put("phone", cleanPhone)
      put("companyPhone", COMPANY_WHATSAPP_NUMBER)
      put("adminPhone", COMPANY_WHATSAPP_NUMBER)
      put("email", payment.email.trim())
      put("planName", payment.displayItemDescription)
      put("amount", payment.amount)
      put("paymentMode", payment.displayPaymentMode)
      put("status", payment.displayStatusLabel)
      put("eventType", eventType)
      put("source", "android_customer")
    }
  }

  fun buildWhatsAppReceiptMessage(payment: PaymentRecord): String {
    val invoiceNo = payment.displayInvoiceNo
    val invoiceUrl = buildInvoiceUrl(invoiceNo)
    val cleanMobile = payment.mobile.filter(Char::isDigit).takeLast(10)
    return buildString {
      appendLine("*ONECLICK INTERNET BROADBAND SERVICES*")
      appendLine("✅ Official Payment Receipt (${payment.displayStatusLabel})")
      appendLine()
      if (payment.customerName.isNotBlank()) {
        appendLine("• *Name:* ${payment.customerName.trim()}")
      }
      if (payment.userId.isNotBlank()) {
        appendLine("• *User ID:* ${payment.userId.trim()}")
      }
      if (cleanMobile.isNotBlank()) {
        appendLine("• *Mobile:* $cleanMobile")
      }
      appendLine("• *Plan:* ${payment.displayItemDescription}")
      appendLine("• *Amount:* ${payment.displayAmountFormatted} (All-Inclusive)")
      appendLine("• *Invoice No:* $invoiceNo")
      appendLine("• *Bank UTR:* ${payment.displayUtr}")
      appendLine("• *Track ID:* ${payment.displayTrackId}")
      appendLine("• *Gateway:* ${payment.displayPaymentMode}")
      appendLine()
      append("🧾 *Download A4 Invoice:* $invoiceUrl")
    }
  }

  fun buildCompanyWhatsAppUrl(payment: PaymentRecord): String {
    val message = buildWhatsAppReceiptMessage(payment)
    val encoded = URLEncoder.encode(message, Charsets.UTF_8.name()).replace("+", "%20")
    return "https://wa.me/$COMPANY_WHATSAPP_NUMBER?text=$encoded"
  }

  fun openCompanyWhatsAppReceipt(context: Context, payment: PaymentRecord): Boolean =
    launchWhatsAppUri(context, Uri.parse(buildCompanyWhatsAppUrl(payment)))

  fun openWhatsAppReceipt(context: Context, payment: PaymentRecord): Boolean {
    val message = buildWhatsAppReceiptMessage(payment)
    return launchWhatsAppUri(context, Uri.parse("https://wa.me/?text=${Uri.encode(message)}"))
  }

  private fun launchWhatsAppUri(context: Context, uri: Uri): Boolean =
    try {
      val intent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
      context.startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(
        context,
        "WhatsApp is not installed. Use Share PDF to send this receipt.",
        Toast.LENGTH_LONG,
      ).show()
      false
    } catch (_: Exception) {
      Toast.makeText(
        context,
        "Unable to open WhatsApp receipt right now.",
        Toast.LENGTH_LONG,
      ).show()
      false
    }

  suspend fun sendReceiptAlert(
    payment: PaymentRecord,
    eventType: String = "PAYMENT_PAID",
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val dedupKey = "${payment.displayInvoiceNo}:${payment.displayTxnId}:$eventType"
      if (!sentReceiptKeys.add(dedupKey)) {
        return@withContext Result.success("already_sent")
      }

      var connection: HttpURLConnection? = null
      try {
        val body = buildReceiptAlertPayload(payment, eventType)
        connection =
          (URL(SEND_RECEIPT_ALERT_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 15_000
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
        val responseText =
          stream?.let {
            BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText)
          }.orEmpty()

        if (statusCode !in 200..299) {
          sentReceiptKeys.remove(dedupKey)
          Log.w(TAG, "Receipt alert HTTP $statusCode")
          return@withContext Result.failure(
            IllegalStateException("Receipt alert endpoint returned HTTP $statusCode.")
          )
        }

        Result.success(responseText.ifBlank { "sent" })
      } catch (e: CancellationException) {
        sentReceiptKeys.remove(dedupKey)
        throw e
      } catch (e: Exception) {
        sentReceiptKeys.remove(dedupKey)
        Log.w(
          TAG,
          "Failed to dispatch /api/send-receipt-alert: ${com.example.security.PiiRedactor.redact(e.message)}",
        )
        Result.failure(e)
      } finally {
        connection?.disconnect()
      }
    }

  internal fun clearDedupForTesting() {
    sentReceiptKeys.clear()
  }
}

fun BookingConfirmation.toPaymentRecord(
  statusOverride: String? = null,
  utrOverride: String? = null,
  paymentModeOverride: String? = null,
  trackIdOverride: String? = null,
  invoiceNoOverride: String? = null,
): PaymentRecord {
  val cleanAddress =
    listOf(flatNo, building, area)
      .filter { it.isNotBlank() }
      .joinToString(", ")
      .let { if (pin.isNotBlank() && it.isNotBlank()) "$it - $pin" else it }
  val resolvedInvoiceNo = invoiceNoOverride?.takeIf { it.isNotBlank() } ?: invoiceNo
  val resolvedStatus = statusOverride?.takeIf { it.isNotBlank() } ?: status
  val upperStatus = resolvedStatus.trim().uppercase(java.util.Locale.US)
  val isPaidStatus =
    upperStatus == "PAID" ||
      upperStatus == "SUCCESS" ||
      upperStatus == "CAPTURED" ||
      upperStatus == "COMPLETED" ||
      upperStatus == "VERIFIED"
  val resolvedUtr =
    utrOverride?.takeIf { it.isNotBlank() }
      ?: utr.ifBlank { if (isPaidStatus) txnId else "" }
  return PaymentRecord(
    id = bookingId,
    receiptNo = resolvedInvoiceNo,
    txnId = txnId,
    trackId = trackIdOverride?.takeIf { it.isNotBlank() } ?: trackId,
    invoiceNo = resolvedInvoiceNo,
    planPackage = "Fiber Connection • ₹$amount",
    customerName = fullName,
    userId = mobile,
    mobile = mobile,
    email = email.orEmpty(),
    address = cleanAddress,
    pinCode = pin,
    planName = "New Fiber Connection Booking (₹$amount/-)",
    itemDescription = "OneClick Fiber New Connection (₹$amount/-)",
    amount = amount.toDouble(),
    paymentMode = paymentModeOverride?.takeIf { it.isNotBlank() } ?: paymentMethod,
    paymentMethod = paymentModeOverride?.takeIf { it.isNotBlank() } ?: paymentMethod,
    utr = resolvedUtr,
    status = resolvedStatus,
    billType = "New Connection Booking",
    serviceType = "New Connection",
    paidAt = if (isPaidStatus) Timestamp.now() else null,
  )
}
