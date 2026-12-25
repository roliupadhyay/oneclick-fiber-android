package com.example.receipt

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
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
import com.example.R
import com.example.data.PaymentRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Pure native Standard A4 (595 x 842 PostScript points / 210mm x 297mm) PDF generator
 * strictly matching the white-background (#FFFFFF) corporate invoice layout of
 * oneclickinternetbroadbandservices.com.
 */
object PdfReceiptGenerator {
  const val A4_WIDTH_POINTS = 595 // 210mm at 72 dpi
  const val A4_HEIGHT_POINTS = 842 // 297mm at 72 dpi

  private val COLOR_BG_WHITE = Color.parseColor("#FFFFFF")
  private val COLOR_INK_DARK = Color.parseColor("#0F172A")
  private val COLOR_INK_BODY = Color.parseColor("#334155")
  private val COLOR_INK_MUTED = Color.parseColor("#475569")
  private val COLOR_BRAND_BLUE = Color.parseColor("#0284C7")
  private val COLOR_HEADER_SUBTEXT = Color.parseColor("#E0F2FE")
  private val COLOR_PAID_GREEN = Color.parseColor("#10B981")
  private val COLOR_PENDING_AMBER = Color.parseColor("#D97706")
  private val COLOR_BOX_BG = Color.parseColor("#F8FAFC")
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
          val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_POINTS, A4_HEIGHT_POINTS, 1).create()
          val page = document.startPage(pageInfo)
          drawA4CorporateInvoice(context, page.canvas, payment)
          document.finishPage(page)

          FileOutputStream(pdfFile).use { output -> document.writeTo(output) }
        } finally {
          document.close()
        }

        pdfFile
      }
    }

  private fun drawA4CorporateInvoice(context: Context, canvas: Canvas, payment: PaymentRecord) {
    // Pure white #FFFFFF A4 canvas
    canvas.drawColor(COLOR_BG_WHITE)

    val margin = 36f
    val rightX = A4_WIDTH_POINTS - margin
    val contentWidth = A4_WIDTH_POINTS - margin * 2f

    val brandBluePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BRAND_BLUE }
    val boxBorderPaint =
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

    // 1. Top Corporate Letterhead (#0284C7)
    val headerTop = 32f
    val headerHeight = 104f
    val headerRect = RectF(margin, headerTop, rightX, headerTop + headerHeight)
    canvas.drawRoundRect(headerRect, 8f, 8f, brandBluePaint)

    // Official Full-Bleed Royal Blue OneClick Fiber Logo (center-cropped rounded square)
    val logoSize = 48f
    val logoLeft = margin + 12f
    val logoTop = headerTop + (headerHeight - logoSize) / 2f
    val logoRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
    runCatching {
      val logoBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.oneclick_brand_logo)
      if (logoBitmap != null) {
        val bw = logoBitmap.width
        val bh = logoBitmap.height
        val cropSide = minOf(bw, bh)
        val srcLeft = (bw - cropSide) / 2
        val srcTop = (bh - cropSide) / 2
        val srcRect = Rect(srcLeft, srcTop, srcLeft + cropSide, srcTop + cropSide)

        canvas.save()
        val clipPath = Path().apply { addRoundRect(logoRect, 9f, 9f, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        canvas.drawBitmap(
          logoBitmap,
          srcRect,
          logoRect,
          Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        canvas.restore()

        canvas.drawRoundRect(
          logoRect,
          9f,
          9f,
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1f
          },
        )
        logoBitmap.recycle()
      }
    }

    val textLeft = logoRect.right + 10f

    val orgTitlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 12.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val orgTaglinePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_HEADER_SUBTEXT
        textSize = 9.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val orgContactPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 8.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }

    canvas.drawText(
      "ONECLICK INTERNET BROADBAND SERVICES",
      textLeft,
      headerTop + 28f,
      orgTitlePaint,
    )
    canvas.drawText(
      "High-Speed FTTH Fiber & IPTV Services",
      textLeft,
      headerTop + 46f,
      orgTaglinePaint,
    )
    canvas.drawText(
      "Kalyan East, Maharashtra - 421306",
      textLeft,
      headerTop + 62f,
      orgTaglinePaint,
    )
    canvas.drawText(
      "Helpline: +91 7208749934  •  www.oneclickinternetbroadbandservices.com",
      textLeft,
      headerTop + 80f,
      orgContactPaint,
    )

    // Right side of Top Letterhead: OFFICIAL RECEIPT / INVOICE & green PAID badge
    val invoiceLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      "OFFICIAL RECEIPT / INVOICE",
      rightX - 16f,
      headerTop + 26f,
      invoiceLabelPaint,
    )

    val badgeTextPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BG_WHITE
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val badgeW = maxOf(68f, badgeTextPaint.measureText(statusBadgeText) + 26f)
    val badgeRect = RectF(rightX - 16f - badgeW, headerTop + 36f, rightX - 16f, headerTop + 60f)
    canvas.drawRoundRect(
      badgeRect,
      12f,
      12f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusBadgeColor },
    )
    val badgeTextX = badgeRect.centerX() - badgeTextPaint.measureText(statusBadgeText) / 2f
    canvas.drawText(statusBadgeText, badgeTextX, badgeRect.bottom - 7.5f, badgeTextPaint)

    val a4RefPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_HEADER_SUBTEXT
        textSize = 8.6f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      "No: ${payment.displayReceiptId.ifBlank { "—" }}",
      rightX - 16f,
      headerTop + 80f,
      a4RefPaint,
    )

    var cursorY = headerTop + headerHeight + 20f

    // 2. 2-Column Box: Left (Billed To) & Right (Invoice Details)
    val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    val formattedDate =
      payment.paidAt?.toDate()?.let { dateFormatter.format(it) } ?: "Not recorded"

    val rawAddress = payment.address.trim()
    val address421306 =
      when {
        rawAddress.isBlank() -> "Kalyan East, Maharashtra - 421306"
        rawAddress.contains("421306") -> rawAddress
        else -> "$rawAddress, Kalyan East - 421306"
      }

    val colSplitX = margin + contentWidth * 0.50f
    val padX = 12f
    val leftLabelWidth = 72f
    val leftValMaxWidth = (colSplitX - margin) - padX * 2f - leftLabelWidth

    val boxHeadingPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BRAND_BLUE
        textSize = 9.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val boxLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val boxValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 9.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val boxRightValuePaint = Paint(boxValuePaint).apply { textAlign = Paint.Align.RIGHT }

    val boxUtrPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val rightInnerW = (rightX - colSplitX) - padX * 2f
    val utrFullLine = "Bank UTR / Ref No.: ${payment.displayUtr}"
    val utrLines = wrapText(utrFullLine, boxUtrPaint, rightInnerW - 10f).take(2)
    val utrRowHeight = if (utrLines.size > 1) 13f * utrLines.size + 8f else 22f

    val addressLines = wrapText(address421306, boxValuePaint, leftValMaxWidth).take(3)
    val leftHeight = 38f + 3 * 18f + addressLines.size * 14f + 12f
    val rightHeight = 160f + utrRowHeight
    val boxHeight = maxOf(148f, leftHeight, rightHeight)

    val twoColRect = RectF(margin, cursorY, rightX, cursorY + boxHeight)
    canvas.drawRoundRect(
      twoColRect,
      6f,
      6f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BOX_BG },
    )
    canvas.drawRoundRect(twoColRect, 6f, 6f, boxBorderPaint)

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
    canvas.drawLine(
      colSplitX,
      cursorY,
      colSplitX,
      cursorY + boxHeight,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER
        strokeWidth = 1f
      },
    )

    canvas.drawText("BILLED TO", margin + padX, cursorY + 18f, boxHeadingPaint)
    canvas.drawText("INVOICE DETAILS", colSplitX + padX, cursorY + 18f, boxHeadingPaint)

    // Left Column (Billed To)
    var leftY = cursorY + 46f
    val billedToRows =
      listOf(
        "Customer Name" to payment.customerName.ifBlank { "OneClick Subscriber" },
        "User ID" to payment.userId.ifBlank { "—" },
        "Mobile" to if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—",
      )
    billedToRows.forEach { (label, value) ->
      canvas.drawText(label, margin + padX, leftY, boxLabelPaint)
      canvas.drawText(
        clipToWidth(value, boxValuePaint, leftValMaxWidth),
        margin + padX + leftLabelWidth + 6f,
        leftY,
        boxValuePaint,
      )
      leftY += 18f
    }
    canvas.drawText("Address 421306", margin + padX, leftY, boxLabelPaint)
    addressLines.forEach { line ->
      canvas.drawText(line, margin + padX + leftLabelWidth + 6f, leftY, boxValuePaint)
      leftY += 14f
    }

    // Right Column (Invoice Details)
    var rightY = cursorY + 46f
    val rightValMaxW = (rightX - colSplitX) * 0.57f
    val invoiceDetailRows =
      listOf(
        "Track ID" to payment.displayTrackId,
        "Invoice No." to payment.displayInvoiceNo,
        "Date & Time" to formattedDate,
        "Payment Mode" to payment.displayPaymentMode,
        "Transaction ID" to payment.displayTxnId,
      )
    invoiceDetailRows.forEach { (label, value) ->
      canvas.drawText(label, colSplitX + padX, rightY, boxLabelPaint)
      canvas.drawText(
        clipToWidth(value, boxRightValuePaint, rightValMaxW),
        rightX - padX,
        rightY,
        boxRightValuePaint,
      )
      rightY += 19f
    }

    // Prominent bold Bank UTR / Ref No. line right below Payment Mode & Transaction ID
    val utrBoxTop = rightY - 11f
    val utrBoxBottom = utrBoxTop + utrRowHeight
    val utrRect = RectF(colSplitX + padX - 4f, utrBoxTop, rightX - padX + 4f, utrBoxBottom)
    canvas.drawRoundRect(
      utrRect,
      4f,
      4f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TOTAL_BG },
    )
    canvas.drawRoundRect(
      utrRect,
      4f,
      4f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BRAND_BLUE
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
      },
    )
    val utrTextStartY = if (utrLines.size > 1) utrBoxTop + 13.5f else utrBoxTop + 14.5f
    utrLines.forEachIndexed { index, line ->
      canvas.drawText(line, colSplitX + padX + 1f, utrTextStartY + index * 13f, boxUtrPaint)
    }

    rightY = utrBoxBottom + 16f
    canvas.drawText("Validity", colSplitX + padX, rightY, boxLabelPaint)
    canvas.drawText(
      clipToWidth(payment.displayValidity, boxRightValuePaint, rightValMaxW),
      rightX - padX,
      rightY,
      boxRightValuePaint,
    )

    cursorY += boxHeight + 24f

    // 3. Full-Width Bordered Table:
    // Sr. No. | Service / Plan Description | Speed / Validity | GST (No Extra GST) | Amount (₹)
    val col0 = margin
    val col1 = margin + contentWidth * 0.08f
    val col2 = margin + contentWidth * 0.46f
    val col3 = margin + contentWidth * 0.66f
    val col4 = margin + contentWidth * 0.83f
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
    canvas.drawText("Service / Plan Description", col1 + 8f, cursorY + 21f, thPaint)
    canvas.drawText("Speed / Validity", (col2 + col3) / 2f, cursorY + 21f, thCenterPaint)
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
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val tdMutedPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 8.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val tdCenterPaint = Paint(tdBodyPaint).apply { textAlign = Paint.Align.CENTER }
    val tdAmountPaint = Paint(tdDarkPaint).apply { textAlign = Paint.Align.RIGHT }

    val descMaxW = (col2 - col1) - 14f
    val descLines = wrapText(payment.displayItemDescription, tdDarkPaint, descMaxW)
    val subLine =
      if (payment.isExtraBill) {
        "${payment.displayBillCategoryLabel} • Operator-Issued Bill"
      } else {
        "${payment.displayBillCategoryLabel} • Final Price"
      }
    val remarkLines =
      if (payment.remarks.isNotBlank()) {
        wrapText("Note: ${payment.remarks}", tdMutedPaint, descMaxW).take(2)
      } else {
        emptyList()
      }

    val speedValidityLine =
      when {
        payment.speedMbps > 0 -> "${payment.speedMbps} Mbps / ${payment.displayValidity}"
        else -> payment.displayValidity
      }
    val speedValidityLines = wrapText(speedValidityLine, tdCenterPaint, (col3 - col2) - 10f).take(2)

    val itemRowH = maxOf(66f, 22f + descLines.size * 14f + 14f + remarkLines.size * 12f + 14f)
    val itemRowRect = RectF(margin, cursorY, rightX, cursorY + itemRowH)
    canvas.drawRect(itemRowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_WHITE })

    val rowMidY = cursorY + itemRowH / 2f + 3f
    canvas.drawText("1", (col0 + col1) / 2f, rowMidY, tdCenterPaint)

    var descY = cursorY + 21f
    descLines.forEach { line ->
      canvas.drawText(line, col1 + 8f, descY, tdDarkPaint)
      descY += 14f
    }
    canvas.drawText(clipToWidth(subLine, tdMutedPaint, descMaxW), col1 + 8f, descY + 1f, tdMutedPaint)
    descY += 13f
    remarkLines.forEach { line ->
      canvas.drawText(line, col1 + 8f, descY + 1f, tdMutedPaint)
      descY += 12f
    }

    val svStartY =
      if (speedValidityLines.size > 1) rowMidY - 6f else rowMidY
    speedValidityLines.forEachIndexed { idx, line ->
      canvas.drawText(line, (col2 + col3) / 2f, svStartY + idx * 13f, tdCenterPaint)
    }

    canvas.drawText("No Extra GST", (col3 + col4) / 2f, rowMidY - 5f, tdCenterPaint)
    canvas.drawText(
      "₹0.00",
      (col3 + col4) / 2f,
      rowMidY + 8f,
      Paint(tdCenterPaint).apply {
        color = COLOR_INK_MUTED
        textSize = 8.4f
      },
    )
    canvas.drawText(payment.displayAmountFormatted, col5 - 8f, rowMidY, tdAmountPaint)

    cursorY += itemRowH

    // Bold Grand Total row inside bordered table
    val grandTotalRowH = 40f
    val grandTotalRect = RectF(margin, cursorY, rightX, cursorY + grandTotalRowH)
    canvas.drawRect(grandTotalRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_TOTAL_BG })

    val grandTotalLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    val grandTotalAmountPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BRAND_BLUE
        textSize = 13.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }

    canvas.drawText(
      "Grand Total  (All-Inclusive • No Extra GST)",
      col4 - 10f,
      cursorY + 24.5f,
      grandTotalLabelPaint,
    )
    canvas.drawText(payment.displayAmountFormatted, col5 - 8f, cursorY + 25f, grandTotalAmountPaint)

    cursorY += grandTotalRowH

    // Amount in Words row inside bordered table
    val amountWords = amountInWordsIndian(payment.amount)
    val wordsLines =
      wrapText("Amount in Words: $amountWords", boxValuePaint, contentWidth - 20f).take(2)
    val wordsRowH = if (wordsLines.size > 1) 42f else 30f
    val wordsRect = RectF(margin, cursorY, rightX, cursorY + wordsRowH)
    canvas.drawRect(wordsRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BOX_BG })

    var wordsY = cursorY + 19f
    wordsLines.forEach { line ->
      canvas.drawText(line, margin + 10f, wordsY, boxValuePaint)
      wordsY += 14f
    }

    // Draw clean borders for the entire table + Grand Total + Amount in Words
    val tableTopY = tableHeaderRect.top
    val tableBottomY = wordsRect.bottom
    canvas.drawRect(margin, tableTopY, rightX, tableBottomY, tableBorderPaint)
    listOf(col1, col2, col3).forEach { x ->
      canvas.drawLine(x, tableTopY, x, itemRowRect.bottom, tableBorderPaint)
    }
    canvas.drawLine(col4, tableTopY, col4, grandTotalRect.bottom, tableBorderPaint)
    canvas.drawLine(margin, itemRowRect.top, rightX, itemRowRect.top, tableBorderPaint)
    canvas.drawLine(margin, grandTotalRect.top, rightX, grandTotalRect.top, tableBorderPaint)
    canvas.drawLine(margin, wordsRect.top, rightX, wordsRect.top, tableBorderPaint)

    cursorY = tableBottomY + 20f

    // Payment Status & Verification strip
    val verifyRect = RectF(margin, cursorY, rightX, cursorY + 42f)
    canvas.drawRoundRect(verifyRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BOX_BG })
    canvas.drawRoundRect(verifyRect, 6f, 6f, boxBorderPaint)
    canvas.drawText(
      "Status: $statusBadgeText  •  Payment Mode: ${payment.displayPaymentMode}  •  Final Price: ${payment.displayAmountFormatted} (No Extra GST)",
      margin + 12f,
      cursorY + 25f,
      boxValuePaint,
    )

    // 4. A4 Bottom Footer
    val footerLineY = A4_HEIGHT_POINTS - 102f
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

    // Authentic Double-Ring Corporate Round Stamp at bottom-right (curving ONECLICK INTERNET BROADBAND SERVICES • KALYAN EAST 421306 around PAID • VERIFIED)
    drawCorporateRoundStamp(canvas, rightX - 72f, footerLineY - 36f, 32f)

    // Draw Authorised Signature Bitmap (user-provided signature image)
    runCatching {
      val sigBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.auth_signature)
      if (sigBitmap != null) {
        val sigWidth = 110f
        val sigHeight = 42f
        val sigLeft = rightX - 220f
        val sigTop = footerLineY - 40f
        val sigRect = RectF(sigLeft, sigTop, sigLeft + sigWidth, sigTop + sigHeight)
        canvas.drawBitmap(sigBitmap, null, sigRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        sigBitmap.recycle()
      }
    }

    val signatoryPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 10.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }
    canvas.drawText(
      "Authorised Signatory — OneClick Internet Broadband Services",
      rightX - 115f,
      footerLineY + 22f,
      signatoryPaint,
    )

    val footerSubPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 9.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText(
      "Computer-generated official receipt.",
      A4_WIDTH_POINTS / 2f - 40f,
      footerLineY + 52f,
      footerSubPaint,
    )
    canvas.drawText(
      "ONECLICK INTERNET BROADBAND SERVICES • Kalyan East, Maharashtra - 421306 • www.oneclickinternetbroadbandservices.com",
      A4_WIDTH_POINTS / 2f - 40f,
      footerLineY + 68f,
      Paint(footerSubPaint).apply {
        color = COLOR_BRAND_BLUE
        textSize = 8.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )
  }

  private fun drawCorporateRoundStamp(canvas: Canvas, cx: Float, cy: Float, radius: Float) {
    val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0284C7")
      style = Paint.Style.STROKE
      strokeWidth = 1.8f
    }
    val innerStampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0284C7")
      style = Paint.Style.STROKE
      strokeWidth = 0.8f
    }
    // Outer and inner rings
    canvas.drawCircle(cx, cy, radius, stampPaint)
    canvas.drawCircle(cx, cy, radius - 4f, innerStampPaint)

    // Center badge text
    val centerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0284C7")
      textSize = 8.0f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      textAlign = Paint.Align.CENTER
    }
    canvas.drawText("PAID", cx, cy - 3f, centerTextPaint)
    canvas.drawText("VERIFIED", cx, cy + 9f, centerTextPaint)

    // Curved text along top arc
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0284C7")
      textSize = 5.8f
      typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    }
    val pathTop = Path().apply {
      addArc(RectF(cx - radius + 4f, cy - radius + 4f, cx + radius - 4f, cy + radius - 4f), -180f, 180f)
    }
    canvas.drawTextOnPath("ONECLICK INTERNET BROADBAND", pathTop, 0f, 3f, textPaint)

    // Curved text along bottom arc
    val pathBottom = Path().apply {
      addArc(RectF(cx - radius + 4f, cy - radius + 4f, cx + radius - 4f, cy + radius - 4f), 0f, 180f)
    }
    canvas.drawTextOnPath("KALYAN EAST • 421306", pathBottom, 0f, 6f, textPaint)
  }

  private fun amountInWordsIndian(amount: Double): String {
    if (amount <= 0.0) return "Rupees Zero Only"
    val totalPaise = (amount * 100.0).roundToLong()
    val rupees = totalPaise / 100L
    val paise = (totalPaise % 100L).toInt()

    val rupeesWords = convertIndianNumberToWords(rupees)
    return if (paise > 0) {
      val paiseWords = convertTwoDigits(paise)
      "Rupees $rupeesWords and $paiseWords Paise Only"
    } else {
      "Rupees $rupeesWords Only"
    }
  }

  private fun convertIndianNumberToWords(number: Long): String {
    if (number == 0L) return "Zero"
    val sb = StringBuilder()
    var n = number

    val crores = n / 10_000_000L
    if (crores > 0) {
      sb.append(convertIndianNumberToWords(crores)).append(" Crore")
      n %= 10_000_000L
    }
    val lakhs = (n / 100_000L).toInt()
    if (lakhs > 0) {
      if (sb.isNotEmpty()) sb.append(' ')
      sb.append(convertTwoDigits(lakhs)).append(" Lakh")
      n %= 100_000L
    }
    val thousands = (n / 1_000L).toInt()
    if (thousands > 0) {
      if (sb.isNotEmpty()) sb.append(' ')
      sb.append(convertTwoDigits(thousands)).append(" Thousand")
      n %= 1_000L
    }
    val hundreds = (n / 100L).toInt()
    if (hundreds > 0) {
      if (sb.isNotEmpty()) sb.append(' ')
      sb.append(ONES[hundreds]).append(" Hundred")
      n %= 100L
    }
    val remainder = n.toInt()
    if (remainder > 0) {
      if (sb.isNotEmpty()) sb.append(' ')
      sb.append(convertTwoDigits(remainder))
    }
    return sb.toString()
  }

  private fun convertTwoDigits(n: Int): String {
    if (n < 20) return ONES[n]
    val tens = TENS[n / 10]
    val ones = ONES[n % 10]
    return if (ones.isEmpty()) tens else "$tens $ones"
  }

  private val ONES =
    arrayOf(
      "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
      "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
      "Seventeen", "Eighteen", "Nineteen",
    )

  private val TENS =
    arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety")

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

  fun savePdfToDownloads(context: Context, sourceFile: File, fileName: String): File? {
    return try {
      val destinationFile: File
      if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val contentValues = android.content.ContentValues().apply {
          put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
          put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
          put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = resolver.insert(android.provider.MediaStore.Files.getContentUri("external"), contentValues)
        if (uri != null) {
          resolver.openOutputStream(uri)?.use { outputStream ->
            sourceFile.inputStream().use { inputStream ->
              inputStream.copyTo(outputStream)
            }
          }
          sourceFile
        } else {
          null
        }
      } else {
        val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        downloadsDir.mkdirs()
        destinationFile = File(downloadsDir, fileName)
        sourceFile.copyTo(destinationFile, overwrite = true)
        destinationFile
      }
    } catch (e: Exception) {
      null
    }
  }
}
