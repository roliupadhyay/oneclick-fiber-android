package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.FolderShared
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiPassword
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CustomerVaultDocument
import com.example.data.KalyanEastData
import com.example.data.ServiceRequestItem
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.VerificationBadgeState
import com.example.ui.profile.CustomerProfileUiState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerProfileScreen(
  uiState: CustomerProfileUiState,
  onBackClick: () -> Unit,
  onNameChange: (String) -> Unit,
  onMobileChange: (String) -> Unit,
  onMobileFocusChange: (Boolean) -> Unit,
  onEmailChange: (String) -> Unit,
  onEmailFocusChange: (Boolean) -> Unit,
  onUserIdChange: (String) -> Unit,
  onCurrentAddressChange: (String) -> Unit,
  onSaveProfile: () -> Unit,
  onNewAreaSelected: (String) -> Unit,
  onNewBuildingChange: (String) -> Unit,
  onNewFlatNoChange: (String) -> Unit,
  onSubmitAddressUpdate: () -> Unit,
  onWifiPasswordChange: (String) -> Unit,
  onWifiPasswordFocusChange: (Boolean) -> Unit,
  onSubmitWifiPasswordChange: () -> Unit,
  onMacRemarkChange: (String) -> Unit,
  onSubmitMacReset: () -> Unit,
  onPreviewDocument: (CustomerVaultDocument) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val colorScheme = MaterialTheme.colorScheme
  var areaMenuExpanded by remember { mutableStateOf(false) }
  var showWifiPassword by remember { mutableStateOf(false) }
  val dateFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()) }

  val fieldColors =
    OutlinedTextFieldDefaults.colors(
      focusedBorderColor = colorScheme.primary,
      unfocusedBorderColor = colorScheme.outline,
      errorBorderColor = VerificationErrorRed,
      focusedContainerColor = colorScheme.background,
      unfocusedContainerColor = colorScheme.background,
    )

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
        // Header bar
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("profile_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.profile_screen_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.profile_screen_subtitle),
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
          // 0. Live Shared Cloud PDF Document Vault
          item(key = "document_vault_card", contentType = "vault_card") {
            CustomerDocumentVaultCard(
              documents = uiState.vaultDocuments,
              isLoading = uiState.isLoadingDocuments,
              isLiveSynced = uiState.vaultSyncActive,
              dateFormatter = dateFormatter,
              onPreviewDocument = onPreviewDocument,
            )
          }

          // 1. Editable Customer Profile Card
          item(key = "profile_details_card", contentType = "service_card") {
            ServiceSectionCard(
              icon = Icons.Rounded.Person,
              title = stringResource(id = R.string.profile_section_title),
              subtitle = null,
              badgeState = VerificationBadgeState.IDLE,
              feedback = uiState.profileFeedback,
              error = uiState.profileError,
              testTag = "profile_details_card",
            ) {
              OutlinedTextField(
                value = uiState.customerName,
                onValueChange = onNameChange,
                label = { Text(stringResource(id = R.string.field_full_name)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input"),
              )
              OutlinedTextField(
                value = uiState.mobile,
                onValueChange = onMobileChange,
                label = { Text(stringResource(id = R.string.field_mobile_number)) },
                prefix = { Text("+91 ") },
                trailingIcon = {
                  if (uiState.profileMobileBadge != VerificationBadgeState.IDLE) {
                    Box(modifier = Modifier.padding(end = 6.dp)) {
                      LottieVerificationBadge(state = uiState.profileMobileBadge)
                    }
                  }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                isError = uiState.profileMobileBadge == VerificationBadgeState.ERROR,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier =
                  Modifier.fillMaxWidth()
                    .onFocusChanged { onMobileFocusChange(it.isFocused) }
                    .testTag("profile_mobile_input"),
              )
              OutlinedTextField(
                value = uiState.email,
                onValueChange = onEmailChange,
                label = { Text(stringResource(id = R.string.field_email_optional)) },
                trailingIcon = {
                  if (uiState.profileEmailBadge != VerificationBadgeState.IDLE) {
                    Box(modifier = Modifier.padding(end = 6.dp)) {
                      LottieVerificationBadge(state = uiState.profileEmailBadge)
                    }
                  }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                isError = uiState.profileEmailBadge == VerificationBadgeState.ERROR,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier =
                  Modifier.fillMaxWidth()
                    .onFocusChanged { onEmailFocusChange(it.isFocused) }
                    .testTag("profile_email_input"),
              )
              OutlinedTextField(
                value = uiState.userId,
                onValueChange = onUserIdChange,
                label = { Text(stringResource(id = R.string.profile_field_userid)) },
                placeholder = { Text(stringResource(id = R.string.profile_field_userid_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("profile_userid_input"),
              )
              OutlinedTextField(
                value = uiState.currentBuildingArea,
                onValueChange = onCurrentAddressChange,
                label = { Text(stringResource(id = R.string.profile_field_current_address)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("profile_current_address_input"),
              )
              Button(
                onClick = onSaveProfile,
                enabled = !uiState.isSavingProfile,
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                  ),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_save_button"),
              ) {
                if (uiState.isSavingProfile) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(id = R.string.profile_save_button))
              }
            }
          }

          // 2. Address Update Request Card
          item(key = "address_update_card", contentType = "service_card") {
            ServiceSectionCard(
              icon = Icons.Rounded.EditLocationAlt,
              title = stringResource(id = R.string.service_address_title),
              subtitle = stringResource(id = R.string.service_address_subtitle),
              badgeState = uiState.addressBadge,
              feedback = uiState.addressFeedback,
              error = uiState.addressError,
              testTag = "address_update_card",
            ) {
              ExposedDropdownMenuBox(
                expanded = areaMenuExpanded,
                onExpandedChange = { areaMenuExpanded = it },
              ) {
                OutlinedTextField(
                  value = uiState.newArea,
                  onValueChange = {},
                  readOnly = true,
                  label = { Text(stringResource(id = R.string.field_area)) },
                  placeholder = { Text(stringResource(id = R.string.field_area_hint)) },
                  trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = areaMenuExpanded)
                  },
                  shape = MaterialTheme.shapes.medium,
                  colors = fieldColors,
                  modifier =
                    Modifier.fillMaxWidth()
                      .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                      .testTag("service_area_dropdown"),
                )
                ExposedDropdownMenu(
                  expanded = areaMenuExpanded,
                  onDismissRequest = { areaMenuExpanded = false },
                ) {
                  KalyanEastData.AREAS.forEach { area ->
                    DropdownMenuItem(
                      text = { Text(area) },
                      onClick = {
                        onNewAreaSelected(area)
                        areaMenuExpanded = false
                      },
                    )
                  }
                }
              }

              OutlinedTextField(
                value = uiState.newBuilding,
                onValueChange = onNewBuildingChange,
                label = { Text(stringResource(id = R.string.field_building)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("service_new_building_input"),
              )
              OutlinedTextField(
                value = uiState.newFlatNo,
                onValueChange = onNewFlatNoChange,
                label = { Text(stringResource(id = R.string.field_flat_no)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("service_new_flat_input"),
              )

              Button(
                onClick = onSubmitAddressUpdate,
                enabled = !uiState.isSubmittingAddress,
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.secondary,
                    contentColor = colorScheme.onSecondary,
                  ),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_address_update_button"),
              ) {
                if (uiState.isSubmittingAddress) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onSecondary,
                  )
                  Spacer(modifier = Modifier.size(8.dp))
                }
                Text(stringResource(id = R.string.service_address_submit))
              }
            }
          }

          // 3. Wi-Fi Password Change Request Card
          item(key = "wifi_password_card", contentType = "service_card") {
            ServiceSectionCard(
              icon = Icons.Rounded.WifiPassword,
              title = stringResource(id = R.string.service_wifi_title),
              subtitle = stringResource(id = R.string.service_wifi_subtitle),
              badgeState = uiState.wifiBadge,
              feedback = uiState.wifiFeedback,
              error = uiState.wifiError,
              testTag = "wifi_password_card",
            ) {
              OutlinedTextField(
                value = uiState.newWifiPassword,
                onValueChange = onWifiPasswordChange,
                label = { Text(stringResource(id = R.string.service_wifi_field_label)) },
                placeholder = { Text(stringResource(id = R.string.service_wifi_field_hint)) },
                singleLine = true,
                visualTransformation =
                  if (showWifiPassword) VisualTransformation.None
                  else PasswordVisualTransformation(),
                trailingIcon = {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uiState.wifiBadge != VerificationBadgeState.IDLE) {
                      LottieVerificationBadge(state = uiState.wifiBadge)
                    }
                    IconButton(onClick = { showWifiPassword = !showWifiPassword }) {
                      Icon(
                        imageVector =
                          if (showWifiPassword) Icons.Rounded.VisibilityOff
                          else Icons.Rounded.Visibility,
                        contentDescription = if (showWifiPassword) "Hide password" else "Show password",
                        tint = colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                },
                isError = uiState.wifiError != null,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier =
                  Modifier.fillMaxWidth()
                    .onFocusChanged { onWifiPasswordFocusChange(it.isFocused) }
                    .testTag("service_wifi_password_input"),
              )

              Button(
                onClick = onSubmitWifiPasswordChange,
                enabled = !uiState.isSubmittingWifi,
                shape = MaterialTheme.shapes.medium,
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                  ),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_wifi_password_button"),
              ) {
                if (uiState.isSubmittingWifi) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                  )
                  Spacer(modifier = Modifier.size(8.dp))
                }
                Text(stringResource(id = R.string.service_wifi_submit))
              }
            }
          }

          // 4. MAC Reset Request Card
          item(key = "mac_reset_card", contentType = "service_card") {
            ServiceSectionCard(
              icon = Icons.Rounded.RestartAlt,
              title = stringResource(id = R.string.service_mac_title),
              subtitle = stringResource(id = R.string.service_mac_subtitle),
              badgeState = uiState.macBadge,
              feedback = uiState.macFeedback,
              error = uiState.macError,
              testTag = "mac_reset_card",
            ) {
              OutlinedTextField(
                value = uiState.macRemark,
                onValueChange = onMacRemarkChange,
                label = { Text(stringResource(id = R.string.service_mac_remark_label)) },
                placeholder = { Text(stringResource(id = R.string.service_mac_remark_hint)) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth().testTag("service_mac_remark_input"),
              )

              OutlinedButton(
                onClick = onSubmitMacReset,
                enabled = !uiState.isSubmittingMac,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.25.dp, colorScheme.secondary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.secondary),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_mac_reset_button"),
              ) {
                if (uiState.isSubmittingMac) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colorScheme.secondary,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                }
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(id = R.string.service_mac_submit))
              }
            }
          }

          // 5. Live Submitted Requests History
          item(key = "service_history_heading", contentType = "heading") {
            Text(
              text = stringResource(id = R.string.service_history_heading),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
            )
          }

          if (uiState.myRequests.isEmpty()) {
            item(key = "service_history_empty", contentType = "empty_state") {
              Text(
                text = stringResource(id = R.string.service_history_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
            }
          } else {
            items(
              items = uiState.myRequests,
              key = { it.id },
              contentType = { "service_request_row" },
            ) { req ->
              ServiceRequestHistoryRow(item = req, dateFormatter = dateFormatter)
            }
          }

          item(key = "profile_version_footer", contentType = "footer") {
            Text(
              text =
                stringResource(
                  id = R.string.about_version_footer,
                  com.example.BuildConfig.VERSION_NAME,
                  com.example.BuildConfig.VERSION_CODE,
                ),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp).testTag("profile_version_footer"),
            )
          }

          item(key = "profile_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(14.dp)) }
        }
      }
    }
  }
}

@Composable
private fun ServiceSectionCard(
  icon: ImageVector,
  title: String,
  subtitle: String?,
  badgeState: VerificationBadgeState,
  feedback: String?,
  error: String?,
  testTag: String,
  content: @Composable () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          modifier = Modifier.weight(1f),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colorScheme.primaryContainer,
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        if (badgeState != VerificationBadgeState.IDLE) {
          LottieVerificationBadge(state = badgeState)
        }
      }

      content()

      if (feedback != null) {
        Text(
          text = feedback,
          style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
          color = VerificationSuccessEmerald,
        )
      }
      if (error != null) {
        Text(
          text = error,
          style = MaterialTheme.typography.bodySmall,
          color = VerificationErrorRed,
        )
      }
    }
  }
}

@Composable
private fun ServiceRequestHistoryRow(
  item: ServiceRequestItem,
  dateFormatter: SimpleDateFormat,
) {
  val colorScheme = MaterialTheme.colorScheme
  val dateText =
    remember(item.timestamp) {
      item.timestamp?.toDate()?.let { dateFormatter.format(it) } ?: "Just now"
    }
  val isPending = item.status.equals("Pending", ignoreCase = true)
  val statusColor = if (isPending) colorScheme.secondary else VerificationSuccessEmerald

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("service_request_row"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.type.replace("_", " "),
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
        )
        Text(
          text = item.summary,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = dateText,
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      Surface(
        shape = RoundedCornerShape(50),
        color = statusColor.copy(alpha = 0.16f),
      ) {
        Text(
          text = item.status.uppercase(Locale.ROOT),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = statusColor,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun CustomerDocumentVaultCard(
  documents: List<CustomerVaultDocument>,
  isLoading: Boolean,
  isLiveSynced: Boolean,
  dateFormatter: SimpleDateFormat,
  onPreviewDocument: (CustomerVaultDocument) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val countLabel =
    when (documents.size) {
      1 -> stringResource(id = R.string.vault_doc_count_singular)
      else -> stringResource(id = R.string.vault_doc_count_plural, documents.size)
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
    tonalElevation = 1.dp,
    modifier = Modifier.fillMaxWidth().testTag("document_vault_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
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
            color = colorScheme.primaryContainer,
            modifier = Modifier.size(42.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.Rounded.FolderShared,
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(id = R.string.vault_section_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.vault_section_subtitle),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (isLiveSynced) VerificationSuccessEmerald.copy(alpha = 0.14f)
            else colorScheme.surfaceVariant,
        ) {
          Text(
            text = if (isLiveSynced) countLabel else stringResource(id = R.string.vault_live_badge),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isLiveSynced) VerificationSuccessEmerald else colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      when {
        isLoading -> {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = colorScheme.primary,
            )
            Spacer(modifier = Modifier.size(10.dp))
            Text(
              text = "Syncing document vault…",
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        documents.isEmpty() -> {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth().testTag("vault_empty_state"),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(30.dp),
              )
              Text(
                text = stringResource(id = R.string.vault_empty_title),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colorScheme.onSurface,
              )
              Text(
                text = stringResource(id = R.string.vault_empty_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        else -> {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            documents.forEach { doc ->
              VaultDocumentRow(
                document = doc,
                dateFormatter = dateFormatter,
                onPreviewClick = { onPreviewDocument(doc) },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VaultDocumentRow(
  document: CustomerVaultDocument,
  dateFormatter: SimpleDateFormat,
  onPreviewClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val dateLabel =
    remember(document.uploadedAt) {
      document.uploadedAt?.let { dateFormatter.format(it) } ?: "Synced"
    }
  val categoryIcon =
    when (document.categoryLabel) {
      "AADHAAR", "PAN" -> Icons.Rounded.Badge
      "CAF" -> Icons.Rounded.Description
      else -> Icons.Rounded.PictureAsPdf
    }
  val badgeTint =
    when (document.categoryLabel) {
      "AADHAAR" -> colorScheme.primary
      "PAN" -> colorScheme.secondary
      "CAF" -> VerificationSuccessEmerald
      else -> colorScheme.tertiary
    }

  Surface(
    onClick = onPreviewClick,
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surfaceVariant.copy(alpha = 0.35f),
    border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.7f)),
    modifier = Modifier.fillMaxWidth().testTag("vault_doc_row_${document.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = badgeTint.copy(alpha = 0.14f),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = categoryIcon,
            contentDescription = document.categoryLabel,
            tint = badgeTint,
            modifier = Modifier.size(21.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = document.displayTitle,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = document.fileName,
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
          color = colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${document.categoryLabel} • ${stringResource(id = R.string.vault_uploaded_by, document.uploaderLabel)} • $dateLabel",
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = colorScheme.primary,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Visibility,
            contentDescription = "Preview ${document.displayTitle}",
            tint = colorScheme.onPrimary,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = stringResource(id = R.string.vault_preview_button),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onPrimary,
          )
        }
      }
    }
  }
}
