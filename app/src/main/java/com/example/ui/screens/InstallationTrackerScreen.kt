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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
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
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.ui.tracker.InstallationTrackerUiState
import java.text.SimpleDateFormat
import java.util.Locale

private val TRACKING_STEPS =
  listOf(
    "Booking Saved" to "₹300 connection request received",
    "Payment & KYC" to "PayU receipt & KYC verification",
    "Technician Assigned" to "Fiber splicing & router setup scheduled",
    "Fiber Active" to "High-speed FTTH internet connected",
  )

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
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("tracker_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }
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
          item {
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
              item {
                Box(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(color = colorScheme.primary)
                }
              }
            }

            uiState.bookings.isEmpty() -> {
              item {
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

            else -> {
              items(items = uiState.bookings, key = { it.bookingId }) { booking ->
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
            text = booking.status.uppercase(Locale.getDefault()),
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

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TRACKING_STEPS.forEachIndexed { index, (title, subtitle) ->
          val completed = index <= booking.currentStepIndex
          Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = CircleShape,
              color =
                if (completed) VerificationSuccessEmerald.copy(alpha = 0.18f)
                else colorScheme.surfaceVariant,
              modifier = Modifier.size(26.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector =
                    if (completed) Icons.Rounded.CheckCircle
                    else Icons.Rounded.RadioButtonUnchecked,
                  contentDescription = null,
                  tint =
                    if (completed) VerificationSuccessEmerald
                    else colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (completed) colorScheme.onSurface else colorScheme.onSurfaceVariant,
              )
              Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      if (booking.technicianName.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = colorScheme.primaryContainer.copy(alpha = 0.45f),
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Engineering,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text =
                buildString {
                  append("Technician: ${booking.technicianName}")
                  if (booking.technicianPhone.isNotBlank()) append(" (${booking.technicianPhone})")
                },
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = colorScheme.primary,
            )
          }
        }
      }
    }
  }
}
