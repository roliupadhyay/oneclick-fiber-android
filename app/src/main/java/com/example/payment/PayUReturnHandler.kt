package com.example.payment

import android.content.Intent
import android.net.Uri
import com.example.data.TrackingAndInvoiceHelper
import java.util.Locale

data class PayUReturnPayload(
  val txnId: String,
  val utr: String,
  val bankRefNum: String,
  val mihpayid: String,
  val trackId: String,
  val invoiceNo: String,
  val status: String,
  val paymentMode: String,
  val amount: Double,
  val customerName: String,
  val userId: String,
  val mobile: String,
  val email: String,
  val planName: String,
  val speedMbps: Int,
  val validityDays: Int,
  val isNewConnection: Boolean,
  val razorpayPaymentId: String = "",
  val razorpayOrderId: String = "",
  val razorpaySignature: String = "",
)

/**
 * Parses PayU / Razorpay / multi-gateway checkout return deep links (`oneclick://payment...`,
 * `oneclick://payment-result...`, or `https://oneclickinternetbroadbandservices.com/api/.../success?...`)
 * and extracts the verified UTR (`bank_ref_num` / `razorpay_payment_id` / `mihpayid`), `trackId`, and `invoiceNo`.
 */
object PayUReturnHandler {

  fun parseReturnUrl(url: String?): PayUReturnPayload? {
    if (url.isNullOrBlank()) return null
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
    return parseReturnUri(uri)
  }

  fun parseReturnIntent(intent: Intent?): PayUReturnPayload? {
    val uri = intent?.data ?: return null
    return parseReturnUri(uri)
  }

  fun parseReturnUri(uri: Uri): PayUReturnPayload? {
    if (!isPayUReturnUri(uri)) return null

    fun firstParam(vararg keys: String): String {
      for (key in keys) {
        val value = uri.getQueryParameter(key)?.trim().orEmpty()
        if (value.isNotBlank()) return value
      }
      return ""
    }

    val statusRaw = firstParam("status", "paymentStatus", "result").uppercase(Locale.US)
    val txnId = firstParam("txnid", "txnId", "orderId", "order_id", "razorpay_order_id")
    val bankRefNum = firstParam("bank_ref_num", "bankRefNum", "bank_ref_no")
    val razorpayPaymentId = firstParam("razorpay_payment_id", "razorpayPaymentId")
    val razorpayOrderId = firstParam("razorpay_order_id", "razorpayOrderId")
    val razorpaySignature = firstParam("razorpay_signature", "razorpaySignature")
    val mihpayid = firstParam("mihpayid", "mihPayId", "payuId")
    val resolvedUtr =
      listOf(
          firstParam("utr", "utrNo", "rrn"),
          bankRefNum,
          razorpayPaymentId,
          mihpayid,
        )
        .firstOrNull { it.isNotBlank() }
        .orEmpty()

    if (txnId.isBlank() && resolvedUtr.isBlank()) return null

    val udf1 = firstParam("udf1")
    val udf2 = firstParam("udf2")
    val udf3 = firstParam("udf3")
    val udf4 = firstParam("udf4")
    val udf5 = firstParam("udf5")

    val productInfo = firstParam("productinfo", "planName", "plan")
    val isNewConnection =
      udf1.startsWith("OCF-", ignoreCase = true) ||
        udf1.contains("NEW", ignoreCase = true) ||
        productInfo.contains("New Connection", ignoreCase = true) ||
        txnId.contains("NEW", ignoreCase = true)

    val trackId =
      firstParam("trackId", "track_id").ifBlank {
        TrackingAndInvoiceHelper.generateTrackId(
          if (isNewConnection) TrackingAndInvoiceHelper.PREFIX_NEW
          else TrackingAndInvoiceHelper.PREFIX_RENEW
        )
      }
    val invoiceNo =
      firstParam("invoiceNo", "invoice_no", "receiptNo").ifBlank {
        TrackingAndInvoiceHelper.generateInvoiceNo()
      }

    val amount = firstParam("amount", "net_amount_debit").toDoubleOrNull() ?: 0.0
    val gatewayParam = firstParam("gateway")
    val methodParam = firstParam("method")
    val isRazorpay =
      gatewayParam.equals("razorpay", ignoreCase = true) ||
        razorpayPaymentId.isNotBlank() ||
        razorpaySignature.isNotBlank()
    val paymentMode =
      firstParam("mode", "paymentMode", "payment_source", "PG_TYPE")
        .ifBlank {
          when {
            isRazorpay && methodParam.isNotBlank() -> "Razorpay (${methodParam.uppercase(Locale.US)})"
            isRazorpay -> "Razorpay"
            else -> "PayU / Online"
          }
        }
    val normalizedStatus =
      when {
        statusRaw.contains("CANCEL") ||
          statusRaw.contains("NOT PROCESS") ||
          statusRaw.contains("NOT_PROCESS") ||
          statusRaw.contains("ABORT") ||
          statusRaw.contains("EXIT") ||
          statusRaw.contains("DISMISS") -> "NOT PROCESSED"
        statusRaw.contains("FAIL") || statusRaw.contains("ERROR") || statusRaw.contains("DECLIN") -> "FAILED"
        statusRaw.contains("IN PROCESS") || statusRaw.contains("IN_PROCESS") -> "IN PROCESS"
        statusRaw.contains("PEND") -> "PENDING"
        statusRaw.contains("SUCC") ||
          statusRaw.contains("PAID") ||
          statusRaw.contains("CAPTUR") ||
          statusRaw.contains("COMPLET") ||
          statusRaw.contains("VERIF") -> "SUCCESS"
        resolvedUtr.isNotBlank() -> "SUCCESS"
        else -> "IN PROCESS"
      }

    return PayUReturnPayload(
      txnId = txnId.ifBlank { resolvedUtr },
      utr = resolvedUtr,
      bankRefNum = bankRefNum,
      mihpayid = mihpayid,
      trackId = trackId,
      invoiceNo = invoiceNo,
      status = normalizedStatus,
      paymentMode = paymentMode,
      amount = amount,
      customerName = firstParam("firstname", "customerName", "name"),
      userId = firstParam("userId", "username").ifBlank { if (!isNewConnection) udf2 else "" },
      mobile = firstParam("phone", "mobile").filter(Char::isDigit).takeLast(10),
      email = firstParam("email"),
      planName = productInfo.ifBlank {
        if (isNewConnection) "OneClick Fiber New Connection (₹300/-)"
        else "OneClick Fiber Plan Renewal"
      },
      speedMbps = udf4.toIntOrNull() ?: 0,
      validityDays = udf5.toIntOrNull() ?: if (isNewConnection) 0 else 30,
      isNewConnection = isNewConnection,
      razorpayPaymentId = razorpayPaymentId,
      razorpayOrderId = razorpayOrderId,
      razorpaySignature = razorpaySignature,
    )
  }

  private fun isPayUReturnUri(uri: Uri): Boolean {
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    val path = uri.path?.lowercase(Locale.US).orEmpty()

    if (scheme in setOf("oneclick", "oneclickfiber")) {
      return host in setOf("payment", "payu", "payu-return", "payment-return", "payment-result", "razorpay") ||
        path.contains("payu") ||
        path.contains("razorpay") ||
        path.contains("payment") ||
        path.contains("result")
    }
    if ((scheme == "https" || scheme == "http") && (host.endsWith("oneclickinternetbroadbandservices.com") || host.contains("oneclick"))) {
      return path.startsWith("/api/payu/success") ||
        path.startsWith("/api/payu/callback") ||
        path.startsWith("/api/easebuzz/success") ||
        path.startsWith("/api/easebuzz/callback") ||
        path.startsWith("/api/paytm/success") ||
        path.startsWith("/api/zaakpay/success") ||
        path.startsWith("/api/razorpay/success") ||
        path.startsWith("/api/razorpay/callback") ||
        path.startsWith("/api/razorpay-verify") ||
        path.startsWith("/payu-return") ||
        path.startsWith("/payment-return") ||
        path.contains("callback") ||
        path.contains("success")
    }
    return false
  }
}
