package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.OneClickBackButton
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

private data class RouterGuideItem(
  val title: String,
  val ledBadge: String,
  val isAlertColor: Boolean,
  val steps: List<String>,
)

private val OFFLINE_ROUTER_GUIDES =
  listOf(
    RouterGuideItem(
      title = "LOS Light Blinking Red",
      ledBadge = "RED LOS",
      isAlertColor = true,
      steps =
        listOf(
          "Turn off router power for 30 seconds and unplug nothing near the yellow/blue fiber cable.",
          "Check if the thin fiber patch cord is bent sharply or loose at the green/blue SC connector.",
          "Gently press the connector until it clicks; wait 60 seconds for PON light to turn steady green.",
          "If LOS still blinks red, outdoor fiber may be cut — raise a Support Ticket from this app.",
        ),
    ),
    RouterGuideItem(
      title = "PON Light Blinking Green",
      ledBadge = "PON BLINK",
      isAlertColor = false,
      steps =
        listOf(
          "Blinking green PON means the router is trying to register with the Kalyan East OLT.",
          "Restart the router once and wait 2 minutes without pressing the Reset pinhole.",
          "If you recently changed routers, request a MAC Reset inside Customer Profile.",
        ),
    ),
    RouterGuideItem(
      title = "Wi-Fi Connected, No Internet",
      ledBadge = "NO NET",
      isAlertColor = true,
      steps =
        listOf(
          "Open Customer Dashboard to verify your active plan validity hasn't expired.",
          "Check whether the Internet/WAN globe LED is green on the router.",
          "Power cycle router for 30 seconds; avoid pressing the tiny factory Reset button.",
        ),
    ),
    RouterGuideItem(
      title = "Slow Wi-Fi Speed Tips",
      ledBadge = "5GHz TIP",
      isAlertColor = false,
      steps =
        listOf(
          "For 100–500 Mbps plans, connect to your router's 5GHz Wi-Fi name (not 2.4GHz).",
          "Keep the router in an open central spot away from thick walls, TVs, or microwaves.",
          "Reboot router once a week to clear cached Wi-Fi channels.",
        ),
    ),
  )

@Composable
fun RouterHelpAndReferralScreen(
  referralCode: String,
  onBackClick: () -> Unit,
  onReferralShared: (String) -> Unit,
  onRaiseSupportTicketClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var expandedIndex by remember { mutableIntStateOf(0) }
  val inviteMessage = stringResource(id = R.string.referral_share_message, referralCode)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors =
                listOf(
                  colorScheme.primary.copy(alpha = 0.08f),
                  colorScheme.background,
                  colorScheme.background,
                )
            )
          )
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("help_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.help_screen_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.help_screen_subtitle),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.primary,
            )
          }
        }

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // 1. Refer & Earn Card
          item(key = "referral_card", contentType = "referral_card") {
            Surface(
              shape = MaterialTheme.shapes.large,
              color = colorScheme.surface,
              border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth().testTag("referral_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.secondaryContainer,
                    modifier = Modifier.size(44.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Rounded.CardGiftcard,
                        contentDescription = null,
                        tint = colorScheme.secondary,
                        modifier = Modifier.size(22.dp),
                      )
                    }
                  }
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = VerificationSuccessEmerald.copy(alpha = 0.16f),
                    ) {
                      Text(
                        text = stringResource(id = R.string.referral_reward_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = VerificationSuccessEmerald,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                      )
                    }
                    Text(
                      text = stringResource(id = R.string.referral_card_title),
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                    )
                    Text(
                      text = stringResource(id = R.string.referral_card_subtitle),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                    )
                  }
                }

                if (referralCode.isNotBlank()) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.background,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = stringResource(id = R.string.referral_code_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = referralCode,
                        style =
                          MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                          ),
                        color = colorScheme.primary,
                        modifier = Modifier.testTag("referral_code_text"),
                      )
                    }
                  }

                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Button(
                      onClick = {
                        onReferralShared("WhatsApp")
                        val encoded = Uri.encode(inviteMessage)
                        val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/?text=$encoded"))
                        runCatching { context.startActivity(waIntent) }
                      },
                      shape = MaterialTheme.shapes.medium,
                      colors =
                        ButtonDefaults.buttonColors(
                          containerColor = VerificationSuccessEmerald,
                          contentColor = colorScheme.background,
                        ),
                      modifier = Modifier.weight(1f).height(48.dp).testTag("referral_whatsapp_button"),
                    ) {
                      Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.size(6.dp))
                      Text(
                        text = stringResource(id = R.string.referral_whatsapp_button),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }

                    OutlinedButton(
                      onClick = {
                        onReferralShared("ShareSheet")
                        val shareIntent =
                          Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, inviteMessage)
                          }
                        runCatching {
                          context.startActivity(Intent.createChooser(shareIntent, "Share OneClick Fiber"))
                        }
                      },
                      shape = MaterialTheme.shapes.medium,
                      border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                      modifier = Modifier.weight(1f).height(48.dp).testTag("referral_share_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                      )
                      Spacer(modifier = Modifier.size(6.dp))
                      Text(
                        text = stringResource(id = R.string.referral_share_button),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                } else {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.background,
                    border = BorderStroke(1.dp, colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(
                      text = stringResource(id = R.string.referral_login_cta_subtitle),
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(14.dp),
                    )
                  }
                }
              }
            }
          }

          // 2. Offline Router Light & Speed Guide
          item(key = "router_guide_heading", contentType = "heading") {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Router,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = stringResource(id = R.string.router_guide_heading),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onBackground,
              )
            }
          }

          itemsIndexed(
            items = OFFLINE_ROUTER_GUIDES,
            key = { index, guide -> "router_guide_${index}_${guide.ledBadge}" },
            contentType = { _, _ -> "router_guide_item" },
          ) { index, guide ->
            val expanded = expandedIndex == index
            val badgeColor = if (guide.isAlertColor) VerificationErrorRed else colorScheme.primary

            Surface(
              shape = MaterialTheme.shapes.medium,
              color = colorScheme.surface,
              border =
                BorderStroke(
                  1.dp,
                  if (expanded) badgeColor.copy(alpha = 0.6f) else colorScheme.outline,
                ),
              modifier =
                Modifier.fillMaxWidth()
                  .clip(MaterialTheme.shapes.medium)
                  .clickable { expandedIndex = if (expanded) -1 else index }
                  .testTag("router_guide_item_$index"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(50),
                      color = badgeColor.copy(alpha = 0.16f),
                    ) {
                      Text(
                        text = guide.ledBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                      )
                    }
                    Text(
                      text = guide.title,
                      style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                      color = colorScheme.onSurface,
                    )
                  }
                  Icon(
                    imageVector =
                      if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                  )
                }

                AnimatedVisibility(visible = expanded) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    guide.steps.forEachIndexed { stepIdx, stepText ->
                      Text(
                        text = "${stepIdx + 1}. $stepText",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }

          item(key = "help_raise_ticket_footer", contentType = "footer") {
            OutlinedButton(
              onClick = onRaiseSupportTicketClick,
              shape = MaterialTheme.shapes.medium,
              border = BorderStroke(1.25.dp, colorScheme.secondary),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.secondary),
              modifier = Modifier.fillMaxWidth().height(50.dp).testTag("help_raise_ticket_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.SupportAgent,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = stringResource(id = R.string.router_guide_raise_ticket),
                style = MaterialTheme.typography.labelLarge,
              )
            }
            Spacer(modifier = Modifier.height(12.dp))
          }
        }
      }
    }
  }
}
