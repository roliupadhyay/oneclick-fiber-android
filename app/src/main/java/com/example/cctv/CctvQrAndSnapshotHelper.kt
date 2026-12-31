package com.example.cctv

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CctvQrAndSnapshotHelper {

  fun generateQrBitmap(content: String, sizePx: Int = 840): Bitmap? {
    val clean = content.trim()
    if (clean.isEmpty()) return null
    val clampedSize = sizePx.coerceIn(256, 1400)
    return runCatching {
      val hints =
        mapOf(
          EncodeHintType.CHARACTER_SET to "UTF-8",
          EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
          EncodeHintType.MARGIN to 2,
        )
      val matrix = QRCodeWriter().encode(clean, BarcodeFormat.QR_CODE, clampedSize, clampedSize, hints)
      val width = matrix.width
      val height = matrix.height
      val pixels = IntArray(width * height)
      for (y in 0 until height) {
        val offset = y * width
        for (x in 0 until width) {
          pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
        }
      }
      Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
      }
    }.getOrNull()
  }

  fun saveSnapshotBitmap(
    context: Context,
    bitmap: Bitmap,
    cameraName: String,
  ): Result<String> {
    val safeName =
      cameraName.trim()
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        .take(28)
        .ifBlank { "camera" }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val fileName = "OneClick_${safeName}_$stamp.jpg"

    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
          ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
              MediaStore.Images.Media.RELATIVE_PATH,
              "${Environment.DIRECTORY_PICTURES}/OneClickCCTV",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
          }
        val resolver = context.contentResolver
        val uri =
          resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return Result.failure(IllegalStateException("Could not create snapshot entry."))
        resolver.openOutputStream(uri)?.use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        } ?: return Result.failure(IllegalStateException("Could not open snapshot stream."))
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        Result.success("Saved to Pictures/OneClickCCTV/$fileName")
      } else {
        val dir =
          File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "OneClickCCTV").apply {
            mkdirs()
          }
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { out ->
          bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        Result.success("Saved snapshot: $fileName")
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }
}
