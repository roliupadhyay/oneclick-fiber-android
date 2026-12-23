package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

sealed interface UpdateDownloadState {
  data object Idle : UpdateDownloadState

  data class Downloading(
    val progressPercent: Int?,
    val downloadedMb: Double,
    val totalMb: Double?,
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

object ApkUpdateDownloader {
  private const val UPDATES_DIR = "updates"
  private const val UPDATE_APK_FILENAME = "OneClickFiber-update.apk"
  private const val CONNECT_TIMEOUT_MS = 15_000
  private const val READ_TIMEOUT_MS = 30_000
  private const val BUFFER_BYTES = 16 * 1024
  private const val MAX_REDIRECTS = 6

  suspend fun downloadApk(
    context: Context,
    apkUrl: String,
    versionCode: Int,
    onProgress: (UpdateDownloadState.Downloading) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val appContext = context.applicationContext
      val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
      val targetFile = File(updatesDir, UPDATE_APK_FILENAME)
      val tempFile = File(updatesDir, "$UPDATE_APK_FILENAME.part")

      if (!apkUrl.trim().startsWith("https://", ignoreCase = true)) {
        return@withContext Result.failure(
          IllegalArgumentException("Update download URL must use HTTPS.")
        )
      }

      try {
        // Reuse cleanly only if the cached APK matches this app and is >= requested versionCode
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
            )
          )
          return@withContext Result.success(targetFile)
        }

        if (tempFile.exists()) tempFile.delete()

        val connection = openFollowingRedirects(apkUrl)
        try {
          val statusCode = connection.responseCode
          if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
            return@withContext Result.failure(
              IllegalStateException("Update APK file is not published yet. Please try again shortly.")
            )
          }
          if (statusCode !in 200..299) {
            return@withContext Result.failure(
              IllegalStateException("Update server returned HTTP $statusCode.")
            )
          }

          val contentType = connection.contentType.orEmpty().lowercase()
          if (contentType.contains("text/html")) {
            return@withContext Result.failure(
              IllegalStateException(
                "Update link returned a web page instead of a direct Android APK file."
              )
            )
          }

          val totalBytes = connection.contentLengthLong
          val totalMb = totalBytes.takeIf { it > 0L }?.let { it / (1024.0 * 1024.0) }

          var downloadedBytes = 0L
          var lastReportedPercent = -1
          var lastReportedAtMs = 0L

          connection.inputStream.use { input ->
            FileOutputStream(tempFile).use { output ->
              val buffer = ByteArray(BUFFER_BYTES)
              var firstChunk = true

              while (true) {
                coroutineContext.ensureActive()
                val read = input.read(buffer)
                if (read == -1) break

                if (firstChunk) {
                  firstChunk = false
                  // APK files are ZIP archives starting with PK (0x50, 0x4B)
                  if (read < 2 || buffer[0] != 0x50.toByte() || buffer[1] != 0x4B.toByte()) {
                    return@withContext Result.failure(
                      IllegalStateException("Downloaded file is not a valid Android APK package.")
                    )
                  }
                }

                output.write(buffer, 0, read)
                downloadedBytes += read

                val percent =
                  totalBytes.takeIf { it > 0L }?.let { total ->
                    ((downloadedBytes * 100L) / total).toInt().coerceIn(0, 100)
                  }
                val now = System.currentTimeMillis()
                if (
                  percent != lastReportedPercent && (percent == 100 || now - lastReportedAtMs >= 150L)
                ) {
                  lastReportedPercent = percent ?: -1
                  lastReportedAtMs = now
                  onProgress(
                    UpdateDownloadState.Downloading(
                      progressPercent = percent,
                      downloadedMb = downloadedBytes / (1024.0 * 1024.0),
                      totalMb = totalMb,
                    )
                  )
                }
              }
              output.flush()
            }
          }

          if (downloadedBytes <= 0L) {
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
              IllegalStateException("Downloaded package does not match OneClick Fiber (${appContext.packageName}).")
            )
          }

          onProgress(
            UpdateDownloadState.Downloading(
              progressPercent = 100,
              downloadedMb = downloadedBytes / (1024.0 * 1024.0),
              totalMb = totalMb ?: (downloadedBytes / (1024.0 * 1024.0)),
            )
          )
          Result.success(targetFile)
        } finally {
          connection.disconnect()
        }
      } catch (e: CancellationException) {
        if (tempFile.exists()) tempFile.delete()
        throw e
      } catch (e: Exception) {
        if (tempFile.exists()) tempFile.delete()
        Result.failure(e)
      }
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

  private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
    var currentUrl = startUrl.trim()
    repeat(MAX_REDIRECTS + 1) {
      val connection =
        (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          instanceFollowRedirects = false
          connectTimeout = CONNECT_TIMEOUT_MS
          readTimeout = READ_TIMEOUT_MS
          requestMethod = "GET"
          setRequestProperty("Accept", "application/vnd.android.package-archive,*/*")
          setRequestProperty("User-Agent", "OneClickFiber-Android")
        }
      val code = connection.responseCode
      if (
        code == HttpURLConnection.HTTP_MOVED_PERM ||
          code == HttpURLConnection.HTTP_MOVED_TEMP ||
          code == HttpURLConnection.HTTP_SEE_OTHER ||
          code == 307 ||
          code == 308
      ) {
        val location = connection.getHeaderField("Location").orEmpty()
        connection.disconnect()
        if (location.isBlank()) {
          throw IllegalStateException("Redirect returned an empty Location header.")
        }
        currentUrl = URL(URL(currentUrl), location).toString()
      } else {
        return connection
      }
    }
    throw IllegalStateException("Too many redirects while downloading APK.")
  }
}
