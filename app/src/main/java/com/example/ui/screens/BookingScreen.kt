package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apartment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.KalyanEastData
import com.example.data.KycDocumentTypes
import com.example.payment.PaymentGateway
import com.example.ui.booking.BookingUiState
import com.example.ui.components.DocumentPreviewModal
import com.example.ui.components.DocumentPreviewPayload
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.PaymentGatewaySelector
import com.example.ui.components.VerificationBadgeState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookingScreen(
  uiState: BookingUiState,
  onBackClick: () -> Unit,
  onFullNameChange: (String) -> Unit,
  onMobileChange: (String) -> Unit,
  onMobileFocusChange: (Boolean) -> Unit = {},
  onWhatsappChange: (String) -> Unit,
  onWhatsappFocusChange: (Boolean) -> Unit = {},
  onSameAsMobileToggle: (Boolean) -> Unit,
  onEmailChange: (String) -> Unit,
  onEmailFocusChange: (Boolean) -> Unit = {},
  onAreaSelected: (String) -> Unit,
  onBuildingQueryChange: (String) -> Unit,
  onBuildingSelected: (String) -> Unit,
  onFlatNoChange: (String) -> Unit,
  onDocumentTypeSelected: (String) -> Unit = {},
  onShowAtInstallationToggle: (Boolean) -> Unit = {},
  onKycDocumentPicked: (Uri) -> Unit = {},
  onClearKycFile: () -> Unit = {},
  onSyncPartialLead: () -> Unit = {},
  onDetectLocation: () -> Unit,
  onGpsPermissionDenied: () -> Unit,
  onReferralCodeChange: (String) -> Unit = {},
  onGatewaySelected: (PaymentGateway) -> Unit = {},
  onSubmitBooking: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(enabled = !uiState.isSubmitting) { onBackClick() }

  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme
  var showKycPreviewModal by remember { mutableStateOf(false) }

  // 1.5s debounced partial lead sync whenever the user enters their Name or updates any field
  LaunchedEffect(
    uiState.fullName,
    uiState.mobile,
    uiState.whatsapp,
    uiState.sameAsMobile,
    uiState.email,
    uiState.area,
    uiState.buildingQuery,
    uiState.flatNo,
    uiState.googleMapsUrl,
    uiState.documentType,
    uiState.showAtInstallation,
  ) {
    if (uiState.fullName.trim().isNotEmpty() && !uiState.isSubmitting) {
      delay(1_500L)
      onSyncPartialLead()
    }
  }

  val imagePickerLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) onKycDocumentPicked(uri)
    }

  val pdfPickerLauncher =
    rememberLauncherForActivityResult(contract = ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) onKycDocumentPicked(uri)
    }

  val locationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
      val fineGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
      val coarseGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
      if (fineGranted || coarseGranted) {
        onDetectLocation()
      } else {
        onGpsPermissionDenied()
      }
    }

  val handleGpsTap = {
    val fineGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarseGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (fineGranted || coarseGranted) {
      onDetectLocation()
    } else {
      locationPermissionLauncher.launch(
        arrayOf(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
        )
      )
    }
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = stringResource(id = R.string.booking_screen_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        navigationIcon = {
          Box(modifier = Modifier.padding(start = 8.dp, end = 4.dp)) {
            OneClickBackButton(
              onClick = onBackClick,
              enabled = !uiState.isSubmitting,
              modifier = Modifier.testTag("booking_back_button"),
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
                  colorScheme.primary.copy(alpha = 0.06f),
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
          Modifier.widthIn(max = 580.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Compact Offer Summary Banner
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = colorScheme.secondaryContainer,
          border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(id = R.string.booking_banner_title),
                style = MaterialTheme.typography.titleSmall,
                color = colorScheme.secondary,
              )
              Text(
                text = stringResource(id = R.string.booking_banner_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
              )
            }
            Surface(
              shape = RoundedCornerShape(50),
              color = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ) {
              Text(
                text = stringResource(id = R.string.booking_offer_badge),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }

        // Card 1: Customer Details
        BookingSectionCard(
          title = stringResource(id = R.string.section_customer_details),
          subtitle = stringResource(id = R.string.section_customer_details_sub),
        ) {
          OutlinedTextField(
            value = uiState.fullName,
            onValueChange = onFullNameChange,
            label = { Text(stringResource(id = R.string.field_full_name)) },
            placeholder = { Text(stringResource(id = R.string.field_full_name_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = colorScheme.primary,
              )
            },
            isError = uiState.fullNameError != null,
            supportingText = uiState.fullNameError?.let { msg -> { Text(msg) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            colors = bookingTextFieldColors(),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("full_name_input"),
          )

          OutlinedTextField(
            value = uiState.mobile,
            onValueChange = onMobileChange,
            label = { Text(stringResource(id = R.string.field_mobile_number)) },
            placeholder = { Text(stringResource(id = R.string.field_mobile_hint)) },
            prefix = {
              Text(
                text = "+91 ",
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
              )
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Phone,
                contentDescription = null,
                tint = colorScheme.primary,
              )
            },
            trailingIcon = {
              if (uiState.mobileBadge != VerificationBadgeState.IDLE) {
                Box(modifier = Modifier.padding(end = 6.dp)) {
                  LottieVerificationBadge(
                    state = uiState.mobileBadge,
                    testTag = "booking_mobile_lottie_badge",
                  )
                }
              }
            },
            isError = uiState.mobileError != null,
            supportingText = uiState.mobileError?.let { msg -> { Text(msg) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            colors = bookingTextFieldColors(),
            shape = MaterialTheme.shapes.medium,
            modifier =
              Modifier.fillMaxWidth()
                .onFocusChanged { onMobileFocusChange(it.isFocused) }
                .testTag("mobile_input"),
          )

          // 1-tap Same as Mobile toggle row
          Surface(
            shape = MaterialTheme.shapes.small,
            color = colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, colorScheme.outline),
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onSameAsMobileToggle(!uiState.sameAsMobile) }
                .testTag("same_as_mobile_row"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = stringResource(id = R.string.toggle_same_as_mobile),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurface,
              )
              Switch(
                checked = uiState.sameAsMobile,
                onCheckedChange = onSameAsMobileToggle,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = colorScheme.onPrimary,
                    checkedTrackColor = colorScheme.primary,
                    uncheckedThumbColor = colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = colorScheme.surface,
                  ),
                modifier = Modifier.testTag("same_as_mobile_switch"),
              )
            }
          }

          AnimatedVisibility(visible = !uiState.sameAsMobile) {
            OutlinedTextField(
              value = uiState.whatsapp,
              onValueChange = onWhatsappChange,
              label = { Text(stringResource(id = R.string.field_whatsapp_number)) },
              placeholder = { Text(stringResource(id = R.string.field_mobile_hint)) },
              prefix = {
                Text(
                  text = "+91 ",
                  color = colorScheme.onSurfaceVariant,
                  style = MaterialTheme.typography.bodyLarge,
                )
              },
              leadingIcon = {
                Icon(
                  imageVector = Icons.Rounded.Phone,
                  contentDescription = null,
                  tint = colorScheme.primary,
                )
              },
              trailingIcon = {
                if (uiState.whatsappBadge != VerificationBadgeState.IDLE) {
                  Box(modifier = Modifier.padding(end = 6.dp)) {
                    LottieVerificationBadge(
                      state = uiState.whatsappBadge,
                      testTag = "booking_whatsapp_lottie_badge",
                    )
                  }
                }
              },
              isError = uiState.whatsappError != null,
              supportingText = uiState.whatsappError?.let { msg -> { Text(msg) } },
              singleLine = true,
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
              colors = bookingTextFieldColors(),
              shape = MaterialTheme.shapes.medium,
              modifier =
                Modifier.fillMaxWidth()
                  .onFocusChanged { onWhatsappFocusChange(it.isFocused) }
                  .testTag("whatsapp_input"),
            )
          }

          OutlinedTextField(
            value = uiState.email,
            onValueChange = onEmailChange,
            label = { Text(stringResource(id = R.string.field_email_optional)) },
            placeholder = { Text(stringResource(id = R.string.field_email_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.Email,
                contentDescription = null,
                tint = colorScheme.primary,
              )
            },
            trailingIcon = {
              if (uiState.emailBadge != VerificationBadgeState.IDLE) {
                Box(modifier = Modifier.padding(end = 6.dp)) {
                  LottieVerificationBadge(
                    state = uiState.emailBadge,
                    testTag = "booking_email_lottie_badge",
                  )
                }
              }
            },
            isError = uiState.emailError != null,
            supportingText =
              uiState.emailError?.let { msg -> { Text(msg) } }
                ?: {
                  Text(
                    text = stringResource(id = R.string.field_email_helper),
                    color = colorScheme.onSurfaceVariant,
                  )
                },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            colors = bookingTextFieldColors(),
            shape = MaterialTheme.shapes.medium,
            modifier =
              Modifier.fillMaxWidth()
                .onFocusChanged { onEmailFocusChange(it.isFocused) }
                .testTag("email_input"),
          )
        }

        // Card 2: Native GPS + PIN 421306 Address & Building Selection
        BookingSectionCard(
          title = stringResource(id = R.string.section_installation_location),
          subtitle = stringResource(id = R.string.section_installation_location_sub),
        ) {
          OutlinedButton(
            onClick = handleGpsTap,
            enabled = !uiState.isDetectingGps,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("auto_detect_gps_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.75f)),
            colors =
              ButtonDefaults.outlinedButtonColors(
                containerColor = colorScheme.primaryContainer.copy(alpha = 0.45f),
                contentColor = colorScheme.primary,
              ),
          ) {
            if (uiState.isDetectingGps) {
              CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = colorScheme.primary,
              )
              Spacer(modifier = Modifier.size(10.dp))
              Text(
                text = stringResource(id = R.string.gps_detecting),
                style = MaterialTheme.typography.labelLarge,
              )
            } else {
              Icon(
                imageVector = Icons.Rounded.MyLocation,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(8.dp))
              Text(
                text = stringResource(id = R.string.gps_button_label),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (uiState.googleMapsUrl != null) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = colorScheme.primaryContainer.copy(alpha = 0.6f),
              border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    runCatching {
                      context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(uiState.googleMapsUrl))
                      )
                    }
                  }
                  .testTag("gps_pin_saved_card"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CheckCircle,
                  contentDescription = null,
                  tint = colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = stringResource(id = R.string.gps_pin_captured),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.primary,
                  )
                  Text(
                    text = uiState.gpsAddressSummary ?: uiState.googleMapsUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                Icon(
                  imageVector = Icons.Rounded.OpenInNew,
                  contentDescription = stringResource(id = R.string.open_in_maps_description),
                  tint = colorScheme.primary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }

          if (uiState.gpsError != null) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = uiState.gpsError,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.secondary,
              )
            }
          }

          AreaDropdownField(
            selectedArea = uiState.area,
            error = uiState.areaError,
            onAreaSelected = onAreaSelected,
          )

          SearchableBuildingDropdownField(
            query = uiState.buildingQuery,
            allBuildings = uiState.availableBuildings,
            error = uiState.buildingError,
            onQueryChange = onBuildingQueryChange,
            onBuildingSelected = onBuildingSelected,
          )

          OutlinedTextField(
            value = uiState.flatNo,
            onValueChange = onFlatNoChange,
            label = { Text(stringResource(id = R.string.field_flat_no)) },
            placeholder = { Text(stringResource(id = R.string.field_flat_no_hint)) },
            leadingIcon = {
              Icon(
                imageVector = Icons.Rounded.DoorFront,
                contentDescription = null,
                tint = colorScheme.primary,
              )
            },
            isError = uiState.flatNoError != null,
            supportingText = uiState.flatNoError?.let { msg -> { Text(msg) } },
            singleLine = true,
            colors = bookingTextFieldColors(),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("flat_no_input"),
          )
        }

        // Card 3: KYC Document Dropdown + Optional Upload / Show at Installation
        BookingSectionCard(
          title = stringResource(id = R.string.section_kyc_document),
          subtitle = stringResource(id = R.string.section_kyc_document_sub),
        ) {
          KycDocumentDropdownField(
            selectedDocument = uiState.documentType,
            error = uiState.kycDocumentTypeError,
            onDocumentSelected = onDocumentTypeSelected,
          )

          Surface(
            shape = MaterialTheme.shapes.small,
            color = colorScheme.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, colorScheme.outline),
            modifier =
              Modifier.fillMaxWidth()
                .clickable { onShowAtInstallationToggle(!uiState.showAtInstallation) }
                .testTag("kyc_show_at_installation_row"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                  text = stringResource(id = R.string.kyc_show_at_installation),
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                  color = colorScheme.onSurface,
                )
                Text(
                  text = stringResource(id = R.string.kyc_show_at_installation_sub),
                  style = MaterialTheme.typography.labelSmall,
                  color = colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = uiState.showAtInstallation,
                onCheckedChange = onShowAtInstallationToggle,
                colors =
                  SwitchDefaults.colors(
                    checkedThumbColor = colorScheme.onPrimary,
                    checkedTrackColor = colorScheme.primary,
                    uncheckedThumbColor = colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = colorScheme.surface,
                  ),
                modifier = Modifier.testTag("kyc_show_at_installation_switch"),
              )
            }
          }

          AnimatedVisibility(visible = !uiState.showAtInstallation) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (uiState.kycFileUri != null) {
                Surface(
                  shape = MaterialTheme.shapes.medium,
                  color = colorScheme.primaryContainer.copy(alpha = 0.45f),
                  border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                  onClick = { showKycPreviewModal = true },
                  modifier = Modifier.fillMaxWidth().testTag("kyc_file_preview_card"),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    val isPdf =
                      uiState.kycFileMimeType?.contains("pdf", ignoreCase = true) == true ||
                        uiState.kycFileName?.endsWith(".pdf", ignoreCase = true) == true
                    Icon(
                      imageVector = if (isPdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                      contentDescription = null,
                      tint = colorScheme.primary,
                      modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = uiState.kycFileName ?: "kyc_document",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      val sizeLabel =
                        uiState.kycFileSizeBytes?.let { bytes ->
                          val kb = bytes / 1024.0
                          if (kb >= 1024.0) String.format(Locale.US, "%.1f MB", kb / 1024.0)
                          else String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
                        }
                      Text(
                        text =
                          if (sizeLabel != null) {
                            "👁️ Tap to Preview • $sizeLabel"
                          } else {
                            "👁️ Tap to Preview Document"
                          },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = colorScheme.primary,
                      )
                    }
                    IconButton(
                      onClick = onClearKycFile,
                      modifier = Modifier.testTag("kyc_remove_file_button"),
                    ) {
                      Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(id = R.string.kyc_remove_file_desc),
                        tint = colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = { imagePickerLauncher.launch("image/*") },
                  enabled = !uiState.isSubmitting,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("kyc_pick_image_button"),
                  shape = MaterialTheme.shapes.medium,
                  border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(
                    text = stringResource(id = R.string.kyc_upload_image),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }

                OutlinedButton(
                  onClick = { pdfPickerLauncher.launch("application/pdf") },
                  enabled = !uiState.isSubmitting,
                  modifier = Modifier.weight(1f).height(48.dp).testTag("kyc_pick_pdf_button"),
                  shape = MaterialTheme.shapes.medium,
                  border = BorderStroke(1.dp, colorScheme.outline),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.size(6.dp))
                  Text(
                    text = stringResource(id = R.string.kyc_upload_pdf),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }

              Text(
                text = stringResource(id = R.string.kyc_size_limit_note),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }

          if (uiState.kycUploadError != null) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              modifier = Modifier.fillMaxWidth().testTag("kyc_upload_error"),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colorScheme.error,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = uiState.kycUploadError,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error,
              )
            }
          }
        }

        if (uiState.hasSyncedPartialLead && !uiState.isSubmitting) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.CloudDone,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = stringResource(id = R.string.booking_lead_sync_note),
              style = MaterialTheme.typography.labelSmall,
              color = VerificationSuccessEmerald,
            )
          }
        }

        if (uiState.submitBadge != VerificationBadgeState.IDLE) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            LottieVerificationBadge(
              state = uiState.submitBadge,
              testTag = "booking_submit_lottie_badge",
            )
          }
        }

        if (uiState.submitError != null) {
          Surface(
            shape = MaterialTheme.shapes.medium,
            color = colorScheme.errorContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("booking_submit_error"),
          ) {
            Row(
              modifier = Modifier.padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = colorScheme.error,
                modifier = Modifier.size(20.dp),
              )
              Text(
                text = uiState.submitError,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onBackground,
              )
            }
          }
        }

        OutlinedTextField(
          value = uiState.referralCode,
          onValueChange = onReferralCodeChange,
          label = { Text(stringResource(id = R.string.booking_referral_field_label)) },
          placeholder = { Text(stringResource(id = R.string.booking_referral_field_hint)) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.CardGiftcard,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
            )
          },
          supportingText =
            if (uiState.referralCode.length >= 3) {
              {
                Text(
                  text = stringResource(id = R.string.booking_referral_applied_helper),
                  color = VerificationSuccessEmerald,
                )
              }
            } else {
              null
            },
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          colors = bookingTextFieldColors(),
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth().testTag("booking_referral_input"),
        )

        PaymentGatewaySelector(
          enabledGateways = uiState.enabledGateways,
          selectedGateway = uiState.selectedGateway,
          onGatewaySelected = onGatewaySelected,
          title = "Select Payment Gateway",
          gatewayConfig = uiState.gatewayConfig,
        )

        val activeGateway = uiState.selectedGateway
        Button(
          onClick = onSubmitBooking,
          enabled = !uiState.isSubmitting && activeGateway != null,
          modifier =
            Modifier.fillMaxWidth().height(56.dp).testTag("submit_booking_pay_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
          contentPadding = PaddingValues(horizontal = 20.dp),
          elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
        ) {
          if (uiState.isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.5.dp,
              color = colorScheme.onSecondary,
            )
            Spacer(modifier = Modifier.size(10.dp))
            Text(
              text =
                if (uiState.isUploadingKyc) {
                  stringResource(id = R.string.kyc_uploading)
                } else {
                  stringResource(id = R.string.booking_submitting)
                },
              style = MaterialTheme.typography.labelLarge,
            )
          } else {
            Text(
              text =
                if (activeGateway != null) {
                  "Proceed to Pay ₹300.00 (${activeGateway.shortName})"
                } else {
                  "Payments Temporarily Paused"
                },
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (activeGateway != null) {
              Spacer(modifier = Modifier.size(8.dp))
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        Text(
          text =
            if (activeGateway != null) {
              "Opens ${activeGateway.displayName} checkout securely for UPI apps (GPay, PhonePe, Paytm) & cards."
            } else {
              "Admin has temporarily paused online payment gateways. Please contact WhatsApp Support (+91 7208749934)."
            },
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showKycPreviewModal && uiState.kycFileUri != null) {
    DocumentPreviewModal(
      payload =
        DocumentPreviewPayload(
          title = "KYC Verification Document",
          fileName = uiState.kycFileName ?: "kyc_document",
          mimeType = uiState.kycFileMimeType,
          sourceUri = uiState.kycFileUri,
          subtitleExtra = uiState.documentType.ifBlank { "Selected ID Proof" },
        ),
      onDismiss = { showKycPreviewModal = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AreaDropdownField(
  selectedArea: String,
  error: String?,
  onAreaSelected: (String) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val colorScheme = MaterialTheme.colorScheme

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = Modifier.fillMaxWidth().testTag("area_dropdown"),
  ) {
    OutlinedTextField(
      value = selectedArea,
      onValueChange = {},
      readOnly = true,
      label = { Text(stringResource(id = R.string.field_area)) },
      placeholder = { Text(stringResource(id = R.string.field_area_hint)) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.LocationOn,
          contentDescription = null,
          tint = colorScheme.primary,
        )
      },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      isError = error != null,
      supportingText = error?.let { msg -> { Text(msg) } },
      singleLine = true,
      colors = bookingTextFieldColors(),
      shape = MaterialTheme.shapes.medium,
      modifier =
        Modifier.fillMaxWidth()
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
    )

    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.background(colorScheme.surfaceVariant).heightIn(max = 280.dp),
    ) {
      KalyanEastData.AREAS.forEach { area ->
        DropdownMenuItem(
          text = {
            Text(
              text = area,
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurface,
            )
          },
          onClick = {
            onAreaSelected(area)
            expanded = false
          },
          contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchableBuildingDropdownField(
  query: String,
  allBuildings: List<String>,
  error: String?,
  onQueryChange: (String) -> Unit,
  onBuildingSelected: (String) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val colorScheme = MaterialTheme.colorScheme

  val trimmedQuery = query.trim()
  val filteredBuildings =
    remember(trimmedQuery, allBuildings) {
      if (trimmedQuery.isEmpty()) allBuildings
      else allBuildings.filter { it.contains(trimmedQuery, ignoreCase = true) }
    }
  val hasExactMatch =
    remember(trimmedQuery, allBuildings) {
      trimmedQuery.isNotEmpty() && allBuildings.any { it.equals(trimmedQuery, ignoreCase = true) }
    }

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = Modifier.fillMaxWidth().testTag("building_dropdown"),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = {
        onQueryChange(it)
        expanded = true
      },
      label = { Text(stringResource(id = R.string.field_building)) },
      placeholder = { Text(stringResource(id = R.string.field_building_hint)) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Apartment,
          contentDescription = null,
          tint = colorScheme.primary,
        )
      },
      trailingIcon = {
        Icon(
          imageVector = Icons.Rounded.Search,
          contentDescription = null,
          tint = colorScheme.onSurfaceVariant,
        )
      },
      isError = error != null,
      supportingText =
        error?.let { msg -> { Text(msg) } }
          ?: {
            Text(
              text = stringResource(id = R.string.field_building_helper),
              color = colorScheme.onSurfaceVariant,
            )
          },
      singleLine = true,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
      colors = bookingTextFieldColors(),
      shape = MaterialTheme.shapes.medium,
      modifier =
        Modifier.fillMaxWidth()
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable, enabled = true)
          .testTag("building_input"),
    )

    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.background(colorScheme.surfaceVariant).heightIn(max = 260.dp),
    ) {
      if (trimmedQuery.length >= 2 && !hasExactMatch) {
        DropdownMenuItem(
          leadingIcon = {
            Icon(
              imageVector = Icons.Rounded.Add,
              contentDescription = null,
              tint = colorScheme.secondary,
            )
          },
          text = {
            Text(
              text = stringResource(id = R.string.building_use_custom, trimmedQuery),
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              color = colorScheme.secondary,
            )
          },
          onClick = {
            onBuildingSelected(trimmedQuery)
            expanded = false
          },
          contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
        )
      }

      filteredBuildings.forEach { building ->
        DropdownMenuItem(
          text = {
            Text(
              text = building,
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurface,
            )
          },
          onClick = {
            onBuildingSelected(building)
            expanded = false
          },
          contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
        )
      }
    }
  }
}

@Composable
private fun BookingSectionCard(
  title: String,
  subtitle: String,
  content: @Composable () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    tonalElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
      content()
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KycDocumentDropdownField(
  selectedDocument: String,
  error: String?,
  onDocumentSelected: (String) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val colorScheme = MaterialTheme.colorScheme

  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = !expanded },
    modifier = Modifier.fillMaxWidth().testTag("kyc_document_dropdown"),
  ) {
    OutlinedTextField(
      value = selectedDocument,
      onValueChange = {},
      readOnly = true,
      label = { Text(stringResource(id = R.string.field_kyc_document_type)) },
      placeholder = { Text(stringResource(id = R.string.field_kyc_document_hint)) },
      leadingIcon = {
        Icon(
          imageVector = Icons.Rounded.Badge,
          contentDescription = null,
          tint = colorScheme.primary,
        )
      },
      trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
      isError = error != null,
      supportingText = error?.let { msg -> { Text(msg) } },
      singleLine = true,
      colors = bookingTextFieldColors(),
      shape = MaterialTheme.shapes.medium,
      modifier =
        Modifier.fillMaxWidth()
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true),
    )

    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.background(colorScheme.surfaceVariant).heightIn(max = 280.dp),
    ) {
      KycDocumentTypes.OPTIONS.forEach { option ->
        DropdownMenuItem(
          text = {
            Text(
              text = option,
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurface,
            )
          },
          onClick = {
            onDocumentSelected(option)
            expanded = false
          },
          contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
        )
      }
    }
  }
}

@Composable
private fun bookingTextFieldColors() =
  OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    errorBorderColor = VerificationErrorRed,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
    unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.35f),
  )
