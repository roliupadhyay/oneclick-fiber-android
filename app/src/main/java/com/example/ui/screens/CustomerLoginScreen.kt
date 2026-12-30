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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.OtpChannel
import com.example.ui.auth.CustomerLoginMode
import com.example.ui.auth.CustomerLoginUiState
import com.example.ui.components.AnimatedVerificationEmblem
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.VerificationBadgeState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLoginScreen(
  uiState: CustomerLoginUiState,
  onBackClick: () -> Unit,
  onLoginModeSelect: (CustomerLoginMode) -> Unit,
  onChannelSelect: (OtpChannel) -> Unit = {},
  onIdentifierChange: (String) -> Unit,
  onIdentifierFocusChange: (Boolean) -> Unit,
  onSendOtp: () -> Unit,
  onResendOtp: () -> Unit,
  onOtpChange: (String) -> Unit,
  onOtpFocusChange: (Boolean) -> Unit,
  onVerifyOtp: () -> Unit,
  onEditIdentifier: () -> Unit,
  onBookNewConnectionClick: () -> Unit = {},
  showBackButton: Boolean = true,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = !uiState.isVerifyingOtp && (uiState.otpSent || showBackButton)) {
    if (uiState.otpSent) onEditIdentifier() else onBackClick()
  }

  val colorScheme = MaterialTheme.colorScheme
  val isMobileMode = uiState.loginMode == CustomerLoginMode.MOBILE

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
          if (showBackButton || uiState.otpSent) {
            Box(modifier = Modifier.padding(start = 8.dp, end = 4.dp)) {
              OneClickBackButton(
                onClick = { if (uiState.otpSent) onEditIdentifier() else onBackClick() },
                enabled = !uiState.isVerifyingOtp,
                modifier = Modifier.testTag("login_back_button"),
              )
            }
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
        // Heading + 2 Easy Login Method Tabs (Mobile Number vs User ID)
        Text(
          text = "CHOOSE LOGIN METHOD",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp),
        )

        Row(
          modifier = Modifier.fillMaxWidth().testTag("login_mode_selector"),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          LoginModeTab(
            title = "Mobile Number",
            subtitle = "10-Digit OTP",
            icon = Icons.Rounded.PhoneAndroid,
            selected = isMobileMode,
            onClick = {
              onLoginModeSelect(CustomerLoginMode.MOBILE)
              onChannelSelect(OtpChannel.SMS)
            },
            modifier = Modifier.weight(1f).testTag("login_mode_mobile"),
          )
          LoginModeTab(
            title = "User ID",
            subtitle = "Lookup & OTP",
            icon = Icons.Rounded.Badge,
            selected = !isMobileMode,
            onClick = {
              onLoginModeSelect(CustomerLoginMode.USER_ID)
              onChannelSelect(OtpChannel.SMS)
            },
            modifier = Modifier.weight(1f).testTag("login_mode_userid"),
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
                text =
                  if (isMobileMode) "Login with Mobile Number" else "Login with Customer User ID",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
              )
              Text(
                text =
                  when {
                    uiState.otpSent && uiState.resolvedMaskedMobile.isNotBlank() ->
                      "Enter the 6-digit OTP sent to ${uiState.resolvedMaskedMobile}."
                    uiState.otpSent ->
                      stringResource(id = R.string.otp_enter_code_subtitle, uiState.identifier)
                    isMobileMode ->
                      "Enter your registered 10-digit mobile number to receive a 6-digit OTP."
                    else ->
                      "Enter your Customer User ID. We'll look up your registered mobile and send a 6-digit OTP."
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
              )
            }

            // Centered animated verification emblem
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              AnimatedVerificationEmblem(
                state = uiState.overallBadge,
                verifyingSecondsLeft =
                  uiState.verifyingSecondsLeft.takeIf { uiState.isVerifyingOtp && it > 0 },
                idleSubtitle =
                  if (uiState.otpSent) "Enter 6-digit OTP to unlock"
                  else "Private session on this device only",
                scanningSubtitle =
                  if (uiState.isSendingOtp) "Sending 6-digit OTP…"
                  else "Checking your account…",
                successSubtitle = "OTP Verified • Opening Dashboard",
                errorSubtitle =
                  if (uiState.otpSent) "Wrong OTP • Please try again"
                  else "Check your details & retry",
                testTag = "login_center_lottie_badge",
              )
            }

            // Resolved Account Banner after User ID / Mobile lookup succeeds
            AnimatedVisibility(
              visible = uiState.otpSent &&
                (uiState.resolvedCustomerName.isNotBlank() || uiState.resolvedUserId.isNotBlank()),
            ) {
              Surface(
                modifier = Modifier.fillMaxWidth().testTag("login_resolved_account_banner"),
                shape = RoundedCornerShape(14.dp),
                color = VerificationSuccessEmerald.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.4f)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = VerificationSuccessEmerald,
                    modifier = Modifier.size(18.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = uiState.resolvedCustomerName.ifBlank { uiState.resolvedUserId },
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    val meta =
                      listOfNotNull(
                        uiState.resolvedUserId.takeIf { it.isNotBlank() }?.let { "ID: $it" },
                        uiState.resolvedMaskedMobile.takeIf { it.isNotBlank() },
                      ).joinToString(" • ")
                    if (meta.isNotBlank()) {
                      Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }

            if (!uiState.otpSent) {
              OutlinedTextField(
                value = uiState.identifier,
                onValueChange = onIdentifierChange,
                label = {
                  Text(if (isMobileMode) "Registered 10-Digit Mobile" else "Customer User ID")
                },
                placeholder = {
                  Text(if (isMobileMode) "10-digit mobile number" else "e.g. dinesh_click")
                },
                prefix = if (isMobileMode) { { Text("+91 ", fontWeight = FontWeight.SemiBold) } } else null,
                leadingIcon = {
                  Icon(
                    imageVector = if (isMobileMode) Icons.Rounded.PhoneAndroid else Icons.Rounded.Badge,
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
                    keyboardType = if (isMobileMode) KeyboardType.Phone else KeyboardType.Text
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
                    text = "Send 6-Digit OTP",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
                label = { Text("6-Digit OTP Code") },
                placeholder = { Text("Enter 6-digit OTP") },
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
                    text = stringResource(id = R.string.otp_verifying),
                    style = MaterialTheme.typography.labelLarge,
                  )
                } else {
                  Text(
                    text = stringResource(id = R.string.otp_verify_login_button),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
                    text = if (isMobileMode) "Change Number" else "Change User ID",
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

        // New Visitor CTA — Book New Fiber Connection
        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surfaceVariant.copy(alpha = 0.65f),
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Text(
              text = "New to OneClick Fiber?",
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            Text(
              text = "Don't have a User ID yet? Book a new high-speed FTTH fiber connection in Ulhasnagar, Dombivli, and Kalyan.",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
            OutlinedButton(
              onClick = onBookNewConnectionClick,
              shape = RoundedCornerShape(14.dp),
              border = BorderStroke(1.2.dp, colorScheme.primary),
              colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 50.dp)
                  .testTag("login_book_new_connection_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.AddCircleOutline,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "Book New Fiber Connection",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
              Spacer(modifier = Modifier.width(6.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
            }
          }
        }

        Text(
          text = "Your login stays privately on this device only. All account data is strictly isolated to your verified User ID.",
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
private fun LoginModeTab(
  title: String,
  subtitle: String,
  icon: ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = modifier.heightIn(min = 60.dp).clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = if (selected) colorScheme.primaryContainer else colorScheme.surface,
    border =
      BorderStroke(
        width = if (selected) 1.6.dp else 1.dp,
        color = if (selected) colorScheme.primary else colorScheme.outline,
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier.size(34.dp)
            .clip(CircleShape)
            .background(
              if (selected) colorScheme.primary else colorScheme.surfaceVariant
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = title,
          tint = if (selected) Color.White else colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold
          ),
          color = if (selected) colorScheme.primary else colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
