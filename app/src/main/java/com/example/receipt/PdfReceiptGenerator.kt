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
 * Pure native A4 PDF receipt generator 100% aligned with the official
 * oneclickinternetbroadbandservices.com white-background (#FFFFFF), dark slate (#0F172A),
 * #0284C7 top brand header bar, and #10B981 green PAID badge invoice layout.
 */
object PdfReceiptGenerator {
  private const val PAGE_WIDTH = 595 // A4 width in points (72 dpi)
  private const val PAGE_HEIGHT = 842 // A4 height in points (72 dpi)

  private val COLOR_BG_WHITE = Color.parseColor("#FFFFFF")
  private val COLOR_INK_DARK = Color.parseColor("#0F172A")
  private val COLOR_INK_BODY = Color.parseColor("#334155")
  private val COLOR_INK_MUTED = Color.parseColor("#475569")
  private val COLOR_BRAND_BLUE = Color.parseColor("#0284C7")
  private val COLOR_HEADER_SUBTEXT = Color.parseColor("#E0F2FE")
  private val COLOR_PAID_GREEN = Color.parseColor("#10B981")
  private val COLOR_PENDING_AMBER = Color.parseColor("#D97706")
  private val COLOR_GRID_BG = Color.parseColor("#F8FAFC")
  private val COLOR_TOTAL_BG = Color.parseColor("#F0F9FF")
  private val COLOR_BORDER = Color.parseColor("#CBD5E1")
  private val COLOR_BORDER_DARK = Color.parseColor("#94A3B8")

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
    // Pure #FFFFFF background
    canvas.drawColor(COLOR_BG_WHITE)

    val margin = 36f
    val rightX = PAGE_WIDTH - margin
    val contentWidth = PAGE_WIDTH - margin * 2f

    val brandBluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BRAND_BLUE }
    val borderStrokePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        style = Paint.Style.STROKE
        strokeWidth = 1f
      }
    val tableBorderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_DARK
        style = Paint.Style.STROKE
        strokeWidth = 1f
      }

    val isPending = payment.isPendingStatus
    val statusBadgeText = if (isPending) payment.displayStatusLabel else "PAID"
    val statusBadgeColor = if (isPending) COLOR_PENDING_AMBER else COLOR_PAID_GREEN

    // 1. Top #0284C7 Brand Header Bar
    val headerTop = 32f
    val headerHeight = 98f
    val headerRect = RectF(margin, headerTop, rightX, headerTop + headerHeight)
    canvas.drawRoundRect(headerRect, 8f, 8f, brandBluePaint)

    val headerTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 15.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val headerSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_HEADER_SUBTEXT
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val headerContactPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 9.3f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }

    canvas.drawText(
      "ONECLICK INTERNET BROADBAND SERVICES",
      margin + 18f,
      headerTop + 28f,
      headerTitlePaint,
    )
    canvas.drawText(
      "High-Speed FTTH Fiber & IPTV  •  Kalyan East, Maharashtra - 421306",
      margin + 18f,
      headerTop + 47f,
      headerSubPaint,
    )
    canvas.drawText(
      "Helpline: +91 7208749934  •  www.oneclickinternetbroadbandservices.com",
      margin + 18f,
      headerTop + 65f,
      headerContactPaint,
    )
    canvas.drawText(
      "OFFICIAL PAYMENT RECEIPT",
      margin + 18f,
      headerTop + 83f,
      headerSubPaint,
    )

    // #10B981 Green PAID Badge inside top header right
    val badgeTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 11f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val badgeW = maxOf(68f, badgeTextPaint.measureText(statusBadgeText) + 26f)
    val badgeRect = RectF(rightX - 18f - badgeW, headerTop + 20f, rightX - 18f, headerTop + 44f)
    canvas.drawRoundRect(
      badgeRect,
      12f,
      12f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusBadgeColor },
    )
    val badgeTextX = badgeRect.centerX() - badgeTextPaint.measureText(statusBadgeText) / 2f
    canvas.drawText(statusBadgeText, badgeTextX, badgeRect.bottom - 7.5f, badgeTextPaint)

    val headerReceiptPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 9.2f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      "No: ${payment.displayReceiptId.ifBlank { "—" }}",
      rightX - 18f,
      headerTop + 66f,
      headerReceiptPaint,
    )

    var cursorY = headerTop + headerHeight + 20f

    // 2. 2-Column Meta & Billed-To Bordered Grid
    val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val formattedDate =
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "Not recorded"

    val rawAddress = payment.address.trim()
    val addressWithPin =
      when {
        rawAddress.isBlank() -> "Kalyan East, Maharashtra - 421306"
        rawAddress.contains("421306") -> rawAddress
        else -> "$rawAddress, Kalyan East - 421306"
      }

    val colSplitX = margin + contentWidth * 0.50f
    val leftBoxPad = 12f
    val leftLabelW = 74f
    val leftValMaxW = (colSplitX - margin) - leftBoxPad * 2f - leftLabelW

    val boxHeadingPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BRAND_BLUE
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val gridLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val gridValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 9.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }

    val addressLines = wrapText(addressWithPin, gridValuePaint, leftValMaxW).take(3)
    val leftContentHeight = 38f + 3 * 18f + addressLines.size * 14f + 12f
    val rightContentHeight = 38f + 5 * 19f + 10f
    val gridHeight = maxOf(148f, leftContentHeight, rightContentHeight)

    val gridRect = RectF(margin, cursorY, rightX, cursorY + gridHeight)
    canvas.drawRoundRect(
      gridRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GRID_BG },
    )
    canvas.drawRoundRect(gridRect, 6f, 6f, borderStrokePaint)

    // Header band inside 2-column grid
    canvas.drawLine(
      margin,
      cursorY + 28f,
      rightX,
      cursorY + 28f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )
    // Center vertical divider inside 2-column grid
    canvas.drawLine(
      colSplitX,
      cursorY,
      colSplitX,
      cursorY + gridHeight,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )

    canvas.drawText("BILLED TO (CUSTOMER DETAILS)", margin + leftBoxPad, cursorY + 18f, boxHeadingPaint)
    canvas.drawText("RECEIPT & PAYMENT META", colSplitX + leftBoxPad, cursorY + 18f, boxHeadingPaint)

    // Left Box Rows
    var leftY = cursorY + 46f
    val leftRows =
      listOf(
        "Customer Name" to payment.customerName.ifBlank { "OneClick Subscriber" },
        "User ID" to payment.userId.ifBlank { "—" },
        "Mobile" to if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—",
      )
    leftRows.forEach { (label, value) ->
      canvas.drawText(label, margin + leftBoxPad, leftY, gridLabelPaint)
      canvas.drawText(
        clipToWidth(value, gridValuePaint, leftValMaxW),
        margin + leftBoxPad + leftLabelW + 6f,
        leftY,
        gridValuePaint,
      )
      leftY += 18f
    }
    canvas.drawText("Address (421306)", margin + leftBoxPad, leftY, gridLabelPaint)
    addressLines.forEach { line ->
      canvas.drawText(line, margin + leftBoxPad + leftLabelW + 6f, leftY, gridValuePaint)
      leftY += 14f
    }

    // Right Box Rows
    var rightY = cursorY + 46f
    val rightBoxValX = rightX - leftBoxPad
    val rightBoxMaxValW = (rightX - colSplitX) * 0.56f
    val rightValueAlignPaint = Paint(gridValuePaint).apply { textAlign = Paint.Align.RIGHT }

    val rightRows =
      listOf(
        "Receipt / Invoice No." to payment.displayReceiptId.ifBlank { "—" },
        "Date & Time" to formattedDate,
        "Payment Mode" to payment.displayPaymentMode,
        "Txn / Ref ID" to payment.txnId.ifBlank { payment.displayReceiptId.ifBlank { "—" } },
      )
    rightRows.forEach { (label, value) ->
      canvas.drawText(label, colSplitX + leftBoxPad, rightY, gridLabelPaint)
      canvas.drawText(
        clipToWidth(value, rightValueAlignPaint, rightBoxMaxValW),
        rightBoxValX,
        rightY,
        rightValueAlignPaint,
      )
      rightY += 19f
    }

    // Status: PAID row with green pill
    canvas.drawText("Status", colSplitX + leftBoxPad, rightY, gridLabelPaint)
    val miniBadgeW = badgeTextPaint.measureText(statusBadgeText) + 18f
    val miniBadgeRect =
      RectF(rightBoxValX - miniBadgeW, rightY - 12.5f, rightBoxValX, rightY + 4.5f)
    canvas.drawRoundRect(
      miniBadgeRect,
      8f,
      8f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusBadgeColor },
    )
    val miniTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 8.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText(statusBadgeText, miniBadgeRect.centerX(), rightY - 1f, miniTextPaint)

    cursorY += gridHeight + 24f

    // 3. Bordered 5-Column Itemized Table:
    // Sr. No. | Plan / Service Description | Validity | GST (No Extra GST) | Amount (₹)
    val col0 = margin // Sr. No. (~7%)
    val col1 = margin + contentWidth * 0.08f // Plan / Service Description (~40%)
    val col2 = margin + contentWidth * 0.48f // Validity (~16%)
    val col3 = margin + contentWidth * 0.64f // GST (No Extra GST) (~19%)
    val col4 = margin + contentWidth * 0.83f // Amount (₹) (~17%)
    val col5 = rightX

    val tableHeaderH = 34f
    val tableHeaderRect = RectF(margin, cursorY, rightX, cursorY + tableHeaderH)
    canvas.drawRect(tableHeaderRect, brandBluePaint)

    val thPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 8.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val thCenterPaint = Paint(thPaint).apply { textAlign = Paint.Align.CENTER }
    val thRightPaint = Paint(thPaint).apply { textAlign = Paint.Align.RIGHT }

    canvas.drawText("Sr.", (col0 + col1) / 2f, cursorY + 14.5f, thCenterPaint)
    canvas.drawText("No.", (col0 + col1) / 2f, cursorY + 25.5f, thCenterPaint)
    canvas.drawText("Plan / Service Description", col1 + 8f, cursorY + 21f, thPaint)
    canvas.drawText("Validity", (col2 + col3) / 2f, cursorY + 21f, thCenterPaint)
    canvas.drawText("GST", (col3 + col4) / 2f, cursorY + 14.5f, thCenterPaint)
    canvas.drawText("(No Extra GST)", (col3 + col4) / 2f, cursorY + 25.5f, thCenterPaint)
    canvas.drawText("Amount (₹)", col5 - 8f, cursorY + 21f, thRightPaint)

    cursorY += tableHeaderH

    val tdDarkPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 9.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val tdBodyPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 9.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val tdMutedPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 8.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val tdCenterPaint = Paint(tdBodyPaint).apply { textAlign = Paint.Align.CENTER }
    val tdAmountPaint = Paint(tdDarkPaint).apply { textAlign = Paint.Align.RIGHT }

    val descMaxWidth = (col2 - col1) - 16f
    val descLines = wrapText(payment.displayItemDescription, tdDarkPaint, descMaxWidth)
    val subLine =
      buildString {
        append(payment.displayBillCategoryLabel)
        if (payment.speedMbps > 0 && !payment.displayItemDescription.contains("Mbps", ignoreCase = true)) {
          append(" • ${payment.speedMbps} Mbps FTTH")
        }
      }
    val remarkLines =
      if (payment.remarks.isNotBlank()) {
        wrapText("Note: ${payment.remarks}", tdMutedPaint, descMaxWidth).take(2)
      } else {
        emptyList()
      }

    val itemRowH = maxOf(64f, 22f + descLines.size * 14f + 14f + remarkLines.size * 12f + 14f)
    val itemRowRect = RectF(margin, cursorY, rightX, cursorY + itemRowH)
    canvas.drawRect(itemRowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_WHITE })

    val rowMidY = cursorY + itemRowH / 2f + 3f
    canvas.drawText("1", (col0 + col1) / 2f, rowMidY, tdCenterPaint)

    var descY = cursorY + 21f
    descLines.forEach { line ->
      canvas.drawText(line, col1 + 8f, descY, tdDarkPaint)
      descY += 14f
    }
    canvas.drawText(clipToWidth(subLine, tdMutedPaint, descMaxWidth), col1 + 8f, descY + 1f, tdMutedPaint)
    descY += 13f
    remarkLines.forEach { line ->
      canvas.drawText(line, col1 + 8f, descY + 1f, tdMutedPaint)
      descY += 12f
    }

    canvas.drawText(
      clipToWidth(payment.displayValidity, tdCenterPaint, (col3 - col2) - 10f),
      (col2 + col3) / 2f,
      rowMidY,
      tdCenterPaint,
    )
    canvas.drawText("No Extra GST", (col3 + col4) / 2f, rowMidY - 5f, tdCenterPaint)
    canvas.drawText("₹0.00", (col3 + col4) / 2f, rowMidY + 8f, Paint(tdCenterPaint).apply {
      color = COLOR_INK_MUTED
      textSize = 8.4f
    })
    canvas.drawText(payment.displayAmountFormatted, col5 - 8f, rowMidY, tdAmountPaint)

    cursorY += itemRowH

    // Bold Total Paid row inside bordered table
    val totalRowH = 40f
    val totalRowRect = RectF(margin, cursorY, rightX, cursorY + totalRowH)
    canvas.drawRect(totalRowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TOTAL_BG })

    val totalLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    val totalValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BRAND_BLUE
        textSize = 13.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }

    val totalPrefix = if (isPending) "Total Payable" else "Total Paid"
    canvas.drawText("$totalPrefix  (All-Inclusive • No Extra GST)", col4 - 10f, cursorY + 24.5f, totalLabelPaint)
    canvas.drawText(payment.displayAmountFormatted, col5 - 8f, cursorY + 25f, totalValuePaint)

    // Draw outer table border + column vertical lines + horizontal dividers
    val tableTopY = tableHeaderRect.top
    val tableBottomY = totalRowRect.bottom
    canvas.drawRect(margin, tableTopY, rightX, tableBottomY, tableBorderPaint)
    listOf(col1, col2, col3).forEach { x ->
      canvas.drawLine(x, tableTopY, x, itemRowRect.bottom, tableBorderPaint)
    }
    canvas.drawLine(col4, tableTopY, col4, tableBottomY, tableBorderPaint)
    canvas.drawLine(margin, itemRowRect.top, rightX, itemRowRect.top, tableBorderPaint)
    canvas.drawLine(margin, totalRowRect.top, rightX, totalRowRect.top, tableBorderPaint)

    cursorY = tableBottomY + 26f

    // Payment confirmation summary strip
    val noteRect = RectF(margin, cursorY, rightX, cursorY + 46f)
    canvas.drawRoundRect(noteRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GRID_BG })
    canvas.drawRoundRect(noteRect, 6f, 6f, borderStrokePaint)
    canvas.drawText(
      "Payment Verification:  $statusBadgeText  •  Mode: ${payment.displayPaymentMode}  •  Amount: ${payment.displayAmountFormatted}",
      margin + 14f,
      cursorY + 20f,
      gridValuePaint,
    )
    canvas.drawText(
      "Pricing Policy: Final Price • No Extra GST. For billing queries, call Helpline +91 7208749934.",
      margin + 14f,
      cursorY + 35f,
      tdMutedPaint,
    )

    // 4. Official Footer
    val footerLineY = PAGE_HEIGHT - 108f
    canvas.drawLine(
      margin,
      footerLineY,
      rightX,
      footerLineY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )

    val signatoryPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      "Authorised Signatory — OneClick Internet Broadband Services",
      rightX,
      footerLineY + 28f,
      signatoryPaint,
    )

    val disclaimerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText(
      "This is a computer-generated official receipt. No signature required.",
      PAGE_WIDTH / 2f,
      footerLineY + 56f,
      disclaimerPaint,
    )
    canvas.drawText(
      "ONECLICK INTERNET BROADBAND SERVICES • Kalyan East, Maharashtra - 421306 • www.oneclickinternetbroadbandservices.com",
      PAGE_WIDTH / 2f,
      footerLineY + 72f,
      Paint(disclaimerPaint).apply {
        color = COLOR_BRAND_BLUE
        textSize = 8.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )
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
