package com.example

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.VerifiedCustomerSession
import com.example.data.BookingRepository
import com.example.data.OneClickLinks
import com.example.data.PlansAndPaymentsRepository
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.example.ui.auth.CustomerLoginViewModel
import com.example.ui.booking.BookingViewModel
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.NoticeCenterSheet
import com.example.ui.home.HomeHubViewModel
import com.example.ui.plans.FiberPlansViewModel
import com.example.ui.receipt.ReceiptViewModel
import com.example.ui.screens.BookingConfirmationScreen
import com.example.ui.screens.BookingScreen
import com.example.ui.screens.CustomerDashboardScreen
import com.example.ui.screens.CustomerLoginScreen
import com.example.ui.screens.FiberPlansScreen
import com.example.ui.screens.OneClickHomeScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.theme.OneClickFiberTheme

private enum class AppScreen {
  HOME,
  BOOKING,
  LOGIN,
  DASHBOARD,
  PLANS,
  RENEW,
  RECEIPT,
}

class MainActivity : ComponentActivity() {
  private var openNoticesOnLaunch = mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    NotificationHelper.ensureHighPriorityChannel(this)
    if (NotificationHelper.shouldOpenNotices(intent)) {
      openNoticesOnLaunch.value = true
    }

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      OneClickFiberTheme {
        var currentScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
        var previousScreen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
        var activeSession by remember { mutableStateOf<VerifiedCustomerSession?>(null) }
        var didPromptNotificationPermission by rememberSaveable { mutableStateOf(false) }
        val context = LocalContext.current

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
          ) { /* Gracefully continue regardless of grant or deny */ }

        LaunchedEffect(Unit) {
          if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              !didPromptNotificationPermission &&
              ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
              ) != PackageManager.PERMISSION_GRANTED
          ) {
            didPromptNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }

        val homeHubViewModel: HomeHubViewModel = viewModel()
        val homeHubState by homeHubViewModel.uiState.collectAsStateWithLifecycle()

        val shouldOpenNotices by openNoticesOnLaunch
        LaunchedEffect(shouldOpenNotices) {
          if (shouldOpenNotices) {
            openNoticesOnLaunch.value = false
            currentScreen = AppScreen.HOME
            homeHubViewModel.openNoticeSheet()
          }
        }

        val plansAndPaymentsRepository =
          remember { PlansAndPaymentsRepository(FirebaseProvider.firestore()) }

        val bookingViewModel: BookingViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  BookingViewModel(BookingRepository(FirebaseProvider.firestore()))
                }
              }
          )
        val bookingUiState by bookingViewModel.uiState.collectAsStateWithLifecycle()

        val plansViewModel: FiberPlansViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { FiberPlansViewModel(plansAndPaymentsRepository) }
              }
          )
        val plansUiState by plansViewModel.uiState.collectAsStateWithLifecycle()

        val receiptViewModel: ReceiptViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { ReceiptViewModel(plansAndPaymentsRepository) }
              }
          )
        val receiptUiState by receiptViewModel.uiState.collectAsStateWithLifecycle()

        val loginViewModel: CustomerLoginViewModel = viewModel()
        val loginUiState by loginViewModel.uiState.collectAsStateWithLifecycle()

        fun openPlans(isRenewal: Boolean, from: AppScreen) {
          previousScreen = from
          plansViewModel.configureMode(
            isRenewal = isRenewal,
            prefillIdentifier = activeSession?.identifier.orEmpty(),
          )
          currentScreen = if (isRenewal) AppScreen.RENEW else AppScreen.PLANS
        }

        fun openReceipt(prefillQuery: String?, from: AppScreen) {
          previousScreen = from
          receiptViewModel.resetFeedback()
          if (!prefillQuery.isNullOrBlank()) {
            receiptViewModel.search(prefillQuery)
          }
          currentScreen = AppScreen.RECEIPT
        }

        val targetKey =
          when {
            currentScreen == AppScreen.RECEIPT -> "RECEIPT"
            currentScreen == AppScreen.PLANS || currentScreen == AppScreen.RENEW -> "PLANS"
            currentScreen == AppScreen.DASHBOARD && activeSession != null -> "DASHBOARD"
            currentScreen == AppScreen.LOGIN -> "LOGIN"
            currentScreen == AppScreen.BOOKING && bookingUiState.confirmation != null -> "CONFIRM"
            currentScreen == AppScreen.BOOKING -> "BOOKING"
            else -> "HOME"
          }

        AnimatedContent(
          targetState = targetKey,
          transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
          label = "app_screen_transition",
        ) { target ->
          when (target) {
            "RECEIPT" -> {
              ReceiptScreen(
                uiState = receiptUiState,
                onBackClick = { currentScreen = previousScreen },
                onSearchQueryChange = receiptViewModel::onSearchQueryChange,
                onSearchSubmit = { receiptViewModel.search() },
                onSelectPayment = receiptViewModel::selectPayment,
                onPrintClick = { activity -> receiptViewModel.printSelectedReceipt(activity) },
                onShareClick = { ctx -> receiptViewModel.shareSelectedReceipt(ctx) },
                onOpenPdfClick = { ctx -> receiptViewModel.openSelectedReceiptPdf(ctx) },
              )
            }

            "PLANS" -> {
              FiberPlansScreen(
                uiState = plansUiState,
                onBackClick = { currentScreen = previousScreen },
                onDurationSelected = plansViewModel::selectDuration,
                onSubscriberIdentifierChange = plansViewModel::onSubscriberIdentifierChange,
                onPayPlanClick = { plan -> plansViewModel.startPayUCheckout(context, plan) },
                onOpenReceiptLookup = { txnId -> openReceipt(txnId, currentScreen) },
              )
            }

            "DASHBOARD" -> {
              val session = activeSession
              if (session != null) {
                CustomerDashboardScreen(
                  session = session,
                  firestoreDatabaseId = FirebaseProvider.DEFAULT_DATABASE_ID,
                  onBookNewConnectionClick = {
                    bookingViewModel.resetForm()
                    currentScreen = AppScreen.BOOKING
                  },
                  onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.DASHBOARD) },
                  onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.DASHBOARD) },
                  onViewReceiptClick = {
                    openReceipt(session.identifier, from = AppScreen.DASHBOARD)
                  },
                  onLogoutClick = {
                    activeSession = null
                    loginViewModel.resetAll()
                    currentScreen = AppScreen.HOME
                  },
                )
              }
            }

            "LOGIN" -> {
              CustomerLoginScreen(
                uiState = loginUiState,
                onBackClick = { currentScreen = AppScreen.HOME },
                onChannelSelect = loginViewModel::selectChannel,
                onIdentifierChange = loginViewModel::onIdentifierChange,
                onIdentifierFocusChange = loginViewModel::onIdentifierFocusChange,
                onSendOtp = loginViewModel::sendOtp,
                onResendOtp = loginViewModel::resendOtp,
                onOtpChange = loginViewModel::onOtpChange,
                onOtpFocusChange = loginViewModel::onOtpFocusChange,
                onVerifyOtp = {
                  loginViewModel.verifyOtp { session ->
                    activeSession = session
                    currentScreen = AppScreen.DASHBOARD
                  }
                },
                onEditIdentifier = loginViewModel::editIdentifier,
              )
            }

            "CONFIRM" -> {
              val confirmation = bookingUiState.confirmation
              if (confirmation != null) {
                BookingConfirmationScreen(
                  confirmation = confirmation,
                  isRetryingPayment = bookingUiState.isRetryingPayment,
                  onRetryPayUClick = { bookingViewModel.retryPayUCheckout(context) },
                  onViewReceiptClick = {
                    openReceipt(confirmation.txnId, from = AppScreen.BOOKING)
                  },
                  onDoneHomeClick = {
                    bookingViewModel.resetForm()
                    currentScreen = AppScreen.HOME
                  },
                )
              }
            }

            "BOOKING" -> {
              BookingScreen(
                uiState = bookingUiState,
                onBackClick = { currentScreen = AppScreen.HOME },
                onFullNameChange = bookingViewModel::onFullNameChange,
                onMobileChange = bookingViewModel::onMobileChange,
                onMobileFocusChange = bookingViewModel::onMobileFocusChange,
                onWhatsappChange = bookingViewModel::onWhatsappChange,
                onWhatsappFocusChange = bookingViewModel::onWhatsappFocusChange,
                onSameAsMobileToggle = bookingViewModel::onSameAsMobileToggle,
                onEmailChange = bookingViewModel::onEmailChange,
                onEmailFocusChange = bookingViewModel::onEmailFocusChange,
                onAreaSelected = bookingViewModel::onAreaSelected,
                onBuildingQueryChange = bookingViewModel::onBuildingQueryChange,
                onBuildingSelected = bookingViewModel::onBuildingSelected,
                onFlatNoChange = bookingViewModel::onFlatNoChange,
                onDetectLocation = { bookingViewModel.detectLocation(context) },
                onGpsPermissionDenied = bookingViewModel::onGpsPermissionDenied,
                onSubmitBooking = { bookingViewModel.submitBookingAndPay(context) },
              )
            }

            else -> {
              OneClickHomeScreen(
                versionName = BuildConfig.VERSION_NAME,
                notices = homeHubState.notices,
                unreadNoticeCount = homeHubState.unreadCount,
                onBellClick = homeHubViewModel::openNoticeSheet,
                onBookNowClick = {
                  bookingViewModel.resetForm()
                  currentScreen = AppScreen.BOOKING
                },
                onCustomerLoginClick = {
                  loginViewModel.resetAll()
                  currentScreen = AppScreen.LOGIN
                },
                onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.HOME) },
                onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.HOME) },
                onViewReceiptClick = {
                  openReceipt(activeSession?.identifier, from = AppScreen.HOME)
                },
              )
            }
          }
        }

        if (homeHubState.isNoticeSheetOpen) {
          NoticeCenterSheet(
            notices = homeHubState.notices,
            onDismiss = homeHubViewModel::closeNoticeSheet,
          )
        }

        val availableUpdate = homeHubState.availableUpdate
        if (homeHubState.isUpdateDialogVisible && availableUpdate != null) {
          AppUpdateDialog(
            installedVersionName = BuildConfig.VERSION_NAME,
            updateConfig = availableUpdate,
            onUpdateNow = {
              val downloadUrl =
                availableUpdate.apkUrl.ifBlank { OneClickLinks.DEFAULT_APK_UPDATE_URL }
              val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
              try {
                context.startActivity(viewIntent)
              } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    context,
                    context.getString(R.string.update_open_error),
                    Toast.LENGTH_SHORT,
                  )
                  .show()
              }
            },
            onDismiss = homeHubViewModel::dismissUpdateDialog,
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (NotificationHelper.shouldOpenNotices(intent)) {
      openNoticesOnLaunch.value = true
    }
  }
}
