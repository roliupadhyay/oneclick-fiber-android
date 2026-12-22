package com.example.receipt

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.example.data.PaymentRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Pure native A4 PDF receipt generator matching the exact clean white-background (#FFFFFF),
 * dark-text (#0F172A), #0284C7 accented official invoice layout of oneclickinternetbroadbandservices.com.
 */
object PdfReceiptGenerator {
  private const val PAGE_WIDTH = 595 // A4 width in points (72 dpi)
  private const val PAGE_HEIGHT = 842 // A4 height in points (72 dpi)

  private val COLOR_BG_WHITE = Color.parseColor("#FFFFFF")
  private val COLOR_INK_DARK = Color.parseColor("#0F172A")
  private val COLOR_INK_BODY = Color.parseColor("#334155")
  private val COLOR_INK_MUTED = Color.parseColor("#64748B")
  private val COLOR_ACCENT_BLUE = Color.parseColor("#0284C7")
  private val COLOR_ACCENT_SOFT = Color.parseColor("#F0F9FF")
  private val COLOR_CARD_BG = Color.parseColor("#F8FAFC")
  private val COLOR_BORDER = Color.parseColor("#CBD5E1")
  private val COLOR_BORDER_LIGHT = Color.parseColor("#E2E8F0")
  private val COLOR_PAID_BG = Color.parseColor("#DCFCE7")
  private val COLOR_PAID_TEXT = Color.parseColor("#166534")
  private val COLOR_PENDING_BG = Color.parseColor("#FEF3C7")
  private val COLOR_PENDING_TEXT = Color.parseColor("#92400E")

  suspend fun generateReceiptPdf(
    context: Context,
    payment: PaymentRecord,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeId =
          payment.displayReceiptId
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .ifBlank { "payment" }
        val pdfFile = File(receiptsDir, "OneClick_Receipt_${safeId}.pdf")

        val document = PdfDocument()
        try {
          val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
          val page = document.startPage(pageInfo)
          drawReceiptPage(page.canvas, payment)
          document.finishPage(page)

          FileOutputStream(pdfFile).use { output -> document.writeTo(output) }
        } finally {
          document.close()
        }

        pdfFile
      }
    }

  private fun drawReceiptPage(canvas: Canvas, payment: PaymentRecord) {
    // 1. Crisp pure white page background (#FFFFFF)
    canvas.drawColor(COLOR_BG_WHITE)

    val margin = 38f
    val contentWidth = PAGE_WIDTH - margin * 2f

    // Top #0284C7 brand accent bar
    val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ACCENT_BLUE }
    canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 7f, accentPaint)

    // 2. White-background Official Brand Header
    var cursorY = 44f
    val brandTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 16f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val brandLocationPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val brandMetaPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }

    canvas.drawText("ONECLICK INTERNET", margin, cursorY, brandTitlePaint)
    canvas.drawText("BROADBAND SERVICES", margin, cursorY + 18f, brandTitlePaint)
    canvas.drawText("ONECLICK INTERNET BROADBAND SERVICES • Kalyan East - 421306", margin, cursorY + 35f, brandLocationPaint)
    canvas.drawText(
      "oneclickinternetbroadbandservices.com  |  Support: +91 7208749934",
      margin,
      cursorY + 50f,
      brandMetaPaint,
    )

    // Right side: OFFICIAL RECEIPT label + Status badge + Receipt No.
    val rightX = PAGE_WIDTH - margin
    val invoiceTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        textSize = 17f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText("OFFICIAL RECEIPT", rightX, cursorY + 2f, invoiceTitlePaint)

    val statusText = payment.displayStatusLabel
    val isPending = payment.isPendingStatus
    val statusTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isPending) COLOR_PENDING_TEXT else COLOR_PAID_TEXT
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val pillW = statusTextPaint.measureText(statusText) + 22f
    val pillRect = RectF(rightX - pillW, cursorY + 12f, rightX, cursorY + 31f)
    val pillBgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isPending) COLOR_PENDING_BG else COLOR_PAID_BG
      }
    canvas.drawRoundRect(pillRect, 9.5f, 9.5f, pillBgPaint)
    canvas.drawText(statusText, pillRect.left + 11f, pillRect.bottom - 5.8f, statusTextPaint)

    val receiptRefPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 9.5f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText("Receipt No: ${payment.displayReceiptId.ifBlank { "—" }}", rightX, cursorY + 48f, receiptRefPaint)

    // #0284C7 accent divider rule under header
    cursorY += 66f
    val accentLinePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        strokeWidth = 2f
      }
    canvas.drawLine(margin, cursorY, rightX, cursorY, accentLinePaint)
    cursorY += 20f

    // 3. Two-Column Customer & Receipt Details Card
    val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val formattedDate =
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "Not recorded"

    val colGap = 18f
    val leftColW = contentWidth * 0.52f - colGap / 2f
    val rightColX = margin + leftColW + colGap
    val rightColW = contentWidth - leftColW - colGap

    val labelUpperPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        textSize = 8.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val metaLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val metaValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val metaBodyPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 9.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }

    // Wrap address lines safely so long Kalyan East addresses never clip
    val displayAddress =
      payment.address.ifBlank { "Kalyan East - 421306, Maharashtra" }
    val addressLines = wrapText(displayAddress, metaBodyPaint, leftColW - 28f).take(3)

    val cardTop = cursorY
    val estimatedLeftLines = 3 + (if (payment.email.isNotBlank()) 1 else 0) + addressLines.size
    val cardHeight = maxOf(128f, 34f + estimatedLeftLines * 15f)
    val cardRect = RectF(margin, cardTop, rightX, cardTop + cardHeight)

    canvas.drawRoundRect(
      cardRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD_BG },
    )
    canvas.drawRoundRect(
      cardRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_LIGHT
        style = Paint.Style.STROKE
        strokeWidth = 1f
      },
    )
    // Left #0284C7 accent strip inside card
    canvas.drawRoundRect(
      RectF(margin, cardTop, margin + 4f, cardTop + cardHeight),
      2f,
      2f,
      accentPaint,
    )

    // Left column: BILLED TO
    var leftY = cardTop + 20f
    canvas.drawText("BILLED TO", margin + 16f, leftY, labelUpperPaint)
    leftY += 17f
    canvas.drawText(
      clipToWidth(payment.customerName.ifBlank { "OneClick Subscriber" }, metaValuePaint, leftColW - 24f),
      margin + 16f,
      leftY,
      metaValuePaint,
    )
    leftY += 15f
    canvas.drawText(
      "User ID: ${payment.userId.ifBlank { "—" }}",
      margin + 16f,
      leftY,
      metaBodyPaint,
    )
    leftY += 14f
    canvas.drawText(
      "Mobile: ${if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—"}",
      margin + 16f,
      leftY,
      metaBodyPaint,
    )
    if (payment.email.isNotBlank()) {
      leftY += 14f
      canvas.drawText(
        clipToWidth("Email: ${payment.email}", metaBodyPaint, leftColW - 24f),
        margin + 16f,
        leftY,
        metaBodyPaint,
      )
    }
    leftY += 15f
    canvas.drawText("Address:", margin + 16f, leftY, metaLabelPaint)
    addressLines.forEachIndexed { idx, line ->
      leftY += 13f
      canvas.drawText(
        line,
        margin + 16f,
        leftY,
        metaBodyPaint,
      )
      if (idx == 2 && addressLines.size == 3 && !displayAddress.endsWith(line)) {
        // Already capped at 3 lines
      }
    }

    // Subtle vertical divider between columns
    canvas.drawLine(
      rightColX - colGap / 2f,
      cardTop + 14f,
      rightColX - colGap / 2f,
      cardTop + cardHeight - 14f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_LIGHT
        strokeWidth = 1f
      },
    )

    // Right column: RECEIPT DETAILS
    var rY = cardTop + 20f
    canvas.drawText("RECEIPT DETAILS", rightColX + 6f, rY, labelUpperPaint)
    rY += 18f

    val detailPairs =
      buildList {
        add("Receipt No." to payment.displayReceiptId.ifBlank { "—" })
        add("Transaction ID" to payment.txnId.ifBlank { payment.displayReceiptId.ifBlank { "—" } })
        add("Billing Date" to formattedDate)
        add("Payment Mode" to payment.displayPaymentMode)
        add("Bill Type" to payment.displayBillCategoryLabel)
        if (payment.issuedBy.isNotBlank()) {
          add("Issued By" to payment.issuedBy)
        }
      }

    detailPairs.forEach { (lbl, valText) ->
      canvas.drawText(lbl, rightColX + 6f, rY, metaLabelPaint)
      val clippedVal = clipToWidth(valText, metaValuePaint, rightColW * 0.62f)
      canvas.drawText(
        clippedVal,
        rightX - 14f - metaValuePaint.measureText(clippedVal),
        rY,
        metaValuePaint,
      )
      rY += 16.5f
    }

    cursorY = cardTop + cardHeight + 24f

    // 4. Itemized Plan / Service Line-Item Table (#0284C7 Header)
    val tableHeaderHeight = 30f
    val colDescX = margin + 14f
    val colValidityCenterX = margin + contentWidth * 0.64f
    val colAmountRightX = rightX - 14f

    val headerRect = RectF(margin, cursorY, rightX, cursorY + tableHeaderHeight)
    canvas.drawRect(headerRect, accentPaint)

    val thPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val thCenterPaint = Paint(thPaint).apply { textAlign = Paint.Align.CENTER }
    val thRightPaint = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }

    canvas.drawText("PLAN / ITEM DESCRIPTION", colDescX, cursorY + 19f, thPaint)
    canvas.drawText("VALIDITY", colValidityCenterX, cursorY + 19f, thCenterPaint)
    canvas.drawText("AMOUNT", colAmountRightX, cursorY + 19f, thRightPaint)

    cursorY += tableHeaderHeight

    val descMaxW = contentWidth * 0.50f
    val itemTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 11.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val itemSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val itemValueCenterPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 10.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val itemAmountRightPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 11.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }

    val descLines = wrapText(payment.displayItemDescription, itemTitlePaint, descMaxW)
    val subNote =
      buildString {
        append("Final Price • No Extra GST")
        if (payment.speedMbps > 0 && !payment.displayItemDescription.contains("Mbps", ignoreCase = true)) {
          append("  |  ${payment.speedMbps} Mbps FTTH")
        }
        if (payment.isExtraBill) {
          append("  |  Operator-Issued Extra Bill")
        }
      }
    val remarkLines =
      if (payment.remarks.isNotBlank()) {
        wrapText("Note: ${payment.remarks}", itemSubPaint, descMaxW).take(2)
      } else {
        emptyList()
      }

    val rowHeight = maxOf(68f, 28f + descLines.size * 15f + remarkLines.size * 13f + 16f)
    val rowRect = RectF(margin, cursorY, rightX, cursorY + rowHeight)
    val borderStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        style = Paint.Style.STROKE
        strokeWidth = 1f
      }
    canvas.drawRect(rowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_WHITE })
    canvas.drawRect(rowRect, borderStroke)

    var itemY = cursorY + 24f
    descLines.forEach { line ->
      canvas.drawText(line, colDescX, itemY, itemTitlePaint)
      itemY += 15f
    }
    canvas.drawText(subNote, colDescX, itemY + 2f, itemSubPaint)
    itemY += 15f
    remarkLines.forEach { line ->
      canvas.drawText(line, colDescX, itemY + 1f, itemSubPaint)
      itemY += 13f
    }

    val midY = cursorY + rowHeight / 2f + 4f
    canvas.drawText(
      clipToWidth(payment.displayValidity, itemValueCenterPaint, contentWidth * 0.22f),
      colValidityCenterX,
      midY,
      itemValueCenterPaint,
    )
    canvas.drawText(payment.displayAmountFormatted, colAmountRightX, midY, itemAmountRightPaint)

    cursorY += rowHeight + 22f

    // 5. Right-aligned Totals Box (#F0F9FF soft tint + #0284C7 border)
    val summaryW = contentWidth * 0.50f
    val summaryLeft = rightX - summaryW
    val summaryH = 104f
    val summaryRect = RectF(summaryLeft, cursorY, rightX, cursorY + summaryH)

    canvas.drawRoundRect(
      summaryRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ACCENT_SOFT },
    )
    canvas.drawRoundRect(
      summaryRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        style = Paint.Style.STROKE
        strokeWidth = 1.25f
      },
    )

    val sumLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 10f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val sumValPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 10f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }

    canvas.drawText("Subtotal", summaryLeft + 14f, cursorY + 23f, sumLabelPaint)
    canvas.drawText(payment.displayAmountFormatted, rightX - 14f, cursorY + 23f, sumValPaint)

    canvas.drawText("Tax / GST", summaryLeft + 14f, cursorY + 41f, sumLabelPaint)
    canvas.drawText(
      "No Extra GST",
      rightX - 14f,
      cursorY + 41f,
      Paint(sumValPaint).apply { color = COLOR_ACCENT_BLUE },
    )

    canvas.drawLine(
      summaryLeft + 14f,
      cursorY + 52f,
      rightX - 14f,
      cursorY + 52f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )

    val totalLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val totalAmountPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ACCENT_BLUE
        textSize = 18.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      if (isPending) "TOTAL PAYABLE" else "TOTAL PAID",
      summaryLeft + 14f,
      cursorY + 76f,
      totalLabelPaint,
    )
    canvas.drawText(payment.displayAmountFormatted, rightX - 14f, cursorY + 78f, totalAmountPaint)
    canvas.drawText(
      "Final Price • No Extra GST",
      summaryLeft + 14f,
      cursorY + 93f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 8.8f
      },
    )

    // Left note next to totals box confirming payment mode & authenticity
    val noteMaxW = summaryLeft - margin - 18f
    canvas.drawText("PAYMENT SUMMARY", margin, cursorY + 18f, labelUpperPaint)
    canvas.drawText(
      "Mode: ${payment.displayPaymentMode}",
      margin,
      cursorY + 36f,
      metaValuePaint,
    )
    wrapText(
      "Thank you for choosing OneClick Internet Broadband Services. Keep this receipt for your records.",
      metaBodyPaint,
      noteMaxW,
    ).forEachIndexed { idx, line ->
      canvas.drawText(line, margin, cursorY + 54f + idx * 14f, metaBodyPaint)
    }

    // 6. Official Computer-Generated Footer
    val footerY = PAGE_HEIGHT - 86f
    canvas.drawLine(
      margin,
      footerY,
      rightX,
      footerY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )
    val footerTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 10.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val footerSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText(
      "Computer-Generated Official Receipt",
      PAGE_WIDTH / 2f,
      footerY + 20f,
      footerTitlePaint,
    )
    canvas.drawText(
      "This receipt is system-generated and requires no physical signature. Support: +91 7208749934",
      PAGE_WIDTH / 2f,
      footerY + 36f,
      footerSubPaint,
    )
    canvas.drawText(
      "ONECLICK INTERNET BROADBAND SERVICES • Kalyan East - 421306 • oneclickinternetbroadbandservices.com",
      PAGE_WIDTH / 2f,
      footerY + 51f,
      Paint(footerSubPaint).apply {
        color = COLOR_ACCENT_BLUE
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )

    // Bottom thin #0284C7 rule matching top bar
    canvas.drawRect(0f, PAGE_HEIGHT - 5f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), accentPaint)
  }

  private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return listOf("—")
    val lines = mutableListOf<String>()
    var current = StringBuilder()

    for (word in words) {
      val candidate = if (current.isEmpty()) word else "$current $word"
      if (paint.measureText(candidate) <= maxWidth) {
        current = StringBuilder(candidate)
      } else {
        if (current.isNotEmpty()) lines.add(current.toString())
        current = StringBuilder(clipToWidth(word, paint, maxWidth))
      }
    }
    if (current.isNotEmpty()) lines.add(current.toString())
    return lines
  }

  private fun clipToWidth(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    var end = text.length
    while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
      end--
    }
    return text.substring(0, end) + "…"
  }

  fun printReceipt(activity: Activity, pdfFile: File, jobName: String) {
    val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter =
      object : PrintDocumentAdapter() {
        override fun onLayout(
          oldAttributes: PrintAttributes?,
          newAttributes: PrintAttributes,
          cancellationSignal: CancellationSignal?,
          callback: LayoutResultCallback,
          extras: Bundle?,
        ) {
          if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
          }
          val info =
            PrintDocumentInfo.Builder(pdfFile.name)
              .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
              .setPageCount(1)
              .build()
          callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
          pages: Array<out PageRange>?,
          destination: ParcelFileDescriptor,
          cancellationSignal: CancellationSignal?,
          callback: WriteResultCallback,
        ) {
          runCatching {
            FileInputStream(pdfFile).use { input ->
              FileOutputStream(destination.fileDescriptor).use { output ->
                input.copyTo(output)
              }
            }
          }.onSuccess {
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
          }.onFailure { error ->
            callback.onWriteFailed(error.message)
          }
        }
      }
    printManager.print(
      jobName,
      adapter,
      PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
    )
  }

  fun sharePdf(context: Context, pdfFile: File, title: String): Boolean {
    return try {
      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
      val intent =
        Intent(Intent.ACTION_SEND).apply {
          type = "application/pdf"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, title)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      context.startActivity(Intent.createChooser(intent, title))
      true
    } catch (_: ActivityNotFoundException) {
      false
    } catch (_: Exception) {
      false
    }
  }

  fun viewPdf(context: Context, pdfFile: File): Boolean {
    return try {
      val uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
      val intent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "application/pdf")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      true
    } catch (_: ActivityNotFoundException) {
      false
    } catch (_: Exception) {
      false
    }
  }
}
