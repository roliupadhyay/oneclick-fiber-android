package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PaymentRecord
import com.example.receipt.PdfReceiptGenerator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure native In-App A4 Invoice Viewer with top-left "← Back" button, hardware/gesture
 * [BackHandler], high-DPI [PdfRenderer] page rendering, and 1-tap Print / Download / Share actions.
 */
@Composable
fun A4InvoiceViewerModal(
  payment: PaymentRecord,
  pdfFile: File,
  onBackClick: () -> Unit,
  onDownloadPdfClick: (Context, PaymentRecord) -> Unit,
  onPrintClick: (Activity, PaymentRecord) -> Unit,
  onShareClick: (Context, PaymentRecord) -> Unit,
  onOpenExternalClick: (Context, File) -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var renderedBitmap by remember(pdfFile.absolutePath) { mutableStateOf<Bitmap?>(null) }
  var isRendering by remember(pdfFile.absolutePath) { mutableStateOf(true) }

  LaunchedEffect(pdfFile.absolutePath, pdfFile.lastModified()) {
    isRendering = true
    renderedBitmap =
      withContext(Dispatchers.IO) {
        renderFirstPageToBitmap(pdfFile)
      }
    isRendering = false
  }

  DisposableEffect(renderedBitmap) {
    val bmp = renderedBitmap
    onDispose {
      if (bmp != null && !bmp.isRecycled) {
        bmp.recycle()
      }
    }
  }

  Dialog(
    onDismissRequest = onBackClick,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
      ),
  ) {
    BackHandler { onBackClick() }

    Scaffold(
      modifier = Modifier.fillMaxSize().testTag("a4_invoice_viewer_modal"),
      containerColor = colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        Surface(
          color = colorScheme.surface,
          shadowElevation = 2.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OneClickBackButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("invoice_viewer_back_button"),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Official A4 Invoice",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${payment.displayInvoiceNo} • ${payment.displayTrackId}",
                  style =
                    MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                  color = colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
          }
        }
      },
      bottomBar = {
        Surface(
          color = colorScheme.surface,
          shadowElevation = 6.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Button(
                onClick = { onDownloadPdfClick(context, payment) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("invoice_viewer_download_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Download,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Download PDF",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              Button(
                onClick = {
                  context.findActivityOrNull()?.let { activity ->
                    onPrintClick(activity, payment)
                  }
                },
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.secondary,
                    contentColor = colorScheme.onSecondary,
                  ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier =
                  Modifier.weight(1.1f)
                    .heightIn(min = 48.dp)
                    .testTag("invoice_viewer_print_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Print,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Print A4 Invoice",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }

              OutlinedButton(
                onClick = { onShareClick(context, payment) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colorScheme.outline),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier =
                  Modifier.heightIn(min = 48.dp).testTag("invoice_viewer_share_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Share,
                  contentDescription = "Share A4 Invoice PDF",
                  modifier = Modifier.size(18.dp),
                )
              }

              OutlinedButton(
                onClick = { onOpenExternalClick(context, pdfFile) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colorScheme.outline),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier =
                  Modifier.heightIn(min = 48.dp).testTag("invoice_viewer_external_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                  contentDescription = "Open in PDF app",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
        val pageAspectRatio =
          PdfReceiptGenerator.A4_WIDTH_POINTS.toFloat() /
            PdfReceiptGenerator.A4_HEIGHT_POINTS.toFloat()

        when {
          isRendering -> {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = colorScheme.primary)
            }
          }

          renderedBitmap != null && renderedBitmap?.isRecycled == false -> {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = Color.White,
              shadowElevation = 6.dp,
              border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.4f)),
              modifier =
                Modifier.widthIn(max = 640.dp)
                  .fillMaxWidth()
                  .aspectRatio(pageAspectRatio),
            ) {
              Image(
                bitmap = renderedBitmap!!.asImageBitmap(),
                contentDescription = "Official A4 Invoice ${payment.displayInvoiceNo}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
              )
            }
          }

          else -> {
            // Safe structured summary fallback when PdfRenderer is unsupported on host JVM
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color.White,
              shadowElevation = 4.dp,
              border = BorderStroke(1.dp, colorScheme.outline),
              modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "ONECLICK INTERNET BROADBAND SERVICES",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                  color = colorScheme.primary,
                )
                Text(
                  text = "OFFICIAL INVOICE / PAYMENT RECEIPT",
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color = Color(0xFF3B0764),
                )
                HorizontalDivider()
                Text("Invoice No: ${payment.displayInvoiceNo}", style = MaterialTheme.typography.bodyMedium)
                Text("Track ID: ${payment.displayTrackId}", style = MaterialTheme.typography.bodyMedium)
                Text("Plan / Service: ${payment.displayItemDescription}", style = MaterialTheme.typography.bodyMedium)
                Text("Amount: ${payment.displayAmountFormatted} (No Extra GST)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text("Gateway: ${payment.displayPaymentMode}", style = MaterialTheme.typography.bodySmall)
                Text("UTR / Bank Ref: ${payment.displayUtr}", style = MaterialTheme.typography.bodySmall)
                Text("Status: ${payment.displayStatusLabel}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
              }
            }
          }
        }
      }
    }
  }
}

private fun renderFirstPageToBitmap(pdfFile: File): Bitmap? {
  if (!pdfFile.exists() || pdfFile.length() <= 0L) return null
  return runCatching {
    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        if (renderer.pageCount <= 0) return@use null
        renderer.openPage(0).use { page ->
          val scale = 2.5f
          val width = (page.width * scale).toInt().coerceAtLeast(1)
          val height = (page.height * scale).toInt().coerceAtLeast(1)
          val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
          bitmap.eraseColor(AndroidColor.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          bitmap
        }
      }
    }
  }.getOrNull()
}

private tailrec fun Context.findActivityOrNull(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
  }
