package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OneClickLinks
import com.example.data.SupportTicketCreatedResult
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationSuccessEmerald

private data class CustomerReviewItem(
  val name: String,
  val locality: String,
  val initials: String,
  val avatarColor: Color,
  val quote: String,
  val rating: Int = 5,
)

private val KALYAN_EAST_REVIEWS =
  listOf(
    CustomerReviewItem(
      name = "Rohit Deshmukh",
      locality = "Hanuman Nagar",
      initials = "RD",
      avatarColor = Color(0xFF0A2885),
      quote =
        "Consistent FTTH speed even during heavy Kalyan rains. Steady ping for WFH video calls and quick local support.",
    ),
    CustomerReviewItem(
      name = "Sneha Kulkarni",
      locality = "Katemanivali",
      initials = "SK",
      avatarColor = Color(0xFF059669),
      quote =
        "Switched to the 200 Mbps Fiber + IPTV pack. Zero buffering on 4K TV and very polite technicians.",
    ),
    CustomerReviewItem(
      name = "Amit Patil",
      locality = "Tisgaon",
      initials = "AP",
      avatarColor = Color(0xFFD97706),
      quote =
        "Best fiber broadband in 421306! Same-day installation after my ₹300 booking with neat wiring.",
    ),
    CustomerReviewItem(
      name = "Priya Nair",
      locality = "Chinchpada",
      initials = "PN",
      avatarColor = Color(0xFF7C3AED),
      quote =
        "Honest pricing with zero extra GST surprises. Local engineer fixed my loose cable in under an hour.",
    ),
  )

// Palette tokens tailored to the website-synced sections
private val RoseSurfaceBg = Color(0xFFFFF1F2)
private val RoseBorder = Color(0xFFFECDD3)
private val RosePrimaryRed = Color(0xFFE11D48)
private val RoseDarkInk = Color(0xFF881337)
private val RoseMutedInk = Color(0xFF9F1239)

private val RewardGradientDarkGreen = Color(0xFF064E3B)
private val RewardGradientEmerald = Color(0xFF047857)
private val RewardGradientGoldDeep = Color(0xFF785A0E)
private val RewardButtonStartGreen = Color(0xFF22C55E)
private val RewardButtonMidLime = Color(0xFF84CC16)
private val RewardButtonEndGold = Color(0xFFFACC15)
private val RewardButtonDarkInk = Color(0xFF052E16)
private val RewardGoldBadgeText = Color(0xFFFDE68A)

/**
 * 1. Customer Reviews & Google Ratings Card (`4.8 ★ out of 5`)
 * Crisp white card with horizontal Kalyan East review cards + 2 full-width Google Review CTAs.
 */
@Composable
fun GoogleReviewsSectionCard(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  fun openGoogleReviews() {
    runCatching {
      context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(OneClickLinks.GOOGLE_REVIEWS_URL))
      )
    }
  }

  Surface(
    modifier = modifier.fillMaxWidth().testTag("google_reviews_card"),
    shape = RoundedCornerShape(20.dp),
    color = Color.White,
    border = BorderStroke(1.dp, colorScheme.outline),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Header row with rating + 5 gold stars
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color(0xFFFEF3C7),
          border = BorderStroke(1.dp, Color(0xFFFCD34D)),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              text = "4.8",
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 18.sp,
                ),
              color = Color(0xFF92400E),
              maxLines = 1,
            )
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(id = R.string.google_reviews_rating_text),
              style =
                MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            repeat(5) {
              Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = GoldAmber,
                modifier = Modifier.size(16.dp),
              )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
              imageVector = Icons.Rounded.Verified,
              contentDescription = null,
              tint = RoyalBluePrimary,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = "Google",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = RoyalBluePrimary,
              maxLines = 1,
            )
          }
        }
      }

      Text(
        text = stringResource(id = R.string.google_reviews_subtitle),
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = colorScheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      // Horizontal scrollable Kalyan East reviews
      LazyRow(
        modifier = Modifier.fillMaxWidth().testTag("google_reviews_row"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(horizontal = 2.dp),
      ) {
        items(items = KALYAN_EAST_REVIEWS, key = { it.name }) { review ->
          CustomerReviewCardItem(review = review)
        }
      }

      // 2 Full-Width Action Buttons
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { openGoogleReviews() },
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RoyalBluePrimary,
              contentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier =
            Modifier.fillMaxWidth().height(48.dp).testTag("write_google_review_button"),
        ) {
          Text(
            text = stringResource(id = R.string.google_reviews_write_button),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = { openGoogleReviews() },
          shape = RoundedCornerShape(14.dp),
          border = BorderStroke(1.25.dp, RoyalBluePrimary.copy(alpha = 0.65f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBluePrimary),
          contentPadding = PaddingValues(horizontal = 12.dp),
          modifier =
            Modifier.fillMaxWidth().height(48.dp).testTag("read_all_google_reviews_button"),
        ) {
          Text(
            text = stringResource(id = R.string.google_reviews_read_all_button),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun CustomerReviewCardItem(review: CustomerReviewItem) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = Color(0xFFF8FAFC),
    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
    modifier = Modifier.width(262.dp),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier.size(34.dp).clip(CircleShape).background(review.avatarColor),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = review.initials,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = Color.White,
            maxLines = 1,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = review.name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${review.locality} • Kalyan East",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(review.rating) {
          Icon(
            imageVector = Icons.Rounded.Star,
            contentDescription = null,
            tint = GoldAmber,
            modifier = Modifier.size(14.dp),
          )
        }
      }

      Text(
        text = "\"${review.quote}\"",
        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
        color = colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * 2. Neighbor Rewards Card ("Refer a Neighbor & Get 1 Month FREE Internet!")
 * Rich dark-green/gold gradient card with trilingual WhatsApp share button + Firestore logging.
 */
@Composable
fun NeighborRewardsSectionCard(
  referralCode: String,
  onShareWhatsAppLogged: (channel: String) -> Unit,
  onOpenError: (String) -> Unit,
  onLoginToUnlockClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val cleanCode = referralCode.trim()
  val hasPersonalCode = cleanCode.isNotBlank()
  val trilingualInvite =
    if (hasPersonalCode) {
      stringResource(id = R.string.neighbor_rewards_trilingual_message, cleanCode)
    } else {
      ""
    }
  val whatsappError = stringResource(id = R.string.whatsapp_open_error)

  Surface(
    modifier = modifier.fillMaxWidth().testTag("neighbor_rewards_card"),
    shape = RoundedCornerShape(20.dp),
    color = Color.Transparent,
    border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.55f)),
    shadowElevation = 4.dp,
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(
            Brush.linearGradient(
              colors =
                listOf(
                  RewardGradientDarkGreen,
                  RewardGradientEmerald,
                  RewardGradientGoldDeep,
                )
            )
          )
          .padding(18.dp)
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Eyebrow badge
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(50),
            color = Color.Black.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, RewardGoldBadgeText.copy(alpha = 0.5f)),
          ) {
            Text(
              text = stringResource(id = R.string.neighbor_rewards_badge),
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.6.sp,
                ),
              color = RewardGoldBadgeText,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          if (hasPersonalCode) {
            Surface(
              shape = RoundedCornerShape(50),
              color = Color.White.copy(alpha = 0.14f),
            ) {
              Text(
                text = cleanCode,
                style =
                  MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = Color.White,
                modifier =
                  Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("neighbor_rewards_code_badge"),
                maxLines = 1,
              )
            }
          }
        }

        Text(
          text =
            if (hasPersonalCode) {
              stringResource(id = R.string.neighbor_rewards_title)
            } else {
              stringResource(id = R.string.referral_login_cta_title)
            },
          style =
            MaterialTheme.typography.titleLarge.copy(
              fontWeight = FontWeight.ExtraBold,
              lineHeight = 26.sp,
            ),
          color = Color.White,
        )

        Text(
          text =
            if (hasPersonalCode) {
              stringResource(id = R.string.neighbor_rewards_subtitle)
            } else {
              stringResource(id = R.string.referral_login_cta_subtitle)
            },
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
          color = Color.White.copy(alpha = 0.92f),
        )

        // Vibrant green-to-gold gradient CTA button (Shares ?ref={code} if logged in, or opens Login)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = Color.Transparent,
          shadowElevation = 3.dp,
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = 50.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(
                Brush.horizontalGradient(
                  colors =
                    listOf(
                      RewardButtonStartGreen,
                      RewardButtonMidLime,
                      RewardButtonEndGold,
                    )
                )
              )
              .clickable {
                if (hasPersonalCode) {
                  onShareWhatsAppLogged("WhatsApp (EN+MR+HI)")
                  val encoded = Uri.encode(trilingualInvite)
                  val uri = Uri.parse("https://wa.me/?text=$encoded")
                  try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                  } catch (_: ActivityNotFoundException) {
                    onOpenError(whatsappError)
                  }
                } else {
                  onLoginToUnlockClick?.invoke()
                }
              }
              .testTag("neighbor_rewards_whatsapp_button"),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text =
                if (hasPersonalCode) {
                  stringResource(id = R.string.neighbor_rewards_whatsapp_button)
                } else {
                  stringResource(id = R.string.referral_login_cta_button)
                },
              style =
                MaterialTheme.typography.labelLarge.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 12.5.sp,
                ),
              color = RewardButtonDarkInk,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              textAlign = TextAlign.Center,
            )
          }
        }
      }
    }
  }
}

/**
 * 3. "Fix No Internet / Red LOS Light" 2-Step Self-Check & Instant Ticket Card
 * Soft rose-tinted card (#FFF1F2) with 2 quick-check steps and 2 side-by-side 1-tap ticket buttons.
 */
@Composable
fun RedLosSelfCheckCard(
  isSubmittingCategory: String?,
  onRedLosClick: () -> Unit,
  onNoInternetClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isBusy = isSubmittingCategory != null

  Surface(
    modifier = modifier.fillMaxWidth().testTag("red_los_self_check_card"),
    shape = RoundedCornerShape(20.dp),
    color = RoseSurfaceBg,
    border = BorderStroke(1.25.dp, RoseBorder),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Header row
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = RosePrimaryRed.copy(alpha = 0.14f),
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Router,
              contentDescription = null,
              tint = RosePrimaryRed,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = stringResource(id = R.string.self_check_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = RoseDarkInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(id = R.string.self_check_subtitle),
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = RoseMutedInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      // Step 1
      SelfCheckStepRow(
        stepNumber = "1",
        icon = Icons.Rounded.PowerSettingsNew,
        title = stringResource(id = R.string.self_check_step1_title),
        body = stringResource(id = R.string.self_check_step1_body),
      )

      // Step 2
      SelfCheckStepRow(
        stepNumber = "2",
        icon = Icons.Rounded.Cable,
        title = stringResource(id = R.string.self_check_step2_title),
        body = stringResource(id = R.string.self_check_step2_body),
      )

      // Two side-by-side 1-tap complaint buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onRedLosClick,
          enabled = !isBusy,
          shape = RoundedCornerShape(12.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = RosePrimaryRed,
              contentColor = Color.White,
              disabledContainerColor = RosePrimaryRed.copy(alpha = 0.6f),
              disabledContentColor = Color.White,
            ),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 50.dp)
              .testTag("self_check_red_los_button"),
        ) {
          if (isSubmittingCategory == INSTANT_CAT_RED_LOS) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = Color.White,
            )
            Spacer(modifier = Modifier.width(6.dp))
          } else {
            Icon(
              imageVector = Icons.Rounded.ErrorOutline,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text(
            text = stringResource(id = R.string.self_check_btn_red_los),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                lineHeight = 13.sp,
              ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }

        OutlinedButton(
          onClick = onNoInternetClick,
          enabled = !isBusy,
          shape = RoundedCornerShape(12.dp),
          border = BorderStroke(1.25.dp, RosePrimaryRed),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = Color.White,
              contentColor = RoseMutedInk,
              disabledContainerColor = Color.White.copy(alpha = 0.7f),
              disabledContentColor = RoseMutedInk.copy(alpha = 0.6f),
            ),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          modifier =
            Modifier.weight(1f)
              .heightIn(min = 50.dp)
              .testTag("self_check_no_internet_button"),
        ) {
          if (isSubmittingCategory == INSTANT_CAT_NO_INTERNET) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = RosePrimaryRed,
            )
            Spacer(modifier = Modifier.width(6.dp))
          } else {
            Icon(
              imageVector = Icons.Rounded.WifiOff,
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
          }
          Text(
            text = stringResource(id = R.string.self_check_btn_no_internet),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                lineHeight = 13.sp,
              ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}

@Composable
private fun SelfCheckStepRow(
  stepNumber: String,
  icon: ImageVector,
  title: String,
  body: String,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = Color.White,
    border = BorderStroke(1.dp, Color(0xFFFFE4E6)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(28.dp).clip(CircleShape).background(RosePrimaryRed),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stepNumber,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = Color.White,
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RosePrimaryRed,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = RoseDarkInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = body,
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
          color = Color(0xFF475569),
        )
      }
    }
  }
}

@Composable
fun InstantComplaintTicketDialog(
  category: String,
  ticketResult: SupportTicketCreatedResult,
  onOpenSupportClick: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val resolvedTrackId = ticketResult.trackId.ifBlank { ticketResult.ticketNo }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color.White,
    shape = RoundedCornerShape(20.dp),
    icon = {
      Surface(
        shape = CircleShape,
        color = VerificationSuccessEmerald.copy(alpha = 0.14f),
        modifier = Modifier.size(48.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = VerificationSuccessEmerald,
            modifier = Modifier.size(28.dp),
          )
        }
      }
    },
    title = {
      Text(
        text = stringResource(id = R.string.self_check_ticket_dialog_title),
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = category,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = RosePrimaryRed,
        )

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFF8FAFC),
          border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Track ID",
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.onSurfaceVariant,
            )
            Text(
              text = resolvedTrackId,
              style =
                MaterialTheme.typography.titleSmall.copy(
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.ExtraBold,
                ),
              color = RoyalBluePrimary,
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color(0xFFECFDF5),
          border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color(0xFF047857),
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "Safe Closure OTP: ${ticketResult.completionOtp}",
                style =
                  MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                  ),
                color = Color(0xFF065F46),
              )
            }
            Text(
              text = stringResource(id = R.string.self_check_ticket_otp_note),
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFF047857),
            )
          }
        }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.NotificationsActive,
            contentDescription = null,
            tint = GoldAmber,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(id = R.string.self_check_ticket_dialog_alert_note),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onOpenSupportClick,
        colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
        modifier = Modifier.testTag("instant_ticket_view_support_button"),
      ) {
        Text("View Tickets")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("instant_ticket_done_button"),
      ) {
        Text("Done")
      }
    },
    modifier = Modifier.testTag("instant_ticket_confirmation_dialog"),
  )
}

const val INSTANT_CAT_RED_LOS = "Red LOS Light Blinking"
const val INSTANT_CAT_NO_INTERNET = "No Internet / Slow Wi-Fi"
