package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PonOutageEntry

private val OutageAmberBgTop = Color(0xFFFFFBEB)
private val OutageAmberBgBottom = Color(0xFFFEF3C7)
private val OutageAmberBorder = Color(0xFFF59E0B)
private val OutageAmberAccent = Color(0xFFD97706)
private val OutageAmberInk = Color(0xFF78350F)
private val OutageAmberBodyInk = Color(0xFF92400E)

/**
 * Helpful maintenance notice shown on the Customer Home Dashboard whenever
 * `olt_status_v2/OUTAGE_ALERTS` indicates a PON outage affecting the customer's linked ONU.
 * Never exposes any OLT or VPS IP address.
 */
@Composable
fun AreaFiberMaintenanceCard(
  outage: PonOutageEntry,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "outage_notice_pulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.4f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "outage_pulse_alpha",
    )

  Surface(
    modifier = modifier.fillMaxWidth().testTag("area_fiber_maintenance_card"),
    shape = RoundedCornerShape(20.dp),
    color = OutageAmberBgTop,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.4.dp, OutageAmberBorder),
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.verticalGradient(
              colors = listOf(OutageAmberBgTop, OutageAmberBgBottom),
            ),
          )
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(40.dp)
              .clip(CircleShape)
              .background(OutageAmberBorder.copy(alpha = 0.22f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.WarningAmber,
            contentDescription = stringResource(id = R.string.area_maintenance_badge),
            tint = OutageAmberAccent,
            modifier = Modifier.size(22.dp),
          )
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier =
                Modifier.size(7.dp)
                  .alpha(pulseAlpha)
                  .clip(CircleShape)
                  .background(OutageAmberAccent),
            )
            Text(
              text = stringResource(id = R.string.area_maintenance_badge),
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.4.sp,
                ),
              color = OutageAmberInk,
              maxLines = 1,
            )
          }

          Text(
            text = stringResource(id = R.string.area_maintenance_message),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = OutageAmberInk,
            modifier = Modifier.testTag("area_fiber_maintenance_message"),
          )
        }
      }

      if (outage.displayPonLabel.isNotBlank() || outage.message.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color.White.copy(alpha = 0.72f),
          border = BorderStroke(1.dp, OutageAmberBorder.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Engineering,
              contentDescription = null,
              tint = OutageAmberAccent,
              modifier = Modifier.size(16.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              if (outage.displayPonLabel.isNotBlank()) {
                Text(
                  text = stringResource(id = R.string.area_maintenance_affected_pon, outage.displayPonLabel),
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      fontFamily = FontFamily.Monospace,
                    ),
                  color = OutageAmberInk,
                )
              }
              if (outage.message.isNotBlank()) {
                Text(
                  text = outage.message,
                  style = MaterialTheme.typography.bodySmall,
                  color = OutageAmberBodyInk,
                )
              }
            }
          }
        }
      }
    }
  }
}
