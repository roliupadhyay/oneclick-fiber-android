package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppUpdateConfig

@Composable
fun AppUpdateDialog(
  installedVersionName: String,
  updateConfig: AppUpdateConfig,
  onUpdateNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val newVersionLabel =
    updateConfig.versionLabel.ifBlank { "Build ${updateConfig.versionCode}" }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surface,
    titleContentColor = colorScheme.onSurface,
    textContentColor = colorScheme.onSurfaceVariant,
    shape = RoundedCornerShape(22.dp),
    modifier = Modifier.testTag("update_available_dialog"),
    icon = {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = colorScheme.secondary,
        modifier = Modifier.size(32.dp),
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
      }
    },
    confirmButton = {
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
          text = stringResource(id = R.string.update_dialog_download_button),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("update_later_button"),
      ) {
        Text(
          text = stringResource(id = R.string.update_dialog_later_button),
          color = colorScheme.onSurfaceVariant,
        )
      }
    },
  )
}
