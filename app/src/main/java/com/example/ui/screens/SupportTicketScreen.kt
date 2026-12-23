package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SupportCategories
import com.example.data.SupportTicket
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.SafeCompletionOtpBox
import com.example.ui.components.TechnicianStepProgressBar
import com.example.ui.components.VerificationBadgeState
import com.example.ui.support.SupportUiState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupportTicketScreen(
  uiState: SupportUiState,
  onBackClick: () -> Unit,
  onCategorySelected: (String) -> Unit,
  onNameChange: (String) -> Unit,
  onMobileChange: (String) -> Unit,
  onDescriptionChange: (String) -> Unit,
  onSubmitClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val colorScheme = MaterialTheme.colorScheme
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
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("support_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(id = R.string.back_button_description),
              tint = colorScheme.onBackground,
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = stringResource(id = R.string.support_screen_title),
              style = MaterialTheme.typography.titleLarge,
              color = colorScheme.onBackground,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(id = R.string.support_screen_subtitle),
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
              modifier = Modifier.fillMaxWidth().testTag("support_form_card"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = colorScheme.secondaryContainer,
                      modifier = Modifier.size(40.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Rounded.ReportProblem,
                          contentDescription = null,
                          tint = colorScheme.secondary,
                          modifier = Modifier.size(20.dp),
                        )
                      }
                    }
                    Text(
                      text = stringResource(id = R.string.support_raise_heading),
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color = colorScheme.onSurface,
                    )
                  }
                  if (uiState.ticketBadge != VerificationBadgeState.IDLE) {
                    LottieVerificationBadge(state = uiState.ticketBadge)
                  }
                }

                Text(
                  text = stringResource(id = R.string.support_category_label),
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = colorScheme.primary,
                )

                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  SupportCategories.OPTIONS.forEach { category ->
                    val selected = uiState.selectedCategory == category
                    FilterChip(
                      selected = selected,
                      onClick = { onCategorySelected(category) },
                      label = {
                        Text(
                          text = category,
                          style = MaterialTheme.typography.labelSmall,
                        )
                      },
                      colors =
                        FilterChipDefaults.filterChipColors(
                          selectedContainerColor = colorScheme.primaryContainer,
                          selectedLabelColor = colorScheme.primary,
                          containerColor = colorScheme.background,
                          labelColor = colorScheme.onSurfaceVariant,
                        ),
                      modifier = Modifier.testTag("support_cat_${category.lowercase().replace(" ", "_")}"),
                    )
                  }
                }

                OutlinedTextField(
                  value = uiState.customerName,
                  onValueChange = onNameChange,
                  label = { Text(stringResource(id = R.string.field_full_name)) },
                  singleLine = true,
                  shape = MaterialTheme.shapes.medium,
                  colors = fieldColors,
                  modifier = Modifier.fillMaxWidth().testTag("support_name_input"),
                )

                OutlinedTextField(
                  value = uiState.contactMobile,
                  onValueChange = onMobileChange,
                  label = { Text(stringResource(id = R.string.support_callback_mobile)) },
                  prefix = { Text("+91 ") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                  shape = MaterialTheme.shapes.medium,
                  colors = fieldColors,
                  modifier = Modifier.fillMaxWidth().testTag("support_mobile_input"),
                )

                OutlinedTextField(
                  value = uiState.description,
                  onValueChange = onDescriptionChange,
                  label = { Text(stringResource(id = R.string.support_description_label)) },
                  placeholder = { Text(stringResource(id = R.string.support_description_hint)) },
                  minLines = 3,
                  maxLines = 5,
                  isError = uiState.submitError != null,
                  shape = MaterialTheme.shapes.medium,
                  colors = fieldColors,
                  modifier = Modifier.fillMaxWidth().testTag("support_description_input"),
                )

                if (uiState.submitFeedback != null) {
                  Text(
                    text = uiState.submitFeedback,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = VerificationSuccessEmerald,
                  )
                }
                if (uiState.submitError != null) {
                  Text(
                    text = uiState.submitError,
                    style = MaterialTheme.typography.bodySmall,
                    color = VerificationErrorRed,
                  )
                }

                Button(
                  onClick = onSubmitClick,
                  enabled = !uiState.isSubmitting,
                  shape = MaterialTheme.shapes.medium,
                  colors =
                    ButtonDefaults.buttonColors(
                      containerColor = colorScheme.secondary,
                      contentColor = colorScheme.onSecondary,
                    ),
                  modifier = Modifier.fillMaxWidth().height(52.dp).testTag("support_submit_button"),
                ) {
                  if (uiState.isSubmitting) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(18.dp),
                      strokeWidth = 2.dp,
                      color = colorScheme.onSecondary,
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Rounded.Send,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                  Spacer(modifier = Modifier.size(8.dp))
                  Text(
                    text = stringResource(id = R.string.support_submit_button),
                    style = MaterialTheme.typography.labelLarge,
                  )
                }
              }
            }
          }

          item {
            Text(
              text = stringResource(id = R.string.support_my_tickets_heading),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
            )
          }

          if (uiState.myTickets.isEmpty()) {
            item {
              Surface(
                shape = MaterialTheme.shapes.medium,
                color = colorScheme.surface,
                border = BorderStroke(1.dp, colorScheme.outline),
                modifier = Modifier.fillMaxWidth().testTag("support_empty_state"),
              ) {
                Row(
                  modifier = Modifier.padding(16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.ConfirmationNumber,
                    contentDescription = null,
                    tint = colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = stringResource(id = R.string.support_my_tickets_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          } else {
            items(items = uiState.myTickets, key = { it.id }) { ticket ->
              SupportTicketRow(ticket = ticket, dateFormatter = dateFormatter)
            }
          }

          item { Spacer(modifier = Modifier.height(12.dp)) }
        }
      }
    }
  }
}

@Composable
private fun SupportTicketRow(
  ticket: SupportTicket,
  dateFormatter: SimpleDateFormat,
) {
  val colorScheme = MaterialTheme.colorScheme
  val dateText =
    remember(ticket.timestamp) {
      ticket.timestamp?.toDate()?.let { dateFormatter.format(it) } ?: "Just now"
    }
  val isResolved =
    ticket.status.equals("Resolved", ignoreCase = true) ||
      ticket.status.equals("Closed", ignoreCase = true)
  val statusColor = if (isResolved) VerificationSuccessEmerald else colorScheme.secondary

  Surface(
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    modifier = Modifier.fillMaxWidth().testTag("support_ticket_row"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${ticket.ticketNo} • ${ticket.category}",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.primary,
          modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = statusColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = ticket.status.uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = statusColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
      }

      if (ticket.description.isNotBlank()) {
        Text(
          text = ticket.description,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurface,
        )
      }
      if (ticket.technicianNote.isNotBlank()) {
        Text(
          text = "Engineer Note: ${ticket.technicianNote}",
          style = MaterialTheme.typography.bodySmall,
          color = VerificationSuccessEmerald,
        )
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.55f))

      TechnicianStepProgressBar(
        currentStep = ticket.trackingStep,
        technicianName = ticket.technicianName,
        technicianPhone = ticket.technicianPhone,
        finalStepLabel = stringResource(id = R.string.tech_tracker_step_3_ticket),
        testTagPrefix = "support_tech_steps",
      )

      if (!ticket.isCompleted && ticket.completionOtp.isNotBlank()) {
        SafeCompletionOtpBox(
          completionOtp = ticket.completionOtp,
          testTag = "support_safe_otp_box",
        )
      }

      Text(
        text = dateText,
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}
