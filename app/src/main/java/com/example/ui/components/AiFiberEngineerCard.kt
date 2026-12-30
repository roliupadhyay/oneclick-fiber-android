package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AiDiagnosisSeverity
import com.example.data.AiEngineerUiState
import com.example.data.AiRecommendedAction
import com.example.data.FiberEngineerTelemetrySnapshot
import com.example.data.FiberSymptomPreset
import com.example.data.RouterCommandStatus
import com.example.data.WifiRouterCommandStatus
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AiFiberEngineerCard(
  telemetry: FiberEngineerTelemetrySnapshot,
  aiState: AiEngineerUiState,
  latestRebootCommand: WifiRouterCommandStatus? = null,
  isSubmittingAutoFix: Boolean = false,
  autoFixError: String? = null,
  onAskQuestion: (String) -> Unit,
  onSelectSymptom: (FiberSymptomPreset) -> Unit,
  onTriggerAutoFix: (AiRecommendedAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  var customQuestion by rememberSaveable { mutableStateOf("") }
  var isAssistantSheetOpen by rememberSaveable { mutableStateOf(false) }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("ai_fiber_engineer_card"),
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.3.dp, RoyalBluePrimary.copy(alpha = 0.32f)),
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
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier =
              Modifier.size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                  Brush.linearGradient(
                    colors = listOf(RoyalBluePrimary, Color(0xFF4F46E5))
                  )
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.Psychology,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.ai_engineer_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = stringResource(id = R.string.ai_engineer_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        IconButton(
          onClick = { isAssistantSheetOpen = true },
          modifier = Modifier.testTag("ai_engineer_expand_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.OpenInFull,
            contentDescription = stringResource(id = R.string.ai_engineer_open_sheet_button),
            tint = RoyalBluePrimary,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      // Live Telemetry Summary Strip (Rx Power, Devices, Plan Days)
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TelemetryMiniPill(
          label = "Rx: ${telemetry.rxPowerText}",
          highlightColor =
            if (telemetry.isLosOrWeakSignal) VerificationErrorRed else VerificationSuccessEmerald,
        )
        TelemetryMiniPill(
          label = "${telemetry.connectedDeviceCount} Wi-Fi Devices",
          highlightColor = RoyalBluePrimary,
        )
        val planPill =
          when {
            telemetry.daysRemaining != null && telemetry.daysRemaining < 0 -> "Plan Expired"
            telemetry.daysRemaining != null -> "${telemetry.daysRemaining}d Left"
            telemetry.planName.isNotBlank() -> telemetry.planName.take(18)
            else -> "Plan Syncing"
          }
        TelemetryMiniPill(
          label = planPill,
          highlightColor =
            if (telemetry.daysRemaining != null && telemetry.daysRemaining < 0) {
              VerificationErrorRed
            } else {
              Color(0xFF0284C7)
            },
        )
      }

      AiEngineerInteractiveBody(
        aiState = aiState,
        customQuestion = customQuestion,
        onQuestionChange = { customQuestion = it },
        latestRebootCommand = latestRebootCommand,
        isSubmittingAutoFix = isSubmittingAutoFix,
        autoFixError = autoFixError,
        onSelectSymptom = { preset ->
          customQuestion = preset.label
          onSelectSymptom(preset)
        },
        onSubmitQuestion = {
          val trimmed = customQuestion.trim()
          if (trimmed.isNotEmpty()) {
            onAskQuestion(trimmed)
          }
        },
        onTriggerAutoFix = onTriggerAutoFix,
      )
    }
  }

  if (isAssistantSheetOpen) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
      onDismissRequest = { isAssistantSheetOpen = false },
      sheetState = sheetState,
      containerColor = colorScheme.surface,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
            .testTag("ai_fiber_engineer_sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.ai_engineer_title),
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = "Live Telemetry: Rx ${telemetry.rxPowerText} • ${telemetry.ponStatus} • ${telemetry.connectedDeviceCount} devices",
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = { isAssistantSheetOpen = false }) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(id = R.string.policy_dialog_close),
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f))

        AiEngineerInteractiveBody(
          aiState = aiState,
          customQuestion = customQuestion,
          onQuestionChange = { customQuestion = it },
          latestRebootCommand = latestRebootCommand,
          isSubmittingAutoFix = isSubmittingAutoFix,
          autoFixError = autoFixError,
          onSelectSymptom = { preset ->
            customQuestion = preset.label
            onSelectSymptom(preset)
          },
          onSubmitQuestion = {
            val trimmed = customQuestion.trim()
            if (trimmed.isNotEmpty()) {
              onAskQuestion(trimmed)
            }
          },
          onTriggerAutoFix = onTriggerAutoFix,
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiEngineerInteractiveBody(
  aiState: AiEngineerUiState,
  customQuestion: String,
  onQuestionChange: (String) -> Unit,
  latestRebootCommand: WifiRouterCommandStatus?,
  isSubmittingAutoFix: Boolean,
  autoFixError: String?,
  onSelectSymptom: (FiberSymptomPreset) -> Unit,
  onSubmitQuestion: () -> Unit,
  onTriggerAutoFix: (AiRecommendedAction) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      text = "QUICK SYMPTOMS",
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.7.sp,
      ),
      color = colorScheme.onSurfaceVariant,
    )

    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FiberSymptomPreset.entries.forEach { preset ->
        Surface(
          shape = RoundedCornerShape(50),
          color = colorScheme.primaryContainer.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
          modifier =
            Modifier.minimumInteractiveComponentSize()
              .clip(RoundedCornerShape(50))
              .clickable(enabled = aiState !is AiEngineerUiState.Loading) {
                onSelectSymptom(preset)
              }
              .testTag("ai_symptom_${preset.name.lowercase()}"),
        ) {
          Text(
            text = preset.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = customQuestion,
        onValueChange = onQuestionChange,
        placeholder = {
          Text(
            text = stringResource(id = R.string.ai_engineer_input_hint),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSubmitQuestion() }),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).testTag("ai_engineer_question_input"),
      )

      Button(
        onClick = onSubmitQuestion,
        enabled = customQuestion.isNotBlank() && aiState !is AiEngineerUiState.Loading,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.heightIn(min = 52.dp).testTag("ai_engineer_ask_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Send,
          contentDescription = stringResource(id = R.string.ai_engineer_ask_button),
          modifier = Modifier.size(18.dp),
        )
      }
    }

    AnimatedVisibility(visible = aiState !is AiEngineerUiState.Idle) {
      when (aiState) {
        is AiEngineerUiState.Loading,
        is AiEngineerUiState.Streaming -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = colorScheme.primaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth().testTag("ai_engineer_loading_box"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.2.dp)
              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = stringResource(id = R.string.ai_engineer_analyzing),
                  style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                  color = colorScheme.onSurface,
                )
                if (aiState is AiEngineerUiState.Streaming && aiState.rawChars > 0) {
                  Text(
                    text = "Streaming diagnostics (${aiState.rawChars} chars)…",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        is AiEngineerUiState.Error -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = VerificationErrorRed.copy(alpha = 0.1f),
            border = BorderStroke(1.dp, VerificationErrorRed.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("ai_engineer_error_box"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = VerificationErrorRed,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = aiState.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = VerificationErrorRed,
                )
                OutlinedButton(
                  onClick = { onAskQuestionRetry(aiState.question, onSelectSymptom = {}, onAsk = onSubmitQuestion) },
                  modifier = Modifier.heightIn(min = 48.dp),
                ) {
                  Text("Retry Diagnostics")
                }
              }
            }
          }
        }

        is AiEngineerUiState.Success -> {
          val diagnosis = aiState.diagnosis
          val accentColor =
            when (diagnosis.severity) {
              AiDiagnosisSeverity.OPTIMAL -> VerificationSuccessEmerald
              AiDiagnosisSeverity.ATTENTION -> GoldAmber
              AiDiagnosisSeverity.CRITICAL -> VerificationErrorRed
            }

          Surface(
            shape = RoundedCornerShape(18.dp),
            color = accentColor.copy(alpha = 0.08f),
            border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth().testTag("ai_engineer_result_box"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = diagnosis.rootCauseTitle,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.onSurface,
                  modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Surface(
                  shape = RoundedCornerShape(50),
                  color = accentColor.copy(alpha = 0.16f),
                ) {
                  Text(
                    text = diagnosis.severity.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      fontFamily = FontFamily.Monospace,
                    ),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }

              if (diagnosis.explanationEn.isNotBlank()) {
                Text(
                  text = diagnosis.explanationEn,
                  style = MaterialTheme.typography.bodySmall,
                  color = colorScheme.onSurface,
                )
              }

              if (diagnosis.explanationHi.isNotBlank()) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = colorScheme.surface.copy(alpha = 0.78f),
                  border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.5f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = "हिंदी / Hinglish: ${diagnosis.explanationHi}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp),
                  )
                }
              }

              if (diagnosis.quickTips.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  diagnosis.quickTips.forEach { tip ->
                    Text(
                      text = "• $tip",
                      style = MaterialTheme.typography.labelSmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }

              if (diagnosis.recommendedAction != AiRecommendedAction.NONE &&
                diagnosis.actionButtonLabel.isNotBlank()
              ) {
                Button(
                  onClick = { onTriggerAutoFix(diagnosis.recommendedAction) },
                  enabled = !isSubmittingAutoFix,
                  shape = RoundedCornerShape(14.dp),
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor =
                        if (diagnosis.recommendedAction == AiRecommendedAction.RAISE_TECH_TICKET) {
                          VerificationErrorRed
                        } else {
                          RoyalBluePrimary
                        },
                      contentColor = Color.White,
                    ),
                  modifier =
                    Modifier.fillMaxWidth()
                      .heightIn(min = 48.dp)
                      .testTag("ai_engineer_autofix_button"),
                ) {
                  if (isSubmittingAutoFix) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = Color.White,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = stringResource(id = R.string.ai_engineer_autofix_running),
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                  } else {
                    Icon(
                      imageVector =
                        when (diagnosis.recommendedAction) {
                          AiRecommendedAction.REBOOT_ROUTER -> Icons.Rounded.RestartAlt
                          AiRecommendedAction.RAISE_TECH_TICKET -> Icons.Rounded.Build
                          else -> Icons.Rounded.AutoFixHigh
                        },
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                      text = diagnosis.actionButtonLabel,
                      style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                  }
                }
              }
            }
          }
        }

        AiEngineerUiState.Idle -> Unit
      }
    }

    if (latestRebootCommand != null) {
      RebootRouterCommandStatusBanner(command = latestRebootCommand)
    }

    if (!autoFixError.isNullOrBlank()) {
      Text(
        text = autoFixError,
        style = MaterialTheme.typography.bodySmall,
        color = VerificationErrorRed,
      )
    }
  }
}

private inline fun onAskQuestionRetry(
  @Suppress("UNUSED_PARAMETER") question: String,
  onSelectSymptom: () -> Unit,
  onAsk: () -> Unit,
) {
  onSelectSymptom()
  onAsk()
}

@Composable
private fun TelemetryMiniPill(
  label: String,
  highlightColor: Color,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = highlightColor.copy(alpha = 0.12f),
    border = BorderStroke(1.dp, highlightColor.copy(alpha = 0.35f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
      ),
      color = highlightColor,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun RebootRouterCommandStatusBanner(command: WifiRouterCommandStatus) {
  val status = command.normalizedStatus
  val (accent, icon, label) =
    when (status) {
      RouterCommandStatus.COMPLETED ->
        Triple(
          VerificationSuccessEmerald,
          Icons.Rounded.CheckCircle,
          "Router reboot completed",
        )
      RouterCommandStatus.FAILED ->
        Triple(
          VerificationErrorRed,
          Icons.Rounded.ErrorOutline,
          command.statusMessage.ifBlank { "Router reboot could not be completed" },
        )
      else ->
        Triple(
          RoyalBluePrimary,
          Icons.Rounded.Schedule,
          "Router reboot queued (usually 60–90 sec)…",
        )
    }

  Surface(
    shape = RoundedCornerShape(12.dp),
    color = accent.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth().testTag("ai_engineer_reboot_status_banner"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f),
      )
      Surface(shape = RoundedCornerShape(50), color = accent.copy(alpha = 0.15f)) {
        Text(
          text = command.statusBadgeLabel,
          style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
          color = accent,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
  }
}
