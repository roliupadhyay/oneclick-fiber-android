package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
  val newVersionLabel = updateConfig.versionLabel.ifBlank { "v${updateConfig.versionCode}" }
  val isDownloading = downloadState is UpdateDownloadState.Downloading

  BackHandler(enabled = !isDownloading) { onDismiss() }

  // Spring-In Entrance Animation
  val scaleAnim = remember { Animatable(0.82f) }
  LaunchedEffect(Unit) {
    scaleAnim.animateTo(
      targetValue = 1f,
      animationSpec = spring(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessLow
      )
    )
  }

  // Pulsing live dot transition
  val infiniteTransition = rememberInfiniteTransition(label = "pulse_transition")
  val pulseAlpha by infiniteTransition.animateFloat(
    initialValue = 0.3f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(800),
      repeatMode = RepeatMode.Reverse
    ),
    label = "pulse_alpha"
  )

  Dialog(
    onDismissRequest = { if (!isDownloading) onDismiss() },
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false
    )
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(24.dp),
      contentAlignment = Alignment.Center
    ) {
      Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.3f)),
        modifier = Modifier
          .widthIn(max = 420.dp)
          .fillMaxWidth()
          .scale(scaleAnim.value)
          .testTag("update_available_dialog"),
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
          // Top Header Row with Floating Rocket Icon & Pulsing Badge
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              Surface(
                shape = CircleShape,
                color = colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(44.dp)
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (downloadState is UpdateDownloadState.ReadyToInstall) Icons.Rounded.CheckCircle else Icons.Rounded.RocketLaunch,
                    contentDescription = null,
                    tint = if (downloadState is UpdateDownloadState.ReadyToInstall) VerificationSuccessEmerald else colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                  )
                }
              }
              Column {
                Text(
                  text = stringResource(id = R.string.update_dialog_title),
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .size(8.dp)
                      .clip(CircleShape)
                      .background(VerificationSuccessEmerald.copy(alpha = pulseAlpha))
                  )
                  Text(
                    text = "Update Available • $newVersionLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.primary
                  )
                }
              }
            }
          }

          // Version comparison card
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colorScheme.background,
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = stringResource(
                id = R.string.update_dialog_versions,
                installedVersionName,
                newVersionLabel,
              ),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
              color = colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            )
          }

          // What's New in This Update Section
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colorScheme.background,
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              Text(
                text = "✨ What's New in This Update:",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.primary
              )
              val cleanNotes = updateConfig.releaseNotes
                .takeIf { notes ->
                  val lower = notes.lowercase()
                  notes.isNotBlank() &&
                    !lower.contains("com.oneclick") &&
                    !lower.contains("firestore") &&
                    !lower.contains("jetpack compose") &&
                    !lower.contains("kotlin") &&
                    !lower.contains("(code ")
                }
                ?: "• Faster 1-Tap Plan Renewal & Instant A4 PDF Invoice\n• Improved In-App UPI & Payment Checkout\n• Real-Time Bill Tracking & Live Support Alerts"
              Text(
                text = cleanNotes,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
              )
            }
          }

          // Download State / Progress / Ready / Error
          when (downloadState) {
            UpdateDownloadState.Idle -> Unit

            is UpdateDownloadState.Downloading -> {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.background,
                border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().testTag("update_downloading_card"),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = "Downloading Update…",
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.secondary,
                    )
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      if (downloadState.speedMbPerSec > 0.0) {
                        Surface(
                          shape = RoundedCornerShape(50),
                          color = VerificationSuccessEmerald.copy(alpha = 0.14f),
                          border = BorderStroke(0.5.dp, VerificationSuccessEmerald.copy(alpha = 0.4f)),
                          modifier = Modifier.testTag("update_speed_badge"),
                        ) {
                          val speedLabel =
                            if (downloadState.activeThreads > 1) {
                              String.format(
                                java.util.Locale.US,
                                "⚡ %.1f MB/s • %dx",
                                downloadState.speedMbPerSec,
                                downloadState.activeThreads,
                              )
                            } else {
                              String.format(
                                java.util.Locale.US,
                                "⚡ %.1f MB/s",
                                downloadState.speedMbPerSec,
                              )
                            }
                          Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = VerificationSuccessEmerald,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                          )
                        }
                      }
                      if (downloadState.progressPercent != null) {
                        Text(
                          text = "${downloadState.progressPercent}%",
                          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                          color = colorScheme.primary,
                        )
                      }
                    }
                  }
                  Text(
                    text = progressText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                  )
                  if (downloadState.progressPercent != null) {
                    LinearProgressIndicator(
                      progress = { (downloadState.progressPercent / 100f).coerceIn(0f, 1f) },
                      color = colorScheme.secondary,
                      trackColor = colorScheme.outline.copy(alpha = 0.3f),
                      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    )
                  } else {
                    LinearProgressIndicator(
                      color = colorScheme.secondary,
                      trackColor = colorScheme.outline.copy(alpha = 0.3f),
                      modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    )
                  }
                }
              }
            }

            is UpdateDownloadState.ReadyToInstall -> {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = VerificationSuccessEmerald.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("update_ready_card"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = null,
                    tint = VerificationSuccessEmerald,
                    modifier = Modifier.size(24.dp),
                  )
                  Text(
                    text = if (downloadState.needsInstallPermission) {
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

          // Action Buttons Row
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
          ) {
            if (!isDownloading) {
              TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("update_later_button")
              ) {
                Text(
                  text = stringResource(id = R.string.update_dialog_later_button),
                  color = colorScheme.onSurfaceVariant,
                  style = MaterialTheme.typography.labelLarge
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
            }

            when (downloadState) {
              is UpdateDownloadState.Downloading -> Unit

              is UpdateDownloadState.ReadyToInstall -> {
                Button(
                  onClick = onInstallNow,
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = VerificationSuccessEmerald,
                    contentColor = colorScheme.background,
                  ),
                  modifier = Modifier.height(48.dp).testTag("update_install_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(
                    text = stringResource(id = R.string.update_install_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  )
                }
              }

              is UpdateDownloadState.Error -> {
                Button(
                  onClick = onUpdateNow,
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.secondary,
                    contentColor = colorScheme.onSecondary,
                  ),
                  modifier = Modifier.height(48.dp).testTag("update_now_button"),
                ) {
                  Text(
                    text = stringResource(id = R.string.update_retry_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  )
                }
              }

              UpdateDownloadState.Idle -> {
                Button(
                  onClick = onUpdateNow,
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                  ),
                  modifier = Modifier.height(48.dp).testTag("update_now_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(
                    text = stringResource(id = R.string.update_dialog_download_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
