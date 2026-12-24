package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonPin
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppNotice
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import java.util.Locale

/**
 * Clean MyJio-style Bilingual (English + मराठी) Alert & Plan Offer Pop-Up Dialog
 * supporting BOTH Broadcast/Area notices (`targetUserId` empty) AND single-user-ID targeted notices.
 * Zero text overflow across compact screens.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BilingualNoticeDialog(
  notice: AppNotice,
  onGotItClick: () -> Unit,
  onRenewOrViewOfferClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val rawCategory = notice.category.ifBlank { notice.type }.trim()
  val isUrgentAlert =
    notice.priority.equals("high", ignoreCase = true) ||
      rawCategory.contains("cut", ignoreCase = true) ||
      rawCategory.contains("outage", ignoreCase = true) ||
      rawCategory.contains("alert", ignoreCase = true)
  val isOffer =
    rawCategory.contains("offer", ignoreCase = true) ||
      rawCategory.contains("plan", ignoreCase = true) ||
      rawCategory.contains("promo", ignoreCase = true) ||
      rawCategory.contains("renew", ignoreCase = true)

  val headerGradient =
    when {
      isUrgentAlert -> listOf(Color(0xFF9F1239), VerificationErrorRed)
      isOffer -> listOf(Color(0xFF065F46), VerificationSuccessEmerald)
      else -> listOf(Color(0xFF0A2885), RoyalBluePrimary)
    }

  val accentColor =
    when {
      isUrgentAlert -> VerificationErrorRed
      isOffer -> VerificationSuccessEmerald
      else -> RoyalBluePrimary
    }

  val headerIcon =
    when {
      isUrgentAlert -> Icons.Rounded.WarningAmber
      isOffer -> Icons.Rounded.LocalOffer
      notice.isTargeted -> Icons.Rounded.NotificationsActive
      else -> Icons.Rounded.Campaign
    }

  val categoryLabel =
    when {
      isUrgentAlert -> {
        val normalized = rawCategory.uppercase(Locale.ROOT)
        if (normalized.isBlank() || normalized == "ALERT") "⚠️ SERVICE ALERT"
        else "⚠️ $normalized"
      }
      isOffer -> {
        val normalized = rawCategory.uppercase(Locale.ROOT)
        if (normalized.isBlank() || normalized == "OFFER" || normalized == "PROMO") "🎉 OFFER"
        else "🎉 $normalized"
      }
      else -> {
        val normalized = rawCategory.uppercase(Locale.ROOT)
        if (normalized.isBlank() || normalized == "NOTICE") "🔔 NOTICE"
        else "🔔 $normalized"
      }
    }

  val cleanArea = notice.area.trim().ifBlank { "Kalyan East" }
  val areaPillText =
    if (cleanArea.contains("421306")) "📍 $cleanArea" else "📍 $cleanArea • 421306"

  Dialog(
    onDismissRequest = onGotItClick,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = colorScheme.surface,
      border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.35f)),
      shadowElevation = 12.dp,
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .widthIn(max = 360.dp)
          .wrapContentHeight()
          .testTag("bilingual_notice_popup_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        // MyJio-style Top Banner Header
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .background(Brush.horizontalGradient(headerGradient))
              .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f).padding(end = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.18f),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = headerIcon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                  )
                }
              }

              Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  text = "ONECLICK FIBER UPDATE",
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.ExtraBold,
                      letterSpacing = 0.6.sp,
                    ),
                  color = Color.White.copy(alpha = 0.88f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text =
                    if (notice.isTargeted) "Personal Account Alert"
                    else "Customer Announcement",
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }

            IconButton(
              onClick = onGotItClick,
              modifier = Modifier.testTag("bilingual_popup_close_button"),
            ) {
              Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.24f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                modifier = Modifier.size(34.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cut / Close notice",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        // Scrollable Body Content (safe on small phones & large font scales)
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 330.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 18.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Category Badge + Area Pill + Optional Personal Badge using FlowRow (zero clipping)
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(50),
              color = accentColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
              modifier = Modifier.testTag("bilingual_popup_category_badge"),
            ) {
              Text(
                text = categoryLabel,
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                  ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }

            Surface(
              shape = RoundedCornerShape(50),
              color = Color(0xFFEFF6FF),
              border = BorderStroke(1.dp, Color(0xFFBFDBFE)),
              modifier = Modifier.testTag("bilingual_popup_area_pill"),
            ) {
              Text(
                text = areaPillText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = RoyalBluePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }

            if (notice.isTargeted) {
              Surface(
                shape = RoundedCornerShape(50),
                color = GoldAmber.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.5f)),
                modifier = Modifier.testTag("bilingual_popup_user_badge"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PersonPin,
                    contentDescription = null,
                    tint = Color(0xFF92400E),
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    text = "ID: ${notice.targetUserId.uppercase(Locale.ROOT)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF92400E),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }

          // English Section
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = notice.displayTitleEn,
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                  lineHeight = 22.sp,
                ),
              color = colorScheme.onSurface,
              softWrap = true,
              modifier = Modifier.testTag("bilingual_popup_title_en"),
            )
            if (notice.displayMessageEn.isNotBlank()) {
              Text(
                text = notice.displayMessageEn,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = colorScheme.onSurfaceVariant,
                softWrap = true,
                modifier = Modifier.testTag("bilingual_popup_message_en"),
              )
            }
          }

          // Marathi Section (मराठी)
          if (notice.hasMarathi) {
            HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.45f))
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = Color(0xFFF8FAFC),
              border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
              modifier = Modifier.fillMaxWidth().testTag("bilingual_popup_marathi_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(50),
                  color = RoyalBluePrimary.copy(alpha = 0.12f),
                ) {
                  Text(
                    text = "मराठी सूचना",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = RoyalBluePrimary,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }

                if (notice.titleMr.isNotBlank()) {
                  Text(
                    text = notice.titleMr,
                    style =
                      MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 20.sp,
                      ),
                    color = colorScheme.onSurface,
                    softWrap = true,
                    modifier = Modifier.testTag("bilingual_popup_title_mr"),
                  )
                }

                if (notice.messageMr.isNotBlank()) {
                  Text(
                    text = notice.messageMr,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = colorScheme.onSurfaceVariant,
                    softWrap = true,
                    modifier = Modifier.testTag("bilingual_popup_message_mr"),
                  )
                }
              }
            }
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.45f))

        // Full-width Action Buttons (guaranteed 48.dp touch target & zero overflow)
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (isOffer) {
            Button(
              onClick = onRenewOrViewOfferClick,
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = accentColor,
                  contentColor = Color.White,
                ),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .testTag("bilingual_popup_renew_offer_button"),
            ) {
              Text(
                text = "Renew / View Offer",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }

          OutlinedButton(
            onClick = onGotItClick,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.65f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accentColor),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("bilingual_popup_got_it_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Cut / Close",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
