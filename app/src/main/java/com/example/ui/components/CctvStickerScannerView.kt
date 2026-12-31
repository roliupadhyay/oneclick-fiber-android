package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.ElectricCyan
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@OptIn(ExperimentalGetImage::class)
@Composable
fun CctvStickerScannerView(
  onCodeScanned: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var lastScannedValue by remember { mutableStateOf<String?>(null) }

  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasCameraPermission = granted
    }

  if (!hasCameraPermission) {
    Surface(
      shape = RoundedCornerShape(18.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = modifier.fillMaxWidth().testTag("cctv_scanner_permission_prompt"),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.QrCodeScanner,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(40.dp),
        )
        Text(
          text = "Allow Camera to Scan Device Sticker QR",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          textAlign = TextAlign.Center,
        )
        Text(
          text = "Point your phone camera at the QR sticker on any CP Plus, Tapo, Hikvision, Dahua, V380, or Qubo box/camera.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
        Button(
          onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.heightIn(min = 48.dp).testTag("cctv_grant_camera_button"),
        ) {
          Text("Grant Camera Permission")
        }
      }
    }
    return
  }

  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
  val scanner = remember { BarcodeScanning.getClient() }
  val previewView = remember(context) { PreviewView(context) }

  DisposableEffect(lifecycleOwner) {
    val providerFuture = ProcessCameraProvider.getInstance(context)
    val mainExecutor = ContextCompat.getMainExecutor(context)
    var cameraProvider: ProcessCameraProvider? = null

    providerFuture.addListener({
      runCatching {
        cameraProvider = providerFuture.get()
        val preview =
          Preview.Builder().build().also { p ->
            p.surfaceProvider = previewView.surfaceProvider
          }
        val analysis =
          ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(analysisExecutor) { imageProxy ->
          val mediaImage = imageProxy.image
          if (mediaImage != null) {
            val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            scanner.process(input)
              .addOnSuccessListener { barcodes ->
                val raw = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                if (raw != null && raw != lastScannedValue) {
                  lastScannedValue = raw
                  onCodeScanned(raw)
                }
              }
              .addOnCompleteListener {
                imageProxy.close()
              }
          } else {
            imageProxy.close()
          }
        }
        cameraProvider?.unbindAll()
        cameraProvider?.bindToLifecycle(
          lifecycleOwner,
          CameraSelector.DEFAULT_BACK_CAMERA,
          preview,
          analysis,
        )
      }
    }, mainExecutor)

    onDispose {
      runCatching { cameraProvider?.unbindAll() }
      runCatching { scanner.close() }
      runCatching { analysisExecutor.shutdown() }
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .height(250.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(Color.Black)
        .testTag("cctv_camerax_scanner_view"),
    contentAlignment = Alignment.Center,
  ) {
    AndroidView(
      factory = { previewView },
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier =
        Modifier.size(180.dp)
          .border(2.5.dp, ElectricCyan, RoundedCornerShape(18.dp))
    )
    Surface(
      shape = RoundedCornerShape(50),
      color = Color.Black.copy(alpha = 0.65f),
      modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
    ) {
      Text(
        text = "Align camera/DVR QR sticker inside the frame",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = Color.White,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}
