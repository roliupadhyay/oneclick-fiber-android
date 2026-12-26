package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.PaymentRecord
import com.example.data.TestPaymentCleanup
import com.example.payment.ReceiptAlertClient
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.VerificationSuccessEmerald

private const val AUTO_OPEN_A4_DELAY_MS = 2500

/**
 * Step 1 of the 2-Step Post-Payment Success Flow:
 * - Shows a compact, high-contrast "Payment Receipt" summary card with
 *   Customer Name, User ID, Mobile Number, Plan Name, Amount, Invoice No, and Bank UTR.
 * - Includes a prominent green "Share on Company WhatsApp (7208749934)" button.
 * - Automatically advances to Step 2 (Full A4 Corporate PDF Invoice Preview) after 2.5s
 *   (or immediately when tapping "View Full A4 Invoice"). Pauses auto-advance if the user
 *   taps WhatsApp so they can send cleanly without being interrupted.
 */
@Composable
fun CompactPaymentReceiptDialog(
  payment: PaymentRecord,
  onOpenFullInvoice: () -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var appeared by remember { mutableStateOf(false) }
  var autoAdvancePaused by remember(payment.displayInvoiceNo) { mutableStateOf(false) }
  val progress = remember(payment.displayInvoiceNo) { Animatable(0f) }

  val scale by
    animateFloatAsState(
      targetValue = if (appeared) 1f else 0.9f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
      label = "compact_receipt_scale",
    )

  LaunchedEffect(payment.displayInvoiceNo) {
    appeared = true
  }

  LaunchedEffect(payment.displayInvoiceNo, autoAdvancePaused) {
    if (!autoAdvancePaused) {
      progress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = AUTO_OPEN_A4_DELAY_MS, easing = LinearEasing),
      )
      if (!autoAdvancePaused) {
        onOpenFullInvoice()
      }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        dismissOnClickOutside = false,
      ),
  ) {
    BackHandler { onDismiss() }

    Box(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 18.dp, vertical = 24.dp),
      contentAlignment = Alignment.Center,
    ) {
      Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surface,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.35f)),
        modifier =
          Modifier.widthIn(max = 460.dp)
            .fillMaxWidth()
            .scale(scale)
            .testTag("compact_payment_receipt_dialog"),
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .verticalScroll(rememberScrollState()),
        ) {
          // Top emerald success header band
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .background(
                  Brush.horizontalGradient(
                    colors =
                      listOf(
                        VerificationSuccessEmerald,
                        Color(0xFF047857),
                      ),
                  ),
                )
                .padding(start = 18.dp, top = 16.dp, end = 6.dp, bottom = 16.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Payment Verified",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "✅ Payment Receipt",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                  color = Color.White,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "Verified • Auto-alert sent to 7208749934",
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White.copy(alpha = 0.9f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("compact_receipt_close_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Close,
                  contentDescription = "Close receipt",
                  tint = Color.White,
                )
              }
            }
          }

          Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            // Amount hero highlight strip
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = colorScheme.primaryContainer.copy(alpha = 0.5f),
              border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                  Text(
                    text = "AMOUNT PAID",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.primary,
                  )
                  Text(
                    text = payment.displayItemDescription,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Text(
                  text = payment.displayAmountFormatted,
                  style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                  color = colorScheme.primary,
                  modifier = Modifier.testTag("compact_receipt_amount"),
                )
              }
            }

            if (payment.isStrictTestTransaction) {
              Surface(
                shape = RoundedCornerShape(50),
                color = GoldAmber.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("test_payment_auto_delete_badge"),
              ) {
                Text(
                  text = TestPaymentCleanup.AUTO_DELETE_BADGE_LABEL,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                  color = Color(0xFFB45309),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                  maxLines = 1,
                )
              }
            }

            // Structured receipt details card
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = colorScheme.surfaceVariant.copy(alpha = 0.35f),
              border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.55f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                ReceiptDetailRow(
                  label = "Customer Name",
                  value = payment.customerName.trim().ifBlank { "OneClick Subscriber" },
                )
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                ReceiptDetailRow(
                  label = "User ID",
                  value = payment.userId.trim().ifBlank { "—" },
                  monospace = true,
                )
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                ReceiptDetailRow(
                  label = "Mobile Number",
                  value = payment.mobile.filter(Char::isDigit).takeLast(10).ifBlank { "—" },
                  monospace = true,
                )
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                ReceiptDetailRow(
                  label = "Plan Name",
                  value = payment.displayItemDescription,
                )
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                ReceiptDetailRow(
                  label = "Invoice No",
                  value = payment.displayInvoiceNo,
                  monospace = true,
                  valueColor = colorScheme.primary,
                )
                HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.35f))
                ReceiptDetailRow(
                  label = "Bank UTR",
                  value = payment.displayUtr,
                  monospace = true,
                  valueColor = VerificationSuccessEmerald,
                  emphasize = true,
                )
              }
            }

            // Prominent green Company WhatsApp Share button
            Button(
              onClick = {
                autoAdvancePaused = true
                ReceiptAlertClient.openCompanyWhatsAppReceipt(context, payment)
              },
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = Color(0xFF16A34A),
                  contentColor = Color.White,
                ),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 52.dp)
                  .testTag("compact_receipt_whatsapp_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Share,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "📲 Share on Company WhatsApp (${ReceiptAlertClient.COMPANY_WHATSAPP_DISPLAY})",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            // Primary action to jump straight into Full A4 Invoice Preview
            Button(
              onClick = {
                autoAdvancePaused = true
                onOpenFullInvoice()
              },
              shape = RoundedCornerShape(14.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = colorScheme.primary,
                  contentColor = colorScheme.onPrimary,
                ),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 50.dp)
                  .testTag("compact_receipt_view_a4_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Description,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "📄 View Full A4 Invoice",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }

            if (!autoAdvancePaused) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                  progress = { progress.value },
                  color = colorScheme.primary,
                  trackColor = colorScheme.primaryContainer.copy(alpha = 0.6f),
                  modifier =
                    Modifier.fillMaxWidth()
                      .height(4.dp)
                      .clip(RoundedCornerShape(50)),
                )
                Text(
                  text = "Opening Full A4 Invoice automatically…",
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ReceiptDetailRow(
  label: String,
  value: String,
  monospace: Boolean = false,
  valueColor: Color = Color.Unspecified,
  emphasize: Boolean = false,
) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(end = 10.dp),
    )
    Text(
      text = value,
      style =
        MaterialTheme.typography.bodySmall.copy(
          fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
          fontWeight = if (emphasize || monospace) FontWeight.Bold else FontWeight.SemiBold,
        ),
      color = if (valueColor == Color.Unspecified) colorScheme.onSurface else valueColor,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
