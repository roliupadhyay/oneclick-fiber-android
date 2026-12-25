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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.TrackedBookingStatus
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.SafeCompletionOtpBox
import com.example.ui.components.TechnicianStepProgressBar
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.ui.tracker.InstallationTrackerUiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun InstallationTrackerScreen(
  uiState: InstallationTrackerUiState,
  onBackClick: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onSearchClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val colorScheme = MaterialTheme.colorScheme
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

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
            modifier = Modifier.testTag("tracker_back_button"),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.tracker_screen_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.tracker_screen_subtitle),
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
          item(key = "tracker_search_card", contentType = "search_card") {
            Surface(
              shape = MaterialTheme.shapes.large,
              color = colorScheme.surface,
              border = BorderStroke(1.dp, colorScheme.outline),
              modifier = Modifier.fillMaxWidth().testTag("tracker_search_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                OutlinedTextField(
                  value = uiState.searchQuery,
                  onValueChange = onSearchQueryChange,
                  label = { Text(stringResource(id = R.string.tracker_search_label)) },
                  placeholder = { Text(stringResource(id = R.string.tracker_search_hint)) },
                  singleLine = true,
                  isError = uiState.errorMessage != null,
                  supportingText =
                    uiState.errorMessage?.let { msg -> { Text(msg, color = VerificationErrorRed) } },
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    OutlinedTextFieldDefaults.colors(
                      focusedBorderColor = colorScheme.primary,
                      unfocusedBorderColor = colorScheme.outline,
                      errorBorderColor = VerificationErrorRed,
                      focusedContainerColor = colorScheme.background,
                      unfocusedContainerColor = colorScheme.background,
                    ),
                  modifier = Modifier.fillMaxWidth().testTag("tracker_search_input"),
                )

                Button(
                  onClick = onSearchClick,
                  enabled = !uiState.isLoading,
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.primary,
                      contentColor = colorScheme.onPrimary,
                    ),
                  modifier = Modifier.fillMaxWidth().height(50.dp).testTag("tracker_search_button"),
                ) {
                  if (uiState.isLoading) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = colorScheme.onPrimary,
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Search,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  Text(
                    text = stringResource(id = R.string.tracker_search_button),
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }
            }
          }

          when {
            uiState.isLoading -> {
              item(key = "tracker_loading", contentType = "loading") {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(color = colorScheme.primary)
                }
              }
            }

            uiState.unifiedItems.isEmpty() && uiState.bookings.isEmpty() -> {
              item(key = "tracker_empty_state", contentType = "empty_state") {
                Surface(
                  shape = MaterialTheme.shapes.large,
                  color = colorScheme.surface,
                  border = BorderStroke(1.dp, colorScheme.outline),
                  modifier = Modifier.fillMaxWidth().testTag("tracker_empty_card"),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.Router,
                      contentDescription = null,
                      tint = colorScheme.primary,
                      modifier = Modifier.size(34.dp),
                    )
                    Text(
                      text =
                        if (uiState.hasSearched) stringResource(id = R.string.tracker_empty_title)
                        else stringResource(id = R.string.tracker_screen_title),
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                      textAlign = TextAlign.Center,
                    )
                    Text(
                      text =
                        if (uiState.hasSearched) stringResource(id = R.string.tracker_empty_subtitle)
                        else stringResource(id = R.string.tracker_prompt_subtitle),
                      style = MaterialTheme.typography.bodyMedium,
                      color = colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                    )
                  }
                }
              }
            }

            uiState.unifiedItems.isNotEmpty() -> {
              items(
                items = uiState.unifiedItems,
                key = { it.uniqueKey },
                contentType = { "tracked_item" },
              ) { item ->
                TrackedRequestCard(item = item, dateFormatter = dateFormatter)
              }
            }

            else -> {
              items(
                items = uiState.bookings,
                key = { it.bookingId },
                contentType = { "tracked_booking" },
              ) { booking ->
                TrackedBookingCard(booking = booking, dateFormatter = dateFormatter)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun TrackedRequestCard(
  item: com.example.data.BookingRepository.TrackedRequestItem,
  dateFormatter: SimpleDateFormat,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val dateText =
    remember(item.timestampMillis) {
      if (item.timestampMillis > 0L) dateFormatter.format(java.util.Date(item.timestampMillis))
      else "Recently updated"
    }
  val isDone = item.stepIndex >= 3
  val badgeTint =
    when (item.type) {
      com.example.data.BookingRepository.TrackedRequestType.NEW_CONNECTION -> colorScheme.primary
      com.example.data.BookingRepository.TrackedRequestType.RENEWAL -> VerificationSuccessEmerald
      com.example.data.BookingRepository.TrackedRequestType.COMPLAINT -> VerificationErrorRed
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, if (isDone) VerificationSuccessEmerald.copy(alpha = 0.55f) else colorScheme.primary.copy(alpha = 0.35f)),
    modifier = modifier.fillMaxWidth().testTag("tracked_request_card_${item.uniqueKey}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeTint.copy(alpha = 0.14f),
          ) {
            Text(
              text = item.type.badgeLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
              color = badgeTint,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = item.trackId,
              style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = dateText,
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (isDone) VerificationSuccessEmerald.copy(alpha = 0.16f)
            else colorScheme.secondaryContainer,
        ) {
          Text(
            text = item.statusLabel.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (isDone) VerificationSuccessEmerald else colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.title,
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = colorScheme.onSurface,
        )
        if (item.subtitle.isNotBlank()) {
          Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (item.extraMeta.isNotBlank()) {
          Text(
            text = item.extraMeta,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.primary,
          )
        }
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.6f))

      FourStepProgressBar(
        currentStep = item.stepIndex,
        finalStepLabel = item.finalStepLabel,
        technicianName = item.technicianName,
        technicianPhone = item.technicianPhone,
      )

      if (item.completionOtp.isNotBlank()) {
        SafeCompletionOtpBox(
          completionOtp = item.completionOtp,
          testTag = "tracker_safe_otp_box_${item.uniqueKey}",
        )
      }
    }
  }
}

@Composable
private fun FourStepProgressBar(
  currentStep: Int,
  finalStepLabel: String,
  technicianName: String,
  technicianPhone: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  val steps =
    listOf(
      "Submitted",
      "Verified",
      "Technician Assigned",
      finalStepLabel,
    )

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      steps.forEachIndexed { index, _ ->
        val active = index <= currentStep
        val isCurrent = index == currentStep
        val dotColor =
          when {
            active && index == 3 -> VerificationSuccessEmerald
            active -> colorScheme.primary
            else -> colorScheme.outline
          }

        Box(
          modifier =
            Modifier.size(if (isCurrent) 22.dp else 18.dp)
              .background(dotColor, shape = androidx.compose.foundation.shape.CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = if (active) "✓" else "${index + 1}",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = if (active) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
          )
        }

        if (index < steps.lastIndex) {
          Box(
            modifier =
              Modifier.weight(1f)
                .height(3.dp)
                .background(
                  if (index < currentStep) colorScheme.primary
                  else colorScheme.outline.copy(alpha = 0.5f)
                )
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      steps.forEachIndexed { index, label ->
        val active = index <= currentStep
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
          ),
          color =
            when {
              active && index == 3 -> VerificationSuccessEmerald
              active -> colorScheme.onSurface
              else -> colorScheme.onSurfaceVariant
            },
          textAlign =
            when (index) {
              0 -> TextAlign.Start
              steps.lastIndex -> TextAlign.End
              else -> TextAlign.Center
            },
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
        )
      }
    }

    if (technicianName.isNotBlank()) {
      val techLine =
        if (technicianPhone.isNotBlank()) "Assigned Technician: $technicianName ($technicianPhone)"
        else "Assigned Technician: $technicianName"
      Text(
        text = techLine,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.primary,
      )
    }
  }
}

@Composable
private fun TrackedBookingCard(
  booking: TrackedBookingStatus,
  dateFormatter: SimpleDateFormat,
) {
  val colorScheme = MaterialTheme.colorScheme
  val createdText =
    remember(booking.createdAt) {
      booking.createdAt?.toDate()?.let { dateFormatter.format(it) } ?: "Recently booked"
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth().testTag("tracked_booking_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = booking.fullName.ifBlank { "Fiber Customer" },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = "ID: ${booking.bookingId} • $createdText",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        Surface(
          shape = RoundedCornerShape(50),
          color =
            if (booking.currentStepIndex >= 3) VerificationSuccessEmerald.copy(alpha = 0.16f)
            else colorScheme.secondaryContainer,
        ) {
          Text(
            text = booking.status.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color =
              if (booking.currentStepIndex >= 3) VerificationSuccessEmerald
              else colorScheme.secondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (booking.address.isNotBlank() || booking.building.isNotBlank()) {
        Text(
          text =
            booking.address.ifBlank {
              listOf(booking.flatNo, booking.building, booking.area)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            },
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.7f))

      TechnicianStepProgressBar(
        currentStep = booking.trackingStep,
        technicianName = booking.technicianName,
        technicianPhone = booking.technicianPhone,
        finalStepLabel = stringResource(id = R.string.tech_tracker_step_3_booking),
        testTagPrefix = "tracker_tech_steps",
      )

      if (!booking.isCompleted && booking.completionOtp.isNotBlank()) {
        SafeCompletionOtpBox(
          completionOtp = booking.completionOtp,
          testTag = "tracker_safe_otp_box",
        )
      }
    }
  }
}
