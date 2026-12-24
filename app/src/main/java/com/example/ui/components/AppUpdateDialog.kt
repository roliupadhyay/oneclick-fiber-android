package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppUpdateConfig
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.update.UpdateDownloadState

@Composable
fun AppUpdateDialog(
  installedVersionName: String,
  updateConfig: AppUpdateConfig,
  downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
  onUpdateNow: () -> Unit,
  onInstallNow: () -> Unit = {},
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val newVersionLabel =
    updateConfig.versionLabel.ifBlank { "Build ${updateConfig.versionCode}" }
  val isDownloading = downloadState is UpdateDownloadState.Downloading

  BackHandler(enabled = !isDownloading) { onDismiss() }

  AlertDialog(
    onDismissRequest = { if (!isDownloading) onDismiss() },
    containerColor = colorScheme.surface,
    titleContentColor = colorScheme.onSurface,
    textContentColor = colorScheme.onSurfaceVariant,
    shape = RoundedCornerShape(22.dp),
    modifier = Modifier.testTag("update_available_dialog"),
    icon = {
      Icon(
        imageVector =
          if (downloadState is UpdateDownloadState.ReadyToInstall) Icons.Rounded.CheckCircle
          else Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint =
          if (downloadState is UpdateDownloadState.ReadyToInstall) VerificationSuccessEmerald
          else colorScheme.secondary,
        modifier = Modifier.size(34.dp),
      )
    },
    title = {
      Text(
        text = stringResource(id = R.string.update_dialog_title),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colorScheme.background,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text =
              stringResource(
                id = R.string.update_dialog_versions,
                installedVersionName,
                newVersionLabel,
              ),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }

        Text(
          text =
            updateConfig.releaseNotes.ifBlank {
              stringResource(id = R.string.update_dialog_body)
            },
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )

        when (downloadState) {
          UpdateDownloadState.Idle -> Unit

          is UpdateDownloadState.Downloading -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = colorScheme.background,
              border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth().testTag("update_downloading_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                val progressText =
                  if (downloadState.progressPercent != null && downloadState.totalMb != null) {
                    stringResource(
                      id = R.string.update_downloading_percent,
                      downloadState.progressPercent,
                      downloadState.downloadedMb,
                      downloadState.totalMb,
                    )
                  } else {
                    stringResource(
                      id = R.string.update_downloading_indeterminate,
                      downloadState.downloadedMb,
                    )
                  }
                Text(
                  text = progressText,
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.secondary,
                )
                if (downloadState.progressPercent != null) {
                  LinearProgressIndicator(
                    progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = colorScheme.secondary,
                    trackColor = colorScheme.outline.copy(alpha = 0.4f),
                    modifier =
                      Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                  )
                } else {
                  LinearProgressIndicator(
                    color = colorScheme.secondary,
                    trackColor = colorScheme.outline.copy(alpha = 0.4f),
                    modifier =
                      Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                  )
                }
              }
            }
          }

          is UpdateDownloadState.ReadyToInstall -> {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = VerificationSuccessEmerald.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.5f)),
              modifier = Modifier.fillMaxWidth().testTag("update_ready_card"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.InstallMobile,
                  contentDescription = null,
                  tint = VerificationSuccessEmerald,
                  modifier = Modifier.size(20.dp),
                )
                Text(
                  text =
                    if (downloadState.needsInstallPermission) {
                      stringResource(id = R.string.update_permission_prompt)
                    } else {
                      stringResource(id = R.string.update_ready_to_install)
                    },
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                  color = VerificationSuccessEmerald,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }

          is UpdateDownloadState.Error -> {
            Text(
              text = downloadState.message,
              style = MaterialTheme.typography.bodySmall,
              color = VerificationErrorRed,
            )
          }
        }
      }
    },
    confirmButton = {
      when (downloadState) {
        is UpdateDownloadState.Downloading -> Unit

        is UpdateDownloadState.ReadyToInstall -> {
          Button(
            onClick = onInstallNow,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = VerificationSuccessEmerald,
                contentColor = colorScheme.background,
              ),
            modifier = Modifier.testTag("update_install_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.InstallMobile,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.update_install_button),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        is UpdateDownloadState.Error -> {
          Button(
            onClick = onUpdateNow,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colorScheme.secondary,
                contentColor = colorScheme.onSecondary,
              ),
            modifier = Modifier.testTag("update_now_button"),
          ) {
            Text(
              text = stringResource(id = R.string.update_retry_button),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        UpdateDownloadState.Idle -> {
          Button(
            onClick = onUpdateNow,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colorScheme.secondary,
                contentColor = colorScheme.onSecondary,
              ),
            modifier = Modifier.testTag("update_now_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Download,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.update_dialog_download_button),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    },
    dismissButton = {
      if (!isDownloading) {
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("update_later_button"),
        ) {
          Text(
            text = stringResource(id = R.string.update_dialog_later_button),
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    },
  )
}
