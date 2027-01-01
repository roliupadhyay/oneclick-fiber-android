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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AreaOutageBroadcast
import com.example.ui.theme.EmblemRoseRed
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.GoldAmberContainer
import com.example.ui.theme.OnGoldAmber

private val CriticalBgTop = Color(0xFFFEF2F2)
private val CriticalBgBottom = Color(0xFFFEE2E2)
private val CriticalTextDark = Color(0xFF7F1D1D)
private val CriticalLabelDark = Color(0xFF991B1B)
private val AmberBgTop = Color(0xFFFFFBEB)

/**
 * High-visibility real-time amber/red top alert banner for Firestore `area_outages`.
 * Renders critical red for fiber cuts and amber for MSEB power outages or OLT maintenance.
 * Automatically renders nothing when [broadcasts] is empty.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AreaOutageBroadcastCard(
  broadcasts: List<AreaOutageBroadcast>,
  modifier: Modifier = Modifier,
) {
  if (broadcasts.isEmpty()) return

  val infiniteTransition = rememberInfiniteTransition(label = "broadcast_pulse")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 800, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "broadcast_pulse_alpha",
    )

  Column(
    modifier = modifier.fillMaxWidth().testTag("area_outage_broadcast_container"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    broadcasts.forEach { broadcast ->
      val isCritical = broadcast.isCriticalFiberCut
      val borderColor = if (isCritical) EmblemRoseRed else GoldAmber
      val bgTop = if (isCritical) CriticalBgTop else AmberBgTop
      val bgBottom = if (isCritical) CriticalBgBottom else GoldAmberContainer
      val accentColor = if (isCritical) EmblemRoseRed else GoldAmber
      val headingColor = if (isCritical) CriticalLabelDark else OnGoldAmber
      val bodyColor = if (isCritical) CriticalTextDark else OnGoldAmber
      val chipBg =
        if (isCritical) EmblemRoseRed.copy(alpha = 0.14f) else GoldAmber.copy(alpha = 0.24f)

      Surface(
        modifier =
          Modifier.fillMaxWidth().testTag("area_outage_broadcast_card_${broadcast.id}"),
        shape = RoundedCornerShape(18.dp),
        color = bgTop,
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.5.dp, borderColor),
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .background(Brush.verticalGradient(colors = listOf(bgTop, bgBottom)))
              .padding(14.dp),
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(38.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = "Service alert warning for ${broadcast.normalizedAreaName}",
              tint = headingColor,
              modifier = Modifier.size(22.dp),
            )
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
              itemVerticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Box(
                  modifier =
                    Modifier.size(7.dp)
                      .alpha(pulseAlpha)
                      .clip(CircleShape)
                      .background(accentColor),
                )
                Text(
                  text = "LIVE SERVICE ALERT",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontSize = 10.sp,
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 0.5.sp,
                    ),
                  color = headingColor,
                )
              }
              Surface(
                shape = RoundedCornerShape(50),
                color = chipBg,
                modifier = Modifier.testTag("area_outage_eta_badge_${broadcast.id}"),
              ) {
                Text(
                  text = "ETA: ${broadcast.normalizedEtaTime}",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold,
                    ),
                  color = headingColor,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
              }
            }

            Text(
              text = broadcast.displayBannerMessage,
              style =
                MaterialTheme.typography.bodySmall.copy(
                  fontWeight = FontWeight.Bold,
                  lineHeight = 18.sp,
                ),
              color = bodyColor,
              modifier = Modifier.testTag("area_outage_banner_text"),
            )

            val customNote = broadcast.displayCustomMessage
            if (customNote.isNotBlank()) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color.White.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, borderColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = customNote,
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Medium,
                      lineHeight = 16.sp,
                    ),
                  color = bodyColor,
                  modifier =
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                      .testTag("area_outage_custom_message_${broadcast.id}"),
                )
              }
            }
          }
        }
      }
    }
  }
}
