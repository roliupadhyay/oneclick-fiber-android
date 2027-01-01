package com.example.receipt

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.PaymentRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Unified pure-native Standard A4 (595 x 842 PostScript points / 210mm x 297mm)
 * Corporate Invoice & Payment Receipt generator strictly branded for
 * ONECLICK INTERNET BROADBAND SERVICES (zero third-party logos, GSTIN, or CIN).
 */
object PdfReceiptGenerator {
  const val A4_WIDTH_POINTS = 595 // 210mm at 72 dpi
  const val A4_HEIGHT_POINTS = 842 // 297mm at 72 dpi

  // Strictly OneClick Royal Blue & Deep Purple Corporate Palette
  private val COLOR_WHITE = Color.parseColor("#FFFFFF")
  private val COLOR_INK_DARK = Color.parseColor("#0F172A")
  private val COLOR_INK_BODY = Color.parseColor("#334155")
  private val COLOR_INK_MUTED = Color.parseColor("#475569")
  private val COLOR_ROYAL_BLUE = Color.parseColor("#1D4ED8")
  private val COLOR_DEEP_NAVY = Color.parseColor("#1E3A8A")
  private val COLOR_DEEP_PURPLE = Color.parseColor("#3B0764")
  private val COLOR_ROYAL_PURPLE = Color.parseColor("#5B21B6")
  private val COLOR_VIVID_VIOLET = Color.parseColor("#7E22CE")
  private val COLOR_BORDER_GRID = Color.parseColor("#64748B")
  private val COLOR_BORDER_SOFT = Color.parseColor("#CBD5E1")
  private val COLOR_BG_SUBTLE = Color.parseColor("#F8FAFC")
  private val COLOR_BG_LAVENDER = Color.parseColor("#F5F3FF")
  private val COLOR_BG_INDIGO_TINT = Color.parseColor("#EEF2FF")
  private val COLOR_PAID_GREEN = Color.parseColor("#059669")
  private val COLOR_PENDING_AMBER = Color.parseColor("#D97706")
  private val COLOR_UNPAID_RED = Color.parseColor("#DC2626")
  private val COLOR_STAMP_BLUE = Color.parseColor("#1E40AF")

  private data class CachedSignature(
    val bitmap: Bitmap,
    val srcRect: Rect,
    val aspect: Float,
  )

  private val assetLock = Any()

  @Volatile
  private var cachedLogoBitmap: Bitmap? = null

  @Volatile
  private var cachedSignature: CachedSignature? = null

  /**
   * Pre-decodes and cleans corporate invoice bitmap assets on [Dispatchers.IO] so the first
   * PDF render never spends CPU decoding resources or knocking out signature pixels on demand.
   */
  suspend fun prewarmAssets(context: Context) {
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext ?: context
      runCatching { getOrDecodeLogoBitmap(appContext) }
      runCatching { getOrDecodeSignature(appContext) }
    }
  }

  private fun getOrDecodeLogoBitmap(context: Context): Bitmap? {
    cachedLogoBitmap?.takeIf { !it.isRecycled }?.let { return it }
    return synchronized(assetLock) {
      cachedLogoBitmap?.takeIf { !it.isRecycled }?.let { return it }
      val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
      BitmapFactory.decodeResource(context.resources, R.drawable.oneclick_brand_logo, opts)
        ?.also { cachedLogoBitmap = it }
    }
  }

  private fun getOrDecodeSignature(context: Context): CachedSignature? {
    cachedSignature?.takeIf { !it.bitmap.isRecycled }?.let { return it }
    return synchronized(assetLock) {
      cachedSignature?.takeIf { !it.bitmap.isRecycled }?.let { return it }
      val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
      val raw = BitmapFactory.decodeResource(context.resources, R.drawable.auth_signature, opts)
        ?: return null
      val w = raw.width
      val h = raw.height
      // Crop safely away from the faint left paper smudge to focus cleanly on the blue signature
      val startX = (w * 0.26f).toInt().coerceIn(0, w - 1)
      val endX = (w * 0.78f).toInt().coerceIn(startX + 1, w)
      val startY = (h * 0.14f).toInt().coerceIn(0, h - 1)
      val endY = (h * 0.84f).toInt().coerceIn(startY + 1, h)
      val cw = endX - startX
      val ch = endY - startY

      val pixels = IntArray(cw * ch)
      raw.getPixels(pixels, 0, cw, startX, startY, cw, ch)
      raw.recycle()

      var minX = cw
      var minY = ch
      var maxX = 0
      var maxY = 0
      for (y in 0 until ch) {
        val rowOffset = y * cw
        for (x in 0 until cw) {
          val c = pixels[rowOffset + x]
          val r = Color.red(c)
          val g = Color.green(c)
          val b = Color.blue(c)
          val blueness = b - r
          val darkness = 255 - (r + g + b) / 3
          if (blueness > 18 && b > g + 6 && darkness > 40) {
            val strength = ((blueness * 2.1f) + (darkness * 1.1f)).toInt().coerceIn(0, 255)
            pixels[rowOffset + x] = Color.argb(strength, 17, 46, 138)
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
          } else {
            pixels[rowOffset + x] = Color.TRANSPARENT
          }
        }
      }

      if (minX >= maxX || minY >= maxY) return null
      val trimW = maxX - minX + 1
      val trimH = maxY - minY + 1
      val cleanedFull = Bitmap.createBitmap(pixels, cw, ch, Bitmap.Config.ARGB_8888)
      val cropped = Bitmap.createBitmap(cleanedFull, minX, minY, trimW, trimH)
      cleanedFull.recycle()
      CachedSignature(
        bitmap = cropped,
        srcRect = Rect(0, 0, trimW, trimH),
        aspect = trimW.toFloat() / trimH.toFloat(),
      ).also { cachedSignature = it }
    }
  }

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
        val pdfFile = File(receiptsDir, "OneClick_Invoice_${safeId}.pdf")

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

  internal fun drawA4CorporateInvoice(context: Context, canvas: Canvas, payment: PaymentRecord) {
    canvas.drawColor(COLOR_WHITE)

    val margin = 24f
    val rightX = A4_WIDTH_POINTS - margin
    val contentWidth = A4_WIDTH_POINTS - margin * 2f

    val borderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_GRID
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
      }
    val softBorderPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_SOFT
        style = Paint.Style.STROKE
        strokeWidth = 0.8f
      }

    // -------------------------------------------------------------------------
    // 1. TOP CORPORATE HEADER & WAVE BANNER
    // -------------------------------------------------------------------------
    val headerTop = 20f
    val headerHeight = 68f
    drawHeaderAndWaveBanner(context, canvas, margin, rightX, headerTop, headerHeight)

    // Centered Title Band + Status Pill
    val titleDividerY = headerTop + headerHeight + 8f
    canvas.drawLine(
      margin,
      titleDividerY,
      rightX,
      titleDividerY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            margin,
            titleDividerY,
            rightX,
            titleDividerY,
            intArrayOf(COLOR_ROYAL_BLUE, COLOR_ROYAL_PURPLE, COLOR_VIVID_VIOLET),
            null,
            Shader.TileMode.CLAMP,
          )
        strokeWidth = 1.6f
      },
    )

    val titleBaselineY = titleDividerY + 21f
    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_PURPLE
        textSize = 12.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.04f
      }
    canvas.drawText(
      "OFFICIAL INVOICE / PAYMENT RECEIPT",
      A4_WIDTH_POINTS / 2f,
      titleBaselineY,
      titlePaint,
    )

    val statusText = payment.displayStatusLabel
    val statusColor =
      when {
        statusText.contains("FAIL") ||
          statusText.contains("UNPAID") ||
          statusText.contains("BALANCE DUE") -> COLOR_UNPAID_RED
        payment.isPendingStatus -> COLOR_PENDING_AMBER
        else -> COLOR_PAID_GREEN
      }
    val statusPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_WHITE
        textSize = 7.8f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val pillW = maxOf(52f, statusPaint.measureText(statusText) + 18f)
    val pillH = 16f
    val pillRect = RectF(rightX - pillW, titleDividerY + 8f, rightX, titleDividerY + 8f + pillH)
    canvas.drawRoundRect(pillRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusColor })
    canvas.drawText(statusText, pillRect.centerX(), pillRect.centerY() + 2.8f, statusPaint)

    // -------------------------------------------------------------------------
    // 2. STRUCTURED 2-COLUMN BORDERED GRID (ZERO TEXT OVERFLOW)
    // -------------------------------------------------------------------------
    val gridTop = titleDividerY + 29f
    val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    val invoiceDateStr = payment.paidAt?.toDate()?.let { dateFmt.format(it) } ?: "—"
    val startDateStr = payment.resolveServiceStartDate()?.let { dateFmt.format(it) } ?: invoiceDateStr
    val endDateStr =
      payment.resolveServiceEndDate()?.let { dateFmt.format(it) }
        ?: if (payment.isGatewayTest || payment.isExtraBill) "One-Time" else "—"

    val colSplitX = margin + contentWidth * 0.49f
    val padX = 9f

    val sectionHeadPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ROYAL_PURPLE
        textSize = 9.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val labelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 8.1f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val valuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 8.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val monoValuePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_NAVY
        textSize = 7.9f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
      }

    // Prepare Left Column rows
    val leftInnerW = (colSplitX - margin) - padX * 2f
    val leftLabelW = 90f
    val leftValW = leftInnerW - leftLabelW - 4f

    data class KeyValRow(val label: String, val value: String, val isMono: Boolean = false, val highlightBg: Boolean = false)

    val leftTopRows =
      buildList {
        add(KeyValRow("Nature of Service", payment.displayNatureOfService))
        add(KeyValRow("Invoice Number", payment.displayInvoiceNo, isMono = true))
        add(KeyValRow("Invoice Date", invoiceDateStr))
        if (payment.promiseDate.isNotBlank()) {
          add(KeyValRow("Due / Promise Date", payment.promiseDate))
        }
        add(KeyValRow("Customer User ID", payment.userId.ifBlank { "—" }))
        add(KeyValRow("Track ID", payment.displayTrackId, isMono = true))
        add(KeyValRow("Bank UTR Number", payment.displayUtr, isMono = true, highlightBg = true))
        add(KeyValRow("Gateway Mode", payment.displayPaymentMode))
      }

    val leftTopMeasured =
      leftTopRows.map { row ->
        val p = if (row.isMono) monoValuePaint else valuePaint
        val lines = wrapTextBreakLongTokens(row.value, p, leftValW).take(3)
        val rowH = maxOf(15.5f, lines.size * 10.8f + (if (row.highlightBg) 7f else 4.5f))
        Triple(row, lines, rowH)
      }
    val leftTopHeight = 10f + leftTopMeasured.sumOf { it.third.toDouble() }.toFloat() + 6f

    val leftBottomRows =
      listOf(
        KeyValRow("Service Start Date", startDateStr),
        KeyValRow("Service End Date", endDateStr),
      )
    val leftBottomHeight = 14f + leftBottomRows.size * 17f + 8f
    val leftTotalHeight = leftTopHeight + leftBottomHeight

    // Prepare Right Top ("BILLED TO") and Right Bottom ("INSTALLED / DELIVERED AT")
    val rightInnerW = (rightX - colSplitX) - padX * 2f
    val rightLabelW = 74f
    val rightValW = rightInnerW - rightLabelW - 4f

    val customerName = payment.customerName.ifBlank { "OneClick Subscriber" }
    val cleanAddress = payment.displayCleanAddress
    val pinCode = payment.displayPinCode
    val mobileStr = if (payment.mobile.isNotBlank()) "+91 ${payment.mobile}" else "—"
    val emailStr = payment.email.ifBlank { "—" }

    val billedToRows =
      listOf(
        KeyValRow("Customer Name", customerName),
        KeyValRow("Address", cleanAddress),
        KeyValRow("Pin Code", pinCode),
        KeyValRow("Mobile Number", mobileStr),
        KeyValRow("Email", emailStr),
        KeyValRow("Provider", "OneClick Internet Broadband Services"),
      )
    val billedToMeasured =
      billedToRows.map { row ->
        val lines = wrapTextBreakLongTokens(row.value, valuePaint, rightValW).take(3)
        val rowH = maxOf(14.5f, lines.size * 10.4f + 4.2f)
        Triple(row, lines, rowH)
      }
    val rightTopHeight = 25f + billedToMeasured.sumOf { it.third.toDouble() }.toFloat() + 8f

    val deliveredRows =
      listOf(
        KeyValRow("Customer Name", customerName),
        KeyValRow("Address", cleanAddress),
        KeyValRow("Pin Code", pinCode),
        KeyValRow("Place of Supply", payment.displayPlaceOfSupply),
        KeyValRow("Contact Number", mobileStr),
      )
    val deliveredMeasured =
      deliveredRows.map { row ->
        val lines = wrapTextBreakLongTokens(row.value, valuePaint, rightValW).take(3)
        val rowH = maxOf(14.5f, lines.size * 10.4f + 4.2f)
        Triple(row, lines, rowH)
      }
    val rightBottomHeight = 25f + deliveredMeasured.sumOf { it.third.toDouble() }.toFloat() + 8f

    val gridHeight = maxOf(leftTotalHeight, rightTopHeight + rightBottomHeight)
    val gridBottom = gridTop + gridHeight

    // Subtle header strip tint inside Right Top & Right Bottom
    canvas.drawRect(
      RectF(colSplitX, gridTop, rightX, gridTop + 20f),
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_INDIGO_TINT },
    )
    val rightSplitY = gridTop + maxOf(rightTopHeight, gridHeight - rightBottomHeight)
    canvas.drawRect(
      RectF(colSplitX, rightSplitY, rightX, rightSplitY + 20f),
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_INDIGO_TINT },
    )

    // Left bottom section divider (matching balanced reference structure)
    val leftSplitY = gridBottom - maxOf(leftBottomHeight, rightBottomHeight * 0.5f)
    canvas.drawRect(
      RectF(margin, leftSplitY, colSplitX, gridBottom),
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_SUBTLE },
    )

    // Draw Left Top rows
    var ly = gridTop + 14f
    leftTopMeasured.forEach { (row, lines, rowH) ->
      if (row.highlightBg) {
        val chipRect =
          RectF(
            margin + padX - 2f,
            ly - 9.5f,
            colSplitX - padX + 2f,
            ly - 9.5f + rowH - 1.5f,
          )
        canvas.drawRoundRect(
          chipRect,
          3f,
          3f,
          Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_LAVENDER },
        )
        canvas.drawRoundRect(
          chipRect,
          3f,
          3f,
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ROYAL_PURPLE.copyAlpha(80)
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
          },
        )
      }
      canvas.drawText(row.label, margin + padX, ly + 0.5f, labelPaint)
      canvas.drawText(":", margin + padX + leftLabelW - 4f, ly + 0.5f, labelPaint)
      val vp = if (row.isMono) monoValuePaint else valuePaint
      lines.forEachIndexed { idx, line ->
        canvas.drawText(line, margin + padX + leftLabelW + 2f, ly + 0.5f + idx * 10.6f, vp)
      }
      ly += rowH
    }

    // Draw Left Bottom rows (Service Start Date & Service End Date)
    var lby = leftSplitY + 20f
    leftBottomRows.forEach { row ->
      canvas.drawText(row.label, margin + padX, lby, labelPaint)
      canvas.drawText(":", margin + padX + leftLabelW - 4f, lby, labelPaint)
      canvas.drawText(
        row.value,
        margin + padX + leftLabelW + 2f,
        lby,
        Paint(valuePaint).apply { color = COLOR_DEEP_NAVY },
      )
      lby += 17f
    }

    // Draw Right Top ("BILLED TO")
    canvas.drawText("BILLED TO", colSplitX + padX, gridTop + 13.5f, sectionHeadPaint)
    var rty = gridTop + 33f
    billedToMeasured.forEach { (row, lines, rowH) ->
      canvas.drawText(row.label, colSplitX + padX, rty, labelPaint)
      canvas.drawText(":", colSplitX + padX + rightLabelW - 4f, rty, labelPaint)
      val vp =
        if (row.label == "Provider") {
          Paint(valuePaint).apply { color = COLOR_DEEP_NAVY }
        } else {
          valuePaint
        }
      lines.forEachIndexed { idx, line ->
        canvas.drawText(line, colSplitX + padX + rightLabelW + 2f, rty + idx * 10.2f, vp)
      }
      rty += rowH
    }

    // Draw Right Bottom ("INSTALLED / DELIVERED AT")
    canvas.drawText("INSTALLED / DELIVERED AT", colSplitX + padX, rightSplitY + 13.5f, sectionHeadPaint)
    var rby = rightSplitY + 33f
    deliveredMeasured.forEach { (row, lines, rowH) ->
      canvas.drawText(row.label, colSplitX + padX, rby, labelPaint)
      canvas.drawText(":", colSplitX + padX + rightLabelW - 4f, rby, labelPaint)
      lines.forEachIndexed { idx, line ->
        canvas.drawText(line, colSplitX + padX + rightLabelW + 2f, rby + idx * 10.2f, valuePaint)
      }
      rby += rowH
    }

    // Draw outer & internal borders for 2-Column Grid
    canvas.drawRect(margin, gridTop, rightX, gridBottom, borderPaint)
    canvas.drawLine(colSplitX, gridTop, colSplitX, gridBottom, borderPaint)
    canvas.drawLine(margin, leftSplitY, colSplitX, leftSplitY, borderPaint)
    canvas.drawLine(colSplitX, rightSplitY, rightX, rightSplitY, borderPaint)
    canvas.drawLine(colSplitX, gridTop + 20f, rightX, gridTop + 20f, softBorderPaint)
    canvas.drawLine(colSplitX, rightSplitY + 20f, rightX, rightSplitY + 20f, softBorderPaint)

    // -------------------------------------------------------------------------
    // 3. MIDDLE PAYMENT STRIP (STYLIZED WI-FI GRAPHIC + ACCEPTED PAYMENTS)
    // -------------------------------------------------------------------------
    val stripTop = gridBottom + 12f
    val stripHeight = 84f
    val graphicRight = margin + 216f
    drawMiddlePaymentStrip(canvas, margin, graphicRight, rightX, stripTop, stripHeight)

    // -------------------------------------------------------------------------
    // 4. BORDERED 7-COLUMN ITEM TABLE
    // -------------------------------------------------------------------------
    var cursorY = stripTop + stripHeight + 13f
    val col0 = margin
    val col1 = margin + contentWidth * 0.135f // Type of Service (74pt)
    val col2 = margin + contentWidth * 0.375f // Plan Name (131pt)
    val col3 = margin + contentWidth * 0.485f // Duration (60pt)
    val col4 = margin + contentWidth * 0.605f // Plan Rate (66pt)
    val col5 = margin + contentWidth * 0.715f // Discount (60pt)
    val col6 = margin + contentWidth * 0.865f // GST (82pt)
    val col7 = rightX // Total Amount (74pt)

    val thHeight = 32f
    val thRect = RectF(margin, cursorY, rightX, cursorY + thHeight)
    canvas.drawRect(
      thRect,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            margin,
            cursorY,
            rightX,
            cursorY,
            intArrayOf(COLOR_DEEP_NAVY, COLOR_ROYAL_PURPLE),
            null,
            Shader.TileMode.CLAMP,
          )
      },
    )

    val thPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_WHITE
        textSize = 7.7f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    canvas.drawText("Type of", (col0 + col1) / 2f, cursorY + 13.5f, thPaint)
    canvas.drawText("Service", (col0 + col1) / 2f, cursorY + 23.5f, thPaint)
    canvas.drawText("Plan Name", (col1 + col2) / 2f, cursorY + 19f, thPaint)
    canvas.drawText("Duration", (col2 + col3) / 2f, cursorY + 19f, thPaint)
    canvas.drawText("Plan Rate", (col3 + col4) / 2f, cursorY + 13.5f, thPaint)
    canvas.drawText("(₹)", (col3 + col4) / 2f, cursorY + 23.5f, thPaint)
    canvas.drawText("Discount", (col4 + col5) / 2f, cursorY + 13.5f, thPaint)
    canvas.drawText("(₹)", (col4 + col5) / 2f, cursorY + 23.5f, thPaint)
    canvas.drawText("GST", (col5 + col6) / 2f, cursorY + 19f, thPaint)
    canvas.drawText("Total Amount", (col6 + col7) / 2f, cursorY + 13.5f, thPaint)
    canvas.drawText("(₹)", (col6 + col7) / 2f, cursorY + 23.5f, thPaint)

    cursorY += thHeight

    val tdCenter =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 7.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      }
    val tdBold =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 8.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val tdMuted =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 7.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val tdBoldCenter = Paint(tdBold).apply { textAlign = Paint.Align.CENTER }

    val planColW = (col2 - col1) - 10f
    val planLines = wrapTextByWordsFit(payment.displayItemDescription, tdBold, planColW, minSize = 6.8f).take(3)
    val subNote =
      when {
        payment.remarks.isNotBlank() -> "Note: ${payment.remarks}"
        payment.baseMonths > 0 && payment.extraFreeMonths > 0 ->
          "${if (payment.speedMbps > 0) "${payment.speedMbps} Mbps • " else ""}${payment.baseMonths} Mo + ${payment.extraFreeMonths} Free Mo"
        payment.speedMbps > 0 -> "${payment.speedMbps} Mbps High-Speed Fiber"
        else -> ""
      }
    val subLines = if (subNote.isNotBlank()) wrapTextByWordsFit(subNote, tdMuted, planColW, minSize = 6.4f).take(2) else emptyList()

    val typeLines = wrapTextByWordsFit(payment.displayServiceType, tdCenter, (col1 - col0) - 8f, minSize = 6.8f).take(2)
    val durationLines = wrapTextByWordsFit(payment.displayValidity, tdCenter, (col3 - col2) - 6f, minSize = 6.8f).take(2)

    val rowH =
      maxOf(
        48f,
        14f + planLines.size * 10.6f + subLines.size * 9.2f + 12f,
      )
    val rowRect = RectF(margin, cursorY, rightX, cursorY + rowH)
    canvas.drawRect(rowRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE })

    val rowMidY = cursorY + rowH / 2f + 2.5f

    // Type of Service
    val typeStartY = rowMidY - (typeLines.size - 1) * 5.0f
    typeLines.forEachIndexed { idx, line ->
      canvas.drawText(line, (col0 + col1) / 2f, typeStartY + idx * 10.0f, tdCenter)
    }

    // Plan Name
    val planBlockH = planLines.size * 10.6f + subLines.size * 9.2f
    var py = cursorY + (rowH - planBlockH) / 2f + 8.5f
    planLines.forEach { line ->
      canvas.drawText(line, col1 + 5f, py, tdBold)
      py += 10.6f
    }
    subLines.forEach { line ->
      canvas.drawText(line, col1 + 5f, py, tdMuted)
      py += 9.2f
    }

    // Duration
    val durStartY = rowMidY - (durationLines.size - 1) * 5.0f
    durationLines.forEachIndexed { idx, line ->
      canvas.drawText(line, (col2 + col3) / 2f, durStartY + idx * 10.0f, tdCenter)
    }

    // Plan Rate (₹)
    canvas.drawText(
      String.format(Locale.US, "%.2f", payment.displayPlanRate),
      (col3 + col4) / 2f,
      rowMidY,
      tdCenter,
    )

    // Discount (₹)
    canvas.drawText(
      String.format(Locale.US, "%.2f", payment.displayDiscountAmount),
      (col4 + col5) / 2f,
      rowMidY,
      tdCenter,
    )

    // Inclusive Tax
    canvas.drawText(
      "All-Inclusive",
      (col5 + col6) / 2f,
      rowMidY - 4.2f,
      Paint(tdCenter).apply {
        color = COLOR_PAID_GREEN
        textSize = 7.3f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )
    canvas.drawText(
      "₹0.00",
      (col5 + col6) / 2f,
      rowMidY + 6.8f,
      Paint(tdCenter).apply {
        color = COLOR_INK_MUTED
        textSize = 7.4f
      },
    )

    // Total Amount (₹)
    canvas.drawText(
      payment.displayAmountPlain,
      (col6 + col7) / 2f,
      rowMidY,
      tdBoldCenter,
    )

    // Table borders
    canvas.drawRect(margin, thRect.top, rightX, rowRect.bottom, borderPaint)
    listOf(col1, col2, col3, col4, col5, col6).forEach { x ->
      canvas.drawLine(x, thRect.top, x, rowRect.bottom, borderPaint)
    }
    canvas.drawLine(margin, rowRect.top, rightX, rowRect.top, borderPaint)

    cursorY = rowRect.bottom + 14f

    // -------------------------------------------------------------------------
    // 5. BOTTOM SUMMARY ROW (FIGURES + WORDS LEFT | STAMP + SIGNATORY RIGHT)
    // -------------------------------------------------------------------------
    val summaryTop = cursorY
    val leftAreaRight = margin + 322f
    val summaryBoxH = 78f
    val boxGap = 8f
    val figBoxW = 114f
    val figBoxRect = RectF(margin, summaryTop, margin + figBoxW, summaryTop + summaryBoxH)
    val wordsBoxRect =
      RectF(figBoxRect.right + boxGap, summaryTop, leftAreaRight, summaryTop + summaryBoxH)

    val boxHeaderH = 26f
    val boxHeaderFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_INDIGO_TINT }
    val boxHeadText =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_NAVY
        textSize = 7.6f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }

    // Box 1: Total Invoice Value (In Figures)
    canvas.drawRect(RectF(figBoxRect.left, figBoxRect.top, figBoxRect.right, figBoxRect.top + boxHeaderH), boxHeaderFill)
    canvas.drawRect(figBoxRect, borderPaint)
    canvas.drawLine(figBoxRect.left, figBoxRect.top + boxHeaderH, figBoxRect.right, figBoxRect.top + boxHeaderH, borderPaint)
    canvas.drawText("Total Invoice Value", figBoxRect.centerX(), figBoxRect.top + 11f, boxHeadText)
    canvas.drawText("(In Figures)", figBoxRect.centerX(), figBoxRect.top + 20.5f, boxHeadText)

    val figAmountPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_PURPLE
        textSize = 13.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val figText = payment.displayAmountFormatted
    while (figAmountPaint.measureText(figText) > figBoxW - 12f && figAmountPaint.textSize > 8f) {
      figAmountPaint.textSize -= 0.5f
    }
    canvas.drawText(
      figText,
      figBoxRect.centerX(),
      figBoxRect.top + boxHeaderH + (summaryBoxH - boxHeaderH) / 2f + 4.5f,
      figAmountPaint,
    )

    // Box 2: Total Invoice Value (In Words) — strict word-boundary wrapping (zero word splitting!)
    canvas.drawRect(RectF(wordsBoxRect.left, wordsBoxRect.top, wordsBoxRect.right, wordsBoxRect.top + boxHeaderH), boxHeaderFill)
    canvas.drawRect(wordsBoxRect, borderPaint)
    canvas.drawLine(wordsBoxRect.left, wordsBoxRect.top + boxHeaderH, wordsBoxRect.right, wordsBoxRect.top + boxHeaderH, borderPaint)
    canvas.drawText("Total Invoice Value", wordsBoxRect.centerX(), wordsBoxRect.top + 11f, boxHeadText)
    canvas.drawText("(In Words)", wordsBoxRect.centerX(), wordsBoxRect.top + 20.5f, boxHeadText)

    val wordsText = amountInWordsIndian(payment.amount)
    val wordsPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 8.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    val wordsInnerW = wordsBoxRect.width() - 16f
    val wordLines = fitWordsWithoutSplitting(wordsText, wordsPaint, wordsInnerW, maxLines = 3)
    val lineStep = wordsPaint.textSize + 3.2f
    val wordsBlockH = wordLines.size * lineStep
    var wy = wordsBoxRect.top + boxHeaderH + (summaryBoxH - boxHeaderH - wordsBlockH) / 2f + wordsPaint.textSize
    wordLines.forEach { line ->
      canvas.drawText(line, wordsBoxRect.centerX(), wy, wordsPaint)
      wy += lineStep
    }

    // Verification & Transaction Strip below the Figures + Words boxes
    val verifyTop = summaryTop + summaryBoxH + 8f
    val verifyH = 30f
    val verifyRect = RectF(margin, verifyTop, leftAreaRight, verifyTop + verifyH)
    canvas.drawRoundRect(verifyRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_LAVENDER })
    canvas.drawRoundRect(verifyRect, 5f, 5f, softBorderPaint)

    val verifyLine1 =
      if (payment.balanceDue > 0.0 || payment.paidAmount > 0.0) {
        "Status: $statusText  •  Paid: ₹${String.format(Locale.US, "%.2f", payment.paidAmount)}  •  Balance Due: ₹${String.format(Locale.US, "%.2f", payment.balanceDue)}"
      } else {
        "Payment Status: $statusText  •  Final All-Inclusive Price"
      }
    val verifyLine2 = "Txn ID: ${payment.displayTxnId}  •  Mode: ${payment.displayPaymentMode}"
    val vPaint1 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_PURPLE
        textSize = 7.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val vPaint2 =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 6.9f
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
      }
    canvas.drawText(
      clipToWidth(verifyLine1, vPaint1, verifyRect.width() - 16f),
      verifyRect.left + 8f,
      verifyTop + 12f,
      vPaint1,
    )
    canvas.drawText(
      clipToWidth(verifyLine2, vPaint2, verifyRect.width() - 16f),
      verifyRect.left + 8f,
      verifyTop + 23f,
      vPaint2,
    )

    // Right Corporate Stamp & Authorised Signatory Box
    val authLeft = leftAreaRight + 10f
    val authRect = RectF(authLeft, summaryTop, rightX, verifyTop + verifyH)
    canvas.drawRoundRect(authRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FCFBFF") })
    canvas.drawRoundRect(authRect, 6f, 6f, softBorderPaint)

    // Double-ring corporate round stamp on the right side of the authorization box
    val stampCenterX = authRect.right - 50f
    val stampCenterY = authRect.top + 46f
    val stampBadgeText =
      when {
        statusText.contains("FAIL") || statusText.contains("UNPAID") -> statusText
        payment.isPendingStatus -> "PENDING"
        else -> "PAID & VERIFIED"
      }
    drawCorporateRoundStamp(canvas, stampCenterX, stampCenterY, 37f, stampBadgeText, statusColor)

    // Authentic Blue-Ink Authorised Signature (with paper background stripped cleanly)
    drawCleanSignatureBitmap(
      context = context,
      canvas = canvas,
      targetRect = RectF(authRect.left + 12f, authRect.top + 42f, authRect.left + 114f, authRect.top + 82f),
    )

    // Authorised Signatory line & label
    val sigLineY = authRect.bottom - 29f
    canvas.drawLine(
      authRect.left + 10f,
      sigLineY,
      authRect.right - 10f,
      sigLineY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_BORDER_GRID
        strokeWidth = 0.8f
      },
    )
    canvas.drawText(
      "Authorised Signatory",
      authRect.centerX(),
      sigLineY + 11.5f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_DARK
        textSize = 8.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      },
    )
    canvas.drawText(
      "OneClick Internet Broadband Services",
      authRect.centerX(),
      sigLineY + 21.5f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 6.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      },
    )

    // Subtle authenticity disclaimer below summary row
    val noticeY = A4_HEIGHT_POINTS - 56f
    canvas.drawText(
      "This is a computer-generated official invoice / payment receipt from OneClick Internet Broadband Services.",
      A4_WIDTH_POINTS / 2f,
      noticeY,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 7.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      },
    )

    // -------------------------------------------------------------------------
    // 6. FULL-WIDTH DEEP BLUE-PURPLE FOOTER BAR
    // -------------------------------------------------------------------------
    val footerTop = A4_HEIGHT_POINTS - 44f
    val footerRect = RectF(0f, footerTop, A4_WIDTH_POINTS.toFloat(), A4_HEIGHT_POINTS.toFloat())
    canvas.drawRect(
      footerRect,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            footerTop,
            A4_WIDTH_POINTS.toFloat(),
            footerTop,
            intArrayOf(COLOR_DEEP_NAVY, COLOR_ROYAL_PURPLE, COLOR_VIVID_VIOLET),
            null,
            Shader.TileMode.CLAMP,
          )
      },
    )
    canvas.drawText(
      "Office: Kalyan East, Maharashtra - 421306  •  Customer Care: +91-7208749934",
      A4_WIDTH_POINTS / 2f,
      footerTop + 18f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_WHITE
        textSize = 8.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      },
    )
    canvas.drawText(
      "Web: www.oneclickinternetbroadbandservices.com",
      A4_WIDTH_POINTS / 2f,
      footerTop + 32f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0E7FF")
        textSize = 8.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textAlign = Paint.Align.CENTER
      },
    )
  }

  private fun drawHeaderAndWaveBanner(
    context: Context,
    canvas: Canvas,
    margin: Float,
    rightX: Float,
    headerTop: Float,
    headerHeight: Float,
  ) {
    // Official OneClick Internet Logo on Top-Left
    val logoSize = 52f
    val logoLeft = margin
    val logoTop = headerTop + (headerHeight - logoSize) / 2f
    val logoRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
    runCatching {
      val logoBitmap = getOrDecodeLogoBitmap(context)
      if (logoBitmap != null) {
        val bw = logoBitmap.width
        val bh = logoBitmap.height
        val cropSide = min(bw, bh)
        val srcRect = Rect((bw - cropSide) / 2, (bh - cropSide) / 2, (bw + cropSide) / 2, (bh + cropSide) / 2)

        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(logoRect, 10f, 10f, Path.Direction.CW) })
        canvas.drawBitmap(
          logoBitmap,
          srcRect,
          logoRect,
          Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        canvas.restore()

        canvas.drawRoundRect(
          logoRect,
          10f,
          10f,
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ROYAL_BLUE.copyAlpha(90)
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
          },
        )
      }
    }

    val textLeft = logoRect.right + 10f
    val textMaxRight = 382f
    val maxTextW = textMaxRight - textLeft

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_NAVY
        textSize = 11.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    while (titlePaint.measureText("ONECLICK INTERNET BROADBAND SERVICES") > maxTextW && titlePaint.textSize > 8.5f) {
      titlePaint.textSize -= 0.2f
    }
    canvas.drawText("ONECLICK INTERNET BROADBAND SERVICES", textLeft, headerTop + 26f, titlePaint)

    val subPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 7.7f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val subWebPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ROYAL_BLUE
        textSize = 7.7f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    canvas.drawText(
      "Kalyan East, Maharashtra - 421306  •  Support: +91 7208749934",
      textLeft,
      headerTop + 42f,
      subPaint,
    )
    canvas.drawText(
      "Web: oneclickinternetbroadbandservices.com",
      textLeft,
      headerTop + 55f,
      subWebPaint,
    )

    // Top-Right Decorative Deep Royal Blue & Purple Wave Banner with glowing white Wi-Fi icons
    val bannerRect = RectF(392f, headerTop + 2f, rightX, headerTop + headerHeight - 2f)
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(bannerRect, 6f, 6f, Path.Direction.CW) })
    canvas.drawRect(
      bannerRect,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            bannerRect.left,
            bannerRect.top,
            bannerRect.right,
            bannerRect.bottom,
            intArrayOf(COLOR_DEEP_PURPLE, COLOR_ROYAL_PURPLE, COLOR_ROYAL_BLUE),
            null,
            Shader.TileMode.CLAMP,
          )
      },
    )

    // Decorative layered wave paths
    val waveStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(65, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.0f
      }
    val waveOffsets = listOf(12f, 24f, 36f, 48f)
    waveOffsets.forEachIndexed { idx, offset ->
      val wy = bannerRect.top + offset
      val wavePath =
        Path().apply {
          moveTo(bannerRect.left - 8f, wy + 6f)
          cubicTo(
            bannerRect.left + 44f,
            wy - 10f - idx * 2f,
            bannerRect.left + 110f,
            wy + 16f,
            bannerRect.right + 8f,
            wy - 4f,
          )
        }
      canvas.drawPath(wavePath, waveStroke)
    }

    // Subtle soft glow circles behind banner Wi-Fi signals
    val glowPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(38, 196, 181, 253)
      }
    canvas.drawCircle(bannerRect.left + 38f, bannerRect.top + 38f, 18f, glowPaint)
    canvas.drawCircle(bannerRect.left + 116f, bannerRect.top + 22f, 14f, glowPaint)
    canvas.drawCircle(bannerRect.right - 28f, bannerRect.bottom - 18f, 20f, glowPaint)

    // Crisp glowing white Wi-Fi signal icons across banner
    drawMiniWifiIcon(canvas, bannerRect.left + 30f, bannerRect.top + 34f, 8.5f, 0.92f)
    drawMiniWifiIcon(canvas, bannerRect.left + 74f, bannerRect.top + 18f, 7.0f, 0.80f)
    drawMiniWifiIcon(canvas, bannerRect.left + 106f, bannerRect.top + 46f, 9.5f, 0.95f)
    drawMiniWifiIcon(canvas, bannerRect.left + 146f, bannerRect.top + 24f, 7.5f, 0.85f)
    drawMiniWifiIcon(canvas, bannerRect.right - 22f, bannerRect.top + 50f, 6.2f, 0.72f)
    canvas.restore()
  }

  private fun drawMiddlePaymentStrip(
    canvas: Canvas,
    leftX: Float,
    graphicRightX: Float,
    rightX: Float,
    topY: Float,
    height: Float,
  ) {
    // Left Stylized Royal Blue & Purple Wi-Fi Network Graphic
    val gRect = RectF(leftX, topY, graphicRightX, topY + height)
    canvas.save()
    canvas.clipPath(Path().apply { addRoundRect(gRect, 8f, 8f, Path.Direction.CW) })
    canvas.drawRect(
      gRect,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            gRect.left,
            gRect.top,
            gRect.right,
            gRect.bottom,
            intArrayOf(COLOR_DEEP_NAVY, COLOR_ROYAL_PURPLE, COLOR_VIVID_VIOLET),
            null,
            Shader.TileMode.CLAMP,
          )
      },
    )

    // Concentric translucent fiber signal rings
    val ringPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.1f
      }
    val wcx = gRect.left + 58f
    val wcy = gRect.centerY() + 10f
    canvas.drawCircle(wcx, wcy, 24f, ringPaint)
    canvas.drawCircle(wcx, wcy, 38f, ringPaint)
    canvas.drawCircle(wcx, wcy, 52f, ringPaint)

    // Subtle geometric sparkle dots
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 224, 231, 255) }
    listOf(
      Pair(gRect.left + 16f, gRect.top + 16f),
      Pair(gRect.left + 104f, gRect.top + 14f),
      Pair(gRect.right - 18f, gRect.top + 20f),
      Pair(gRect.right - 26f, gRect.bottom - 14f),
      Pair(gRect.left + 22f, gRect.bottom - 16f),
    ).forEach { (dx, dy) ->
      canvas.drawCircle(dx, dy, 2.0f, dotPaint)
    }

    // Large glowing white Wi-Fi icon inside graphic card
    drawMiniWifiIcon(canvas, wcx, wcy + 2f, 22f, 1.0f)

    // Branded tagline inside graphic card
    canvas.drawText(
      "ONECLICK FIBER",
      gRect.left + 108f,
      gRect.top + 32f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_WHITE
        textSize = 10.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )
    canvas.drawText(
      "Ultra-Fast FTTH & IPTV",
      gRect.left + 108f,
      gRect.top + 45f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E0E7FF")
        textSize = 7.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      },
    )
    val chipRect = RectF(gRect.left + 108f, gRect.top + 54f, gRect.right - 14f, gRect.top + 70f)
    canvas.drawRoundRect(
      chipRect,
      8f,
      8f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(58, 255, 255, 255) },
    )
    canvas.drawText(
      "100% Secure Online Pay",
      chipRect.centerX(),
      chipRect.centerY() + 2.5f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_WHITE
        textSize = 6.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      },
    )
    canvas.restore()

    // Right Accepted Online Payment Options Panel
    val panelLeft = graphicRightX + 12f
    val panelW = rightX - panelLeft
    canvas.drawText(
      "Accepted Online Payment Options:",
      panelLeft,
      topY + 13f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_BODY
        textSize = 8.9f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )

    val boxGap = 6f
    val optY = topY + 20f
    val optH = 29f
    val w1 = panelW * 0.29f
    val w2 = panelW * 0.43f
    val w3 = panelW - w1 - w2 - boxGap * 2f

    val options =
      listOf(
        Triple(panelLeft, w1, "UPI / QR Code"),
        Triple(panelLeft + w1 + boxGap, w2, "RuPay / Debit & Credit Card"),
        Triple(panelLeft + w1 + w2 + boxGap * 2f, w3, "Net Banking"),
      )
    val optBorder =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ROYAL_PURPLE
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
      }
    val optText =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_DEEP_PURPLE
        textSize = 7.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    options.forEach { (ox, ow, label) ->
      val r = RectF(ox, optY, ox + ow, optY + optH)
      canvas.drawRoundRect(r, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_LAVENDER })
      canvas.drawRoundRect(r, 4f, 4f, optBorder)
      val lines = fitWordsWithoutSplitting(label, Paint(optText), ow - 10f, maxLines = 2)
      val startY = if (lines.size > 1) r.centerY() - 2f else r.centerY() + 2.6f
      lines.forEachIndexed { idx, line ->
        canvas.drawText(line, r.centerX(), startY + idx * 8.6f, optText)
      }
    }

    canvas.drawText(
      "Pay, renew or download official receipts anytime online via:",
      panelLeft,
      optY + optH + 15f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_INK_MUTED
        textSize = 7.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      },
    )

    // Small royal-blue globe icon + official URL
    val globeCx = panelLeft + 7f
    val globeCy = optY + optH + 27f
    val globePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ROYAL_PURPLE
        style = Paint.Style.STROKE
        strokeWidth = 0.9f
      }
    canvas.drawCircle(globeCx, globeCy, 6.2f, globePaint)
    canvas.drawOval(RectF(globeCx - 3f, globeCy - 6.2f, globeCx + 3f, globeCy + 6.2f), globePaint)
    canvas.drawLine(globeCx - 6.2f, globeCy, globeCx + 6.2f, globeCy, globePaint)

    canvas.drawText(
      "https://oneclickinternetbroadbandservices.com",
      panelLeft + 18f,
      globeCy + 2.9f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = COLOR_ROYAL_BLUE
        textSize = 8.4f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      },
    )
  }

  private fun drawMiniWifiIcon(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    alpha: Float,
  ) {
    val strokeW = maxOf(1.2f, radius * 0.14f)
    val a = (alpha * 255).toInt().coerceIn(0, 255)
    val glowStroke =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb((a * 0.35f).toInt(), 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = strokeW * 2.1f
        strokeCap = Paint.Cap.ROUND
      }
    val arcPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(a, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = strokeW
        strokeCap = Paint.Cap.ROUND
      }
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(a, 255, 255, 255) }

    listOf(0.42f, 0.71f, 1.0f).forEach { factor ->
      val r = radius * factor
      val arcRect = RectF(cx - r, cy - r, cx + r, cy + r)
      canvas.drawArc(arcRect, -135f, 90f, false, glowStroke)
      canvas.drawArc(arcRect, -135f, 90f, false, arcPaint)
    }
    canvas.drawCircle(cx, cy - radius * 0.04f, strokeW * 0.9f, dotPaint)
  }

  private fun drawCorporateRoundStamp(
    canvas: Canvas,
    cx: Float,
    cy: Float,
    radius: Float,
    centerBadge: String,
    accentColor: Int,
  ) {
    val stampColor = if (accentColor == COLOR_PAID_GREEN) COLOR_STAMP_BLUE else accentColor
    val alphaStamp = stampColor.copyAlpha(215)
    val softWash = stampColor.copyAlpha(18)

    // Subtle circular ink wash
    canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = softWash })

    // Double outer ring + crisp inner ring
    canvas.drawCircle(
      cx,
      cy,
      radius,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        style = Paint.Style.STROKE
        strokeWidth = 1.9f
      },
    )
    canvas.drawCircle(
      cx,
      cy,
      radius - 2.8f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        style = Paint.Style.STROKE
        strokeWidth = 0.75f
      },
    )
    canvas.drawCircle(
      cx,
      cy,
      radius - 11.2f,
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        style = Paint.Style.STROKE
        strokeWidth = 0.85f
      },
    )

    // Curved top & bottom text centered symmetrically along the circular band
    val textRadius = radius - 6.8f
    val arcRect = RectF(cx - textRadius, cy - textRadius, cx + textRadius, cy + textRadius)
    val topArcText = "ONECLICK INTERNET BROADBAND SERVICES"
    val bottomArcText = "• KALYAN EAST - 421306 •"

    val topPath = Path().apply { addArc(arcRect, 168f, 204f) }
    val bottomPath = Path().apply { addArc(arcRect, 168f, -156f) }

    val curvePaintTop =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        textSize = 4.65f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.03f
      }
    val curvePaintBottom =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        textSize = 4.85f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.05f
      }
    canvas.drawTextOnPath(topArcText, topPath, 0f, 1.8f, curvePaintTop)
    canvas.drawTextOnPath(bottomArcText, bottomPath, 0f, 1.8f, curvePaintBottom)

    // Horizontal double divider bars inside inner ring framing central badge
    val lineHalfW = radius - 13.5f
    val barPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = alphaStamp
        strokeWidth = 0.9f
      }
    canvas.drawLine(cx - lineHalfW, cy - 8.5f, cx + lineHalfW, cy - 8.5f, barPaint)
    canvas.drawLine(cx - lineHalfW, cy + 8.5f, cx + lineHalfW, cy + 8.5f, barPaint)

    val centerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor.copyAlpha(235)
        textSize = 6.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
      }
    while (centerPaint.measureText(centerBadge) > lineHalfW * 2f - 2f && centerPaint.textSize > 4.2f) {
      centerPaint.textSize -= 0.25f
    }
    canvas.drawText(centerBadge, cx, cy + 2.3f, centerPaint)
  }

  /**
   * Loads the user's authentic ink signature image and knocks out the off-white paper
   * background (plus excluding the faint far-left smudge dot) so only clean royal-blue
   * ink strokes render on the white A4 invoice.
   */
  private fun drawCleanSignatureBitmap(
    context: Context,
    canvas: Canvas,
    targetRect: RectF,
  ) {
    runCatching {
      val sig = getOrDecodeSignature(context) ?: return
      val aspect = sig.aspect
      val availW = targetRect.width()
      val availH = targetRect.height()
      val drawW: Float
      val drawH: Float
      if (availW / availH > aspect) {
        drawH = availH
        drawW = availH * aspect
      } else {
        drawW = availW
        drawH = availW / aspect
      }
      val destLeft = targetRect.centerX() - drawW / 2f
      val destTop = targetRect.bottom - drawH
      val destRect = RectF(destLeft, destTop, destLeft + drawW, destTop + drawH)
      canvas.drawBitmap(
        sig.bitmap,
        sig.srcRect,
        destRect,
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
      )
    }
  }

  private fun Int.copyAlpha(alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(this), Color.green(this), Color.blue(this))

  // ---------------------------------------------------------------------------
  // TEXT WRAPPING & INDIAN RUPEES AMOUNT-IN-WORDS HELPERS
  // ---------------------------------------------------------------------------

  /**
   * Wraps text cleanly on word boundaries without EVER splitting a word across lines.
   * Smoothly decreases paint.textSize down to 6.0f only if needed so every single word fits.
   */
  private fun fitWordsWithoutSplitting(
    text: String,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int = 3,
  ): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return listOf("—")

    while (paint.textSize > 6.0f) {
      val lines = mutableListOf<String>()
      var current = StringBuilder()
      var fitsAllWords = true
      for (word in words) {
        if (paint.measureText(word) > maxWidth) {
          fitsAllWords = false
          break
        }
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth) {
          current = StringBuilder(candidate)
        } else {
          lines.add(current.toString())
          current = StringBuilder(word)
        }
      }
      if (current.isNotEmpty()) lines.add(current.toString())
      if (fitsAllWords && lines.size <= maxLines) {
        return lines
      }
      paint.textSize -= 0.35f
    }

    // Final safety wrap on words only
    val fallback = mutableListOf<String>()
    var cur = StringBuilder()
    for (word in words) {
      val candidate = if (cur.isEmpty()) word else "$cur $word"
      if (paint.measureText(candidate) <= maxWidth || cur.isEmpty()) {
        cur = StringBuilder(candidate)
      } else {
        fallback.add(cur.toString())
        cur = StringBuilder(word)
      }
    }
    if (cur.isNotEmpty()) fallback.add(cur.toString())
    return fallback
  }

  private fun wrapTextByWordsFit(
    text: String,
    paint: Paint,
    maxWidth: Float,
    minSize: Float = 6.6f,
  ): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return listOf("—")
    val longestWord = words.maxByOrNull { paint.measureText(it) }.orEmpty()
    while (paint.measureText(longestWord) > maxWidth && paint.textSize > minSize) {
      paint.textSize -= 0.25f
    }
    return wrapTextBreakLongTokens(text, paint, maxWidth)
  }

  /**
   * Wraps normally on word boundaries, and only breaks an ultra-long spaceless token
   * (such as a 30-character UTR / Bank Ref / Email) across lines so zero text overflows borders.
   */
  private fun wrapTextBreakLongTokens(text: String, paint: Paint, maxWidth: Float): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return listOf("—")
    val lines = mutableListOf<String>()
    var current = StringBuilder()

    fun flushCurrent() {
      if (current.isNotEmpty()) {
        lines.add(current.toString())
        current = StringBuilder()
      }
    }

    for (word in words) {
      val candidate = if (current.isEmpty()) word else "$current $word"
      if (paint.measureText(candidate) <= maxWidth) {
        current = StringBuilder(candidate)
      } else {
        flushCurrent()
        if (paint.measureText(word) <= maxWidth) {
          current = StringBuilder(word)
        } else {
          // Break spaceless long token strictly at width boundary
          var remaining = word
          while (remaining.isNotEmpty()) {
            var count = remaining.length
            while (count > 1 && paint.measureText(remaining.substring(0, count)) > maxWidth) {
              count--
            }
            lines.add(remaining.substring(0, count))
            remaining = remaining.substring(count)
          }
        }
      }
    }
    flushCurrent()
    return lines
  }

  internal fun amountInWordsIndian(amount: Double): String {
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

  private fun clipToWidth(text: String, paint: Paint, maxWidth: Float): String {
    if (paint.measureText(text) <= maxWidth) return text
    var end = text.length
    while (end > 3 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
      end--
    }
    return text.substring(0, end) + "…"
  }

  // ---------------------------------------------------------------------------
  // PRINT, SHARE, VIEW & DIRECT DOWNLOAD (.pdf) ACTIONS
  // ---------------------------------------------------------------------------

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
          CoroutineScope(Dispatchers.IO).launch {
            if (cancellationSignal?.isCanceled == true) {
              runCatching { destination.close() }
              callback.onWriteCancelled()
              return@launch
            }
            runCatching {
              destination.use { pfd ->
                FileInputStream(pdfFile).use { input ->
                  FileOutputStream(pfd.fileDescriptor).use { output ->
                    input.copyTo(output)
                  }
                }
              }
            }.onSuccess {
              callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            }.onFailure { error ->
              callback.onWriteFailed(error.message)
            }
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

  /**
   * Directly saves the generated `.pdf` into the device's public Downloads folder.
   * Uses [MediaStore.Downloads.EXTERNAL_CONTENT_URI] with IS_PENDING atomicity on API 29+.
   */
  fun savePdfToDownloads(context: Context, sourceFile: File, fileName: String): File? {
    val cleanName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf"
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val contentValues =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
          }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
        if (uri != null) {
          try {
            resolver.openOutputStream(uri)?.use { outputStream ->
              sourceFile.inputStream().use { inputStream ->
                inputStream.copyTo(outputStream)
              }
            } ?: run {
              resolver.delete(uri, null, null)
              return null
            }
            contentValues.clear()
            contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)
            sourceFile
          } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
          }
        } else {
          null
        }
      } else {
        val downloadsDir =
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloadsDir.mkdirs()
        val destinationFile = File(downloadsDir, cleanName)
        sourceFile.copyTo(destinationFile, overwrite = true)
        destinationFile
      }
    } catch (_: Exception) {
      null
    }
  }

  fun saveFileToUri(context: Context, sourceFile: File, targetUri: Uri): Boolean {
    return try {
      context.contentResolver.openOutputStream(targetUri)?.use { outputStream ->
        sourceFile.inputStream().use { inputStream ->
          inputStream.copyTo(outputStream)
        }
      } != null
    } catch (_: Exception) {
      false
    }
  }

  fun saveAnyFileToDownloads(
    context: Context,
    sourceFile: File,
    displayName: String,
    mimeType: String = "application/octet-stream",
  ): File? {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val contentValues =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
          }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
        if (uri != null) {
          try {
            resolver.openOutputStream(uri)?.use { outputStream ->
              sourceFile.inputStream().use { inputStream ->
                inputStream.copyTo(outputStream)
              }
            } ?: run {
              resolver.delete(uri, null, null)
              return null
            }
            contentValues.clear()
            contentValues.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, contentValues, null, null)
            sourceFile
          } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            null
          }
        } else {
          null
        }
      } else {
        val downloadsDir =
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        downloadsDir.mkdirs()
        val destinationFile = File(downloadsDir, displayName)
        sourceFile.copyTo(destinationFile, overwrite = true)
        destinationFile
      }
    } catch (_: Exception) {
      null
    }
  }
}
