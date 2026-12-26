package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownloadDone
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.notifications.NoticeAttachmentDownloader
import com.example.receipt.PdfReceiptGenerator
import com.example.ui.theme.VerificationSuccessEmerald
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Data payload describing a document, KYC file, or notification attachment to preview.
 */
data class DocumentPreviewPayload(
  val title: String,
  val fileName: String,
  val mimeType: String? = null,
  val sourceUri: Uri? = null,
  val sourceFile: File? = null,
  val remoteUrl: String? = null,
  val subtitleExtra: String? = null,
  val requireHttps: Boolean = false,
)

/**
 * Universal In-App Document Preview Modal.
 * Opens full screen before saving to storage:
 * - High-DPI rendered PDF pages using [PdfRenderer]
 * - High-resolution image preview using Coil
 * - APK / document inspection card with package details
 * - Sleek action bar with:
 *   - "💾 Save As" (SAF picker via [ActivityResultContracts.CreateDocument])
 *   - "⬇️ Save to Downloads" (direct saving to public Downloads)
 *   - "📤 Share" (via [Intent.ACTION_SEND] and [FileProvider])
 */
@Composable
fun DocumentPreviewModal(
  payload: DocumentPreviewPayload,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val scope = rememberCoroutineScope()

  var resolvedLocalFile by remember { mutableStateOf<File?>(payload.sourceFile) }
  var isLoadingFile by remember { mutableStateOf(false) }
  var loadingErrorMessage by remember { mutableStateOf<String?>(null) }

  val effectiveMimeType = remember(payload.fileName, payload.mimeType) {
    payload.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
      ?: NoticeAttachmentDownloader.resolveMimeType(payload.fileName, null)
      ?: "application/octet-stream"
  }

  val isPdf = remember(payload.fileName, effectiveMimeType) {
    payload.fileName.endsWith(".pdf", ignoreCase = true) ||
      effectiveMimeType.contains("pdf", ignoreCase = true)
  }

  val isImage = remember(payload.fileName, effectiveMimeType) {
    effectiveMimeType.startsWith("image/", ignoreCase = true) ||
      payload.fileName.endsWith(".jpg", ignoreCase = true) ||
      payload.fileName.endsWith(".jpeg", ignoreCase = true) ||
      payload.fileName.endsWith(".png", ignoreCase = true) ||
      payload.fileName.endsWith(".webp", ignoreCase = true)
  }

  val isApk = remember(payload.fileName, effectiveMimeType) {
    payload.fileName.endsWith(".apk", ignoreCase = true) ||
      effectiveMimeType.contains("package-archive", ignoreCase = true)
  }

  // Ensure remote URLs or content URIs are copied/cached to a local file for PDF rendering and sharing
  LaunchedEffect(payload) {
    if (resolvedLocalFile == null) {
      if (!payload.remoteUrl.isNullOrBlank()) {
        isLoadingFile = true
        loadingErrorMessage = null
        val res = NoticeAttachmentDownloader.cacheAttachmentForPreview(
          context = context,
          attachmentUrl = payload.remoteUrl,
          attachmentName = payload.fileName,
          requireHttps = payload.requireHttps,
        )
        res.onSuccess { file ->
          resolvedLocalFile = file
          isLoadingFile = false
        }.onFailure { err ->
          isLoadingFile = false
          loadingErrorMessage = err.localizedMessage ?: "Failed to load attachment for preview."
        }
      } else if (payload.sourceUri != null) {
        isLoadingFile = true
        loadingErrorMessage = null
        withContext(Dispatchers.IO) {
          runCatching {
            val dir = File(context.cacheDir, "kyc").apply { mkdirs() }
            val cleanName = payload.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(dir, cleanName)
            context.contentResolver.openInputStream(payload.sourceUri)?.use { input ->
              FileOutputStream(target).use { output ->
                input.copyTo(output)
              }
            }
            target
          }.onSuccess { file ->
            resolvedLocalFile = file
            isLoadingFile = false
          }.onFailure { err ->
            isLoadingFile = false
            loadingErrorMessage = err.localizedMessage ?: "Failed to read local document."
          }
        }
      }
    }
  }

  // Bitmaps for rendered PDF pages (multi-page support, memory-safe cap)
  var renderedPdfPages by remember(resolvedLocalFile?.absolutePath) { mutableStateOf<List<Bitmap>>(emptyList()) }
  var totalPdfPageCount by remember(resolvedLocalFile?.absolutePath) { mutableStateOf(0) }
  var isRenderingPdf by remember(resolvedLocalFile?.absolutePath) { mutableStateOf(false) }

  LaunchedEffect(resolvedLocalFile?.absolutePath, isPdf) {
    if (isPdf && resolvedLocalFile != null && resolvedLocalFile?.exists() == true) {
      isRenderingPdf = true
      val (pages, totalCount) = withContext(Dispatchers.IO) {
        renderPdfPages(resolvedLocalFile!!)
      }
      renderedPdfPages = pages
      totalPdfPageCount = totalCount
      isRenderingPdf = false
    }
  }

  DisposableEffect(renderedPdfPages) {
    val pages = renderedPdfPages
    onDispose {
      pages.forEach { bmp ->
        if (!bmp.isRecycled) {
          bmp.recycle()
        }
      }
    }
  }

  // Native SAF "Save As" launcher
  val saveAsLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument(effectiveMimeType),
    ) { targetUri ->
      if (targetUri != null) {
        val srcFile = resolvedLocalFile
        val success = if (srcFile != null && srcFile.exists()) {
          PdfReceiptGenerator.saveFileToUri(context, srcFile, targetUri)
        } else if (payload.sourceUri != null) {
          try {
            context.contentResolver.openInputStream(payload.sourceUri)?.use { input ->
              context.contentResolver.openOutputStream(targetUri)?.use { output ->
                input.copyTo(output)
              }
            } != null
          } catch (_: Exception) {
            false
          }
        } else {
          false
        }
        Toast.makeText(
          context,
          if (success) "✅ Saved ${payload.fileName} to chosen folder" else "Failed to save file",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    BackHandler { onDismiss() }

    Scaffold(
      modifier = Modifier.fillMaxSize().testTag("document_preview_modal"),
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
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OneClickBackButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("doc_preview_back_button"),
              )
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = payload.title,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = payload.fileName + (payload.subtitleExtra?.let { " • $it" } ?: ""),
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                  color = colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("doc_preview_filename"),
                )
              }
              if (resolvedLocalFile != null && !isApk) {
                IconButton(
                  onClick = {
                    val file = resolvedLocalFile
                    if (file != null) {
                      NoticeAttachmentDownloader.shareFile(
                        context = context,
                        file = file,
                        displayName = payload.fileName,
                        mimeType = effectiveMimeType,
                      )
                    }
                  },
                  modifier = Modifier.testTag("doc_preview_top_share_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share",
                    tint = colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))
          }
        }
      },
      bottomBar = {
        Surface(
          color = colorScheme.surface,
          shadowElevation = 8.dp,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 12.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              // Action buttons row: "💾 Save As", "⬇️ Save to Downloads", "📤 Share"
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                // "💾 Save As"
                Button(
                  onClick = { saveAsLauncher.launch(payload.fileName) },
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.primaryContainer,
                      contentColor = colorScheme.onPrimaryContainer,
                    ),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                  modifier =
                    Modifier.weight(1f)
                      .heightIn(min = 50.dp)
                      .testTag("doc_preview_save_as_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.SaveAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Save As",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                // "⬇️ Save to Downloads"
                Button(
                  onClick = {
                    val file = resolvedLocalFile
                    if (file != null && file.exists()) {
                      val saved = PdfReceiptGenerator.saveAnyFileToDownloads(
                        context = context,
                        sourceFile = file,
                        displayName = payload.fileName,
                        mimeType = effectiveMimeType,
                      )
                      Toast.makeText(
                        context,
                        if (saved != null) "✅ Saved to Downloads" else "Failed to save file",
                        Toast.LENGTH_SHORT,
                      ).show()
                    } else {
                      Toast.makeText(context, "Preparing file, please wait...", Toast.LENGTH_SHORT).show()
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.primary,
                      contentColor = colorScheme.onPrimary,
                    ),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                  modifier =
                    Modifier.weight(1f)
                      .heightIn(min = 50.dp)
                      .testTag("doc_preview_download_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Download",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                // "📤 Share"
                Button(
                  onClick = {
                    val file = resolvedLocalFile
                    if (file != null && file.exists()) {
                      val shared = NoticeAttachmentDownloader.shareFile(
                        context = context,
                        file = file,
                        displayName = payload.fileName,
                        mimeType = effectiveMimeType,
                      )
                      if (!shared) {
                        Toast.makeText(context, "No app available to share this file", Toast.LENGTH_SHORT).show()
                      }
                    } else {
                      Toast.makeText(context, "File is loading, please try again", Toast.LENGTH_SHORT).show()
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.secondary,
                      contentColor = colorScheme.onSecondary,
                    ),
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                  modifier =
                    Modifier.weight(1f)
                      .heightIn(min = 50.dp)
                      .testTag("doc_preview_share_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text = "Share",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              // Special extra action for APKs: "⚡ Install APK"
              if (isApk && resolvedLocalFile != null) {
                Button(
                  onClick = {
                    resolvedLocalFile?.let { apkFile ->
                      NoticeAttachmentDownloader.installApk(context, apkFile)
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = VerificationSuccessEmerald,
                      contentColor = Color.White,
                    ),
                  contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("doc_preview_install_apk_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text(
                    text = "⚡ Install APK",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier.fillMaxSize()
            .background(colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(innerPadding)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
        when {
          isLoadingFile -> {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              CircularProgressIndicator(color = colorScheme.primary)
              Text(
                text = "Loading document for preview…",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = colorScheme.onSurfaceVariant,
              )
            }
          }

          loadingErrorMessage != null -> {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = colorScheme.errorContainer,
              modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = "Could Not Open Preview",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onErrorContainer,
                )
                Text(
                  text = loadingErrorMessage ?: "Unknown error loading file.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = colorScheme.onErrorContainer,
                )
              }
            }
          }

          isPdf -> {
            when {
              isRenderingPdf -> {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(color = colorScheme.primary)
                }
              }

              renderedPdfPages.isNotEmpty() -> {
                Column(
                  modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  renderedPdfPages.forEachIndexed { idx, bmp ->
                    if (!bmp.isRecycled) {
                      val pageAspectRatio =
                        (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                          .coerceIn(0.45f, 2.2f)
                      Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.4f)),
                        modifier =
                          Modifier.fillMaxWidth()
                            .aspectRatio(pageAspectRatio),
                      ) {
                        Image(
                          bitmap = bmp.asImageBitmap(),
                          contentDescription = "${payload.fileName} page ${idx + 1}",
                          contentScale = ContentScale.Fit,
                          modifier = Modifier.fillMaxSize(),
                        )
                      }
                      if (totalPdfPageCount > 1) {
                        Surface(
                          shape = RoundedCornerShape(50),
                          color = colorScheme.surfaceVariant,
                        ) {
                          Text(
                            text = "Page ${idx + 1} of $totalPdfPageCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                          )
                        }
                      }
                    }
                  }
                  if (totalPdfPageCount > renderedPdfPages.size) {
                    Text(
                      text = "Showing first ${renderedPdfPages.size} of $totalPdfPageCount pages. Use Save As or Download to view all pages.",
                      style = MaterialTheme.typography.labelSmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }

              else -> {
                // Fallback PDF Card
                Surface(
                  shape = RoundedCornerShape(14.dp),
                  color = colorScheme.surface,
                  shadowElevation = 4.dp,
                  border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.35f)),
                  modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.PictureAsPdf,
                      contentDescription = null,
                      tint = colorScheme.primary,
                      modifier = Modifier.size(56.dp),
                    )
                    Text(
                      text = payload.fileName,
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                    )
                    Text(
                      text = "PDF document ready. Use 'Save As', 'Downloads', or 'Share' below.",
                      style = MaterialTheme.typography.bodyMedium,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          isImage -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colorScheme.surface,
              shadowElevation = 4.dp,
              border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.35f)),
              modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            ) {
              val model = resolvedLocalFile ?: payload.sourceUri ?: payload.remoteUrl
              AsyncImage(
                model =
                  ImageRequest.Builder(context)
                    .data(model)
                    .crossfade(true)
                    .build(),
                contentDescription = payload.fileName,
                contentScale = ContentScale.Fit,
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(8.dp)
                    .heightIn(min = 200.dp, max = 560.dp),
              )
            }
          }

          else -> {
            // General Document / APK Info Card
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = colorScheme.surface,
              shadowElevation = 4.dp,
              border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.35f)),
              modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = if (isApk) Icons.Rounded.Android else Icons.Rounded.Description,
                  contentDescription = null,
                  tint = if (isApk) VerificationSuccessEmerald else colorScheme.primary,
                  modifier = Modifier.size(56.dp),
                )
                Text(
                  text = payload.fileName,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                )
                Text(
                  text = "Type: $effectiveMimeType",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                  color = colorScheme.onSurfaceVariant,
                )
                resolvedLocalFile?.let { file ->
                  val sizeKb = file.length() / 1024.0
                  val sizeText = if (sizeKb >= 1024.0) {
                    String.format(Locale.US, "%.1f MB", sizeKb / 1024.0)
                  } else {
                    String.format(Locale.US, "%.0f KB", sizeKb.coerceAtLeast(1.0))
                  }
                  Text(
                    text = "File Size: $sizeText",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

private const val MAX_PREVIEW_PDF_PAGES = 20

private fun renderPdfPages(pdfFile: File): Pair<List<Bitmap>, Int> {
  if (!pdfFile.exists() || pdfFile.length() <= 0L) return emptyList<Bitmap>() to 0
  return runCatching {
    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        val total = renderer.pageCount
        if (total <= 0) return@use emptyList<Bitmap>() to 0
        val countToRender = total.coerceAtMost(MAX_PREVIEW_PDF_PAGES)
        val scale = if (countToRender <= 3) 2.2f else if (countToRender <= 8) 1.6f else 1.2f
        val bitmaps = mutableListOf<Bitmap>()
        for (i in 0 until countToRender) {
          renderer.openPage(i).use { page ->
            val maxDim = 2200
            val rawW = (page.width * scale).toInt().coerceAtLeast(1)
            val rawH = (page.height * scale).toInt().coerceAtLeast(1)
            val factor =
              if (rawW > maxDim || rawH > maxDim) {
                maxDim.toFloat() / maxOf(rawW, rawH).toFloat()
              } else {
                1f
              }
            val width = (rawW * factor).toInt().coerceAtLeast(1)
            val height = (rawH * factor).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(AndroidColor.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmaps.add(bitmap)
          }
        }
        bitmaps to total
      }
    }
  }.getOrDefault(emptyList<Bitmap>() to 0)
}
