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

object PdfReceiptGenerator {
  private const val PAGE_WIDTH = 595 // A4 width in points
  private const val PAGE_HEIGHT = 842 // A4 height in points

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
    // Crisp pure white background for clean printing & PDF viewing
    canvas.drawColor(Color.WHITE)

    val margin = 40f
    val contentWidth = PAGE_WIDTH - margin * 2

    val inkDark = Color.parseColor("#0F172A")
    val inkMuted = Color.parseColor("#475569")
    val borderColor = Color.parseColor("#CBD5E1")
    val brandNavy = Color.parseColor("#0B192C")
    val accentCyan = Color.parseColor("#0284C7")
    val paidBg = Color.parseColor("#DCFCE7")
    val paidText = Color.parseColor("#166534")
    val zebraBg = Color.parseColor("#F8FAFC")

    // Top brand header block
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandNavy }
    val headerRect = RectF(margin, margin, PAGE_WIDTH - margin, margin + 96f)
    canvas.drawRoundRect(headerRect, 10f, 10f, headerPaint)

    val brandTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 16f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val brandSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    canvas.drawText("ONECLICK INTERNET BROADBAND SERVICES", margin + 18f, margin + 32f, brandTitlePaint)
    canvas.drawText("Kalyan East • PIN 421306, Maharashtra", margin + 18f, margin + 52f, brandSubPaint)
    canvas.drawText(
      "oneclickinternetbroadbandservices.com  |  Support: +91 7208749934",
      margin + 18f,
      margin + 72f,
      brandSubPaint,
    )

    // Title + Status pill
    var cursorY = margin + 132f
    val sectionTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        textSize = 20f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    canvas.drawText("PAYMENT RECEIPT", margin, cursorY, sectionTitlePaint)

    val statusText = payment.status.ifBlank { "VERIFIED" }.uppercase(Locale.getDefault())
    val statusPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = paidText
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val pillWidth = statusPaint.measureText(statusText) + 28f
    val pillRect = RectF(PAGE_WIDTH - margin - pillWidth, cursorY - 20f, PAGE_WIDTH - margin, cursorY + 4f)
    val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = paidBg }
    canvas.drawRoundRect(pillRect, 12f, 12f, pillBgPaint)
    canvas.drawText(statusText, pillRect.left + 14f, cursorY - 4f, statusPaint)

    cursorY += 16f
    val dividerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        strokeWidth = 1f
      }
    canvas.drawLine(margin, cursorY, PAGE_WIDTH - margin, cursorY, dividerPaint)
    cursorY += 22f

    val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val formattedDate =
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "Not recorded"

    val rows =
      listOf(
        "Receipt / Txn ID" to payment.displayReceiptId.ifBlank { "—" },
        "Transaction Ref" to payment.txnId.ifBlank { payment.displayReceiptId.ifBlank { "—" } },
        "Date & Time" to formattedDate,
        "Customer Name" to payment.customerName.ifBlank { "—" },
        "User ID" to payment.userId.ifBlank { "—" },
        "Registered Mobile" to
          if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—",
        "Plan & Validity" to payment.displayPlanAndValidity,
        "Payment Mode" to payment.paymentMode.ifBlank { "PayU / Online" },
        "Tax Details" to "Final Price • No Extra GST",
      )

    val rowHeight = 36f
    val tableTop = cursorY
    val tableBottom = tableTop + rowHeight * rows.size
    val borderStrokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = borderColor
        style = Paint.Style.STROKE
        strokeWidth = 1f
      }
    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkMuted
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val valuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkDark
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = zebraBg }

    rows.forEachIndexed { index, (label, value) ->
      val top = tableTop + index * rowHeight
      if (index % 2 == 0) {
        canvas.drawRect(margin, top, PAGE_WIDTH - margin, top + rowHeight, zebraPaint)
      }
      val textY = top + 22f
      canvas.drawText(label, margin + 14f, textY, labelPaint)
      val valWidth = valuePaint.measureText(value)
      val maxValWidth = contentWidth * 0.6f
      val clippedValue =
        if (valWidth > maxValWidth) value.take(42) + "…" else value
      val finalX = PAGE_WIDTH - margin - 14f - valuePaint.measureText(clippedValue)
      canvas.drawText(clippedValue, finalX, textY, valuePaint)
      if (index < rows.size - 1) {
        canvas.drawLine(margin, top + rowHeight, PAGE_WIDTH - margin, top + rowHeight, dividerPaint)
      }
    }
    canvas.drawRect(margin, tableTop, PAGE_WIDTH - margin, tableBottom, borderStrokePaint)

    // Highlighted Total Amount Paid box
    cursorY = tableBottom + 26f
    val totalRect = RectF(margin, cursorY, PAGE_WIDTH - margin, cursorY + 62f)
    val totalBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EFF6FF") }
    val totalBorderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentCyan
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
      }
    canvas.drawRoundRect(totalRect, 8f, 8f, totalBgPaint)
    canvas.drawRoundRect(totalRect, 8f, 8f, totalBorderPaint)

    val totalLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 13f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val totalSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkMuted
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val totalValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = brandNavy
        textSize = 22f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    canvas.drawText("TOTAL AMOUNT PAID", margin + 18f, cursorY + 28f, totalLabelPaint)
    canvas.drawText("All-inclusive • Final Price (No Extra GST)", margin + 18f, cursorY + 46f, totalSubPaint)
    val amountText = payment.displayAmountFormatted
    val amountX = PAGE_WIDTH - margin - 18f - totalValuePaint.measureText(amountText)
    canvas.drawText(amountText, amountX, cursorY + 39f, totalValuePaint)

    // Footer disclaimer
    val footerY = PAGE_HEIGHT - 86f
    canvas.drawLine(margin, footerY, PAGE_WIDTH - margin, footerY, dividerPaint)
    val footerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkMuted
        textSize = 10f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText(
      "This is a computer-generated payment receipt and requires no physical signature.",
      PAGE_WIDTH / 2f,
      footerY + 20f,
      footerPaint,
    )
    canvas.drawText(
      "Thank you for choosing OneClick Internet Broadband Services • Kalyan East (421306)",
      PAGE_WIDTH / 2f,
      footerY + 36f,
      footerPaint,
    )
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
    printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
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
