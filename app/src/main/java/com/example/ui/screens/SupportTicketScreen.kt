package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OneClickLinks
import com.example.data.SupportCategories
import com.example.data.SupportTicket
import com.example.ui.components.INSTANT_CAT_NO_INTERNET
import com.example.ui.components.INSTANT_CAT_RED_LOS
import com.example.ui.components.LottieVerificationBadge
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.RedLosSelfCheckCard
import com.example.ui.components.SafeCompletionOtpBox
import com.example.ui.components.TechnicianStepProgressBar
import com.example.ui.components.VerificationBadgeState
import com.example.ui.support.SupportUiState
import com.example.ui.theme.RoyalBluePrimary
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
  submittingComplaintCategory: String? = null,
  onInstantComplaintClick: (category: String, priority: String, description: String) -> Unit = { _, _, _ -> },
  onOpenSpeedTestClick: () -> Unit = {},
  onOpenRouterPasswordClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }

  val context = LocalContext.current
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
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("support_back_button"),
          )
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
          // 0. Self-Care Tools (Live Ookla Speedtest & Multi-Router Wi-Fi Password Changer)
          item(key = "support_self_care_tools", contentType = "self_care_tools") {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = stringResource(id = R.string.self_care_tools_heading),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onBackground,
              )

              DirectContactActionCard(
                title = stringResource(id = R.string.tool_speedtest_title),
                subtitle = stringResource(id = R.string.tool_speedtest_subtitle),
                icon = Icons.Rounded.Speed,
                containerColor = colorScheme.primaryContainer.copy(alpha = 0.45f),
                contentColor = colorScheme.onSurface,
                borderColor = colorScheme.primary.copy(alpha = 0.5f),
                iconTint = colorScheme.primary,
                testTag = "support_speedtest_card",
                onClick = onOpenSpeedTestClick,
              )

              DirectContactActionCard(
                title = stringResource(id = R.string.tool_router_pwd_title),
                subtitle = stringResource(id = R.string.tool_router_pwd_subtitle),
                icon = Icons.Rounded.Key,
                containerColor = colorScheme.secondaryContainer.copy(alpha = 0.45f),
                contentColor = colorScheme.onSurface,
                borderColor = colorScheme.secondary.copy(alpha = 0.5f),
                iconTint = colorScheme.secondary,
                testTag = "support_router_password_card",
                onClick = onOpenRouterPasswordClick,
              )
            }
          }

          // 1. Direct 1-Tap Contact Action Cards (WhatsApp, Call, Email)
          item(key = "support_direct_helpdesk", contentType = "helpdesk") {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = "Direct 1-Tap Helpdesk",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onBackground,
              )

              DirectContactActionCard(
                title = "💬 WhatsApp Support • ${OneClickLinks.SUPPORT_PHONE_RAW}",
                subtitle = "Fast chat reply from OneClick Broadband team",
                icon = Icons.AutoMirrored.Rounded.Chat,
                containerColor = VerificationSuccessEmerald,
                contentColor = Color.White,
                borderColor = VerificationSuccessEmerald,
                testTag = "support_whatsapp_card",
                onClick = {
                  val encoded = Uri.encode(OneClickLinks.SUPPORT_WHATSAPP_PREFILL)
                  val uri =
                    Uri.parse("https://wa.me/${OneClickLinks.SUPPORT_WHATSAPP_NUMBER}?text=$encoded")
                  val intent = Intent(Intent.ACTION_VIEW, uri)
                  try {
                    context.startActivity(intent)
                  } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                      context,
                      "WhatsApp is not installed. Please call ${OneClickLinks.SUPPORT_PHONE_RAW}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  } catch (_: Exception) {
                    Toast.makeText(
                      context,
                      "Unable to open WhatsApp. Please call ${OneClickLinks.SUPPORT_PHONE_RAW}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  }
                },
              )

              DirectContactActionCard(
                title = "📞 Call Support • ${OneClickLinks.SUPPORT_PHONE_RAW}",
                subtitle = "Open dialer to speak directly with our team",
                icon = Icons.Rounded.Call,
                containerColor = RoyalBluePrimary,
                contentColor = Color.White,
                borderColor = RoyalBluePrimary,
                testTag = "support_call_card",
                onClick = {
                  val dialIntent =
                    Intent(
                      Intent.ACTION_DIAL,
                      Uri.parse("tel:+${OneClickLinks.SUPPORT_WHATSAPP_NUMBER}"),
                    )
                  try {
                    context.startActivity(dialIntent)
                  } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                      context,
                      "No phone dialer found. Dial ${OneClickLinks.SUPPORT_PHONE_RAW}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  } catch (_: Exception) {
                    Toast.makeText(
                      context,
                      "Unable to open dialer. Call ${OneClickLinks.SUPPORT_PHONE_RAW}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  }
                },
              )

              DirectContactActionCard(
                title = "Email Support: ${OneClickLinks.SUPPORT_EMAIL}",
                subtitle = "oneclickinternetbroadbandservices.com",
                icon = Icons.Rounded.Email,
                containerColor = colorScheme.surface,
                contentColor = colorScheme.onSurface,
                borderColor = colorScheme.primary.copy(alpha = 0.45f),
                iconTint = colorScheme.primary,
                testTag = "support_email_card",
                onClick = {
                  val encodedSubject = Uri.encode(OneClickLinks.SUPPORT_EMAIL_SUBJECT)
                  val mailUri =
                    Uri.parse("mailto:${OneClickLinks.SUPPORT_EMAIL}?subject=$encodedSubject")
                  val mailIntent = Intent(Intent.ACTION_SENDTO, mailUri)
                  try {
                    context.startActivity(mailIntent)
                  } catch (_: ActivityNotFoundException) {
                    Toast.makeText(
                      context,
                      "No email app found. Email ${OneClickLinks.SUPPORT_EMAIL}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  } catch (_: Exception) {
                    Toast.makeText(
                      context,
                      "Unable to open email app. Email ${OneClickLinks.SUPPORT_EMAIL}.",
                      Toast.LENGTH_LONG,
                    ).show()
                  }
                },
              )
            }
          }

          // 2. Red LOS Light 2-Step Check & 1-Tap Instant Ticket
          item(key = "support_red_los_check", contentType = "self_check") {
            RedLosSelfCheckCard(
              isSubmittingCategory = submittingComplaintCategory,
              onRedLosClick = {
                onInstantComplaintClick(
                  INSTANT_CAT_RED_LOS,
                  "Urgent",
                  "Customer completed 2-step router self-check (Power & Fiber Patch Cord). Red LOS light is blinking.",
                )
              },
              onNoInternetClick = {
                onInstantComplaintClick(
                  INSTANT_CAT_NO_INTERNET,
                  "High",
                  "Customer completed 2-step router self-check (Power & Fiber Patch Cord). Reporting No Internet / Slow Wi-Fi.",
                )
              },
            )
          }

          // 3. Raise New Complaint Ticket (COMP/XXXXX) Form
          item(key = "support_ticket_form", contentType = "form") {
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

          item(key = "support_my_tickets_heading", contentType = "heading") {
            Text(
              text = stringResource(id = R.string.support_my_tickets_heading),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
            )
          }

          if (uiState.myTickets.isEmpty()) {
            item(key = "support_empty_state", contentType = "empty_state") {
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
            items(
              items = uiState.myTickets,
              key = { it.id },
              contentType = { "ticket_row" },
            ) { ticket ->
              SupportTicketRow(ticket = ticket, dateFormatter = dateFormatter)
            }
          }

          item(key = "support_bottom_spacer", contentType = "spacer") { Spacer(modifier = Modifier.height(12.dp)) }
        }
      }
    }
  }
}

@Composable
private fun DirectContactActionCard(
  title: String,
  subtitle: String,
  icon: ImageVector,
  containerColor: Color,
  contentColor: Color,
  borderColor: Color,
  onClick: () -> Unit,
  testTag: String,
  iconTint: Color = contentColor,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
    shadowElevation = if (containerColor != MaterialTheme.colorScheme.surface) 3.dp else 1.dp,
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 60.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = iconTint.copy(alpha = 0.16f),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = contentColor,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = contentColor.copy(alpha = 0.85f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
        contentDescription = null,
        tint = contentColor.copy(alpha = 0.8f),
        modifier = Modifier.size(18.dp),
      )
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
