package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.OtpChannel
import com.example.ui.auth.CustomerLoginUiState
import com.example.ui.components.AnimatedVerificationEmblem
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.VerificationBadgeState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLoginScreen(
  uiState: CustomerLoginUiState,
  onBackClick: () -> Unit,
  onChannelSelect: (OtpChannel) -> Unit,
  onIdentifierChange: (String) -> Unit,
  onIdentifierFocusChange: (Boolean) -> Unit,
  onSendOtp: () -> Unit,
  onResendOtp: () -> Unit,
  onOtpChange: (String) -> Unit,
  onOtpFocusChange: (Boolean) -> Unit,
  onVerifyOtp: () -> Unit,
  onEditIdentifier: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = !uiState.isVerifyingOtp) {
    if (uiState.otpSent) onEditIdentifier() else onBackClick()
  }

  val colorScheme = MaterialTheme.colorScheme
  val isEmail = uiState.selectedChannel == OtpChannel.EMAIL

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(id = R.string.login_screen_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onBackground,
          )
        },
        navigationIcon = {
          IconButton(
            onClick = { if (uiState.otpSent) onEditIdentifier() else onBackClick() },
            enabled = !uiState.isVerifyingOtp,
            modifier = Modifier.testTag("login_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = colorScheme.background,
            scrolledContainerColor = colorScheme.surface,
          ),
      )
    },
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
        modifier =
          Modifier.widthIn(max = 540.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // 3 selectable OTP Delivery Channel tabs/chips
        Text(
          text = stringResource(id = R.string.otp_channel_heading),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp),
        )

        Row(
          modifier = Modifier.fillMaxWidth().testTag("otp_channel_selector"),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OtpChannelChip(
            label = OtpChannel.WHATSAPP.shortLabel,
            icon = Icons.AutoMirrored.Rounded.Chat,
            selected = uiState.selectedChannel == OtpChannel.WHATSAPP,
            onClick = { onChannelSelect(OtpChannel.WHATSAPP) },
            modifier = Modifier.weight(1f).testTag("otp_tab_whatsapp"),
          )
          OtpChannelChip(
            label = OtpChannel.SMS.shortLabel,
            icon = Icons.Rounded.Sms,
            selected = uiState.selectedChannel == OtpChannel.SMS,
            onClick = { onChannelSelect(OtpChannel.SMS) },
            modifier = Modifier.weight(1f).testTag("otp_tab_sms"),
          )
          OtpChannelChip(
            label = OtpChannel.EMAIL.shortLabel,
            icon = Icons.Rounded.Email,
            selected = uiState.selectedChannel == OtpChannel.EMAIL,
            onClick = { onChannelSelect(OtpChannel.EMAIL) },
            modifier = Modifier.weight(1f).testTag("otp_tab_email"),
          )
        }

        // Main Login Card
        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          tonalElevation = 3.dp,
          modifier = Modifier.fillMaxWidth().testTag("login_form_card"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = uiState.selectedChannel.label,
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface,
              )
              Text(
                text =
                  if (!uiState.otpSent) {
                    if (isEmail) stringResource(id = R.string.otp_email_subtitle)
                    else stringResource(id = R.string.otp_phone_subtitle)
                  } else {
                    stringResource(
                      id = R.string.otp_enter_code_subtitle,
                      if (isEmail) uiState.identifier else "+91 ${uiState.identifier}",
                    )
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
              )
            }

            // Centered 92.dp × 92.dp animated Scan / 10s Verifying / Sad / Smile Lock Emblem
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              AnimatedVerificationEmblem(
                state = uiState.overallBadge,
                verifyingSecondsLeft =
                  uiState.verifyingSecondsLeft.takeIf { uiState.isVerifyingOtp && it > 0 },
                idleSubtitle =
                  if (uiState.otpSent) "Enter OTP to verify & unlock"
                  else "Ready to scan & verify",
                scanningSubtitle =
                  if (uiState.isSendingOtp) "Sending OTP securely..."
                  else "Scanning details...",
                successSubtitle = "OTP Verified • Opening Dashboard",
                errorSubtitle =
                  if (uiState.otpSent) "Wrong OTP • Please try again"
                  else "Check your details & retry",
                testTag = "login_center_lottie_badge",
              )
            }

            if (!uiState.otpSent) {
              OutlinedTextField(
                value = uiState.identifier,
                onValueChange = onIdentifierChange,
                label = {
                  Text(
                    stringResource(
                      id = if (isEmail) R.string.field_login_email else R.string.field_login_mobile
                    )
                  )
                },
                placeholder = {
                  Text(
                    stringResource(
                      id = if (isEmail) R.string.field_email_hint else R.string.field_mobile_hint
                    )
                  )
                },
                prefix =
                  if (!isEmail) {
                    {
                      Text(
                        text = "+91 ",
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                      )
                    }
                  } else null,
                leadingIcon = {
                  Icon(
                    imageVector = if (isEmail) Icons.Rounded.Email else Icons.Rounded.Phone,
                    contentDescription = null,
                    tint = colorScheme.primary,
                  )
                },
                trailingIcon = {
                  if (uiState.identifierBadge != VerificationBadgeState.IDLE) {
                    Box(modifier = Modifier.padding(end = 6.dp)) {
                      LottieVerificationBadge(
                        state = uiState.identifierBadge,
                        testTag = "login_identifier_lottie_badge",
                      )
                    }
                  }
                },
                isError = uiState.identifierError != null,
                supportingText = uiState.identifierError?.let { msg -> { Text(msg) } },
                singleLine = true,
                keyboardOptions =
                  KeyboardOptions(
                    keyboardType = if (isEmail) KeyboardType.Email else KeyboardType.Phone
                  ),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = colorScheme.outline,
                    errorBorderColor = VerificationErrorRed,
                    focusedLabelColor = colorScheme.primary,
                    unfocusedLabelColor = colorScheme.onSurfaceVariant,
                    cursorColor = colorScheme.primary,
                    focusedContainerColor = colorScheme.background.copy(alpha = 0.55f),
                    unfocusedContainerColor = colorScheme.background.copy(alpha = 0.35f),
                  ),
                shape = MaterialTheme.shapes.medium,
                modifier =
                  Modifier.fillMaxWidth()
                    .onFocusChanged { onIdentifierFocusChange(it.isFocused) }
                    .testTag("login_identifier_input"),
              )

              Button(
                onClick = onSendOtp,
                enabled = !uiState.isSendingOtp,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("send_otp_button"),
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                  ),
                contentPadding = PaddingValues(horizontal = 20.dp),
              ) {
                if (uiState.isSendingOtp) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                  )
                  Spacer(modifier = Modifier.size(10.dp))
                  Text(
                    text = stringResource(id = R.string.otp_sending),
                    style = MaterialTheme.typography.labelLarge,
                  )
                } else {
                  Text(
                    text = stringResource(id = R.string.otp_send_button, uiState.selectedChannel.shortLabel),
                    style = MaterialTheme.typography.labelLarge,
                  )
                  Spacer(modifier = Modifier.size(8.dp))
                  Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            } else {
              OutlinedTextField(
                value = uiState.otp,
                onValueChange = onOtpChange,
                enabled = !uiState.isVerifyingOtp,
                label = { Text(stringResource(id = R.string.field_otp_code)) },
                placeholder = { Text(stringResource(id = R.string.field_otp_hint)) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = colorScheme.primary,
                  )
                },
                trailingIcon = {
                  if (uiState.otpBadge != VerificationBadgeState.IDLE) {
                    Box(modifier = Modifier.padding(end = 6.dp)) {
                      LottieVerificationBadge(
                        state = uiState.otpBadge,
                        testTag = "login_otp_lottie_badge",
                      )
                    }
                  }
                },
                isError = uiState.otpError != null,
                supportingText = uiState.otpError?.let { msg -> { Text(msg) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                colors =
                  OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colorScheme.primary,
                    unfocusedBorderColor = colorScheme.outline,
                    errorBorderColor = VerificationErrorRed,
                    focusedLabelColor = colorScheme.primary,
                    unfocusedLabelColor = colorScheme.onSurfaceVariant,
                    cursorColor = colorScheme.primary,
                    focusedContainerColor = colorScheme.background.copy(alpha = 0.55f),
                    unfocusedContainerColor = colorScheme.background.copy(alpha = 0.35f),
                  ),
                shape = MaterialTheme.shapes.medium,
                modifier =
                  Modifier.fillMaxWidth()
                    .onFocusChanged { onOtpFocusChange(it.isFocused) }
                    .testTag("otp_code_input"),
              )

              AnimatedVisibility(visible = uiState.statusMessage != null) {
                Text(
                  text = uiState.statusMessage.orEmpty(),
                  style = MaterialTheme.typography.bodyMedium,
                  color =
                    if (uiState.otpBadge == VerificationBadgeState.SUCCESS)
                      VerificationSuccessEmerald
                    else colorScheme.primary,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.fillMaxWidth(),
                )
              }

              Button(
                onClick = onVerifyOtp,
                enabled =
                  !uiState.isVerifyingOtp && uiState.otpBadge != VerificationBadgeState.SUCCESS,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("verify_otp_button"),
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.secondary,
                    contentColor = colorScheme.onSecondary,
                  ),
              ) {
                if (uiState.isVerifyingOtp) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onSecondary,
                  )
                  Spacer(modifier = Modifier.size(10.dp))
                  Text(
                    text =
                      if (uiState.verifyingSecondsLeft > 0)
                        "Verifying... ${uiState.verifyingSecondsLeft}s"
                      else stringResource(id = R.string.otp_verifying),
                    style = MaterialTheme.typography.labelLarge,
                  )
                } else {
                  Text(
                    text = stringResource(id = R.string.otp_verify_login_button),
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TextButton(
                  onClick = onEditIdentifier,
                  enabled = !uiState.isVerifyingOtp,
                  modifier = Modifier.testTag("change_identifier_button"),
                ) {
                  Text(
                    text =
                      stringResource(
                        id = if (isEmail) R.string.otp_change_email else R.string.otp_change_number
                      ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                  )
                }

                TextButton(
                  onClick = onResendOtp,
                  enabled = uiState.resendSecondsLeft == 0 && !uiState.isSendingOtp,
                  modifier = Modifier.testTag("resend_otp_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint =
                      if (uiState.resendSecondsLeft == 0) colorScheme.primary
                      else colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.size(4.dp))
                  Text(
                    text =
                      if (uiState.resendSecondsLeft > 0) {
                        stringResource(id = R.string.otp_resend_countdown, uiState.resendSecondsLeft)
                      } else {
                        stringResource(id = R.string.otp_resend_now)
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color =
                      if (uiState.resendSecondsLeft == 0) colorScheme.primary
                      else colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }

        Text(
          text = stringResource(id = R.string.otp_provider_note),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
      }
    }
  }
}

@Composable
private fun OtpChannelChip(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = modifier.height(52.dp).clickable(onClick = onClick),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) colorScheme.primaryContainer else colorScheme.surface,
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) colorScheme.primary else colorScheme.outline,
      ),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        ),
        color = if (selected) colorScheme.primary else colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
