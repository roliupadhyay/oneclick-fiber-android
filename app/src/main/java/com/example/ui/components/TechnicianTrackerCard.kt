package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LiveTechnicianJob
import com.example.data.TechnicianJobType
import com.example.ui.theme.AmberGold
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun LiveTechnicianTrackerCard(
  job: LiveTechnicianJob,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val statusColor =
    when {
      job.isCompleted -> VerificationSuccessEmerald
      job.step >= 2 -> colorScheme.primary
      else -> AmberGold
    }
  val finalStepLabel =
    stringResource(
      id =
        if (job.type == TechnicianJobType.BOOKING) R.string.tech_tracker_step_3_booking
        else R.string.tech_tracker_step_3_ticket,
    )

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.25.dp, statusColor.copy(alpha = 0.5f)),
    modifier = modifier.fillMaxWidth().testTag("dashboard_technician_tracker_card"),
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
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = statusColor.copy(alpha = 0.14f),
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.Engineering,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = job.title,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (job.referenceCode.isNotBlank()) {
              Text(
                text = job.referenceCode,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        Surface(
          shape = RoundedCornerShape(50),
          color = statusColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = job.technicianStatus.ifBlank { job.status },
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = statusColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (job.subtitle.isNotBlank()) {
        Text(
          text = job.subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.65f))

      TechnicianStepProgressBar(
        currentStep = job.step,
        technicianName = job.technicianName,
        technicianPhone = job.technicianPhone,
        finalStepLabel = finalStepLabel,
        testTagPrefix = "dashboard_tech_steps",
      )

      if (!job.isCompleted && job.completionOtp.isNotBlank()) {
        SafeCompletionOtpBox(
          completionOtp = job.completionOtp,
          testTag = "dashboard_safe_otp_box",
        )
      }
    }
  }
}

@Composable
fun TechnicianStepProgressBar(
  currentStep: Int,
  technicianName: String,
  technicianPhone: String = "",
  finalStepLabel: String = stringResource(id = R.string.tech_tracker_step_3_booking),
  testTagPrefix: String = "tech_progress",
) {
  val colorScheme = MaterialTheme.colorScheme
  val step1Label = stringResource(id = R.string.tech_tracker_step_1)
  val step2Label =
    if (technicianName.isNotBlank()) {
      stringResource(id = R.string.tech_tracker_step_2_named, technicianName)
    } else {
      stringResource(id = R.string.tech_tracker_step_2_plain)
    }
  val steps = listOf(step1Label, step2Label, finalStepLabel)

  Column(
    modifier = Modifier.fillMaxWidth().testTag(testTagPrefix),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 3-segment visual progress bar
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      for (stepNumber in 1..3) {
        val active = stepNumber <= currentStep
        val segmentColor =
          when {
            stepNumber == 3 && active -> VerificationSuccessEmerald
            active -> colorScheme.primary
            else -> colorScheme.outline.copy(alpha = 0.55f)
          }
        Box(
          modifier =
            Modifier.weight(1f)
              .height(6.dp)
              .clip(RoundedCornerShape(50))
              .background(segmentColor)
        )
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      steps.forEachIndexed { index, label ->
        val stepNumber = index + 1
        val reached = stepNumber <= currentStep
        val isFinalComplete = stepNumber == 3 && currentStep >= 3
        val accent =
          when {
            isFinalComplete -> VerificationSuccessEmerald
            reached -> colorScheme.primary
            else -> colorScheme.onSurfaceVariant
          }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = CircleShape,
            color =
              if (reached) accent.copy(alpha = 0.16f)
              else colorScheme.surfaceVariant,
            modifier = Modifier.size(22.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector =
                  if (reached) Icons.Rounded.CheckCircle
                  else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
              )
            }
          }
          Text(
            text = label,
            style =
              MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (reached) FontWeight.SemiBold else FontWeight.Normal,
              ),
            color = if (reached) colorScheme.onSurface else colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (technicianPhone.isNotBlank() && currentStep < 3) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "Technician Contact: $technicianPhone",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
          color = colorScheme.primary,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
      }
    }
  }
}

@Composable
fun SafeCompletionOtpBox(
  completionOtp: String,
  testTag: String = "safe_completion_otp_box",
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = AmberGold.copy(alpha = 0.13f),
    border = BorderStroke(1.25.dp, AmberGold.copy(alpha = 0.72f)),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Lock,
          contentDescription = null,
          tint = AmberGold,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = stringResource(id = R.string.safe_otp_title, completionOtp),
          style =
            MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.Bold,
              fontFamily = FontFamily.Monospace,
            ),
          color = colorScheme.onSurface,
        )
      }
      Text(
        text = stringResource(id = R.string.safe_otp_subtitle),
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}
