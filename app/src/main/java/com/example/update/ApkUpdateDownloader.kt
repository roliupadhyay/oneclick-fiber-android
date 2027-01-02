package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

sealed interface UpdateDownloadState {
  data object Idle : UpdateDownloadState

  data class Downloading(
    val progressPercent: Int?,
    val downloadedMb: Double,
    val totalMb: Double?,
    val speedMbPerSec: Double = 0.0,
    val activeThreads: Int = 1,
  ) : UpdateDownloadState

  data class ReadyToInstall(
    val apkPath: String,
    val needsInstallPermission: Boolean = false,
  ) : UpdateDownloadState

  data class Error(val message: String) : UpdateDownloadState
}

enum class InstallLaunchResult {
  LAUNCHED,
  NEEDS_PERMISSION,
  SIGNATURE_MISMATCH,
  FAILED,
}

internal data class ApkProbeMetadata(
  val finalUrl: String,
  val contentLength: Long,
  val supportsRange: Boolean,
)

private class RangeUnsupportedException(message: String) : IllegalStateException(message)

private class NonRetryableUpdateException(message: String) : IllegalStateException(message)

object ApkUpdateDownloader {
  private const val UPDATES_DIR = "updates"
  private const val UPDATE_APK_FILENAME = "app-update.apk"
  private const val LEGACY_APK_FILENAME = "OneClickFiber-update.apk"
  private const val PARALLEL_THREADS = 4
  private const val BUFFER_BYTES = 65_536 // 64 KB buffer
  private const val PROGRESS_INTERVAL_MS = 150L
  private const val MIN_PARALLEL_BYTES = 256L * 1024L // 256 KB
  private const val CONNECT_TIMEOUT_SEC = 15L
  private const val READ_TIMEOUT_SEC = 30L
  private const val USER_AGENT = "OneClickFiber-Android"

  private val okHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .followRedirects(true)
      .followSslRedirects(true)
      .retryOnConnectionFailure(true)
      .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
      .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
      .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
      .build()
  }

  suspend fun downloadApk(
    context: Context,
    apkUrl: String,
    versionCode: Int,
    onProgress: (UpdateDownloadState.Downloading) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val cleanUrl = apkUrl.trim()
      if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
        return@withContext Result.failure(
          IllegalArgumentException("Update download URL must use HTTPS.")
        )
      }

      val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
      cleanupLegacyFiles(updatesDir)
      val targetFile = File(updatesDir, UPDATE_APK_FILENAME)
      val tempFile = File(updatesDir, "$UPDATE_APK_FILENAME.part")

      try {
        // Reuse cached APK only if it matches this app's package and requested versionCode
        if (
          targetFile.exists() &&
            targetFile.length() > 100_000L &&
            isArchiveValidForApp(appContext, targetFile) &&
            getArchiveVersionCode(appContext, targetFile) >= versionCode.toLong()
        ) {
          val cachedMb = targetFile.length() / (1024.0 * 1024.0)
          onProgress(
            UpdateDownloadState.Downloading(
              progressPercent = 100,
              downloadedMb = cachedMb,
              totalMb = cachedMb,
              speedMbPerSec = 0.0,
              activeThreads = PARALLEL_THREADS,
            )
          )
          return@withContext Result.success(targetFile)
        }

        if (tempFile.exists()) tempFile.delete()

        val primaryResult =
          runCatching {
            val probe = probeApkMetadata(cleanUrl)
            if (probe.supportsRange && probe.contentLength >= MIN_PARALLEL_BYTES) {
              try {
                downloadParallel4Threads(
                  url = probe.finalUrl,
                  totalBytes = probe.contentLength,
                  tempFile = tempFile,
                  onProgress = onProgress,
                )
              } catch (rangeErr: RangeUnsupportedException) {
                if (tempFile.exists()) tempFile.delete()
                downloadSingleStream(
                  url = probe.finalUrl,
                  knownTotalBytes = probe.contentLength,
                  tempFile = tempFile,
                  onProgress = onProgress,
                )
              }
            } else {
              downloadSingleStream(
                url = probe.finalUrl,
                knownTotalBytes = probe.contentLength,
                tempFile = tempFile,
                onProgress = onProgress,
              )
            }
          }

        val downloadedBytes =
          primaryResult.getOrElse { primaryError ->
            if (primaryError is CancellationException) throw primaryError
            if (primaryError is NonRetryableUpdateException) throw primaryError
            if (tempFile.exists()) tempFile.delete()
            // Automatic Android DownloadManager fallback if OkHttp stream encounters network stack issues
            downloadViaDownloadManager(
              context = appContext,
              apkUrl = cleanUrl,
              destTempFile = tempFile,
              onProgress = onProgress,
            )
          }

        if (downloadedBytes <= 0L || !tempFile.exists()) {
          return@withContext Result.failure(IllegalStateException("Downloaded APK is empty."))
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
          tempFile.copyTo(targetFile, overwrite = true)
          tempFile.delete()
        }

        if (!isArchiveValidForApp(appContext, targetFile)) {
          targetFile.delete()
          return@withContext Result.failure(
            IllegalStateException(
              "Downloaded package does not match OneClick Fiber (${appContext.packageName})."
            )
          )
        }

        val finalMb = targetFile.length() / (1024.0 * 1024.0)
        onProgress(
          UpdateDownloadState.Downloading(
            progressPercent = 100,
            downloadedMb = finalMb,
            totalMb = finalMb,
            speedMbPerSec = 0.0,
            activeThreads = PARALLEL_THREADS,
          )
        )
        Result.success(targetFile)
      } catch (e: CancellationException) {
        if (tempFile.exists()) tempFile.delete()
        throw e
      } catch (e: Exception) {
        if (tempFile.exists()) tempFile.delete()
        Result.failure(e)
      }
    }

  private fun cleanupLegacyFiles(updatesDir: File) {
    runCatching {
      File(updatesDir, LEGACY_APK_FILENAME).takeIf { it.exists() }?.delete()
      File(updatesDir, "$LEGACY_APK_FILENAME.part").takeIf { it.exists() }?.delete()
    }
  }

  private fun probeApkMetadata(startUrl: String): ApkProbeMetadata {
    runCatching {
      val headReq =
        Request.Builder()
          .url(startUrl)
          .head()
          .header("Accept", "application/vnd.android.package-archive,*/*")
          .header("Accept-Encoding", "identity")
          .header("User-Agent", USER_AGENT)
          .build()

      okHttpClient.newCall(headReq).execute().use { headResp ->
        if (headResp.isSuccessful) {
          val contentType = headResp.header("Content-Type").orEmpty().lowercase()
          if (contentType.contains("text/html")) {
            throw NonRetryableUpdateException(
              "Update link returned a web page instead of a direct Android APK file."
            )
          }
          val resolvedUrl = headResp.request.url.toString()
          val length = headResp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
          val acceptRanges = headResp.header("Accept-Ranges").orEmpty().trim()
          val supportsBytes = acceptRanges.equals("bytes", ignoreCase = true)
          if (length > 0L && supportsBytes) {
            return ApkProbeMetadata(
              finalUrl = resolvedUrl,
              contentLength = length,
              supportsRange = true,
            )
          }
        }
      }
    }.onFailure { err ->
      if (err is NonRetryableUpdateException) throw err
    }

    // Fallback probe via GET Range: bytes=0-0 (handles servers/proxies where HEAD omits headers or returns 403/405)
    return runCatching {
      val rangeProbeReq =
        Request.Builder()
          .url(startUrl)
          .get()
          .header("Range", "bytes=0-0")
          .header("Accept", "application/vnd.android.package-archive,*/*")
          .header("Accept-Encoding", "identity")
          .header("User-Agent", USER_AGENT)
          .build()

      okHttpClient.newCall(rangeProbeReq).execute().use { probeResp ->
        validateProbeResponse(probeResp)
        if (!probeResp.isSuccessful) {
          return@runCatching ApkProbeMetadata(
            finalUrl = startUrl,
            contentLength = -1L,
            supportsRange = false,
          )
        }
        val resolvedUrl = probeResp.request.url.toString()
        val contentRangeTotal =
          parseTotalBytesFromContentRange(probeResp.header("Content-Range"))
        val headerLength = probeResp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
        val totalLength =
          when {
            contentRangeTotal > 0L -> contentRangeTotal
            probeResp.code == 200 && headerLength > 0L -> headerLength
            else -> -1L
          }
        val supportsRange = probeResp.code == 206 && totalLength > 0L
        ApkProbeMetadata(
          finalUrl = resolvedUrl,
          contentLength = totalLength,
          supportsRange = supportsRange,
        )
      }
    }.getOrElse { err ->
      if (err is NonRetryableUpdateException) throw err
      ApkProbeMetadata(
        finalUrl = startUrl,
        contentLength = -1L,
        supportsRange = false,
      )
    }
  }

  private fun validateProbeResponse(response: Response) {
    if (response.code == 404) {
      throw NonRetryableUpdateException(
        "Update APK file is not published yet. Please try again shortly."
      )
    }
    if (
      response.code != 403 &&
        response.code != 405 &&
        response.code != 416 &&
        response.code != 501 &&
        !response.isSuccessful
    ) {
      throw IllegalStateException("Update server returned HTTP ${response.code}.")
    }
    val contentType = response.header("Content-Type").orEmpty().lowercase()
    if (contentType.contains("text/html")) {
      throw NonRetryableUpdateException(
        "Update link returned a web page instead of a direct Android APK file."
      )
    }
  }

  private suspend fun downloadParallel4Threads(
    url: String,
    totalBytes: Long,
    tempFile: File,
    onProgress: (UpdateDownloadState.Downloading) -> Unit,
  ): Long = coroutineScope {
    val ranges = splitIntoByteRanges(totalBytes = totalBytes, threadCount = PARALLEL_THREADS)
    RandomAccessFile(tempFile, "rw").use { it.setLength(totalBytes) }

    val totalDownloaded = AtomicLong(0L)
    val totalMb = totalBytes / (1024.0 * 1024.0)
    val speedTracker = SpeedMeter()

    val progressJob =
      launch(Dispatchers.IO) {
        onProgress(
          UpdateDownloadState.Downloading(
            progressPercent = 0,
            downloadedMb = 0.0,
            totalMb = totalMb,
            speedMbPerSec = 0.0,
            activeThreads = ranges.size,
          )
        )
        while (isActive) {
          delay(PROGRESS_INTERVAL_MS)
          val bytesNow = totalDownloaded.get().coerceAtMost(totalBytes)
          val percent = ((bytesNow * 100L) / totalBytes).toInt().coerceIn(0, 99)
          val speed = speedTracker.sample(bytesNow)
          onProgress(
            UpdateDownloadState.Downloading(
              progressPercent = percent,
              downloadedMb = bytesNow / (1024.0 * 1024.0),
              totalMb = totalMb,
              speedMbPerSec = speed,
              activeThreads = ranges.size,
            )
          )
        }
      }

    try {
      val workers =
        ranges.mapIndexed { partIndex, range ->
          async(Dispatchers.IO) {
            downloadByteRangePart(
              url = url,
              partIndex = partIndex,
              range = range,
              tempFile = tempFile,
              totalDownloaded = totalDownloaded,
            )
          }
        }
      val partTotals = workers.awaitAll()
      val sum = partTotals.sum()
      if (sum != totalBytes) {
        throw IllegalStateException(
          "Incomplete parallel download ($sum of $totalBytes bytes)."
        )
      }
      sum
    } finally {
      progressJob.cancel()
    }
  }

  private suspend fun downloadByteRangePart(
    url: String,
    partIndex: Int,
    range: LongRange,
    tempFile: File,
    totalDownloaded: AtomicLong,
  ): Long =
    withContext(Dispatchers.IO) {
      val expectedLength = (range.last - range.first) + 1L
      val req =
        Request.Builder()
          .url(url)
          .get()
          .header("Range", "bytes=${range.first}-${range.last}")
          .header("Accept", "application/vnd.android.package-archive,*/*")
          .header("Accept-Encoding", "identity")
          .header("User-Agent", USER_AGENT)
          .build()

      okHttpClient.newCall(req).execute().use { response ->
        if (response.code == 200) {
          throw RangeUnsupportedException("Server ignored Range header on part $partIndex.")
        }
        if (response.code != 206) {
          throw IllegalStateException(
            "Part $partIndex download failed with HTTP ${response.code}."
          )
        }
        val body =
          response.body ?: throw IllegalStateException("Empty response body for part $partIndex.")

        var partWritten = 0L
        var checkedApkHeader = partIndex != 0
        val buffer = ByteArray(BUFFER_BYTES)

        body.byteStream().use { input ->
          RandomAccessFile(tempFile, "rw").use { raf ->
            raf.seek(range.first)
            while (true) {
              coroutineContext.ensureActive()
              val remaining = expectedLength - partWritten
              if (remaining <= 0L) break
              val maxToRead = minOf(buffer.size.toLong(), remaining).toInt()
              val read = input.read(buffer, 0, maxToRead)
              if (read == -1) break

              if (!checkedApkHeader) {
                checkedApkHeader = true
                if (read < 2 || buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                  throw NonRetryableUpdateException(
                    "Downloaded file is not a valid Android APK package."
                  )
                }
              }

              raf.write(buffer, 0, read)
              partWritten += read
              totalDownloaded.addAndGet(read.toLong())
            }
          }
        }

        if (partWritten != expectedLength) {
          throw IllegalStateException(
            "Part $partIndex truncated ($partWritten of $expectedLength bytes)."
          )
        }
        partWritten
      }
    }

  private suspend fun downloadSingleStream(
    url: String,
    knownTotalBytes: Long,
    tempFile: File,
    onProgress: (UpdateDownloadState.Downloading) -> Unit,
  ): Long =
    withContext(Dispatchers.IO) {
      val req =
        Request.Builder()
          .url(url)
          .get()
          .header("Accept", "application/vnd.android.package-archive,*/*")
          .header("Accept-Encoding", "identity")
          .header("User-Agent", USER_AGENT)
          .build()

      okHttpClient.newCall(req).execute().use { response ->
        if (response.code == 404) {
          throw NonRetryableUpdateException(
            "Update APK file is not published yet. Please try again shortly."
          )
        }
        if (!response.isSuccessful) {
          throw IllegalStateException("Update server returned HTTP ${response.code}.")
        }
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (contentType.contains("text/html")) {
          throw NonRetryableUpdateException(
            "Update link returned a web page instead of a direct Android APK file."
          )
        }

        val body = response.body ?: throw IllegalStateException("Empty update response body.")
        val headerTotal =
          body.contentLength().takeIf { it > 0L } ?: knownTotalBytes.takeIf { it > 0L } ?: -1L
        val totalMb = headerTotal.takeIf { it > 0L }?.let { it / (1024.0 * 1024.0) }

        onProgress(
          UpdateDownloadState.Downloading(
            progressPercent = if (headerTotal > 0L) 0 else null,
            downloadedMb = 0.0,
            totalMb = totalMb,
            speedMbPerSec = 0.0,
            activeThreads = 1,
          )
        )

        var downloadedBytes = 0L
        var lastReportedAtMs = 0L
        val speedTracker = SpeedMeter()
        val buffer = ByteArray(BUFFER_BYTES)
        var firstChunk = true

        body.byteStream().use { input ->
          FileOutputStream(tempFile).use { output ->
            while (true) {
              coroutineContext.ensureActive()
              val read = input.read(buffer)
              if (read == -1) break

              if (firstChunk) {
                firstChunk = false
                if (read < 2 || buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                  throw NonRetryableUpdateException(
                    "Downloaded file is not a valid Android APK package."
                  )
                }
              }

              output.write(buffer, 0, read)
              downloadedBytes += read

              val now = System.currentTimeMillis()
              if (now - lastReportedAtMs >= PROGRESS_INTERVAL_MS) {
                lastReportedAtMs = now
                val percent =
                  headerTotal.takeIf { it > 0L }?.let { total ->
                    ((downloadedBytes * 100L) / total).toInt().coerceIn(0, 99)
                  }
                val speed = speedTracker.sample(downloadedBytes)
                onProgress(
                  UpdateDownloadState.Downloading(
                    progressPercent = percent,
                    downloadedMb = downloadedBytes / (1024.0 * 1024.0),
                    totalMb = totalMb,
                    speedMbPerSec = speed,
                    activeThreads = 1,
                  )
                )
              }
            }
            output.flush()
          }
        }
        downloadedBytes
      }
    }

  private suspend fun downloadViaDownloadManager(
    context: Context,
    apkUrl: String,
    destTempFile: File,
    onProgress: (UpdateDownloadState.Downloading) -> Unit,
  ): Long =
    withContext(Dispatchers.IO) {
      val dm =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
          ?: throw IllegalStateException("System DownloadManager unavailable.")

      val dmDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
      val dmOutFile =
        if (dmDir != null) {
          File(dmDir, "dm_$UPDATE_APK_FILENAME").apply { if (exists()) delete() }
        } else {
          null
        }

      val request =
        DownloadManager.Request(Uri.parse(apkUrl)).apply {
          setTitle("OneClick Fiber Update")
          setDescription("Downloading app update…")
          setMimeType("application/vnd.android.package-archive")
          setAllowedOverMetered(true)
          setAllowedOverRoaming(true)
          setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
          if (dmOutFile != null) {
            setDestinationInExternalFilesDir(
              context,
              Environment.DIRECTORY_DOWNLOADS,
              dmOutFile.name,
            )
          }
        }

      val downloadId = dm.enqueue(request)
      val speedTracker = SpeedMeter()

      try {
        while (true) {
          coroutineContext.ensureActive()
          val query = DownloadManager.Query().setFilterById(downloadId)
          var status = -1
          var reason = 0
          var bytesDownloaded = 0L
          var bytesTotal = -1L
          var localUri: String? = null

          dm.query(query)?.use { cursor ->
            if (cursor.moveToFirst()) {
              val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
              val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)
              val dlIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
              val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
              val uriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

              if (statusIdx >= 0) status = cursor.getInt(statusIdx)
              if (reasonIdx >= 0) reason = cursor.getInt(reasonIdx)
              if (dlIdx >= 0) bytesDownloaded = cursor.getLong(dlIdx).coerceAtLeast(0L)
              if (totalIdx >= 0) bytesTotal = cursor.getLong(totalIdx)
              if (uriIdx >= 0) localUri = cursor.getString(uriIdx)
            }
          }

          when (status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
              val sourceFile =
                localUri?.let { Uri.parse(it).path }?.let(::File)?.takeIf { it.exists() }
                  ?: dmOutFile?.takeIf { it.exists() }
              if (sourceFile != null && sourceFile.length() > 0L) {
                sourceFile.copyTo(destTempFile, overwrite = true)
                sourceFile.delete()
                return@withContext destTempFile.length()
              }
              dm.openDownloadedFile(downloadId)?.use { pfd ->
                java.io.FileInputStream(pfd.fileDescriptor).use { input ->
                  FileOutputStream(destTempFile).use { output ->
                    input.copyTo(output, BUFFER_BYTES)
                  }
                }
              }
              return@withContext destTempFile.length()
            }

            DownloadManager.STATUS_FAILED -> {
              throw IllegalStateException("DownloadManager failed (code $reason).")
            }

            else -> {
              val percent =
                bytesTotal.takeIf { it > 0L }?.let { total ->
                  ((bytesDownloaded * 100L) / total).toInt().coerceIn(0, 99)
                }
              val speed = speedTracker.sample(bytesDownloaded)
              onProgress(
                UpdateDownloadState.Downloading(
                  progressPercent = percent,
                  downloadedMb = bytesDownloaded / (1024.0 * 1024.0),
                  totalMb = bytesTotal.takeIf { it > 0L }?.let { it / (1024.0 * 1024.0) },
                  speedMbPerSec = speed,
                  activeThreads = 1,
                )
              )
            }
          }
          delay(PROGRESS_INTERVAL_MS)
        }
        @Suppress("UNREACHABLE_CODE")
        throw IllegalStateException("DownloadManager loop exited unexpectedly.")
      } catch (e: CancellationException) {
        runCatching { dm.remove(downloadId) }
        dmOutFile?.delete()
        throw e
      } catch (e: Exception) {
        runCatching { dm.remove(downloadId) }
        dmOutFile?.delete()
        throw e
      }
    }

  internal fun splitIntoByteRanges(totalBytes: Long, threadCount: Int = PARALLEL_THREADS): List<LongRange> {
    if (totalBytes <= 0L) return emptyList()
    val safeThreads = threadCount.coerceAtLeast(1).toLong().coerceAtMost(totalBytes).toInt()
    val chunkSize = totalBytes / safeThreads
    return List(safeThreads) { index ->
      val start = index.toLong() * chunkSize
      val end =
        if (index == safeThreads - 1) totalBytes - 1L
        else ((index + 1L) * chunkSize) - 1L
      start..end
    }
  }

  internal fun parseTotalBytesFromContentRange(header: String?): Long {
    if (header.isNullOrBlank()) return -1L
    val slashIdx = header.lastIndexOf('/')
    if (slashIdx < 0 || slashIdx == header.lastIndex) return -1L
    return header.substring(slashIdx + 1).trim().toLongOrNull()?.takeIf { it > 0L } ?: -1L
  }

  internal fun computeSpeedMbPerSec(deltaBytes: Long, elapsedMs: Long): Double {
    if (deltaBytes <= 0L || elapsedMs <= 0L) return 0.0
    val bytesPerSec = deltaBytes.toDouble() / (elapsedMs.toDouble() / 1000.0)
    return bytesPerSec / (1024.0 * 1024.0)
  }

  fun canRequestPackageInstalls(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }
  }

  fun installApk(context: Context, apkPath: String): InstallLaunchResult {
    val file = File(apkPath)
    if (!file.exists() || file.length() <= 0L) return InstallLaunchResult.FAILED

    if (!isArchiveValidForApp(context, file)) return InstallLaunchResult.FAILED

    if (!hasCompatibleSignature(context, file)) {
      return InstallLaunchResult.SIGNATURE_MISMATCH
    }

    if (!canRequestPackageInstalls(context)) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val permissionIntent =
          Intent(
              Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
              Uri.parse("package:${context.packageName}"),
            )
            .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(permissionIntent) }
      }
      return InstallLaunchResult.NEEDS_PERMISSION
    }

    return runCatching {
      val contentUri =
        FileProvider.getUriForFile(
          context,
          "${context.packageName}.fileprovider",
          file,
        )
      val installIntent =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(contentUri, "application/vnd.android.package-archive")
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
          putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
        }
      context.startActivity(installIntent)
      InstallLaunchResult.LAUNCHED
    }.getOrElse { InstallLaunchResult.FAILED }
  }

  private fun isArchiveValidForApp(context: Context, apkFile: File): Boolean {
    val info = getArchiveInfo(context.packageManager, apkFile.absolutePath, withSignatures = false)
    return info != null && info.packageName == context.packageName
  }

  @Suppress("DEPRECATION")
  private fun getArchiveVersionCode(context: Context, apkFile: File): Long {
    val info = getArchiveInfo(context.packageManager, apkFile.absolutePath, withSignatures = false)
      ?: return -1L
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
    else info.versionCode.toLong()
  }

  @Suppress("DEPRECATION")
  private fun hasCompatibleSignature(context: Context, apkFile: File): Boolean {
    val pm = context.packageManager
    val archiveInfo = getArchiveInfo(pm, apkFile.absolutePath, withSignatures = true) ?: return true
    val installedInfo =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
          )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
          pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
      }.getOrNull() ?: return true

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      val archiveSigners = archiveInfo.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
      val installedSigners = installedInfo.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
      if (archiveSigners.isEmpty() || installedSigners.isEmpty()) true
      else archiveSigners.intersect(installedSigners).isNotEmpty()
    } else {
      val archiveSigners = archiveInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
      val installedSigners = installedInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
      if (archiveSigners.isEmpty() || installedSigners.isEmpty()) true
      else archiveSigners.intersect(installedSigners).isNotEmpty()
    }
  }

  @Suppress("DEPRECATION")
  private fun getArchiveInfo(
    pm: PackageManager,
    apkPath: String,
    withSignatures: Boolean,
  ): PackageInfo? {
    val flags =
      if (!withSignatures) 0
      else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES
      else PackageManager.GET_SIGNATURES
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        pm.getPackageArchiveInfo(apkPath, flags)
      }
    }.getOrNull()
  }

  private class SpeedMeter {
    private var lastBytes = 0L
    private var lastTimeMs = System.currentTimeMillis()
    private var smoothedSpeed = 0.0

    fun sample(currentBytes: Long): Double {
      val now = System.currentTimeMillis()
      val elapsed = now - lastTimeMs
      val delta = (currentBytes - lastBytes).coerceAtLeast(0L)
      if (elapsed >= 100L) {
        val instant = computeSpeedMbPerSec(deltaBytes = delta, elapsedMs = elapsed)
        smoothedSpeed =
          if (smoothedSpeed <= 0.0) instant
          else (smoothedSpeed * 0.55) + (instant * 0.45)
        lastBytes = currentBytes
        lastTimeMs = now
      }
      return smoothedSpeed
    }
  }
}
