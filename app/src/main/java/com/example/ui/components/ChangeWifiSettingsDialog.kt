package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.RouterCommandStatus
import com.example.data.WifiRouterCommandStatus

private val WifiPendingBg = Color(0xFFFFFBEB)
private val WifiPendingBorder = Color(0xFFFDE68A)
private val WifiPendingAccent = Color(0xFFD97706)
private val WifiPendingInk = Color(0xFF78350F)

private val WifiActiveBg = Color(0xFFEFF6FF)
private val WifiActiveBorder = Color(0xFFBFDBFE)
private val WifiActiveAccent = Color(0xFF1D4ED8)
private val WifiActiveInk = Color(0xFF1E3A8A)

private val WifiDoneBg = Color(0xFFECFDF5)
private val WifiDoneBorder = Color(0xFFBBF7D0)
private val WifiDoneAccent = Color(0xFF16A34A)
private val WifiDoneInk = Color(0xFF14532D)

private val WifiFailedBg = Color(0xFFFEF2F2)
private val WifiFailedBorder = Color(0xFFFECACA)
private val WifiFailedAccent = Color(0xFFDC2626)
private val WifiFailedInk = Color(0xFF7F1D1D)

@Composable
fun ChangeWifiSettingsDialog(
  currentSsid: String,
  ontSerial: String,
  latestCommand: WifiRouterCommandStatus?,
  isSubmitting: Boolean,
  submitError: String?,
  submittedCommandId: String?,
  onSubmit: (newSsid: String, newPassword: String) -> Unit,
  onDismiss: () -> Unit,
) {
  var ssidInput by remember { mutableStateOf(currentSsid) }
  var passwordInput by remember { mutableStateOf("") }
  var showPassword by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  // Immediately wipe plaintext password from memory once Firestore queues the command
  LaunchedEffect(submittedCommandId) {
    if (!submittedCommandId.isNullOrBlank()) {
      passwordInput = ""
      showPassword = false
    }
  }

  BackHandler { onDismiss() }

  val colorScheme = MaterialTheme.colorScheme
  val activeError = validationError ?: submitError

  AlertDialog(
    onDismissRequest = { if (!isSubmitting) onDismiss() },
    modifier = Modifier.testTag("change_wifi_dialog"),
    shape = RoundedCornerShape(24.dp),
    containerColor = colorScheme.surface,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.Wifi,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(id = R.string.wifi_dialog_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = colorScheme.onSurface,
          )
          if (ontSerial.isNotBlank()) {
            Text(
              text = "ONT: $ontSerial",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontFamily = FontFamily.Monospace,
                ),
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    },
    text = {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = stringResource(id = R.string.wifi_dialog_subtitle),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )

        if (latestCommand != null) {
          WifiCommandStatusBanner(
            command = latestCommand,
            modifier = Modifier.testTag("wifi_dialog_live_status"),
          )
        }

        if (ontSerial.isBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, colorScheme.outline),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Router,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(id = R.string.wifi_dialog_serial_missing_note),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        OutlinedTextField(
          value = ssidInput,
          onValueChange = { next ->
            if (next.length <= WifiRouterCommandStatus.MAX_SSID_LENGTH) {
              ssidInput = next
              validationError = null
            }
          },
          label = { Text(stringResource(id = R.string.wifi_dialog_ssid_label)) },
          placeholder = { Text(stringResource(id = R.string.wifi_dialog_ssid_hint)) },
          leadingIcon = {
            Icon(imageVector = Icons.Rounded.Wifi, contentDescription = null)
          },
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth().testTag("wifi_dialog_ssid_input"),
        )

        OutlinedTextField(
          value = passwordInput,
          onValueChange = { next ->
            if (next.length <= WifiRouterCommandStatus.MAX_PASSWORD_LENGTH) {
              passwordInput = next
              validationError = null
            }
          },
          label = { Text(stringResource(id = R.string.wifi_dialog_password_label)) },
          placeholder = { Text(stringResource(id = R.string.wifi_dialog_password_hint)) },
          leadingIcon = {
            Icon(imageVector = Icons.Rounded.Lock, contentDescription = null)
          },
          trailingIcon = {
            IconButton(
              onClick = { showPassword = !showPassword },
              modifier = Modifier.testTag("wifi_dialog_password_toggle"),
            ) {
              Icon(
                imageVector =
                  if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription =
                  stringResource(
                    id =
                      if (showPassword) R.string.wifi_dialog_hide_password
                      else R.string.wifi_dialog_show_password,
                  ),
              )
            }
          },
          visualTransformation =
            if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
          singleLine = true,
          enabled = !isSubmitting,
          modifier = Modifier.fillMaxWidth().testTag("wifi_dialog_password_input"),
        )

        if (!activeError.isNullOrBlank()) {
          Surface(
            modifier = Modifier.fillMaxWidth().testTag("wifi_dialog_error"),
            shape = RoundedCornerShape(12.dp),
            color = WifiFailedBg,
            border = BorderStroke(1.dp, WifiFailedBorder),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = WifiFailedAccent,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = activeError,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = WifiFailedInk,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val error = WifiRouterCommandStatus.validateWifiInputs(ssidInput, passwordInput)
          if (error != null) {
            validationError = error
          } else {
            validationError = null
            onSubmit(ssidInput.trim(), passwordInput)
          }
        },
        enabled = !isSubmitting,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = colorScheme.primary),
        modifier = Modifier.heightIn(min = 48.dp).testTag("wifi_dialog_submit_button"),
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = colorScheme.onPrimary,
            strokeWidth = 2.dp,
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(id = R.string.wifi_dialog_submitting),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
        } else {
          Text(
            text = stringResource(id = R.string.wifi_dialog_submit),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          )
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        enabled = !isSubmitting,
        modifier = Modifier.heightIn(min = 48.dp).testTag("wifi_dialog_cancel_button"),
      ) {
        Text(
          text =
            stringResource(
              id =
                if (!submittedCommandId.isNullOrBlank()) R.string.wifi_dialog_close
                else R.string.wifi_dialog_cancel,
            ),
        )
      }
    },
  )
}

@Composable
fun WifiCommandStatusBanner(
  command: WifiRouterCommandStatus,
  modifier: Modifier = Modifier,
) {
  val status = command.normalizedStatus
  val bg: Color
  val border: Color
  val accent: Color
  val ink: Color
  val icon: androidx.compose.ui.graphics.vector.ImageVector
  val heading: String

  when (status) {
    RouterCommandStatus.COMPLETED -> {
      bg = WifiDoneBg
      border = WifiDoneBorder
      accent = WifiDoneAccent
      ink = WifiDoneInk
      icon = Icons.Rounded.CheckCircle
      heading = stringResource(id = R.string.wifi_status_completed_title)
    }
    RouterCommandStatus.PROCESSING -> {
      bg = WifiActiveBg
      border = WifiActiveBorder
      accent = WifiActiveAccent
      ink = WifiActiveInk
      icon = Icons.Rounded.Sync
      heading = stringResource(id = R.string.wifi_status_processing_title)
    }
    RouterCommandStatus.FAILED -> {
      bg = WifiFailedBg
      border = WifiFailedBorder
      accent = WifiFailedAccent
      ink = WifiFailedInk
      icon = Icons.Rounded.ErrorOutline
      heading = stringResource(id = R.string.wifi_status_failed_title)
    }
    else -> {
      bg = WifiPendingBg
      border = WifiPendingBorder
      accent = WifiPendingAccent
      ink = WifiPendingInk
      icon = Icons.Rounded.Schedule
      heading = stringResource(id = R.string.wifi_status_pending_title)
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(12.dp),
    color = bg,
    border = BorderStroke(1.dp, border),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(18.dp),
      )
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          text = heading,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = ink,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val detail =
          buildString {
            if (command.newSsid.isNotBlank()) append("SSID: ${command.newSsid}")
            if (command.statusMessage.isNotBlank()) {
              if (isNotEmpty()) append(" • ")
              append(command.statusMessage)
            }
          }
        if (detail.isNotBlank()) {
          Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = ink.copy(alpha = 0.85f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f),
      ) {
        Text(
          text = command.statusBadgeLabel,
          style =
            MaterialTheme.typography.labelSmall.copy(
              fontSize = 9.5.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.3.sp,
            ),
          color = ink,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }
    }
  }
}
