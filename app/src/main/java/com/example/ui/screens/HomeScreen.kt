package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.AiEngineerUiState
import com.example.data.AiRecommendedAction
import com.example.data.AppNotice
import com.example.data.AppUpdateConfig
import com.example.data.AreaOutageBroadcast
import com.example.data.BillingLedgerRecord
import com.example.data.CctvCamera
import com.example.data.PaymentRecord
import com.example.data.ConnectedWifiDevice
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerKycDraft
import com.example.data.FiberEngineerTelemetrySnapshot
import com.example.data.FiberSymptomPreset
import com.example.data.KycDocumentSlot
import com.example.data.OneClickLinks
import com.example.data.OnuRouterStatus
import com.example.data.OpticalPowerReading
import com.example.data.PingMeasurementResult
import com.example.data.PromoBannerConfig
import com.example.data.SupportTicketCreatedResult
import com.example.data.WifiRouterCommandStatus
import com.example.payment.PaymentGateway
import com.example.data.PonOutageEntry
import com.example.ui.components.AiFiberEngineerCard
import com.example.ui.components.AnimatedFlagshipOfferHeroCard
import com.example.ui.components.AreaFiberMaintenanceCard
import com.example.ui.components.AreaOutageBroadcastCard
import com.example.ui.components.BillingLedgerCard
import com.example.ui.components.BroadbandKycCard
import com.example.ui.components.ChangeWifiSettingsDialog
import com.example.ui.components.ConnectedWifiDevicesCard
import com.example.ui.components.GoogleReviewsSectionCard
import com.example.ui.components.INSTANT_CAT_NO_INTERNET
import com.example.ui.components.INSTANT_CAT_RED_LOS
import com.example.ui.components.InstantComplaintTicketDialog
import com.example.ui.components.LiveOpticalPowerCard
import com.example.ui.components.NeighborRewardsSectionCard
import com.example.ui.components.QuickPlanRechargeHomeCard
import com.example.ui.components.RedLosSelfCheckCard
import com.example.ui.components.SmartCctvHubCard
import com.example.ui.components.SmartPromoCarousel
import com.example.ui.components.TurboGamingModeCard
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.OneClickFiberTheme
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.VerificationSuccessEmerald
import kotlinx.coroutines.launch

@Composable
fun OneClickHomeScreen(
  versionName: String,
  notices: List<AppNotice> = emptyList(),
  marqueeNotices: List<AppNotice> = emptyList(),
  unreadNoticeCount: Int = 0,
  activeSession: VerifiedCustomerSession? = null,
  availableUpdate: AppUpdateConfig? = null,
  onUpdateBannerClick: () -> Unit = {},
  onBellClick: () -> Unit = {},
  onBookNowClick: (() -> Unit)? = null,
  onCustomerLoginClick: (() -> Unit)? = null,
  onOpenDashboardClick: () -> Unit = {},
  onFiberPlansClick: () -> Unit = {},
  promoBanner: PromoBannerConfig = PromoBannerConfig(),
  onFlagshipOfferClick: () -> Unit = onFiberPlansClick,
  onOpenInternetPlansClick: () -> Unit = onFiberPlansClick,
  onOpenIptvPlansClick: () -> Unit = onFiberPlansClick,
  onRenewPlanClick: () -> Unit = {},
  onViewReceiptClick: () -> Unit = {},
  onTrackConnectionClick: () -> Unit = {},
  onWifiRadarClick: () -> Unit = {},
  onSupportClick: () -> Unit = {},
  customerDisplayName: String = "",
  referralCode: String = "",
  onShareReferralWhatsApp: (channel: String) -> Unit = {},
  submittingComplaintCategory: String? = null,
  instantTicketResult: Pair<String, SupportTicketCreatedResult>? = null,
  instantTicketError: String? = null,
  onInstantComplaintClick: (category: String, priority: String, description: String) -> Unit = { _, _, _ -> },
  onDismissInstantTicketDialog: () -> Unit = {},
  onConsumeInstantTicketError: () -> Unit = {},
  opticalPower: OpticalPowerReading = OpticalPowerReading(),
  isLoadingOpticalPower: Boolean = false,
  onBookFiberTechnicianClick: (OpticalPowerReading) -> Unit = { reading ->
    onInstantComplaintClick(
      reading.ticketCategory,
      reading.ticketPriority,
      reading.buildTechnicianTicketDescription(),
    )
  },
  latestWifiCommand: WifiRouterCommandStatus? = null,
  isSubmittingWifiCommand: Boolean = false,
  wifiCommandError: String? = null,
  wifiCommandSubmittedId: String? = null,
  onSubmitWifiChange: (newSsid: String, newPassword: String) -> Unit = { _, _ -> },
  onClearWifiCommandFeedback: () -> Unit = {},
  customerSummary: CustomerAccountSummary = CustomerAccountSummary(),
  enabledGateways: List<PaymentGateway> = emptyList(),
  onuStatus: OnuRouterStatus? = null,
  isLoadingOnuStatus: Boolean = false,
  onuStatusError: String? = null,
  onRefreshOnuStatusClick: () -> Unit = {},
  activeAreaOutage: PonOutageEntry? = null,
  activeAreaOutages: List<AreaOutageBroadcast> = emptyList(),
  billingLedgerRecords: List<BillingLedgerRecord> = emptyList(),
  isLoadingBillingLedger: Boolean = false,
  billingLedgerError: String? = null,
  isOffline: Boolean = false,
  onRetryBillingLedger: () -> Unit = {},
  isSubmittingLedgerPayment: Boolean = false,
  ledgerPaymentError: String? = null,
  onPayRemainingBalance: (ledgerId: String, amount: Double, utr: String, method: String) -> Unit = { _, _, _, _ -> },
  onViewLedgerInvoiceClick: (PaymentRecord) -> Unit = {},
  shouldShowKycCard: Boolean = false,
  kycDraft: CustomerKycDraft = CustomerKycDraft(),
  isUploadingKyc: Boolean = false,
  kycUploadError: String? = null,
  kycUploadSuccess: Boolean = false,
  onSelectKycImage: (KycDocumentSlot, Uri) -> Unit = { _, _ -> },
  onClearKycImage: (KycDocumentSlot) -> Unit = {},
  onSubmitKycClick: () -> Unit = {},
  connectedWifiDevices: List<ConnectedWifiDevice> = emptyList(),
  connectedWifiDeviceCount: Int = 0,
  hasMatchedGenieAcsRouter: Boolean = false,
  genieAcsLastUpdatedAt: java.util.Date? = null,
  latestRefreshCommand: WifiRouterCommandStatus? = null,
  isSubmittingRefreshCommand: Boolean = false,
  refreshCommandError: String? = null,
  onRefreshWifiDevicesClick: () -> Unit = {},
  telemetrySnapshot: FiberEngineerTelemetrySnapshot = FiberEngineerTelemetrySnapshot(),
  aiEngineerState: AiEngineerUiState = AiEngineerUiState.Idle,
  latestRebootCommand: WifiRouterCommandStatus? = null,
  isSubmittingAiAutoFix: Boolean = false,
  aiAutoFixError: String? = null,
  onAskAiEngineer: (String) -> Unit = {},
  onSelectAiSymptom: (FiberSymptomPreset) -> Unit = {},
  onSubmitAiRebootRouter: () -> Unit = {},
  isGamingModeEnabled: Boolean = false,
  isSubmittingGamingMode: Boolean = false,
  latestGamingModeCommand: WifiRouterCommandStatus? = null,
  gamingModeError: String? = null,
  pingResult: PingMeasurementResult = PingMeasurementResult(),
  isMeasuringPing: Boolean = false,
  onToggleGamingMode: (Boolean) -> Unit = {},
  onMeasurePingClick: () -> Unit = {},
  cctvCameras: List<CctvCamera> = emptyList(),
  isSavingCctvCamera: Boolean = false,
  cctvError: String? = null,
  onAddCctvCamera: (cameraName: String, location: String, streamUrl: String) -> Unit = { _, _, _ -> },
  onDeleteCctvCamera: (cameraId: String) -> Unit = {},
  onClearCctvError: () -> Unit = {},
  onOpenCctvScreenClick: () -> Unit = {},
  isUlkaTvActive: Boolean = false,
  liveTvChannelCount: Int = 0,
  onOpenUlkaTvHubClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var isWifiDialogOpen by remember { mutableStateOf(false) }
  val bookingNotice = stringResource(id = R.string.booking_next_step_notice)
  val loginNotice = stringResource(id = R.string.login_next_step_notice)
  val whatsappError = stringResource(id = R.string.whatsapp_open_error)
  val whatsappGreeting = stringResource(id = R.string.whatsapp_support_prefill, versionName)

  var contentVisible by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) { contentVisible = true }

  LaunchedEffect(instantTicketError) {
    val err = instantTicketError ?: return@LaunchedEffect
    snackbarHostState.currentSnackbarData?.dismiss()
    snackbarHostState.showSnackbar(message = err, duration = SnackbarDuration.Long)
    onConsumeInstantTicketError()
  }

  val colorScheme = MaterialTheme.colorScheme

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
          .background(colorScheme.background)
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 640.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        BrandTopHeader(
          versionName = versionName,
          unreadNoticeCount = unreadNoticeCount,
          activeSession = activeSession,
          customerDisplayName = customerDisplayName,
          onBellClick = onBellClick,
          onProfileClick = { if (activeSession != null) onOpenDashboardClick() else onCustomerLoginClick?.invoke() },
        )

        HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.5f), thickness = 1.dp)

        AnimatedVisibility(
          visible = contentVisible,
          enter =
            fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
              slideInVertically(
                initialOffsetY = { it / 12 },
                animationSpec =
                  spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                  ),
              ),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (activeAreaOutages.isNotEmpty()) {
              AreaOutageBroadcastCard(broadcasts = activeAreaOutages)
            }

            if (availableUpdate != null) {
              UpdateAvailableBanner(
                versionLabel =
                  availableUpdate.versionLabel.ifBlank { "v${availableUpdate.versionCode}" },
                onClick = onUpdateBannerClick,
              )
            }

            if (marqueeNotices.isNotEmpty()) {
              RunningMarqueeNewsStrip(
                notices = marqueeNotices,
                onClick = onBellClick,
              )
            }

            // MyJio-Style Animated Hero Poster Banner (live from app_config/promo_banners with default fallback)
            AnimatedFlagshipOfferHeroCard(
              promoBanner = promoBanner,
              onOfferClick = onFlagshipOfferClick,
            )

            // Auto-Sliding Smart Promo Carousel (HorizontalPager + expanding pill dots)
            SmartPromoCarousel(
              onFlagshipOfferClick = onFlagshipOfferClick,
              onBookClick = {
                if (onBookNowClick != null) onBookNowClick()
                else {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = bookingNotice, duration = SnackbarDuration.Short)
                  }
                }
              },
              onIptvPlansClick = onOpenIptvPlansClick,
            )

            // Compact Verified Member / Customer Login Action Strip
            MyJioAccountStripCard(
              activeSession = activeSession,
              customerDisplayName = customerDisplayName,
              onClick = {
                if (activeSession != null) onOpenDashboardClick()
                else if (onCustomerLoginClick != null) onCustomerLoginClick()
                else {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = loginNotice, duration = SnackbarDuration.Short)
                  }
                }
              },
            )

            // Separate Card A — Quick Plan Recharge (4-Step Flow + Active Gateways Only)
            if (activeSession != null) {
              QuickPlanRechargeHomeCard(
                summary = customerSummary,
                enabledGateways = enabledGateways,
                onStartRechargeClick = onRenewPlanClick,
              )
            }

            // Live Pending Balance & Billing Ledger Card (billing_ledger scoped strictly to customerUid)
            if (
              activeSession != null &&
                (billingLedgerRecords.isNotEmpty() ||
                  isLoadingBillingLedger ||
                  !billingLedgerError.isNullOrBlank() ||
                  isOffline)
            ) {
              BillingLedgerCard(
                ledgerRecords = billingLedgerRecords,
                isLoading = isLoadingBillingLedger,
                loadError = billingLedgerError,
                isOffline = isOffline,
                onRetryClick = onRetryBillingLedger,
                isSubmittingPayment = isSubmittingLedgerPayment,
                paymentError = ledgerPaymentError,
                onPayRemainingBalance = onPayRemainingBalance,
                onViewInvoiceClick = onViewLedgerInvoiceClick,
              )
            }

            // Area Fiber Maintenance Notice (olt_status_v2/OUTAGE_ALERTS matched to linked ONU)
            if (activeSession != null && activeAreaOutage != null) {
              AreaFiberMaintenanceCard(outage = activeAreaOutage)
            }

            // Broadband KYC Verification Card (shown whenever kycStatus != "verified")
            if (activeSession != null && shouldShowKycCard) {
              BroadbandKycCard(
                summary = customerSummary,
                draft = kycDraft,
                isUploading = isUploadingKyc,
                uploadError = kycUploadError,
                uploadSuccess = kycUploadSuccess,
                onSelectImage = onSelectKycImage,
                onClearImage = onClearKycImage,
                onSubmitKyc = onSubmitKycClick,
              )
            }

            // Separate Card B — Live Fiber Power & Wi-Fi Control (olt_onus_v2, Zero OLT IP Exposure)
            if (activeSession != null) {
              LiveOpticalPowerCard(
                reading = opticalPower,
                isSyncing = isLoadingOpticalPower,
                isBookingTechnician =
                  submittingComplaintCategory != null &&
                    submittingComplaintCategory == opticalPower.ticketCategory,
                onBookTechnicianClick = onBookFiberTechnicianClick,
                latestWifiCommand = latestWifiCommand,
                onChangeWifiClick = {
                  onClearWifiCommandFeedback()
                  isWifiDialogOpen = true
                },
              )

              ConnectedWifiDevicesCard(
                devices = connectedWifiDevices,
                totalDeviceCount = connectedWifiDeviceCount,
                hasMatchedRouter = hasMatchedGenieAcsRouter,
                lastUpdatedAt = genieAcsLastUpdatedAt,
                latestRefreshCommand = latestRefreshCommand,
                isSubmittingRefresh = isSubmittingRefreshCommand,
                refreshError = refreshCommandError,
                onRefreshDevicesClick = onRefreshWifiDevicesClick,
                onChangeWifiClick = {
                  onClearWifiCommandFeedback()
                  isWifiDialogOpen = true
                },
              )

              AiFiberEngineerCard(
                telemetry = telemetrySnapshot,
                aiState = aiEngineerState,
                latestRebootCommand = latestRebootCommand,
                isSubmittingAutoFix = isSubmittingAiAutoFix || isSubmittingRefreshCommand || isSubmittingGamingMode,
                autoFixError = aiAutoFixError,
                onAskQuestion = onAskAiEngineer,
                onSelectSymptom = onSelectAiSymptom,
                onTriggerAutoFix = { action ->
                  when (action) {
                    AiRecommendedAction.REBOOT_ROUTER -> onSubmitAiRebootRouter()
                    AiRecommendedAction.REFRESH_ROUTER -> onRefreshWifiDevicesClick()
                    AiRecommendedAction.ENABLE_GAMING_MODE -> onToggleGamingMode(true)
                    AiRecommendedAction.RAISE_TECH_TICKET -> onBookFiberTechnicianClick(opticalPower)
                    AiRecommendedAction.RENEW_PLAN -> onRenewPlanClick()
                    AiRecommendedAction.NONE -> Unit
                  }
                },
              )

              TurboGamingModeCard(
                isGamingModeEnabled = isGamingModeEnabled,
                isSubmittingToggle = isSubmittingGamingMode,
                latestGamingCommand = latestGamingModeCommand,
                toggleError = gamingModeError,
                pingResult = pingResult,
                isMeasuringPing = isMeasuringPing,
                onToggleGamingMode = onToggleGamingMode,
                onMeasurePingClick = onMeasurePingClick,
              )

              SmartCctvEntryCard(
                cameraCount = cctvCameras.size,
                remoteReadyCount = cctvCameras.count { it.remoteAccessEnabled },
                onOpenCctvScreenClick = onOpenCctvScreenClick,
              )
            }

            // Dedicated ULKA TV & Live Channels Hub Entry Card (Visible to all visitors & subscribers)
            UlkaTvHomeEntryCard(
              isUlkaActive = isUlkaTvActive || customerSummary.isUlkaTvActive,
              liveChannelCount = liveTvChannelCount,
              onOpenHubClick = onOpenUlkaTvHubClick,
            )

            // 4-Column Compact Quick Grid (White Rounded Tiles with Colored Icons)
            MyJioQuickGridSection(
              onPlansClick = onOpenInternetPlansClick,
              onIptvClick = onOpenIptvPlansClick,
              onRenewClick = onRenewPlanClick,
              onViewBillClick = onViewReceiptClick,
              onWifiRadarClick = onWifiRadarClick,
              onSupportClick = onSupportClick,
              onTrackClick = onTrackConnectionClick,
              onBookNewConnectionClick = {
                if (onBookNowClick != null) onBookNowClick()
                else {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = bookingNotice, duration = SnackbarDuration.Short)
                  }
                }
              },
              onWhatsAppClick = {
                val encodedText = Uri.encode(OneClickLinks.SUPPORT_WHATSAPP_PREFILL)
                val uri = Uri.parse("https://wa.me/${OneClickLinks.SUPPORT_WHATSAPP_NUMBER}?text=$encodedText")
                try {
                  context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (_: ActivityNotFoundException) {
                  android.widget.Toast.makeText(
                    context,
                    "WhatsApp is not installed. Please call ${OneClickLinks.SUPPORT_PHONE_RAW}.",
                    android.widget.Toast.LENGTH_LONG,
                  ).show()
                } catch (_: Exception) {
                  scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(message = whatsappError, duration = SnackbarDuration.Short)
                  }
                }
              },
            )

            // 2 Clean Plan Category Cards (Only Internet Plans & One IPTV & OTT)
            TwoPlanCategoriesSection(
              onInternetPlansClick = onOpenInternetPlansClick,
              onIptvPlansClick = onOpenIptvPlansClick,
            )

            // Royal Blue Offer Banner Card
            RoyalBlueOfferBanner(onViewPlansClick = onFiberPlansClick)

            // Section 3: "Fix No Internet / Red LOS Light" 2-Step Self-Check & Instant Ticket Card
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

            // Section 2: Neighbor Rewards Card (Dark-Green / Gold Gradient + Trilingual WhatsApp Share)
            NeighborRewardsSectionCard(
              referralCode = referralCode,
              onShareWhatsAppLogged = onShareReferralWhatsApp,
              onLoginToUnlockClick = { onCustomerLoginClick?.invoke() },
              onOpenError = { message ->
                scope.launch {
                  snackbarHostState.currentSnackbarData?.dismiss()
                  snackbarHostState.showSnackbar(message = message, duration = SnackbarDuration.Short)
                }
              },
            )

            // Section 1: Customer Reviews & Google Ratings Card (4.8 ★ out of 5)
            GoogleReviewsSectionCard()
          }
        }

        if (isWifiDialogOpen && activeSession != null) {
          ChangeWifiSettingsDialog(
            currentSsid = opticalPower.wifiSsid,
            ontSerial = opticalPower.ontSerial,
            latestCommand = latestWifiCommand,
            isSubmitting = isSubmittingWifiCommand,
            submitError = wifiCommandError,
            submittedCommandId = wifiCommandSubmittedId,
            onSubmit = onSubmitWifiChange,
            onDismiss = {
              isWifiDialogOpen = false
              onClearWifiCommandFeedback()
            },
          )
        }

        instantTicketResult?.let { (category, created) ->
          BackHandler { onDismissInstantTicketDialog() }
          InstantComplaintTicketDialog(
            category = category,
            ticketResult = created,
            onOpenSupportClick = {
              onDismissInstantTicketDialog()
              onSupportClick()
            },
            onDismiss = onDismissInstantTicketDialog,
          )
        }

        var selectedPolicy by remember { mutableStateOf<Pair<String, String>?>(null) }
        LegalPolicyFooterSection(
          onOpenPolicy = { title, resKey -> selectedPolicy = title to resKey }
        )

        selectedPolicy?.let { (title, resKey) ->
          BackHandler { selectedPolicy = null }
          val contentText = stringResource(
            id = when (resKey) {
              "policy_refund_content" -> R.string.policy_refund_content
              "policy_privacy_content" -> R.string.policy_privacy_content
              else -> R.string.policy_terms_content
            }
          )
          LegalPolicyDialog(
            title = title,
            content = contentText,
            onDismiss = { selectedPolicy = null },
          )
        }

        Text(
          text =
            stringResource(
              id = R.string.about_version_footer,
              versionName,
              BuildConfig.VERSION_CODE,
            ),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().testTag("home_version_footer"),
        )

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@Composable
private fun BrandTopHeader(
  versionName: String,
  unreadNoticeCount: Int,
  activeSession: VerifiedCustomerSession?,
  customerDisplayName: String = "",
  onBellClick: () -> Unit,
  onProfileClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val greetingText =
    when {
      activeSession == null -> "Welcome to OneClick Fiber"
      customerDisplayName.isNotBlank() -> "Welcome back, $customerDisplayName"
      else -> "Welcome back, ${activeSession.identifier.take(18)}"
    }

  Row(
    modifier = modifier.fillMaxWidth().testTag("brand_header"),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.weight(1f).padding(end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0A2885),
        modifier = Modifier.size(44.dp).testTag("brand_logo"),
      ) {
        Image(
          painter = painterResource(id = R.drawable.oneclick_brand_logo),
          contentDescription = stringResource(id = R.string.brand_logo_description),
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "ONECLICK INTERNET BROADBAND SERVICES • Fiber Broadband",
          style = MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            lineHeight = 14.5.sp,
          ),
          color = colorScheme.onBackground,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          softWrap = true,
          modifier = Modifier.testTag("brand_title"),
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = if (activeSession != null) Icons.Rounded.VerifiedUser else Icons.Rounded.LocationOn,
            contentDescription = null,
            tint = if (activeSession != null) VerificationSuccessEmerald else RoyalBluePrimary,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = greetingText,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.Bold,
              color = if (activeSession != null) VerificationSuccessEmerald else RoyalBluePrimary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            modifier = Modifier.testTag("header_greeting_text"),
          )
        }
      }
    }

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      // Bell Icon
      Box(contentAlignment = Alignment.Center) {
        IconButton(
          onClick = onBellClick,
          modifier = Modifier.size(40.dp).testTag("notices_bell_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = null,
            tint = if (unreadNoticeCount > 0) GoldAmber else colorScheme.onBackground,
            modifier = Modifier.size(22.dp),
          )
        }
        if (unreadNoticeCount > 0) {
          Box(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = 6.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(GoldAmber)
          )
        }
      }

      // Profile / Login Pill Avatar
      Surface(
        onClick = onProfileClick,
        shape = RoundedCornerShape(50),
        color = if (activeSession != null) VerificationSuccessEmerald.copy(alpha = 0.15f) else colorScheme.primaryContainer,
        border = BorderStroke(1.dp, if (activeSession != null) VerificationSuccessEmerald else RoyalBluePrimary.copy(alpha = 0.3f)),
        modifier = Modifier.testTag("profile_avatar_pill"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = if (activeSession != null) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
            contentDescription = null,
            tint = if (activeSession != null) VerificationSuccessEmerald else RoyalBluePrimary,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = if (activeSession != null) "Account" else "Login",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (activeSession != null) VerificationSuccessEmerald else RoyalBluePrimary,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun MyJioAccountStripCard(
  activeSession: VerifiedCustomerSession?,
  customerDisplayName: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val isLoggedIn = activeSession != null
  val accentColor = if (isLoggedIn) VerificationSuccessEmerald else RoyalBluePrimary

  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth().testTag("myjio_account_strip_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = accentColor.copy(alpha = 0.14f),
          modifier = Modifier.size(42.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (isLoggedIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Person,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text =
              if (isLoggedIn) {
                customerDisplayName.ifBlank { "My OneClick Account" }
              } else {
                "Customer Login (OTP)"
              },
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (isLoggedIn) "Active Member • Manage Plan, Bills & Support"
              else "View PDF bills, active validity & renew online",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            softWrap = true,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = 0.14f),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = if (isLoggedIn) "Open" else "Login",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1,
          )
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(14.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun MyJioQuickGridSection(
  onPlansClick: () -> Unit,
  onIptvClick: () -> Unit,
  onRenewClick: () -> Unit,
  onViewBillClick: () -> Unit,
  onWifiRadarClick: () -> Unit,
  onSupportClick: () -> Unit,
  onTrackClick: () -> Unit,
  onBookNewConnectionClick: () -> Unit,
  onWhatsAppClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Text(
        text = "Quick Actions & Services",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
      )

      // 4-Column Grid: Row 1
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        QuickGridTile(label = "Plans", icon = Icons.Rounded.Speed, tint = RoyalBluePrimary, onClick = onPlansClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "Renew", icon = Icons.Rounded.Bolt, tint = GoldAmber, onClick = onRenewClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "View Bill", icon = Icons.Rounded.ReceiptLong, tint = Color(0xFF0284C7), onClick = onViewBillClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "Wi-Fi Radar", icon = Icons.Rounded.Wifi, tint = Color(0xFF7C3AED), onClick = onWifiRadarClick, modifier = Modifier.weight(1f).testTag("home_wifi_radar_button"))
      }

      // 4-Column Grid: Row 2
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        QuickGridTile(label = "Complaint", icon = Icons.Rounded.SupportAgent, tint = Color(0xFFDC2626), onClick = onSupportClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "IPTV & OTT", icon = Icons.Rounded.Tv, tint = Color(0xFF059669), onClick = onIptvClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "Track ID", icon = Icons.Rounded.TrackChanges, tint = Color(0xFFD97706), onClick = onTrackClick, modifier = Modifier.weight(1f))
        QuickGridTile(label = "WhatsApp", icon = Icons.AutoMirrored.Rounded.Chat, tint = VerificationSuccessEmerald, onClick = onWhatsAppClick, modifier = Modifier.weight(1f))
      }

      HorizontalDivider(color = colorScheme.outline.copy(alpha = 0.55f), thickness = 1.dp)

      // Clean New Connection booking action inside Quick Grid (keeps hero uncluttered)
      Surface(
        onClick = onBookNewConnectionClick,
        shape = RoundedCornerShape(14.dp),
        color = RoyalBluePrimary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, RoyalBluePrimary.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth().testTag("quick_grid_book_300_row"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = GoldAmber.copy(alpha = 0.22f),
              modifier = Modifier.size(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Bolt,
                  contentDescription = null,
                  tint = Color(0xFFB45309),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Book New Connection @ ₹300/-",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalBluePrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Same-day FTTH setup • Kalyan East (421306)",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = "Book New Connection",
            tint = RoyalBluePrimary,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun QuickGridTile(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Column(
    modifier = modifier
      .clip(MaterialTheme.shapes.medium)
      .clickable(onClick = onClick)
      .padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = tint.copy(alpha = 0.12f),
      modifier = Modifier.size(46.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = tint,
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun RoyalBlueOfferBanner(
  onViewPlansClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = RoyalBluePrimary,
    modifier = modifier.fillMaxWidth().testTag("royal_blue_offer_banner"),
    shadowElevation = 4.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = Color.White.copy(alpha = 0.2f),
        ) {
          Text(
            text = "True FTTH Fiber",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
          )
        }
        Text(
          text = "All-Inclusive Price",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = GoldAmber,
          maxLines = 1,
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Unlimited High-Speed Fiber Internet",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          color = Color.White,
        )
        Text(
          text = "Plans starting from ₹500/mo • High Speed • Unlimited Data • Stable Connection",
          style = MaterialTheme.typography.bodyMedium,
          color = Color.White.copy(alpha = 0.85f),
        )
      }

      Button(
        onClick = onViewPlansClick,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
          containerColor = Color.White,
          contentColor = RoyalBluePrimary,
        ),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        Text(
          text = "View All 5 Fiber Plans & Tariffs",
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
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
}

@Composable
private fun UpdateAvailableBanner(
  versionLabel: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .clickable(onClick = onClick)
        .testTag("home_update_banner"),
    shape = MaterialTheme.shapes.medium,
    color = colorScheme.secondaryContainer,
    border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.65f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.SystemUpdate,
        contentDescription = null,
        tint = colorScheme.secondary,
        modifier = Modifier.size(22.dp),
      )
      Text(
        text = stringResource(id = R.string.update_banner_title, versionLabel),
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = colorScheme.onSurface,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(id = R.string.update_banner_action),
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.secondary,
      )
    }
  }
}

@Composable
private fun RunningMarqueeNewsStrip(
  notices: List<AppNotice>,
  onClick: () -> Unit,
) {
  val tickerText =
    remember(notices) {
      val singlePass = notices.joinToString("   •   ") { it.marqueeSegmentText } + "   •   "
      if (singlePass.length < 95) "$singlePass$singlePass" else singlePass
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(50))
        .clickable(onClick = onClick)
        .testTag("live_announcement_banner"),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(50),
      color = RoyalBluePrimary,
      border = BorderStroke(1.25.dp, GoldAmber),
      shadowElevation = 3.dp,
      modifier = Modifier.fillMaxWidth().height(34.dp),
    ) {
      Row(
        modifier =
          Modifier.fillMaxSize()
            .background(
              Brush.horizontalGradient(
                colors = listOf(Color(0xFF0A2885), RoyalBluePrimary, Color(0xFF1D4ED8))
              )
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = GoldAmber,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Campaign,
              contentDescription = null,
              tint = Color(0xFF0F172A),
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = "LIVE",
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 10.sp,
                  fontWeight = FontWeight.ExtraBold,
                  letterSpacing = 0.5.sp,
                ),
              color = Color(0xFF0F172A),
              maxLines = 1,
              softWrap = false,
            )
          }
        }

        Text(
          text = tickerText,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
            ),
          maxLines = 1,
          softWrap = false,
          modifier =
            Modifier.weight(1f)
              .basicMarquee(
                iterations = Int.MAX_VALUE,
                velocity = 44.dp,
              )
              .testTag("home_marquee_ticker_text"),
        )
      }
    }
  }
}

@Composable
private fun CommunityAndSocialCard(
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    modifier = modifier.fillMaxWidth().testTag("community_social_card"),
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    shadowElevation = 2.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = RoyalBluePrimary.copy(alpha = 0.12f),
          modifier = Modifier.size(40.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.Rounded.Star,
              contentDescription = null,
              tint = RoyalBluePrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Community & Reviews",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
          )
          Text(
            text = "Rate us on Google & follow on Instagram",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = {
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://share.google/aIKSZfDkHM8kPh8c7")))
            }
          },
          shape = MaterialTheme.shapes.medium,
          colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier.weight(1f).height(46.dp).testTag("rate_google_button"),
        ) {
          Text(
            text = "Google Review",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        OutlinedButton(
          onClick = {
            runCatching {
              context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.instagram.com/oneclickinternetbroadband/")))
            }
          },
          shape = MaterialTheme.shapes.medium,
          border = BorderStroke(1.25.dp, RoyalBluePrimary),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBluePrimary),
          contentPadding = PaddingValues(horizontal = 8.dp),
          modifier = Modifier.weight(1f).height(46.dp).testTag("follow_insta_button"),
        ) {
          Text(
            text = "Instagram",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegalPolicyFooterSection(
  onOpenPolicy: (String, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  Column(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // FlowRow for footer links to guarantee zero clipping and zero mid-word wrapping
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.Center,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Surface(
        onClick = { onOpenPolicy("Terms & Conditions", "policy_terms_content") },
        shape = RoundedCornerShape(50),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier.testTag("footer_terms_link"),
      ) {
        Text(
          text = "Terms & Conditions",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = RoyalBluePrimary,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          maxLines = 1,
        )
      }

      Spacer(modifier = Modifier.width(6.dp))

      Surface(
        onClick = { onOpenPolicy("Strict No Refund Policy", "policy_refund_content") },
        shape = RoundedCornerShape(50),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier.testTag("footer_refund_link"),
      ) {
        Text(
          text = "No Refund Policy",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = RoyalBluePrimary,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          maxLines = 1,
        )
      }

      Spacer(modifier = Modifier.width(6.dp))

      Surface(
        onClick = { onOpenPolicy("Privacy Policy", "policy_privacy_content") },
        shape = RoundedCornerShape(50),
        color = colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, colorScheme.outline),
        modifier = Modifier.testTag("footer_privacy_link"),
      ) {
        Text(
          text = "Privacy Policy",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = RoyalBluePrimary,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          maxLines = 1,
        )
      }
    }

    Text(
      text = stringResource(id = R.string.footer_registered_address),
      style = MaterialTheme.typography.labelSmall,
      color = colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
      modifier = Modifier.testTag("footer_address"),
    )
  }
}

@Composable
private fun LegalPolicyDialog(
  title: String,
  content: String,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
      )
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = content,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = RoyalBluePrimary),
      ) {
        Text("Close")
      }
    },
    containerColor = colorScheme.surface,
    shape = MaterialTheme.shapes.large,
    modifier = Modifier.testTag("legal_policy_dialog"),
  )
}

@Composable
private fun TwoPlanCategoriesSection(
  onInternetPlansClick: () -> Unit,
  onIptvPlansClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Surface(
    shape = MaterialTheme.shapes.large,
    color = colorScheme.surface,
    border = BorderStroke(1.dp, colorScheme.outline),
    shadowElevation = 2.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Choose Your Plan Category",
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PlanCategoryEntryCard(
          title = "🌐 Only Internet Plans",
          subtitle = "High-Speed FTTH Fiber • 50–500 Mbps",
          icon = Icons.Rounded.Wifi,
          accentColor = RoyalBluePrimary,
          onClick = onInternetPlansClick,
          testTag = "card_internet_plans",
        )
        PlanCategoryEntryCard(
          title = "📺 One IPTV & OTT",
          subtitle = "5 Standalone Live TV & OTT Packs",
          icon = Icons.Rounded.Tv,
          accentColor = Color(0xFF059669),
          onClick = onIptvPlansClick,
          testTag = "card_iptv_plans",
        )
      }
    }
  }
}

@Composable
private fun PlanCategoryEntryCard(
  title: String,
  subtitle: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  accentColor: Color,
  onClick: () -> Unit,
  testTag: String,
) {
  val colorScheme = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = MaterialTheme.shapes.medium,
    color = accentColor.copy(alpha = 0.08f),
    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
    modifier = Modifier.fillMaxWidth().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(20.dp),
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Icon(
        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
        contentDescription = null,
        tint = accentColor,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Preview(showBackground = true, backgroundColor = 0xFFF3F7FF)
@Composable
private fun OneClickHomeScreenPreview() {
  OneClickFiberTheme {
    OneClickHomeScreen(versionName = BuildConfig.VERSION_NAME)
  }
}
