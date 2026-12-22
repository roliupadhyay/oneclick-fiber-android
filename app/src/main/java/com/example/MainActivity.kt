package com.example

import android.Manifest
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.ActivityAndServiceRepository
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
import com.example.ui.profile.CustomerProfileViewModel
import com.example.ui.receipt.ReceiptViewModel
import com.example.ui.screens.BookingConfirmationScreen
import com.example.ui.screens.BookingScreen
import com.example.ui.screens.CustomerDashboardScreen
import com.example.ui.screens.CustomerLoginScreen
import com.example.ui.screens.CustomerProfileScreen
import com.example.ui.screens.FiberPlansScreen
import com.example.ui.screens.OneClickHomeScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.theme.OneClickFiberTheme
import kotlinx.coroutines.launch

private enum class AppScreen {
  HOME,
  BOOKING,
  LOGIN,
  DASHBOARD,
  PROFILE,
  PLANS,
  RENEW,
  VIEW_BILL,
}

class MainActivity : ComponentActivity() {
  private var openNoticesOnLaunch = mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    FirebaseProvider.ensureInitialized(applicationContext)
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
        var currentScreenName by rememberSaveable { mutableStateOf(AppScreen.HOME.name) }
        var previousScreenName by rememberSaveable { mutableStateOf(AppScreen.HOME.name) }
        val currentScreen =
          AppScreen.entries.firstOrNull { it.name == currentScreenName } ?: AppScreen.HOME
        val previousScreen =
          AppScreen.entries.firstOrNull { it.name == previousScreenName } ?: AppScreen.HOME
        fun setCurrentScreen(screen: AppScreen) {
          currentScreenName = screen.name
        }
        fun setPreviousScreen(screen: AppScreen) {
          previousScreenName = screen.name
        }

        var openViewBillAfterLogin by rememberSaveable { mutableStateOf(false) }
        var activeSession by remember { mutableStateOf<VerifiedCustomerSession?>(null) }
        var didPromptNotificationPermission by rememberSaveable { mutableStateOf(false) }
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
          ) { /* Gracefully continue regardless of grant or deny */ }

        LaunchedEffect(lifecycleOwner) {
          lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !didPromptNotificationPermission &&
                ContextCompat.checkSelfPermission(
                  context,
                  Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
              didPromptNotificationPermission = true
              runCatching {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
            }
          }
        }

        val homeHubViewModel: HomeHubViewModel = viewModel()
        val homeHubState by homeHubViewModel.uiState.collectAsStateWithLifecycle()

        val shouldOpenNotices by openNoticesOnLaunch
        LaunchedEffect(shouldOpenNotices) {
          if (shouldOpenNotices) {
            openNoticesOnLaunch.value = false
            setCurrentScreen(AppScreen.HOME)
            homeHubViewModel.openNoticeSheet()
          }
        }

        val firestoreDb = remember { FirebaseProvider.firestoreOrNull(context.applicationContext) }
        val firebaseStorage = remember { FirebaseProvider.storageOrNull(context.applicationContext) }
        val plansAndPaymentsRepository = remember(firestoreDb) { PlansAndPaymentsRepository(firestoreDb) }
        val activityRepository = remember(firestoreDb) { ActivityAndServiceRepository(firestoreDb) }
        val appScope = rememberCoroutineScope()

        val bookingViewModel: BookingViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  BookingViewModel(
                    repository =
                      BookingRepository(
                        db = firestoreDb,
                        storage = firebaseStorage,
                      ),
                    activityRepository = activityRepository,
                  )
                }
              }
          )
        val bookingUiState by bookingViewModel.uiState.collectAsStateWithLifecycle()

        val plansViewModel: FiberPlansViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  FiberPlansViewModel(
                    repository = plansAndPaymentsRepository,
                    activityRepository = activityRepository,
                  )
                }
              }
          )
        val plansUiState by plansViewModel.uiState.collectAsStateWithLifecycle()

        val receiptViewModel: ReceiptViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  ReceiptViewModel(
                    repository = plansAndPaymentsRepository,
                    activityRepository = activityRepository,
                  )
                }
              }
          )
        val receiptUiState by receiptViewModel.uiState.collectAsStateWithLifecycle()

        val profileViewModel: CustomerProfileViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { CustomerProfileViewModel(activityRepository) }
              }
          )
        val profileUiState by profileViewModel.uiState.collectAsStateWithLifecycle()

        // Keep bill & service request listeners strictly synchronized with verified login state
        LaunchedEffect(activeSession) {
          receiptViewModel.bindSession(activeSession)
          profileViewModel.bindSession(activeSession)
        }

        val loginViewModel: CustomerLoginViewModel = viewModel()
        val loginUiState by loginViewModel.uiState.collectAsStateWithLifecycle()

        fun openPlans(isRenewal: Boolean, from: AppScreen) {
          setPreviousScreen(from)
          plansViewModel.configureMode(
            isRenewal = isRenewal,
            prefillIdentifier = activeSession?.identifier.orEmpty(),
          )
          setCurrentScreen(if (isRenewal) AppScreen.RENEW else AppScreen.PLANS)
        }

        fun openViewBill(from: AppScreen) {
          val session = activeSession
          if (session == null) {
            // Strictly require verified OTP login before viewing any PDF bill
            openViewBillAfterLogin = true
            setPreviousScreen(from)
            loginViewModel.resetAll()
            setCurrentScreen(AppScreen.LOGIN)
          } else {
            openViewBillAfterLogin = false
            setPreviousScreen(from)
            receiptViewModel.resetFeedback()
            receiptViewModel.bindSession(session)
            setCurrentScreen(AppScreen.VIEW_BILL)
          }
        }

        val targetKey =
          when {
            currentScreen == AppScreen.VIEW_BILL && activeSession != null -> "VIEW_BILL"
            currentScreen == AppScreen.VIEW_BILL && activeSession == null -> "LOGIN"
            currentScreen == AppScreen.PROFILE && activeSession != null -> "PROFILE"
            currentScreen == AppScreen.PROFILE && activeSession == null -> "LOGIN"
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
            "PROFILE" -> {
              val session = activeSession
              if (session != null) {
                CustomerProfileScreen(
                  uiState = profileUiState,
                  onBackClick = { setCurrentScreen(AppScreen.DASHBOARD) },
                  onNameChange = profileViewModel::onNameChange,
                  onMobileChange = profileViewModel::onMobileChange,
                  onMobileFocusChange = profileViewModel::onMobileFocusChange,
                  onEmailChange = profileViewModel::onEmailChange,
                  onEmailFocusChange = profileViewModel::onEmailFocusChange,
                  onUserIdChange = profileViewModel::onUserIdChange,
                  onCurrentAddressChange = profileViewModel::onCurrentAddressChange,
                  onSaveProfile = profileViewModel::saveProfile,
                  onNewAreaSelected = profileViewModel::onNewAreaSelected,
                  onNewBuildingChange = profileViewModel::onNewBuildingChange,
                  onNewFlatNoChange = profileViewModel::onNewFlatNoChange,
                  onSubmitAddressUpdate = profileViewModel::submitAddressUpdate,
                  onWifiPasswordChange = profileViewModel::onWifiPasswordChange,
                  onWifiPasswordFocusChange = profileViewModel::onWifiPasswordFocusChange,
                  onSubmitWifiPasswordChange = profileViewModel::submitWifiPasswordChange,
                  onMacRemarkChange = profileViewModel::onMacRemarkChange,
                  onSubmitMacReset = profileViewModel::submitMacReset,
                )
              }
            }

            "VIEW_BILL" -> {
              val session = activeSession
              if (session != null) {
                ReceiptScreen(
                  session = session,
                  uiState = receiptUiState,
                  onBackClick = {
                    setCurrentScreen(
                      if (previousScreen == AppScreen.LOGIN || previousScreen == AppScreen.VIEW_BILL) {
                        AppScreen.DASHBOARD
                      } else {
                        previousScreen
                      }
                    )
                  },
                  onPrintClick = { activity, bill ->
                    receiptViewModel.downloadAndPrintBill(activity, bill)
                  },
                  onShareClick = { ctx, bill -> receiptViewModel.shareBillPdf(ctx, bill) },
                  onOpenPdfClick = { ctx, bill -> receiptViewModel.openBillPdf(ctx, bill) },
                )
              }
            }

            "PLANS" -> {
              FiberPlansScreen(
                uiState = plansUiState,
                onBackClick = { setCurrentScreen(previousScreen) },
                onDurationSelected = plansViewModel::selectDuration,
                onSubscriberIdentifierChange = plansViewModel::onSubscriberIdentifierChange,
                onPayPlanClick = { plan -> plansViewModel.startPayUCheckout(context, plan) },
                onOpenReceiptLookup = { _ -> openViewBill(currentScreen) },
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
                    setCurrentScreen(AppScreen.BOOKING)
                  },
                  onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.DASHBOARD) },
                  onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.DASHBOARD) },
                  onViewReceiptClick = { openViewBill(AppScreen.DASHBOARD) },
                  onProfileClick = {
                    profileViewModel.bindSession(session)
                    setCurrentScreen(AppScreen.PROFILE)
                  },
                  onLogoutClick = {
                    openViewBillAfterLogin = false
                    activeSession = null
                    receiptViewModel.clearSession()
                    profileViewModel.clearSession()
                    loginViewModel.resetAll()
                    setCurrentScreen(AppScreen.HOME)
                  },
                )
              }
            }

            "LOGIN" -> {
              CustomerLoginScreen(
                uiState = loginUiState,
                onBackClick = {
                  openViewBillAfterLogin = false
                  setCurrentScreen(AppScreen.HOME)
                },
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
                    receiptViewModel.bindSession(session)
                    profileViewModel.bindSession(session)
                    appScope.launch {
                      activityRepository.logActivity(
                        type = ActivityAndServiceRepository.TYPE_OTP_LOGIN,
                        userId = session.customerId.orEmpty(),
                        mobile = if (session.channel != OtpChannel.EMAIL) session.identifier else "",
                        email = if (session.channel == OtpChannel.EMAIL) session.identifier else "",
                        details = "Logged in via ${session.channel.label}",
                        status = "Verified",
                      )
                    }
                    if (openViewBillAfterLogin) {
                      openViewBillAfterLogin = false
                      setPreviousScreen(AppScreen.DASHBOARD)
                      setCurrentScreen(AppScreen.VIEW_BILL)
                    } else {
                      setCurrentScreen(AppScreen.DASHBOARD)
                    }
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
                  onViewReceiptClick = { openViewBill(AppScreen.BOOKING) },
                  onDoneHomeClick = {
                    bookingViewModel.resetForm()
                    setCurrentScreen(AppScreen.HOME)
                  },
                )
              }
            }

            "BOOKING" -> {
              BookingScreen(
                uiState = bookingUiState,
                onBackClick = { setCurrentScreen(AppScreen.HOME) },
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
                onDocumentTypeSelected = bookingViewModel::onDocumentTypeSelected,
                onShowAtInstallationToggle = bookingViewModel::onShowAtInstallationToggle,
                onKycDocumentPicked = { uri -> bookingViewModel.onKycDocumentPicked(context, uri) },
                onClearKycFile = bookingViewModel::onClearKycFile,
                onSyncPartialLead = { bookingViewModel.syncPartialLead(context) },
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
                  setCurrentScreen(AppScreen.BOOKING)
                },
                onCustomerLoginClick = {
                  openViewBillAfterLogin = false
                  loginViewModel.resetAll()
                  setCurrentScreen(AppScreen.LOGIN)
                },
                onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.HOME) },
                onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.HOME) },
                onViewReceiptClick = { openViewBill(AppScreen.HOME) },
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
              runCatching {
                val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl))
                context.startActivity(viewIntent)
              }.onFailure {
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
