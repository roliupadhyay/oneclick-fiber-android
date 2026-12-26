package com.example.notifications

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.update.ApkUpdateDownloader
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Downloads operator-attached notice files (PDFs, APKs, images, documents) directly into the
 * device's public Downloads folder via [DownloadManager], displays the system download progress/
 * completion notification, and automatically opens the file once completed.
 */
object NoticeAttachmentDownloader {
  private const val TAG = "NoticeAttachmentDl"
  private const val POLL_INTERVAL_MS = 600L
  private const val MAX_POLL_ITERATIONS = 300 // ~3 minutes max

  fun enqueueDownloadAndAutoOpen(
    context: Context,
    scope: CoroutineScope,
    attachmentUrl: String,
    attachmentName: String,
    onStatusMessage: (String) -> Unit,
  ): Result<String> {
    val cleanUrl = attachmentUrl.trim()
    if (
      !cleanUrl.startsWith("https://", ignoreCase = true) &&
        !cleanUrl.startsWith("http://", ignoreCase = true)
    ) {
      val errorMsg = "Attachment download link must use HTTP or HTTPS."
      onStatusMessage(errorMsg)
      return Result.failure(IllegalArgumentException(errorMsg))
    }

    val appContext = context.applicationContext ?: context
    val safeFileName = sanitizeFileName(attachmentName = attachmentName, url = cleanUrl)
    val initialMimeType = resolveMimeType(fileName = safeFileName, reportedMimeType = null)

    val downloadManager =
      appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        ?: run {
          val errorMsg = "Android Download Manager is unavailable on this device."
          onStatusMessage(errorMsg)
          return Result.failure(IllegalStateException(errorMsg))
        }

    val request =
      DownloadManager.Request(Uri.parse(cleanUrl)).apply {
        setTitle(safeFileName)
        setDescription("Downloading from OneClick Fiber")
        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        setAllowedOverMetered(true)
        setAllowedOverRoaming(true)
        if (!initialMimeType.isNullOrBlank()) {
          setMimeType(initialMimeType)
        }
        try {
          setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeFileName)
        } catch (secError: SecurityException) {
          Log.w(TAG, "Public Downloads destination rejected, using app external dir: ${secError.message}")
          setDestinationInExternalFilesDir(
            appContext,
            Environment.DIRECTORY_DOWNLOADS,
            safeFileName,
          )
        }
      }

    val downloadId =
      try {
        downloadManager.enqueue(request)
      } catch (e: Exception) {
        val errorMsg = "Could not start download: ${e.message ?: "Unknown error"}"
        onStatusMessage(errorMsg)
        return Result.failure(e)
      }

    observeCompletionAndOpen(
      appContext = appContext,
      scope = scope,
      downloadManager = downloadManager,
      downloadId = downloadId,
      fileName = safeFileName,
      fallbackMimeType = initialMimeType,
      onStatusMessage = onStatusMessage,
    )

    return Result.success(safeFileName)
  }

  private fun observeCompletionAndOpen(
    appContext: Context,
    scope: CoroutineScope,
    downloadManager: DownloadManager,
    downloadId: Long,
    fileName: String,
    fallbackMimeType: String?,
    onStatusMessage: (String) -> Unit,
  ) {
    val handled = AtomicBoolean(false)
    var receiverRegistered = false
    lateinit var receiver: BroadcastReceiver

    fun unregisterQuietly() {
      if (receiverRegistered) {
        receiverRegistered = false
        runCatching { appContext.unregisterReceiver(receiver) }
      }
    }

    suspend fun checkOnceAndHandleIfTerminal(): Boolean {
      val snapshot = queryDownloadStatus(downloadManager, downloadId) ?: return false
      when (snapshot.status) {
        DownloadManager.STATUS_SUCCESSFUL -> {
          if (handled.compareAndSet(false, true)) {
            unregisterQuietly()
            val contentUri =
              runCatching { downloadManager.getUriForDownloadedFile(downloadId) }.getOrNull()
                ?: snapshot.localUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val resolvedMime =
              resolveMimeType(fileName = fileName, reportedMimeType = snapshot.mediaType)
                ?: fallbackMimeType
                ?: "*/*"
            withContext(Dispatchers.Main) {
              openDownloadedContent(
                appContext = appContext,
                contentUri = contentUri,
                fileName = fileName,
                mimeType = resolvedMime,
                onStatusMessage = onStatusMessage,
              )
            }
          }
          return true
        }
        DownloadManager.STATUS_FAILED -> {
          if (handled.compareAndSet(false, true)) {
            unregisterQuietly()
            withContext(Dispatchers.Main) {
              onStatusMessage("Download failed for $fileName. Please check your connection and try again.")
            }
          }
          return true
        }
        else -> return false
      }
    }

    receiver =
      object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
          if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
          val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
          if (completedId != downloadId) return
          scope.launch(Dispatchers.IO) { checkOnceAndHandleIfTerminal() }
        }
      }

    runCatching {
      ContextCompat.registerReceiver(
        appContext,
        receiver,
        IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
        ContextCompat.RECEIVER_EXPORTED,
      )
      receiverRegistered = true
    }.onFailure { error ->
      Log.w(TAG, "Unable to register DownloadManager receiver; relying on polling: ${error.message}")
    }

    scope.launch(Dispatchers.IO) {
      try {
        repeat(MAX_POLL_ITERATIONS) {
          if (handled.get()) return@launch
          if (checkOnceAndHandleIfTerminal()) return@launch
          delay(POLL_INTERVAL_MS)
        }
      } finally {
        unregisterQuietly()
      }
    }
  }

  private fun openDownloadedContent(
    appContext: Context,
    contentUri: Uri?,
    fileName: String,
    mimeType: String,
    onStatusMessage: (String) -> Unit,
  ) {
    if (contentUri == null) {
      onStatusMessage("✅ Saved $fileName to Downloads.")
      return
    }

    val isApk =
      mimeType.equals("application/vnd.android.package-archive", ignoreCase = true) ||
        fileName.lowercase(Locale.ROOT).endsWith(".apk")

    if (isApk && !ApkUpdateDownloader.canRequestPackageInstalls(appContext)) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val permIntent =
          Intent(
              Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
              Uri.parse("package:${appContext.packageName}"),
            )
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { appContext.startActivity(permIntent) }
      }
      onStatusMessage("✅ Saved $fileName to Downloads. Allow 'Install unknown apps' to open it.")
      return
    }

    val effectiveMime = if (isApk) "application/vnd.android.package-archive" else mimeType
    val viewIntent =
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(contentUri, effectiveMime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isApk) {
          putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
      }

    val launched =
      runCatching {
        appContext.startActivity(viewIntent)
        true
      }.getOrElse {
        runCatching {
          val chooser =
            Intent.createChooser(viewIntent, "Open $fileName").apply {
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
          appContext.startActivity(chooser)
          true
        }.getOrDefault(false)
      }

    if (launched) {
      onStatusMessage("✅ Downloaded $fileName to Downloads.")
    } else {
      onStatusMessage("✅ Saved $fileName to Downloads folder.")
    }
  }

  private data class DownloadSnapshot(
    val status: Int,
    val mediaType: String?,
    val localUri: String?,
  )

  private fun queryDownloadStatus(
    downloadManager: DownloadManager,
    downloadId: Long,
  ): DownloadSnapshot? {
    val query = DownloadManager.Query().setFilterById(downloadId)
    return runCatching {
      downloadManager.query(query)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
        val mimeIdx = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)
        val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        DownloadSnapshot(
          status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1,
          mediaType = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null,
          localUri = if (localUriIdx >= 0) cursor.getString(localUriIdx) else null,
        )
      }
    }.getOrNull()
  }

  fun sanitizeFileName(attachmentName: String, url: String): String {
    val urlTail =
      url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    val candidate =
      attachmentName.trim().ifBlank { urlTail }.ifBlank { "OneClick_Attachment" }

    val cleaned =
      candidate
        .replace('/', '_')
        .replace('\\', '_')
        .replace("..", "_")
        .filter { ch -> ch >= ' ' && ch != '\u007F' }
        .trim()
        .ifBlank { "OneClick_Attachment" }

    // Preserve extension from URL if attachmentName lacks one
    if (!cleaned.contains('.')) {
      val urlExt = urlTail.substringAfterLast('.', missingDelimiterValue = "").trim()
      if (urlExt.isNotEmpty() && urlExt.length <= 6 && urlExt.all { it.isLetterOrDigit() }) {
        return "$cleaned.$urlExt"
      }
    }
    return cleaned
  }

  fun resolveMimeType(fileName: String, reportedMimeType: String?): String? {
    val ext = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
    return when (ext) {
      "apk" -> "application/vnd.android.package-archive"
      "pdf" -> "application/pdf"
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "txt" -> "text/plain"
      else -> {
        val fromExt =
          if (ext.isNotEmpty()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
        fromExt
          ?: reportedMimeType
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
      }
    }
  }

  /**
   * Fetches the attachment file into the local app cache directory so it can be previewed
   * in-app first (as high-DPI rendered PDF pages or high-res image) before the user chooses
   * "Save As" (SAF picker), "Save to Downloads", or "Share".
   */
  suspend fun cacheAttachmentForPreview(
    context: Context,
    attachmentUrl: String,
    attachmentName: String,
    requireHttps: Boolean = false,
  ): Result<File> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanUrl = attachmentUrl.trim()
      val isHttps = cleanUrl.startsWith("https://", ignoreCase = true)
      val isHttp = cleanUrl.startsWith("http://", ignoreCase = true)
      if (requireHttps && !isHttps) {
        throw IllegalArgumentException("Document URL must use secure HTTPS.")
      }
      if (!isHttps && !isHttp) {
        throw IllegalArgumentException("Attachment URL must start with http:// or https://")
      }
      val safeFileName = sanitizeFileName(attachmentName, cleanUrl)
      val urlHash = Integer.toHexString(cleanUrl.hashCode())
      val cacheFileName = "${urlHash}_$safeFileName"
      val cacheDir = File(context.cacheDir, "attachments").apply { mkdirs() }
      val canonicalDir = cacheDir.canonicalPath + File.separator
      val targetFile = File(cacheDir, cacheFileName)
      if (!targetFile.canonicalPath.startsWith(canonicalDir)) {
        throw SecurityException("Invalid attachment cache path.")
      }
      // Reuse cached file if exists and was modified within the last 2 hours
      if (targetFile.exists() && targetFile.length() > 0 && (System.currentTimeMillis() - targetFile.lastModified() < 7200_000L)) {
        return@runCatching targetFile
      }
      val urlObj = java.net.URL(cleanUrl)
      val connection = urlObj.openConnection() as java.net.HttpURLConnection
      connection.connectTimeout = 15_000
      connection.readTimeout = 30_000
      connection.instanceFollowRedirects = true
      try {
        connection.connect()
        val responseCode = connection.responseCode
        if (responseCode !in 200..299) {
          throw java.io.IOException("HTTP error $responseCode downloading attachment.")
        }
        val finalUrl = connection.url?.toString().orEmpty()
        if (requireHttps && finalUrl.isNotBlank() && !finalUrl.startsWith("https://", ignoreCase = true)) {
          throw SecurityException("Document redirect must remain on HTTPS.")
        }
        val maxBytes = 25L * 1024L * 1024L
        if (connection.contentLengthLong > maxBytes) {
          throw java.io.IOException("Document exceeds 25 MB preview limit.")
        }
        val tempFile = File(cacheDir, "$cacheFileName.tmp")
        var totalRead = 0L
        connection.inputStream.use { input ->
          tempFile.outputStream().use { output ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
              val read = input.read(buffer)
              if (read <= 0) break
              totalRead += read
              if (totalRead > maxBytes) {
                throw java.io.IOException("Document exceeds 25 MB preview limit.")
              }
              output.write(buffer, 0, read)
            }
          }
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
          tempFile.copyTo(targetFile, overwrite = true)
          tempFile.delete()
        }
        targetFile
      } finally {
        connection.disconnect()
      }
    }
  }

  fun shareFile(
    context: Context,
    file: File,
    displayName: String,
    mimeType: String = "*/*",
  ): Boolean {
    return try {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, displayName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(Intent.createChooser(intent, "Share $displayName").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      })
      true
    } catch (_: Exception) {
      false
    }
  }

  fun installApk(context: Context, apkFile: File): Boolean {
    return try {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      true
    } catch (_: Exception) {
      false
    }
  }
}
