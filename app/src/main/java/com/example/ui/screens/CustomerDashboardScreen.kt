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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import android.widget.Toast
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.AiRecommendedAction
import com.example.data.CustomerAccountSummary
import com.example.data.FiberSymptomPreset
import com.example.data.KycDocumentSlot
import com.example.data.OnuRouterStatus
import com.example.data.OpticalPowerReading
import com.example.data.PaymentRecord
import com.example.data.PlanHealthStatus
import com.example.payment.ReceiptAlertClient
import com.example.receipt.PdfReceiptGenerator
import com.example.ui.components.A4InvoiceViewerModal
import com.example.ui.components.AiFiberEngineerCard
import com.example.ui.components.AreaFiberMaintenanceCard
import com.example.ui.components.AreaOutageBroadcastCard
import com.example.ui.components.BillingLedgerCard
import com.example.ui.components.BroadbandKycCard
import com.example.ui.components.ChangeWifiSettingsDialog
import com.example.ui.components.ConnectedWifiDevicesCard
import com.example.ui.components.LiveOpticalPowerCard
import com.example.ui.components.LiveTechnicianTrackerCard
import com.example.ui.components.NeighborRewardsSectionCard
import com.example.ui.components.OneClickBackButton
import com.example.ui.components.SmartCctvHubCard
import com.example.ui.components.TurboGamingModeCard
import com.example.ui.dashboard.CustomerDashboardUiState
import com.example.ui.theme.VerificationErrorRed
import com.example.ui.theme.VerificationSuccessEmerald
import com.example.widget.OneClickExpiryWidgetProvider
import com.example.widget.PinWidgetResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun CustomerDashboardScreen(
  session: VerifiedCustomerSession,
  firestoreDatabaseId: String,
  dashboardState: CustomerDashboardUiState = CustomerDashboardUiState(),
  onBookNewConnectionClick: () -> Unit,
  onFiberPlansClick: () -> Unit = {},
  onRenewPlanClick: () -> Unit = {},
  onRenewSamePlanClick: (CustomerAccountSummary) -> Unit = { onRenewPlanClick() },
  onViewReceiptClick: () -> Unit = {},
  onProfileClick: () -> Unit = {},
  onSupportClick: () -> Unit = {},
  onTrackBookingClick: () -> Unit = {},
  onHelpAndReferClick: () -> Unit = {},
  onShareReferralWhatsApp: (channel: String) -> Unit = {},
  onRefreshOnuStatusClick: () -> Unit = {},
  onBookOnuTechnicianClick: (OnuRouterStatus) -> Unit = { onSupportClick() },
  onBookFiberTechnicianClick: (OpticalPowerReading) -> Unit = { onSupportClick() },
  onSubmitWifiChange: (newSsid: String, newPassword: String) -> Unit = { _, _ -> },
  onClearWifiCommandFeedback: () -> Unit = {},
  onSelectKycImage: (KycDocumentSlot, android.net.Uri) -> Unit = { _, _ -> },
  onClearKycImage: (KycDocumentSlot) -> Unit = {},
  onSubmitKycClick: () -> Unit = {},
  onRefreshWifiDevicesClick: () -> Unit = {},
  onAskAiEngineer: (String) -> Unit = {},
  onSelectAiSymptom: (FiberSymptomPreset) -> Unit = {},
  onSubmitAiRebootRouter: () -> Unit = {},
  onToggleGamingMode: (Boolean) -> Unit = {},
  onMeasurePingClick: () -> Unit = {},
  onAddCctvCamera: (cameraName: String, location: String, streamUrl: String) -> Unit = { _, _, _ -> },
  onDeleteCctvCamera: (cameraId: String) -> Unit = {},
  onClearCctvError: () -> Unit = {},
  onOpenWifiRadarClick: () -> Unit = {},
  onOpenCctvScreenClick: () -> Unit = {},
  onPayRemainingBalance: (ledgerId: String, amount: Double, utr: String, method: String) -> Unit = { _, _, _, _ -> },
  onRetryBillingLedger: () -> Unit = {},
  onLogoutClick: () -> Unit,
  onBackClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  BackHandler { onBackClick() }
  val colorScheme = MaterialTheme.colorScheme
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var isWifiDialogOpen by remember { mutableStateOf(false) }
  var isPdfViewerOpen by remember { mutableStateOf(false) }
  var activePdfFile by remember { mutableStateOf<File?>(null) }
  var activePdfPayment by remember { mutableStateOf<PaymentRecord?>(null) }
  val widgetPinRequestedMsg = stringResource(id = R.string.dashboard_widget_pin_requested)
  val widgetPinManualMsg = stringResource(id = R.string.dashboard_widget_pin_manual)

  Scaffold(
    modifier = modifier.fillMaxSize(),
    containerColor = colorScheme.background,
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = colorScheme.surfaceVariant,
          contentColor = colorScheme.onSurface,
          shape = MaterialTheme.shapes.medium,
        )
      }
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
        modifier = Modifier.widthIn(max = 560.dp).fillMaxSize(),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OneClickBackButton(
            onClick = onBackClick,
            modifier = Modifier.testTag("dashboard_back_button"),
          )
          Text(
            text = stringResource(id = R.string.dashboard_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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
              .padding(horizontal = 20.dp, vertical = 20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
        Surface(
          shape = CircleShape,
          color = VerificationSuccessEmerald.copy(alpha = 0.16f),
          border = BorderStroke(1.5.dp, VerificationSuccessEmerald),
          modifier = Modifier.size(64.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.VerifiedUser,
              contentDescription = null,
              tint = VerificationSuccessEmerald,
              modifier = Modifier.size(32.dp),
            )
          }
        }

        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = stringResource(id = R.string.dashboard_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("dashboard_title"),
          )
          Text(
            text = stringResource(id = R.string.dashboard_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        }

        // Area Outage & Maintenance Broadcast Banner
        AreaOutageBroadcastCard(
          broadcasts = dashboardState.activeAreaOutageBroadcasts,
        )

        // Live Active Plan, Speed & Validity Card (real Firestore customer/payments data only)
        ActivePlanHealthCard(
          dashboardState = dashboardState,
          onRenewSamePlanClick = onRenewSamePlanClick,
          onBrowsePlansClick = onFiberPlansClick,
        )

        // Billing Ledger & Balance Due Card (loading / offline / error+retry / empty / records)
        BillingLedgerCard(
          ledgerRecords = dashboardState.billingLedgerRecords,
          isLoading = dashboardState.isLoadingBillingLedger,
          loadError = dashboardState.billingLedgerError,
          isOffline = dashboardState.isOffline,
          showEmptyState = true,
          onRetryClick = onRetryBillingLedger,
          isSubmittingPayment = dashboardState.isSubmittingLedgerPayment,
          paymentError = dashboardState.ledgerPaymentError,
          onPayRemainingBalance = onPayRemainingBalance,
          onViewInvoiceClick = { paymentRecord ->
            scope.launch {
              val result = PdfReceiptGenerator.generateReceiptPdf(context, paymentRecord)
              result
                .onSuccess { file ->
                  activePdfFile = file
                  activePdfPayment = paymentRecord
                  isPdfViewerOpen = true
                }
                .onFailure {
                  Toast.makeText(context, "Could not generate invoice PDF", Toast.LENGTH_SHORT).show()
                }
            }
          },
        )

        // Area Fiber Maintenance Notice (olt_status_v2/OUTAGE_ALERTS matched to linked ONU)
        dashboardState.activeAreaOutage?.let { outage ->
          AreaFiberMaintenanceCard(outage = outage)
        }

        // Broadband KYC Verification Card (shown whenever kycStatus != "verified")
        if (dashboardState.shouldShowKycCard) {
          BroadbandKycCard(
            summary = dashboardState.summary,
            draft = dashboardState.kycDraft,
            isUploading = dashboardState.isUploadingKyc,
            uploadError = dashboardState.kycUploadError,
            uploadSuccess = dashboardState.kycUploadSuccess,
            onSelectImage = onSelectKycImage,
            onClearImage = onClearKycImage,
            onSubmitKyc = onSubmitKycClick,
          )
        }

        // Live Fiber Power & Wi-Fi Control (Firestore olt_onus_v2 — Zero OLT IP Exposure)
        LiveOpticalPowerCard(
          reading = dashboardState.liveOpticalPower,
          isSyncing = dashboardState.isLoadingSummary || dashboardState.isLoadingOltOnu,
          onBookTechnicianClick = onBookFiberTechnicianClick,
          latestWifiCommand = dashboardState.latestWifiCommand,
          onChangeWifiClick = {
            onClearWifiCommandFeedback()
            isWifiDialogOpen = true
          },
        )

        ConnectedWifiDevicesCard(
          devices = dashboardState.connectedWifiDevices,
          totalDeviceCount = dashboardState.connectedWifiDeviceCount,
          hasMatchedRouter = dashboardState.matchedGenieAcsDevice != null,
          lastUpdatedAt =
            dashboardState.matchedGenieAcsDevice?.updatedAt
              ?: dashboardState.genieAcsDevicesState.docUpdatedAt,
          latestRefreshCommand = dashboardState.latestRefreshCommand,
          isSubmittingRefresh = dashboardState.isSubmittingRefreshCommand,
          refreshError = dashboardState.refreshCommandError,
          onRefreshDevicesClick = onRefreshWifiDevicesClick,
          onChangeWifiClick = {
            onClearWifiCommandFeedback()
            isWifiDialogOpen = true
          },
        )

        AiFiberEngineerCard(
          telemetry = dashboardState.telemetrySnapshot,
          aiState = dashboardState.aiEngineerState,
          latestRebootCommand = dashboardState.latestRebootCommand,
          isSubmittingAutoFix =
            dashboardState.isSubmittingAiAutoFix ||
              dashboardState.isSubmittingRefreshCommand ||
              dashboardState.isSubmittingGamingMode,
          autoFixError = dashboardState.aiAutoFixError,
          onAskQuestion = onAskAiEngineer,
          onSelectSymptom = onSelectAiSymptom,
          onTriggerAutoFix = { action ->
            when (action) {
              AiRecommendedAction.REBOOT_ROUTER -> onSubmitAiRebootRouter()
              AiRecommendedAction.REFRESH_ROUTER -> onRefreshWifiDevicesClick()
              AiRecommendedAction.ENABLE_GAMING_MODE -> onToggleGamingMode(true)
              AiRecommendedAction.RAISE_TECH_TICKET ->
                onBookFiberTechnicianClick(dashboardState.liveOpticalPower)
              AiRecommendedAction.RENEW_PLAN -> onRenewPlanClick()
              AiRecommendedAction.NONE -> Unit
            }
          },
        )

        TurboGamingModeCard(
          isGamingModeEnabled = dashboardState.isGamingModeEnabled,
          isSubmittingToggle = dashboardState.isSubmittingGamingMode,
          latestGamingCommand = dashboardState.latestGamingModeCommand,
          toggleError = dashboardState.gamingModeError,
          pingResult = dashboardState.pingResult,
          isMeasuringPing = dashboardState.isMeasuringPing,
          onToggleGamingMode = onToggleGamingMode,
          onMeasurePingClick = onMeasurePingClick,
        )

        DashboardWifiDeadZoneCard(onOpenWifiRadarClick = onOpenWifiRadarClick)

        SmartCctvEntryCard(
          cameraCount = dashboardState.cctvCameras.size,
          remoteReadyCount = dashboardState.cameraForwardCommands.size,
          onOpenCctvScreenClick = onOpenCctvScreenClick,
        )

        // Live Technician Assignment Tracker + 4-Digit Safe Completion OTP (only real Firestore records)
        if (dashboardState.technicianJobs.isNotEmpty()) {
          Column(
            modifier = Modifier.fillMaxWidth().testTag("dashboard_technician_section"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = stringResource(id = R.string.tech_tracker_section_title),
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = colorScheme.onBackground,
              modifier = Modifier.fillMaxWidth(),
            )
            dashboardState.technicianJobs.forEach { job ->
              LiveTechnicianTrackerCard(job = job)
            }
          }
        }

        Surface(
          shape = MaterialTheme.shapes.large,
          color = colorScheme.surface,
          border = BorderStroke(1.dp, colorScheme.outline),
          modifier = Modifier.fillMaxWidth().testTag("dashboard_session_card"),
        ) {
          Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
            if (dashboardState.summary.customerName.isNotBlank()) {
              DashboardRow(
                label = stringResource(id = R.string.field_full_name),
                value = dashboardState.summary.customerName,
              )
              HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = colorScheme.outline,
              )
            }
            DashboardRow(
              label = stringResource(id = R.string.dashboard_verified_via),
              value = session.channel.label,
              valueColor = VerificationSuccessEmerald,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            DashboardRow(
              label =
                stringResource(
                  id =
                    if (session.channel == OtpChannel.EMAIL) R.string.dashboard_email
                    else R.string.dashboard_mobile
                ),
              value =
                if (session.channel == OtpChannel.EMAIL) session.identifier
                else "+91 ${session.identifier}",
              monospace = true,
            )
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 10.dp),
              color = colorScheme.outline,
            )
            DashboardRow(
              label = stringResource(id = R.string.dashboard_database_label),
              value = firestoreDatabaseId,
              monospace = true,
            )
          }
        }

        Button(
          onClick = onRenewPlanClick,
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("dashboard_renew_button"),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.secondary,
              contentColor = colorScheme.onSecondary,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Bolt,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.home_renew_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onFiberPlansClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_plans_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Speed,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.home_plans_button),
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onViewReceiptClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_receipt_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.ReceiptLong,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.receipt_print_button),
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedButton(
            onClick = onSupportClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_support_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.25.dp, colorScheme.secondary.copy(alpha = 0.7f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.secondary),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.SupportAgent,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.dashboard_support_button),
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          OutlinedButton(
            onClick = onTrackBookingClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_tracker_button"),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurface),
            contentPadding = PaddingValues(horizontal = 10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.TrackChanges,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
              text = stringResource(id = R.string.dashboard_tracker_button),
              style = MaterialTheme.typography.labelMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        val effectiveReferralCode =
          remember(
            dashboardState.summary.referralCode,
            session.customerId,
            session.identifier,
          ) {
            dashboardState.summary.referralCode.ifBlank {
              CustomerAccountSummary.computeReferralCode(
                userId = session.customerId.orEmpty(),
                customerName = dashboardState.summary.customerName,
                mobile = if (session.channel != OtpChannel.EMAIL) session.identifier else "",
              )
            }
          }

        NeighborRewardsSectionCard(
          referralCode = effectiveReferralCode,
          onShareWhatsAppLogged = onShareReferralWhatsApp,
          onOpenError = { message ->
            scope.launch {
              snackbarHostState.currentSnackbarData?.dismiss()
              snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
            }
          },
          modifier = Modifier.testTag("dashboard_referral_card"),
        )

        OutlinedButton(
          onClick = onHelpAndReferClick,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_help_refer_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, VerificationSuccessEmerald.copy(alpha = 0.65f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = VerificationSuccessEmerald.copy(alpha = 0.08f),
              contentColor = VerificationSuccessEmerald,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.CardGiftcard,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_help_refer_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onBookNewConnectionClick,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_book_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.6f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.secondary),
        ) {
          Icon(
            imageVector = Icons.Rounded.AddCircleOutline,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.booking_cta_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onProfileClick,
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_profile_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.7f)),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
        ) {
          Icon(
            imageVector = Icons.Rounded.ManageAccounts,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_profile_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = {
            val result = OneClickExpiryWidgetProvider.requestPinExpiryWidget(context)
            scope.launch {
              snackbarHostState.currentSnackbarData?.dismiss()
              snackbarHostState.showSnackbar(
                message =
                  if (result == PinWidgetResult.REQUESTED) widgetPinRequestedMsg
                  else widgetPinManualMsg,
                duration = SnackbarDuration.Short,
              )
            }
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_pin_widget_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.65f)),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = colorScheme.primaryContainer.copy(alpha = 0.2f),
              contentColor = colorScheme.primary,
            ),
        ) {
          Icon(
            imageVector = Icons.Rounded.Widgets,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_add_widget_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        OutlinedButton(
          onClick = onLogoutClick,
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("dashboard_logout_button"),
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, colorScheme.outline),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.onSurfaceVariant),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.size(8.dp))
          Text(
            text = stringResource(id = R.string.dashboard_logout_button),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        Text(
          text =
            stringResource(
              id = R.string.about_version_footer,
              com.example.BuildConfig.VERSION_NAME,
              com.example.BuildConfig.VERSION_CODE,
            ),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp).testTag("dashboard_version_footer"),
        )
        }
      }
    }
  }

  if (isWifiDialogOpen) {
    val livePower = dashboardState.liveOpticalPower
    ChangeWifiSettingsDialog(
      currentSsid = livePower.wifiSsid,
      ontSerial = livePower.ontSerial,
      latestCommand = dashboardState.latestWifiCommand,
      isSubmitting = dashboardState.isSubmittingWifiCommand,
      submitError = dashboardState.wifiCommandError,
      submittedCommandId = dashboardState.wifiCommandSubmittedId,
      onSubmit = onSubmitWifiChange,
      onDismiss = {
        isWifiDialogOpen = false
        onClearWifiCommandFeedback()
      },
    )
  }

  if (isPdfViewerOpen && activePdfFile != null && activePdfPayment != null) {
    A4InvoiceViewerModal(
      payment = activePdfPayment!!,
      pdfFile = activePdfFile!!,
      onBackClick = { isPdfViewerOpen = false },
      onDownloadPdfClick = { ctx, pay ->
        scope.launch {
          val file = PdfReceiptGenerator.generateReceiptPdf(ctx, pay)
          file.onSuccess { f ->
            val saved = PdfReceiptGenerator.savePdfToDownloads(ctx, f, pay.displayInvoiceNo)
            Toast.makeText(ctx, if (saved != null) "⬇️ Saved to Downloads" else "Saved", Toast.LENGTH_SHORT).show()
          }
        }
      },
      onPrintClick = { activity, pay ->
        PdfReceiptGenerator.printReceipt(activity, activePdfFile!!, pay.displayInvoiceNo)
      },
      onShareClick = { ctx, pay ->
        PdfReceiptGenerator.sharePdf(ctx, activePdfFile!!, pay.displayInvoiceNo)
      },
      onOpenExternalClick = { ctx, f ->
        PdfReceiptGenerator.viewPdf(ctx, f)
      },
    )
  }
}

@Composable
private fun ActivePlanHealthCard(
  dashboardState: CustomerDashboardUiState,
  onRenewSamePlanClick: (CustomerAccountSummary) -> Unit,
  onBrowsePlansClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val summary = dashboardState.summary
  val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

  val statusBadge =
    when (summary.status) {
      PlanHealthStatus.ACTIVE ->
        Triple(
          stringResource(id = R.string.dashboard_plan_status_active),
          VerificationSuccessEmerald,
          VerificationSuccessEmerald.copy(alpha = 0.16f),
        )
      PlanHealthStatus.EXPIRING_SOON ->
        Triple(
          stringResource(id = R.string.dashboard_plan_status_expiring),
          colorScheme.secondary,
          colorScheme.secondaryContainer,
        )
      PlanHealthStatus.EXPIRED ->
        Triple(
          stringResource(id = R.string.dashboard_plan_status_expired),
          VerificationErrorRed,
          VerificationErrorRed.copy(alpha = 0.16f),
        )
      PlanHealthStatus.NONE -> null
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border =
      BorderStroke(
        1.dp,
        (statusBadge?.second ?: colorScheme.primary).copy(alpha = 0.45f),
      ),
    modifier = Modifier.fillMaxWidth().testTag("dashboard_active_plan_card"),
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
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Router,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(20.dp),
          )
          Text(
            text = stringResource(id = R.string.dashboard_plan_section_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
        }
        if (statusBadge != null) {
          Surface(
            shape = RoundedCornerShape(50),
            color = statusBadge.third,
          ) {
            Text(
              text = statusBadge.first,
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = statusBadge.second,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }
      }

      when {
        dashboardState.isLoadingSummary && !summary.hasActiveOrPastPlan -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
              text = stringResource(id = R.string.dashboard_plan_loading),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }

        !summary.hasActiveOrPastPlan -> {
          Text(
            text = stringResource(id = R.string.dashboard_plan_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            onClick = onBrowsePlansClick,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.6f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.primary),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_empty_plans_cta"),
          ) {
            Text(
              text = stringResource(id = R.string.home_plans_button),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        else -> {
          val planTitle =
            summary.activePlanName.ifBlank {
              if (summary.speedMbps > 0) "${summary.speedMbps} Mbps Fiber" else "OneClick Fiber"
            }
          Text(
            text =
              if (summary.speedMbps > 0 && !planTitle.contains("${summary.speedMbps}")) {
                "$planTitle • ${summary.speedMbps} Mbps"
              } else {
                planTitle
              },
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            summary.expiryDate?.let { expiry ->
              Text(
                text =
                  stringResource(
                    id = R.string.dashboard_plan_expiry_date,
                    dateFormatter.format(expiry),
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
              )
            }

            summary.daysRemaining?.let { days ->
              val countdownText =
                when {
                  days < 0 -> stringResource(id = R.string.dashboard_plan_expired_ago, -days)
                  days == 0 -> stringResource(id = R.string.dashboard_plan_expires_today)
                  else -> stringResource(id = R.string.dashboard_plan_days_left, days)
                }
              Text(
                text = countdownText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = statusBadge?.second ?: colorScheme.primary,
              )
            }
          }

          if (summary.lastAmountInr > 0) {
            Button(
              onClick = { onRenewSamePlanClick(summary) },
              shape = MaterialTheme.shapes.medium,
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = colorScheme.primaryContainer,
                  contentColor = colorScheme.primary,
                ),
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_renew_same_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.size(6.dp))
              Text(
                text =
                  stringResource(
                    id = R.string.dashboard_plan_renew_same,
                    "₹${summary.lastAmountInr}",
                  ),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DashboardWifiDeadZoneCard(
  onOpenWifiRadarClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(22.dp),
    color = colorScheme.surface,
    border = BorderStroke(1.25.dp, colorScheme.primary.copy(alpha = 0.28f)),
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().testTag("dashboard_wifi_dead_zone_card"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = colorScheme.primaryContainer,
          modifier = Modifier.size(44.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.WifiFind,
              contentDescription = null,
              tint = colorScheme.primary,
              modifier = Modifier.size(24.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = stringResource(id = R.string.home_wifi_radar_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(id = R.string.home_wifi_radar_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = onOpenWifiRadarClick,
        shape = RoundedCornerShape(14.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
          ),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dashboard_wifi_dead_zone_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.WifiFind,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.size(8.dp))
        Text(
          text = stringResource(id = R.string.home_wifi_radar_button),
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}

@Composable
private fun DashboardRow(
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
      modifier = Modifier.weight(0.36f),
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
      modifier = Modifier.weight(0.64f),
    )
  }
}
