package com.example.ui.components

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerKycDraft
import com.example.data.CustomerKycRepository
import com.example.data.KycDocumentSlot
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

private val KycAccentAmber = Color(0xFFD97706)
private val KycTintBackground = Color(0xFFF8FAFC)

/**
 * Displayed on the Customer Home Dashboard whenever the logged-in customer's
 * `kycStatus` is not `"verified"`. Allows capturing or uploading Live Photo,
 * ID Proof Front, and ID Proof Back to Firebase Storage and updates `customers`
 * with `kycStatus: "submitted"`.
 */
@Composable
fun BroadbandKycCard(
  summary: CustomerAccountSummary,
  draft: CustomerKycDraft,
  isUploading: Boolean,
  uploadError: String?,
  uploadSuccess: Boolean,
  onSelectImage: (KycDocumentSlot, Uri) -> Unit,
  onClearImage: (KycDocumentSlot) -> Unit,
  onSubmitKyc: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var isReuploadExpanded by rememberSaveable(summary.kycStatus) { mutableStateOf(false) }
  var localLaunchError by remember { mutableStateOf<String?>(null) }
  var pendingCameraSlotName by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingGallerySlotName by rememberSaveable { mutableStateOf<String?>(null) }

  LaunchedEffect(uploadSuccess) {
    if (uploadSuccess) {
      isReuploadExpanded = false
    }
  }

  val cameraLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.TakePicture()) { saved ->
      val slot = pendingCameraSlotName?.let { name -> KycDocumentSlot.entries.firstOrNull { it.name == name } }
      val uri = pendingCameraUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
      pendingCameraSlotName = null
      pendingCameraUriString = null
      if (saved && slot != null && uri != null) {
        localLaunchError = null
        onSelectImage(slot, uri)
      }
    }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.PickVisualMedia()) { uri ->
      val slot = pendingGallerySlotName?.let { name -> KycDocumentSlot.entries.firstOrNull { it.name == name } }
      pendingGallerySlotName = null
      if (uri != null && slot != null) {
        localLaunchError = null
        onSelectImage(slot, uri)
      }
    }

  fun launchCameraFor(slot: KycDocumentSlot) {
    if (isUploading) return
    val tempUri =
      runCatching { CustomerKycRepository.createCameraTempUri(context, slot) }
        .onFailure {
          localLaunchError = "Unable to prepare camera photo file. Try Upload instead."
        }
        .getOrNull() ?: return
    pendingCameraSlotName = slot.name
    pendingCameraUriString = tempUri.toString()
    try {
      cameraLauncher.launch(tempUri)
    } catch (_: ActivityNotFoundException) {
      pendingCameraSlotName = null
      pendingCameraUriString = null
      localLaunchError = "No camera app found on this device. Please use Upload."
    } catch (_: Exception) {
      pendingCameraSlotName = null
      pendingCameraUriString = null
      localLaunchError = "Could not open camera right now. Please try Upload."
    }
  }

  fun launchGalleryFor(slot: KycDocumentSlot) {
    if (isUploading) return
    pendingGallerySlotName = slot.name
    try {
      photoPickerLauncher.launch(
        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
      )
    } catch (_: Exception) {
      pendingGallerySlotName = null
      localLaunchError = "Could not open photo picker right now."
    }
  }

  val statusBadge =
    when {
      summary.isKycSubmitted ->
        Triple(
          stringResource(id = R.string.broadband_kyc_badge_submitted),
          colorScheme.primary,
          colorScheme.primaryContainer.copy(alpha = 0.65f),
        )
      summary.isKycRejected ->
        Triple(
          stringResource(id = R.string.broadband_kyc_badge_rejected),
          VerificationErrorRed,
          VerificationErrorRed.copy(alpha = 0.14f),
        )
      else ->
        Triple(
          stringResource(id = R.string.broadband_kyc_badge_pending),
          KycAccentAmber,
          KycAccentAmber.copy(alpha = 0.14f),
        )
    }

  val borderColor =
    when {
      summary.isKycSubmitted -> colorScheme.primary.copy(alpha = 0.45f)
      summary.isKycRejected -> VerificationErrorRed.copy(alpha = 0.55f)
      else -> KycAccentAmber.copy(alpha = 0.55f)
    }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("broadband_kyc_card"),
    shape = RoundedCornerShape(20.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 2.dp,
    border = BorderStroke(1.25.dp, borderColor),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(id = R.string.broadband_kyc_card_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = statusBadge.third,
        ) {
          Text(
            text = statusBadge.first,
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
              ),
            color = statusBadge.second,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (summary.isKycSubmitted && !isReuploadExpanded) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.primaryContainer.copy(alpha = 0.35f),
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.3f)),
          modifier = Modifier.fillMaxWidth().testTag("broadband_kyc_submitted_banner"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.VerifiedUser,
                contentDescription = null,
                tint = VerificationSuccessEmerald,
                modifier = Modifier.size(22.dp),
              )
              Text(
                text = stringResource(id = R.string.broadband_kyc_submitted_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
            }
            Text(
              text = stringResource(id = R.string.broadband_kyc_submitted_body),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              SubmittedSlotPill(
                label = stringResource(id = R.string.broadband_kyc_live_photo_title),
                remoteUrl = summary.kycLivePhotoUrl,
                modifier = Modifier.weight(1f),
              )
              SubmittedSlotPill(
                label = stringResource(id = R.string.broadband_kyc_id_front_title),
                remoteUrl = summary.kycIdFrontUrl,
                modifier = Modifier.weight(1f),
              )
              SubmittedSlotPill(
                label = stringResource(id = R.string.broadband_kyc_id_back_title),
                remoteUrl = summary.kycIdBackUrl,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        OutlinedButton(
          onClick = { isReuploadExpanded = true },
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("kyc_reupload_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.broadband_kyc_reupload_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      } else {
        Text(
          text = stringResource(id = R.string.broadband_kyc_card_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )

        KycDocumentSlotRow(
          slot = KycDocumentSlot.LIVE_PHOTO,
          title = stringResource(id = R.string.broadband_kyc_live_photo_title),
          hint = stringResource(id = R.string.broadband_kyc_live_photo_hint),
          placeholderIcon = Icons.Rounded.Face,
          selectedUri = draft.livePhotoUri,
          enabled = !isUploading,
          onCameraClick = { launchCameraFor(KycDocumentSlot.LIVE_PHOTO) },
          onGalleryClick = { launchGalleryFor(KycDocumentSlot.LIVE_PHOTO) },
          onClearClick = { onClearImage(KycDocumentSlot.LIVE_PHOTO) },
        )

        KycDocumentSlotRow(
          slot = KycDocumentSlot.ID_FRONT,
          title = stringResource(id = R.string.broadband_kyc_id_front_title),
          hint = stringResource(id = R.string.broadband_kyc_id_front_hint),
          placeholderIcon = Icons.Rounded.Badge,
          selectedUri = draft.idFrontUri,
          enabled = !isUploading,
          onCameraClick = { launchCameraFor(KycDocumentSlot.ID_FRONT) },
          onGalleryClick = { launchGalleryFor(KycDocumentSlot.ID_FRONT) },
          onClearClick = { onClearImage(KycDocumentSlot.ID_FRONT) },
        )

        KycDocumentSlotRow(
          slot = KycDocumentSlot.ID_BACK,
          title = stringResource(id = R.string.broadband_kyc_id_back_title),
          hint = stringResource(id = R.string.broadband_kyc_id_back_hint),
          placeholderIcon = Icons.Rounded.CreditCard,
          selectedUri = draft.idBackUri,
          enabled = !isUploading,
          onCameraClick = { launchCameraFor(KycDocumentSlot.ID_BACK) },
          onGalleryClick = { launchGalleryFor(KycDocumentSlot.ID_BACK) },
          onClearClick = { onClearImage(KycDocumentSlot.ID_BACK) },
        )

        val effectiveError = uploadError ?: localLaunchError
        if (!effectiveError.isNullOrBlank()) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = VerificationErrorRed.copy(alpha = 0.1f),
            border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth().testTag("broadband_kyc_error_banner"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = VerificationErrorRed,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = effectiveError,
                style = MaterialTheme.typography.bodySmall,
                color = VerificationErrorRed,
              )
            }
          }
        }

        Button(
          onClick = {
            localLaunchError = null
            onSubmitKyc()
          },
          enabled = draft.isComplete && !isUploading,
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
            ),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("kyc_submit_button"),
        ) {
          if (isUploading) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp,
              color = colorScheme.onPrimary,
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = stringResource(id = R.string.broadband_kyc_submitting_button),
              style = MaterialTheme.typography.labelLarge,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.CloudUpload,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = stringResource(id = R.string.broadband_kyc_submit_button, draft.selectedCount),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun KycDocumentSlotRow(
  slot: KycDocumentSlot,
  title: String,
  hint: String,
  placeholderIcon: ImageVector,
  selectedUri: Uri?,
  enabled: Boolean,
  onCameraClick: () -> Unit,
  onGalleryClick: () -> Unit,
  onClearClick: () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val isSelected = selectedUri != null

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = if (isSelected) VerificationSuccessEmerald.copy(alpha = 0.06f) else KycTintBackground,
    border =
      BorderStroke(
        1.dp,
        if (isSelected) VerificationSuccessEmerald.copy(alpha = 0.5f) else colorScheme.outline.copy(alpha = 0.7f),
      ),
    modifier = Modifier.fillMaxWidth().testTag("kyc_slot_${slot.storageKey}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (isSelected) VerificationSuccessEmerald.copy(alpha = 0.14f) else colorScheme.surfaceVariant,
          modifier = Modifier.size(54.dp),
        ) {
          if (selectedUri != null) {
            AsyncImage(
              model =
                ImageRequest.Builder(context)
                  .data(selectedUri)
                  .crossfade(true)
                  .build(),
              contentDescription = title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
            )
          } else {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(26.dp),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (isSelected) {
              Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = stringResource(id = R.string.broadband_kyc_ready_label),
                tint = VerificationSuccessEmerald,
                modifier = Modifier.size(16.dp),
              )
            }
          }
          Text(
            text =
              if (isSelected) stringResource(id = R.string.broadband_kyc_ready_label)
              else hint,
            style = MaterialTheme.typography.bodySmall,
            color = if (isSelected) VerificationSuccessEmerald else colorScheme.onSurfaceVariant,
          )
        }

        if (isSelected) {
          IconButton(
            onClick = onClearClick,
            enabled = enabled,
            modifier = Modifier.testTag("kyc_clear_${slot.storageKey}"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(id = R.string.broadband_kyc_clear_photo_desc, title),
              tint = colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = onCameraClick,
          enabled = enabled,
          shape = MaterialTheme.shapes.small,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("kyc_camera_${slot.storageKey}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.CameraAlt,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = stringResource(id = R.string.broadband_kyc_camera_button),
            style = MaterialTheme.typography.labelMedium,
          )
        }

        OutlinedButton(
          onClick = onGalleryClick,
          enabled = enabled,
          shape = MaterialTheme.shapes.small,
          border = BorderStroke(1.dp, colorScheme.outline),
          contentPadding = PaddingValues(horizontal = 10.dp),
          modifier = Modifier.weight(1f).height(48.dp).testTag("kyc_gallery_${slot.storageKey}"),
        ) {
          Icon(
            imageVector = Icons.Rounded.PhotoLibrary,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(6.dp))
          Text(
            text = stringResource(id = R.string.broadband_kyc_gallery_button),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun SubmittedSlotPill(
  label: String,
  remoteUrl: String,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.4f)),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      if (remoteUrl.startsWith("https://", ignoreCase = true)) {
        AsyncImage(
          model = ImageRequest.Builder(context).data(remoteUrl).crossfade(true).build(),
          contentDescription = label,
          contentScale = ContentScale.Crop,
          modifier = Modifier.size(34.dp).clip(CircleShape).background(colorScheme.surfaceVariant),
        )
      } else {
        Icon(
          imageVector = Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = VerificationSuccessEmerald,
          modifier = Modifier.size(20.dp),
        )
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
