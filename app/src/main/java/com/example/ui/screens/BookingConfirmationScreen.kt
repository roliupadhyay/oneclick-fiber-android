package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BookingConfirmation
import com.example.data.KycDocumentTypes
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewaysConfig
import com.example.payment.ReceiptAlertClient
import com.example.payment.toPaymentRecord
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.components.SafeCompletionOtpBox
import com.example.ui.theme.VerificationSuccessEmerald

@Composable
fun BookingConfirmationScreen(
  confirmation: BookingConfirmation,
  isRetryingPayment: Boolean,
  enabledGateways: List<PaymentGateway> = PaymentGatewaysConfig().enabledGateways(),
  selectedGateway: PaymentGateway? = PaymentGateway.PAYU,
  gatewayConfig: PaymentGatewaysConfig? = null,
  onGatewaySelected: (PaymentGateway) -> Unit = {},
  onRetryPayUClick: () -> Unit,
  onViewReceiptClick: () -> Unit = {},
  onWhatsAppReceiptClick: ((BookingConfirmation) -> Unit)? = null,
  onDoneHomeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onDoneHomeClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  val isBookingPaid =
    confirmation.status.equals("PAID", ignoreCase = true) ||
      confirmation.status.equals("SUCCESS", ignoreCase = true)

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
      Column(
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OneClickBackButton(
            onClick = onDoneHomeClick,
            modifier = Modifier.testTag("confirmation_back_button"),
          )
          Text(
            text =
              if (isBookingPaid) {
                stringResource(id = R.string.confirmation_title_paid)
              } else {
                stringResource(id = R.string.confirmation_title_pending)
              },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        }
        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

        Column(
          modifier =
            Modifier.fillMaxSize()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 20.dp, vertical = 22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
        Surface(
          shape = CircleShape,
          color =
            if (isBookingPaid) {
              colorScheme.primaryContainer
            } else {
              androidx.compose.ui.graphics.Color(0xFFFEF3C7)
            },
          border =
            BorderStroke(
              1.5.dp,
              if (isBookingPaid) colorScheme.primary.copy(alpha = 0.6f) else androidx.compose.ui.graphics.Color(0xFFF59E0B),
            ),
          modifier = Modifier.size(72.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isBookingPaid) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = if (isBookingPaid) colorScheme.primary else androidx.compose.ui.graphics.Color(0xFFD97706),
              modifier = Modifier.size(40.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text =
              if (isBookingPaid) {
                stringResource(id = R.string.confirmation_title_paid)
              } else {
                stringResource(id = R.string.confirmation_title_pending)
              },
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("confirmation_title"),
          )
          Text(
            text =
              if (isBookingPaid) {
                stringResource(id = R.string.confirmation_subtitle_paid)
              } else {
                stringResource(id = R.string.confirmation_subtitle_not_processed)
              },
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        if (confirmation.checkoutError != null) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("checkout_error_banner"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = confirmation.checkoutError,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onBackground,
              )
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth().testTag("confirmation_details_card"),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_booking_id),
              value = confirmation.bookingId,
              monospace = true,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_txn_id),
              value = confirmation.txnId,
              monospace = true,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            val displayStatus =
              if (isBookingPaid) {
                "Paid"
              } else if (confirmation.status.equals("In Process", ignoreCase = true)) {
                "In Process"
              } else {
                "Not Processed"
              }
            val statusColor =
              if (isBookingPaid) {
                VerificationSuccessEmerald
              } else {
                androidx.compose.ui.graphics.Color(0xFFD97706)
              }
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_status),
              value = displayStatus,
              valueColor = statusColor,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_amount),
              value = "₹${confirmation.amount}.00",
              valueColor = colorScheme.primary,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_customer),
              value = "${confirmation.fullName}\n+91 ${confirmation.mobile}",
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_address),
              value =
                "${confirmation.flatNo}, ${confirmation.building}\n${confirmation.area}",
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            ConfirmationRow(
              label = stringResource(id = R.string.confirm_kyc),
              value =
                if (confirmation.documentUrl == KycDocumentTypes.SHOW_AT_INSTALLATION) {
                  "${confirmation.documentType}\n(${KycDocumentTypes.SHOW_AT_INSTALLATION})"
                } else {
                  "${confirmation.documentType}\n(Document Uploaded)"
                },
            )

            if (confirmation.googleMapsUrl != null) {
              Spacer(modifier = Modifier.height(14.dp))
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
                modifier =
                  Modifier.fillMaxWidth().clickable {
                    runCatching {
                      context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(confirmation.googleMapsUrl))
                      )
                    }
                  },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = stringResource(id = R.string.confirm_open_maps_pin),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.primary,
                  )
                  Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = stringResource(id = R.string.open_in_maps_description),
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        if (confirmation.completionOtp.isNotBlank()) {
          SafeCompletionOtpBox(
            completionOtp = confirmation.completionOtp,
            testTag = "confirmation_safe_otp_box",
          )
        }

        if (!isBookingPaid) {
          PaymentGatewaySelector(
            enabledGateways = enabledGateways,
            selectedGateway = selectedGateway,
            onGatewaySelected = onGatewaySelected,
            title = "Choose Payment Gateway",
            gatewayConfig = gatewayConfig,
          )

          Button(
            onClick = onRetryPayUClick,
            enabled = !isRetryingPayment && selectedGateway != null,
            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("retry_payu_button"),
            shape = MaterialTheme.shapes.medium,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
          ) {
            if (isRetryingPayment) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = colorScheme.onPrimary,
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = "Connecting to Secure Checkout…",
                style = MaterialTheme.typography.labelLarge,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.Payment,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text =
                  if (selectedGateway != null) {
                    "💳 Proceed to Payment Now (${selectedGateway.shortName} • ₹${confirmation.amount}.00) →"
                  } else {
                    stringResource(id = R.string.confirmation_proceed_pay_button)
                  },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            }
          }
        }

        if (isBookingPaid) {
          OutlinedButton(
            onClick = onViewReceiptClick,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_view_receipt_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
          ) {
            Icon(
              imageVector = Icons.Rounded.ReceiptLong,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
              text = stringResource(id = R.string.receipt_cta_button),
              style = MaterialTheme.typography.labelLarge,
            )
          }

          Button(
            onClick = {
              onWhatsAppReceiptClick?.invoke(confirmation)
                ?: ReceiptAlertClient.openWhatsAppReceipt(context, confirmation.toPaymentRecord())
            },
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 50.dp)
                .testTag("confirm_whatsapp_receipt_button"),
            shape = MaterialTheme.shapes.medium,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = VerificationSuccessEmerald,
                contentColor = androidx.compose.ui.graphics.Color.White,
              ),
          ) {
            Text(
              text = "📲 WhatsApp Receipt",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
          }
        }

        OutlinedButton(
          onClick = onDoneHomeClick,
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("back_to_home_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
        ) {
          Icon(
            imageVector = Icons.Rounded.Home,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.confirm_back_home_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }
        }
      }
    }
  }
}

@Composable
private fun ConfirmationRow(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
  monospace: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.Top,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.38f),
    )
    Text(
      text = value,
      style =
        if (monospace) {
          MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace)
        } else {
          MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        },
      color = valueColor,
      textAlign = TextAlign.End,
      modifier = Modifier.weight(0.62f),
    )
  }
}
