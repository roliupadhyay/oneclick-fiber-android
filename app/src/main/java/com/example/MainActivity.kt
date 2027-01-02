package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.auth.SingleDeviceSessionManager
import com.example.auth.VerifiedCustomerSession
import com.example.data.ActivityAndServiceRepository
import com.example.data.BookingRepository
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerLogTracker
import com.example.data.OneClickLinks
import com.example.data.PaymentRecord
import com.example.data.PlansAndPaymentsRepository
import com.example.data.PromoBannerConfig
import com.example.data.SupportRepository
import com.example.data.SupportTicketCreatedResult
import java.util.Locale
import com.example.firebase.FirebaseProvider
import com.example.notifications.NoticeAttachmentDownloader
import com.example.notifications.NotificationHealthWorker
import com.example.notifications.NotificationHelper
import com.example.payment.PaymentGateway
import com.example.payment.PaymentGatewayRepository
import com.example.payment.PaymentGatewaysConfig
import com.example.payment.PayUCheckoutClient
import com.example.payment.PayUReturnHandler
import com.example.payment.PayUReturnPayload
import com.example.payment.RazorpayCheckoutClient
import com.example.payment.ReceiptAlertClient
import com.example.payment.toPaymentRecord
import com.example.receipt.PdfReceiptGenerator
import com.example.ui.auth.CustomerLoginViewModel
import com.example.ui.booking.BookingViewModel
import com.example.ui.components.A4InvoiceViewerModal
import com.example.ui.components.AppBottomTab
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.BilingualNoticeDialog
import com.example.ui.components.CompactPaymentReceiptDialog
import com.example.ui.components.DocumentPreviewModal
import com.example.ui.components.DocumentPreviewPayload
import com.example.ui.components.NoticeCenterSheet
import com.example.ui.components.OneClickBottomNavigationBar
import com.example.ui.dashboard.CustomerDashboardViewModel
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
import com.example.ui.screens.InstallationTrackerScreen
import com.example.ui.screens.InAppPaymentScreen
import com.example.ui.screens.OneClickHomeScreen
import com.example.ui.screens.OoklaSpeedTestScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.screens.RouterHelpAndReferralScreen
import com.example.ui.screens.RouterPasswordChangerScreen
import com.example.ui.screens.SmartCctvScreen
import com.example.ui.screens.SupportTicketScreen
import com.example.ui.screens.UlkaTvHubScreen
import com.example.ui.screens.WifiRadarScreen
import com.example.ui.support.SupportViewModel
import com.example.ui.theme.OneClickFiberTheme
import com.example.ui.tracker.InstallationTrackerViewModel
import com.example.ui.ulkatv.UlkaTvViewModel
import com.example.ui.wifi.WifiRadarViewModel
import com.example.widget.ExpiryWidgetStorage
import com.example.widget.OneClickExpiryWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen {
  HOME,
  PLANS,
  RENEW,
  VIEW_BILL,
  SUPPORT,
  SPEED_TEST,
  ROUTER_PASSWORD,
  TRACKER,
  HELP_REFER,
  WIFI_RADAR,
  SMART_CCTV,
  ULKA_TV,
  DASHBOARD,
  LOGIN,
  PROFILE,
  BOOKING,
  CONFIRM,
}

class MainActivity : ComponentActivity() {
  private var openNoticesOnLaunch = mutableStateOf(false)
  private var openUpdateOnLaunch = mutableStateOf(false)
  private var openRenewOnLaunch = mutableStateOf(false)
  private var pendingPayUReturn = mutableStateOf<PayUReturnPayload?>(null)
  private var pendingReferralCode = mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    try {
      FirebaseProvider.ensureInitialized(applicationContext)
    } catch (t: Throwable) {
      android.util.Log.w("MainActivity", "FirebaseApp init skipped safely: ${t.message}")
    }
    try {
      com.example.firebase.configureAppCheck(this, intent)
    } catch (t: Throwable) {
      android.util.Log.w("MainActivity", "AppCheck init skipped safely: ${t.message}")
    }
    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (t: Throwable) {
      android.util.Log.w("MainActivity", "NotificationChannel init skipped safely: ${t.message}")
    }
    try {
      if (NotificationHelper.shouldOpenNotices(intent)) {
        openNoticesOnLaunch.value = true
      }
      if (NotificationHelper.shouldOpenUpdate(intent)) {
        openUpdateOnLaunch.value = true
      }
      if (OneClickExpiryWidgetProvider.shouldOpenRenew(intent)) {
        openRenewOnLaunch.value = true
      }
      PayUReturnHandler.parseReturnIntent(intent)?.let {
        pendingPayUReturn.value = it
      }
      CustomerAccountSummary.extractReferralCodeFromUri(intent?.data)?.let { code ->
        pendingReferralCode.value = code
      }
    } catch (t: Throwable) {
      android.util.Log.w("MainActivity", "Launch intent parsing skipped safely: ${t.message}")
    }

    try {
      enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      )
    } catch (t: Throwable) {
      android.util.Log.w("MainActivity", "enableEdgeToEdge skipped safely: ${t.message}")
    }
    setContent {
      OneClickFiberTheme {
        val context = LocalContext.current
        val appInstance = application
        val initialSessionBundle = remember {
          val loaded = runCatching { SessionStorage.load(appInstance) }.getOrNull()
          if (loaded == null) {
            null to false
          } else {
            val (withId, wasGenerated) = SingleDeviceSessionManager.ensureSessionWithId(loaded)
            if (wasGenerated) {
              SingleDeviceSessionManager.markRegistrationPending(withId.sessionId)
              runCatching { SessionStorage.save(appInstance, withId) }
            }
            withId to wasGenerated
          }
        }
        var activeSession by remember { mutableStateOf(initialSessionBundle.first) }
        var needsLegacySessionSync by remember { mutableStateOf(initialSessionBundle.second) }

        var navStackSerialized by rememberSaveable {
          mutableStateOf(if (initialSessionBundle.first != null) AppScreen.HOME.name else AppScreen.LOGIN.name)
        }
        var pendingPostLoginScreenName by rememberSaveable { mutableStateOf<String?>(null) }

        val navStack =
          remember(navStackSerialized) {
            navStackSerialized
              .split(',')
              .mapNotNull { token -> AppScreen.entries.firstOrNull { it.name == token } }
              .ifEmpty {
                listOf(if (activeSession != null) AppScreen.HOME else AppScreen.LOGIN)
              }
          }
        val currentScreen = navStack.last()
        val previousScreen =
          if (navStack.size >= 2) navStack[navStack.lastIndex - 1]
          else if (activeSession != null) AppScreen.HOME else AppScreen.LOGIN

        fun setCurrentScreen(screen: AppScreen) {
          if (screen == AppScreen.LOGIN && activeSession == null) {
            navStackSerialized = AppScreen.LOGIN.name
            return
          }
          if (screen == AppScreen.HOME) {
            navStackSerialized = AppScreen.HOME.name
            return
          }
          if (screen == currentScreen) return
          val baseRoot = if (activeSession != null) AppScreen.HOME else AppScreen.LOGIN
          val updated =
            (listOf(baseRoot) + navStack.drop(1).filterNot { it == screen || it == baseRoot }) + screen
          navStackSerialized = updated.joinToString(",") { it.name }
        }

        fun setPreviousScreen(screen: AppScreen) {
          // Backstack records actual history automatically; ensure non-Home caller sits beneath top
          if (screen == AppScreen.HOME || screen == currentScreen) return
          val trimmed = navStack.drop(1).filterNot { it == screen }
          val baseRoot = if (activeSession != null) AppScreen.HOME else AppScreen.LOGIN
          val updated = listOf(baseRoot) + trimmed.dropLastWhile { it == currentScreen } + screen +
            if (currentScreen != baseRoot) listOf(currentScreen) else emptyList()
          navStackSerialized = updated.distinct().joinToString(",") { it.name }
        }

        var didPromptNotificationPermission by rememberSaveable { mutableStateOf(false) }
        val lifecycleOwner = LocalLifecycleOwner.current

        var showBatteryOptDialog by rememberSaveable { mutableStateOf(false) }

        val notificationPermissionLauncher =
          rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
          ) { /* Gracefully continue regardless of grant or deny */ }

        LaunchedEffect(Unit) {
          withContext(Dispatchers.IO) {
            NotificationHealthWorker.schedulePeriodicHealthCheck(appInstance)
            PdfReceiptGenerator.prewarmAssets(appInstance)
          }
          if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
              !didPromptNotificationPermission &&
              ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
              ) != PackageManager.PERMISSION_GRANTED
          ) {
            delay(450L)
            didPromptNotificationPermission = true
            runCatching {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
          }
          delay(1_200L)
          val alreadyPrompted =
            withContext(Dispatchers.IO) {
              val batteryPrefs =
                runCatching {
                  appInstance.getSharedPreferences("oneclick_battery_prefs", Context.MODE_PRIVATE)
                }.getOrNull()
              val prompted =
                runCatching { batteryPrefs?.getBoolean("did_prompt_battery_opt", false) ?: true }
                  .getOrDefault(true)
              if (!prompted && !NotificationHelper.isIgnoringBatteryOptimizations(appInstance)) {
                runCatching {
                  batteryPrefs?.edit()?.putBoolean("did_prompt_battery_opt", true)?.apply()
                }
                false
              } else {
                true
              }
            }
          if (!alreadyPrompted) {
            showBatteryOptDialog = true
          }
        }

        val homeHubViewModel: HomeHubViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { HomeHubViewModel(appInstance) }
              }
          )
        val homeHubState by homeHubViewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(lifecycleOwner) {
          lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            homeHubViewModel.refreshInstallPermissionState()
            homeHubViewModel.refreshUpdateCheckIfStale()
          }
        }

        val shouldOpenNotices by openNoticesOnLaunch
        LaunchedEffect(shouldOpenNotices) {
          if (shouldOpenNotices) {
            openNoticesOnLaunch.value = false
            setCurrentScreen(AppScreen.HOME)
            homeHubViewModel.openNoticeSheet()
          }
        }

        val shouldOpenUpdate by openUpdateOnLaunch
        LaunchedEffect(shouldOpenUpdate, homeHubState.availableUpdate) {
          if (shouldOpenUpdate && homeHubState.availableUpdate != null) {
            openUpdateOnLaunch.value = false
            homeHubViewModel.openUpdateDialog()
          }
        }

        val firestoreDb = remember { FirebaseProvider.firestoreOrNull(context.applicationContext) }
        val firebaseStorage = remember { FirebaseProvider.storageOrNull(context.applicationContext) }
        val customerLogTracker = remember { CustomerLogTracker.getInstance(appInstance) }
        val bookingRepository =
          remember(firestoreDb, firebaseStorage) {
            BookingRepository(db = firestoreDb, storage = firebaseStorage)
          }
        val plansAndPaymentsRepository =
          remember(firestoreDb) { PlansAndPaymentsRepository(firestoreDb) }
        val activityRepository =
          remember(firestoreDb) { ActivityAndServiceRepository(firestoreDb) }
        val supportRepository =
          remember(firestoreDb, activityRepository) {
            SupportRepository(firestoreDb, activityRepository)
          }
        val paymentGatewayRepository =
          remember(firestoreDb) { PaymentGatewayRepository(firestoreDb) }
        val paymentGatewaysConfig by
          paymentGatewayRepository
            .observePaymentGateways()
            .collectAsStateWithLifecycle(initialValue = PaymentGatewaysConfig())
        val appScope = rememberCoroutineScope()
        val noticeDownloadSnackbarHostState = remember { SnackbarHostState() }
        var submittingComplaintCategory by remember { mutableStateOf<String?>(null) }
        var instantTicketResult by remember {
          mutableStateOf<Pair<String, SupportTicketCreatedResult>?>(null)
        }
        var instantTicketError by remember { mutableStateOf<String?>(null) }
        var compactReceiptPayment by remember { mutableStateOf<PaymentRecord?>(null) }

        val bookingViewModel: BookingViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer {
                  BookingViewModel(
                    repository = bookingRepository,
                    activityRepository = activityRepository,
                    logTracker = customerLogTracker,
                    plansAndPaymentsRepository = plansAndPaymentsRepository,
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
                    logTracker = customerLogTracker,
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
                    logTracker = customerLogTracker,
                  )
                }
              }
          )
        val receiptUiState by receiptViewModel.uiState.collectAsStateWithLifecycle()

        val profileViewModel: CustomerProfileViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { CustomerProfileViewModel(activityRepository, customerLogTracker) }
              }
          )
        val profileUiState by profileViewModel.uiState.collectAsStateWithLifecycle()

        val dashboardViewModel: CustomerDashboardViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { CustomerDashboardViewModel(appInstance) }
              }
          )
        val dashboardUiState by dashboardViewModel.uiState.collectAsStateWithLifecycle()

        val supportViewModel: SupportViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { SupportViewModel(supportRepository, customerLogTracker) }
              }
          )
        val supportUiState by supportViewModel.uiState.collectAsStateWithLifecycle()

        val trackerViewModel: InstallationTrackerViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { InstallationTrackerViewModel(bookingRepository, customerLogTracker) }
              }
          )
        val trackerUiState by trackerViewModel.uiState.collectAsStateWithLifecycle()

        val wifiRadarViewModel: WifiRadarViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { WifiRadarViewModel(appInstance) }
              }
          )
        val wifiRadarUiState by wifiRadarViewModel.uiState.collectAsStateWithLifecycle()

        val ulkaTvViewModel: UlkaTvViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { UlkaTvViewModel(appInstance) }
              }
          )
        val ulkaTvUiState by ulkaTvViewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(lifecycleOwner) {
          lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            ulkaTvViewModel.refreshAppInstallStatus(appInstance)
          }
        }

        LaunchedEffect(paymentGatewaysConfig) {
          bookingViewModel.applyGatewayConfig(paymentGatewaysConfig)
          plansViewModel.applyGatewayConfig(paymentGatewaysConfig)
        }

        val incomingReferralCode by pendingReferralCode
        LaunchedEffect(incomingReferralCode) {
          val ref = incomingReferralCode ?: return@LaunchedEffect
          pendingReferralCode.value = null
          bookingViewModel.resetForm(preserveReferralCode = false)
          bookingViewModel.prefillReferralCode(ref)
          setCurrentScreen(AppScreen.BOOKING)
        }

        LaunchedEffect(activeSession) {
          if (activeSession == null) {
            ExpiryWidgetStorage.clearOnLogout(appInstance)
          }
        }

        LaunchedEffect(activeSession, dashboardUiState.summary.userId) {
          val summaryUserId = dashboardUiState.summary.userId.takeIf { it.isNotBlank() }
          homeHubViewModel.bindCustomerIdentity(
            session = activeSession,
            summaryUserId = summaryUserId,
          )
          val resolvedUserId =
            summaryUserId
              ?: activeSession?.customerId?.takeIf { it.isNotBlank() }
              ?: activeSession?.identifier
          FirebaseProvider.syncCustomerTopics(
            context = appInstance,
            userId = resolvedUserId,
          )
        }

        LaunchedEffect(activeSession) {
          receiptViewModel.bindSession(activeSession)
          profileViewModel.bindSession(activeSession)
          dashboardViewModel.bindSession(activeSession)
          supportViewModel.bindSession(
            session = activeSession,
            prefillName = dashboardUiState.summary.customerName,
          )
        }

        LaunchedEffect(activeSession, dashboardUiState.summary.customerDocId, dashboardUiState.summary.userId) {
          val authUid = runCatching { FirebaseProvider.authOrNull(appInstance)?.currentUser?.uid }.getOrNull()
          val uid =
            authUid?.takeIf { it.isNotBlank() }
              ?: dashboardUiState.summary.customerDocId.takeIf { it.isNotBlank() }
              ?: dashboardUiState.summary.userId.takeIf { it.isNotBlank() }
              ?: activeSession?.customerId
          ulkaTvViewModel.bindCustomer(if (activeSession != null) uid else null)
        }

        LaunchedEffect(dashboardUiState.summary.customerName, activeSession) {
          val session = activeSession
          val name = dashboardUiState.summary.customerName
          if (session != null && name.isNotBlank()) {
            supportViewModel.bindSession(session = session, prefillName = name)
          }
        }

        LaunchedEffect(activeSession, dashboardUiState.summary) {
          val session = activeSession
          val summary = dashboardUiState.summary
          if (session == null) {
            customerLogTracker.clearAuthenticatedIdentity()
          } else {
            val resolvedUserId =
              summary.userId.ifBlank { session.customerId.orEmpty() }.ifBlank { session.identifier }
            val resolvedMobile =
              summary.mobile.ifBlank {
                if (session.channel != OtpChannel.EMAIL) session.identifier else ""
              }
            customerLogTracker.updateIdentity(
              userId = resolvedUserId,
              customerName = summary.customerName,
              mobile = resolvedMobile,
            )
            if (summary.activePlanName.isNotBlank()) {
              customerLogTracker.updateSelectedPlan(summary.activePlanName)
            }
          }
        }

        val loginViewModel: CustomerLoginViewModel =
          viewModel(
            factory =
              viewModelFactory {
                initializer { CustomerLoginViewModel(appInstance, customerLogTracker) }
              }
          )
        val loginUiState by loginViewModel.uiState.collectAsStateWithLifecycle()

        fun performFullLogout(
          departingSession: VerifiedCustomerSession?,
          clearRemoteFirestoreSession: Boolean,
        ) {
          val oldSummaryUserId = dashboardUiState.summary.userId.takeIf { it.isNotBlank() }
          val oldUserId =
            oldSummaryUserId
              ?: departingSession?.customerId?.takeIf { it.isNotBlank() }
          val oldIdentifier = departingSession?.identifier?.takeIf { it.isNotBlank() }

          pendingPostLoginScreenName = null
          compactReceiptPayment = null
          instantTicketResult = null
          instantTicketError = null
          activeSession = null
          needsLegacySessionSync = false

          // 1. Synchronously wipe private device-local session storage & widget cache
          runCatching { SessionStorage.clear(appInstance) }
          ExpiryWidgetStorage.clearOnLogout(appInstance)
          customerLogTracker.clearAuthenticatedIdentity()
          com.example.auth.OtpAuthClient.clearPendingState()

          // 2. Immediately unsubscribe from previous customer_{oldUserId} FCM topic,
          // delete the active FCM token, and wipe local cached user/KYC/receipt/CCTV files.
          FirebaseProvider.unsubscribeCustomerTopic(
            context = appInstance,
            previousUserId = oldUserId,
            previousIdentifier = oldIdentifier,
          )
          FirebaseProvider.deleteActiveFcmToken(appInstance)
          FirebaseProvider.clearLocalAccountCaches(appInstance)

          // 3. Sign out of Firebase Auth if signed in via Phone Auth
          runCatching { FirebaseProvider.authOrNull(appInstance)?.signOut() }

          // 4. Clear ALL ViewModel state so zero previous customer data can leak
          receiptViewModel.clearSession()
          profileViewModel.clearSession()
          dashboardViewModel.clearSession()
          supportViewModel.clearSession()
          trackerViewModel.clearSession()
          plansViewModel.clearSession()
          bookingViewModel.resetForm(preserveReferralCode = false)
          homeHubViewModel.clearSession()
          ulkaTvViewModel.clearSession()
          loginViewModel.resetAll()

          // 5. Clear remote single-device session lock if this device still owns it
          if (clearRemoteFirestoreSession && departingSession != null) {
            appScope.launch {
              SingleDeviceSessionManager.clearSessionInFirestoreIfMatching(
                firestore = firestoreDb,
                session = departingSession,
              )
            }
          }

          // 6. Reset navigation strictly to clean Login screen (no backstack to previous account)
          navStackSerialized = AppScreen.LOGIN.name
        }

        // Single-device session protection: sync upgraded legacy sessionId once,
        // and immediately log out this phone if another device signs into the same account.
        val otherDeviceLogoutMessage = stringResource(id = R.string.session_logged_out_other_device)
        LaunchedEffect(activeSession, firestoreDb) {
          val session = activeSession ?: return@LaunchedEffect
          val db = firestoreDb ?: return@LaunchedEffect
          val (sessionWithId, wasGenerated) = SingleDeviceSessionManager.ensureSessionWithId(session)
          if (wasGenerated) {
            SingleDeviceSessionManager.markRegistrationPending(sessionWithId.sessionId)
            runCatching { SessionStorage.save(appInstance, sessionWithId) }
            activeSession = sessionWithId
            return@LaunchedEffect
          }
          if (needsLegacySessionSync) {
            needsLegacySessionSync = false
            SingleDeviceSessionManager.registerSessionInFirestore(
              firestore = db,
              session = sessionWithId,
              onlyIfRemoteBlankOrMatching = true,
            )
          }
          SingleDeviceSessionManager.observeRemoteSessionConflict(db, sessionWithId).collect { isConflict ->
            if (isConflict && activeSession?.sessionId == sessionWithId.sessionId) {
              performFullLogout(
                departingSession = sessionWithId,
                clearRemoteFirestoreSession = false,
              )
              appScope.launch {
                noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                noticeDownloadSnackbarHostState.showSnackbar(
                  message = otherDeviceLogoutMessage,
                  duration = SnackbarDuration.Long,
                )
              }
            }
          }
        }

        fun navigateBack() {
          if (navStack.size > 1) {
            val popped = navStack.last()
            val updated = navStack.dropLast(1)
            navStackSerialized = updated.joinToString(",") { it.name }
            if (popped == AppScreen.CONFIRM) {
              bookingViewModel.resetForm()
            }
            val nextTop = updated.last()
            if (popped == AppScreen.RENEW && nextTop == AppScreen.PLANS) {
              plansViewModel.switchToBrowsePlans()
            }
          } else {
            navStackSerialized = AppScreen.HOME.name
          }
        }

        fun closeBookingConfirmation() {
          bookingViewModel.resetForm()
          val cleaned =
            navStack.filterNot { it == AppScreen.BOOKING || it == AppScreen.CONFIRM }
              .ifEmpty { listOf(AppScreen.HOME) }
          navStackSerialized = cleaned.joinToString(",") { it.name }
        }

        fun openPlans(
          isRenewal: Boolean,
          from: AppScreen,
          prefillOverride: String? = null,
          preselectDays: Int? = null,
          preselectSpeedMbps: Int? = null,
          preselectPlanId: String? = null,
          initialTab: Int = 0,
        ) {
          val identifier =
            prefillOverride?.takeIf { it.isNotBlank() }
              ?: dashboardUiState.summary.userId.ifBlank { activeSession?.identifier.orEmpty() }
          plansViewModel.configureMode(
            isRenewal = isRenewal,
            prefillIdentifier = identifier,
            preselectDays = preselectDays,
            preselectSpeedMbps = preselectSpeedMbps,
            preselectPlanId = preselectPlanId,
            initialTab = initialTab,
          )
          setCurrentScreen(if (isRenewal) AppScreen.RENEW else AppScreen.PLANS)
        }

        val payUReturnPayload by pendingPayUReturn
        LaunchedEffect(payUReturnPayload) {
          val rawPayload = payUReturnPayload ?: return@LaunchedEffect
          pendingPayUReturn.value = null
          val isRazorpayReturn =
            rawPayload.razorpaySignature.isNotBlank() ||
              rawPayload.razorpayPaymentId.isNotBlank()
          var isServerVerified = false
          val verifiedPayload =
            if (isRazorpayReturn) {
              noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
              noticeDownloadSnackbarHostState.showSnackbar("Verifying Razorpay payment securely…")
              val verifyResult =
                RazorpayCheckoutClient.verifyPaymentSignature(
                  verifyEndpoint =
                    bookingUiState.gatewayConfig.razorpayVerifyEndpoint
                      ?: RazorpayCheckoutClient.DEFAULT_VERIFY_ENDPOINT,
                  payload = rawPayload,
                )
              val verified = verifyResult.getOrNull()
              if (verified == null) {
                val err =
                  verifyResult.exceptionOrNull()?.localizedMessage
                    ?: "Razorpay payment signature could not be verified."
                noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                noticeDownloadSnackbarHostState.showSnackbar("Payment not verified: $err")
                return@LaunchedEffect
              }
              isServerVerified = verified.verified
              rawPayload.copy(
                utr = verified.utr,
                razorpayPaymentId = verified.paymentId,
                razorpayOrderId = verified.orderId,
                paymentMode = verified.paymentMethod,
                status = verified.status,
                invoiceNo = verified.invoiceNo ?: rawPayload.invoiceNo,
                trackId = verified.trackId ?: rawPayload.trackId,
              )
            } else {
              if (PlansAndPaymentsRepository.hasVerifiedGatewayProof(rawPayload)) {
                noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                noticeDownloadSnackbarHostState.showSnackbar("Verifying PayU payment securely…")
                isServerVerified =
                  PayUCheckoutClient.verifyPaymentWithServer(rawPayload).getOrDefault(false)
              }
              rawPayload
            }
          val savedPayment =
            plansAndPaymentsRepository.upsertVerifiedPayUReturnPayment(
              payload = verifiedPayload,
              fallbackSession = activeSession,
              serverVerified = isServerVerified,
            )
          if (!isServerVerified || !PlansAndPaymentsRepository.hasVerifiedGatewayProof(verifiedPayload) || savedPayment.isPendingStatus) {
            customerLogTracker.logAction(
              intent = "Payment ${savedPayment.displayStatusLabel} (${savedPayment.displayTrackId})",
              screenName = "Checkout Return",
              typedText = savedPayment.displayInvoiceNo,
              selectedPlan = savedPayment.planName.ifBlank { null },
              userIdOverride = savedPayment.userId.ifBlank { null },
              customerNameOverride = savedPayment.customerName.ifBlank { null },
              mobileOverride = savedPayment.mobile.ifBlank { null },
              trackIdOverride = savedPayment.displayTrackId,
              isTestPaymentOverride = savedPayment.isStrictTestTransaction,
            )
            noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
            noticeDownloadSnackbarHostState.showSnackbar(
              when (savedPayment.displayStatusLabel) {
                "FAILED" -> "Payment Failed — not marked Paid."
                "PENDING VERIFICATION" ->
                  "Payment received — awaiting server verification. Your invoice will update once confirmed."
                else -> "Payment Not Processed — cancelled before completion."
              }
            )
            return@LaunchedEffect
          }
          if (activeSession != null) {
            setPreviousScreen(currentScreen)
            setCurrentScreen(AppScreen.VIEW_BILL)
          }
          receiptViewModel.recordVerifiedPayment(savedPayment)
          compactReceiptPayment = savedPayment
          customerLogTracker.logAction(
            intent = "Payment Completed (${savedPayment.displayTrackId})",
            screenName = "Checkout Return",
            typedText = savedPayment.displayInvoiceNo,
            selectedPlan = savedPayment.planName.ifBlank { null },
            userIdOverride = savedPayment.userId.ifBlank { null },
            customerNameOverride = savedPayment.customerName.ifBlank { null },
            mobileOverride = savedPayment.mobile.ifBlank { null },
            trackIdOverride = savedPayment.displayTrackId,
            isTestPaymentOverride = savedPayment.isStrictTestTransaction,
          )
          appScope.launch { ReceiptAlertClient.sendReceiptAlert(savedPayment) }
        }

        val shouldOpenRenew by openRenewOnLaunch
        LaunchedEffect(shouldOpenRenew) {
          if (shouldOpenRenew) {
            openRenewOnLaunch.value = false
            openPlans(
              isRenewal = true,
              from = if (activeSession != null) AppScreen.DASHBOARD else AppScreen.HOME,
            )
          }
        }

        var billsSubTab by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        var previewNoticeAttachment by remember { mutableStateOf<DocumentPreviewPayload?>(null) }

        fun openViewBill(from: AppScreen, subTab: Int = 0) {
          billsSubTab = subTab
          pendingPostLoginScreenName = null
          setPreviousScreen(from)
          val session = activeSession
          if (session != null) {
            receiptViewModel.resetFeedback()
            receiptViewModel.bindSession(session)
          } else {
            receiptViewModel.resetFeedback()
          }
          if (subTab == 1) {
            trackerViewModel.trackForSessionOrPrefill(
              session = session,
              prefillQuery = bookingUiState.confirmation?.mobile,
            )
          }
          setCurrentScreen(AppScreen.VIEW_BILL)
        }

        fun openSupport(from: AppScreen) {
          pendingPostLoginScreenName = null
          setPreviousScreen(from)
          val session = activeSession
          if (session != null) {
            supportViewModel.bindSession(session, dashboardUiState.summary.customerName)
          }
          setCurrentScreen(AppScreen.SUPPORT)
        }

        fun submitInstantComplaint(category: String, priority: String, description: String) {
          if (submittingComplaintCategory != null) return
          submittingComplaintCategory = category
          val session = activeSession
          val summary = dashboardUiState.summary
          customerLogTracker.logAction(
            intent = "1-Tap Instant Complaint ($category)",
            screenName = "Complaint",
            typedText = description,
          )
          appScope.launch {
            supportRepository
              .createInstantComplaintTicket(
                session = session,
                customerName = summary.customerName,
                userId = summary.userId.ifBlank { session?.customerId.orEmpty() },
                mobile =
                  summary.mobile.ifBlank {
                    if (session != null && session.channel != OtpChannel.EMAIL) {
                      session.identifier
                    } else {
                      ""
                    }
                  },
                email =
                  summary.email.ifBlank {
                    if (session?.channel == OtpChannel.EMAIL) session.identifier
                    else ""
                  },
                category = category,
                description = description,
                priority = priority,
              )
              .onSuccess { created ->
                submittingComplaintCategory = null
                instantTicketResult = category to created
                NotificationHelper.showHighPriorityAlert(
                  context = appInstance,
                  title = "Ticket Raised: ${created.trackId}",
                  body =
                    "$category • Safe Closure OTP: ${created.completionOtp} • Alert sent to OneClickAdmin_Sync.",
                  notificationKey = "instant_ticket_${created.trackId}",
                  wakeScreen = false,
                )
                android.widget.Toast.makeText(
                  context,
                  "Ticket ${created.trackId} raised! Safe OTP: ${created.completionOtp}",
                  android.widget.Toast.LENGTH_LONG,
                ).show()
              }
              .onFailure { error ->
                submittingComplaintCategory = null
                val msg =
                  error.localizedMessage
                    ?: "Could not submit complaint ticket right now. Please try again."
                instantTicketError = msg
                android.widget.Toast.makeText(
                  context,
                  msg,
                  android.widget.Toast.LENGTH_LONG,
                ).show()
              }
          }
        }

        fun openTracker(from: AppScreen, prefill: String? = null) {
          billsSubTab = 1
          setPreviousScreen(from)
          trackerViewModel.trackForSessionOrPrefill(
            session = activeSession,
            prefillQuery = prefill ?: bookingUiState.confirmation?.mobile,
          )
          setCurrentScreen(AppScreen.VIEW_BILL)
        }

        fun openHelpAndRefer(from: AppScreen) {
          setPreviousScreen(from)
          setCurrentScreen(AppScreen.HELP_REFER)
        }

        val targetKey =
          when {
            currentScreen == AppScreen.VIEW_BILL -> "VIEW_BILL"
            currentScreen == AppScreen.SUPPORT -> "SUPPORT"
            currentScreen == AppScreen.SPEED_TEST -> "SPEED_TEST"
            currentScreen == AppScreen.ROUTER_PASSWORD -> "ROUTER_PASSWORD"
            currentScreen == AppScreen.PROFILE && activeSession != null -> "PROFILE"
            currentScreen == AppScreen.PROFILE && activeSession == null -> "LOGIN"
            currentScreen == AppScreen.TRACKER -> "TRACKER"
            currentScreen == AppScreen.HELP_REFER -> "HELP_REFER"
            currentScreen == AppScreen.WIFI_RADAR -> "WIFI_RADAR"
            currentScreen == AppScreen.SMART_CCTV -> "SMART_CCTV"
            currentScreen == AppScreen.ULKA_TV -> "ULKA_TV"
            currentScreen == AppScreen.PLANS || currentScreen == AppScreen.RENEW -> "PLANS"
            currentScreen == AppScreen.DASHBOARD && activeSession != null -> "DASHBOARD"
            currentScreen == AppScreen.LOGIN -> "LOGIN"
            (currentScreen == AppScreen.BOOKING || currentScreen == AppScreen.CONFIRM) &&
              bookingUiState.confirmation != null -> "CONFIRM"
            currentScreen == AppScreen.BOOKING -> "BOOKING"
            else -> "HOME"
          }

        val currentTab = when (currentScreen) {
          AppScreen.PLANS, AppScreen.RENEW -> AppBottomTab.PLANS
          AppScreen.ULKA_TV -> AppBottomTab.LIVE_TV
          AppScreen.VIEW_BILL, AppScreen.TRACKER -> AppBottomTab.BILLS
          AppScreen.SUPPORT, AppScreen.SPEED_TEST, AppScreen.ROUTER_PASSWORD -> AppBottomTab.SUPPORT
          AppScreen.DASHBOARD, AppScreen.LOGIN, AppScreen.PROFILE -> AppBottomTab.ACCOUNT
          else -> AppBottomTab.HOME
        }

        LaunchedEffect(targetKey, plansUiState.selectedTab, plansUiState.isRenewalMode) {
          when (targetKey) {
            "HOME" -> customerLogTracker.logScreenView("Home", "Viewing Home")
            "PLANS" -> {
              when {
                plansUiState.selectedTab == 1 ->
                  customerLogTracker.logScreenView("IPTV & OTT", "Viewing IPTV & OTT")
                plansUiState.isRenewalMode ->
                  customerLogTracker.logScreenView("Renew Plan", "Viewing Renew Plan")
                else ->
                  customerLogTracker.logScreenView("Only Internet", "Viewing Only Internet Plans")
              }
            }
            "BOOKING" ->
              customerLogTracker.logScreenView(
                screenName = "Book @ ₹300/-",
                intent = "Viewing Book @ ₹300/-",
                selectedPlan = "New Fiber Connection @ ₹300/-",
              )
            "VIEW_BILL" -> customerLogTracker.logScreenView("View Bill", "Viewing View Bill")
            "WIFI_RADAR" -> customerLogTracker.logScreenView("Wi-Fi Radar", "Viewing Wi-Fi Radar")
            "SMART_CCTV" -> customerLogTracker.logScreenView("Smart CCTV & DVR", "Viewing Smart CCTV Live Wall")
            "ULKA_TV" -> customerLogTracker.logScreenView("ULKA TV Hub", "Viewing ULKA TV & Live Channels Hub")
            "SPEED_TEST" -> customerLogTracker.logScreenView("Ookla Speed Test", "Running Ookla Speed Test")
            "ROUTER_PASSWORD" ->
              customerLogTracker.logScreenView("Wi-Fi Password Changer", "Opening Router Admin Page")
            "SUPPORT" -> customerLogTracker.logScreenView("Complaint", "Viewing Complaint")
            "TRACKER" -> customerLogTracker.logScreenView("Track Connection", "Viewing Track Booking")
            "LOGIN" -> customerLogTracker.logScreenView("Customer Login", "Viewing Customer Login")
            "DASHBOARD" -> customerLogTracker.logScreenView("Dashboard", "Viewing Customer Dashboard")
            "PROFILE" -> customerLogTracker.logScreenView("Customer Profile", "Viewing Customer Profile")
            "HELP_REFER" -> customerLogTracker.logScreenView("Refer & Help", "Viewing Refer & Help")
            "CONFIRM" ->
              customerLogTracker.logScreenView(
                screenName = "Booking Confirmation",
                intent = "Viewing Booking Confirmation",
                selectedPlan = "New Fiber Connection @ ₹300/-",
              )
          }
        }

        androidx.compose.material3.Scaffold(
          snackbarHost = {
            val isPopupShowing =
              homeHubState.activePopupNotice != null &&
                !(plansUiState.inAppCheckoutSession != null ||
                  bookingUiState.inAppCheckoutSession != null) &&
                !(homeHubState.isUpdateDialogVisible && homeHubState.availableUpdate != null)
            if (!isPopupShowing) {
              SnackbarHost(hostState = noticeDownloadSnackbarHostState) { data ->
                Snackbar(
                  snackbarData = data,
                  containerColor = MaterialTheme.colorScheme.inverseSurface,
                  contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                  shape = MaterialTheme.shapes.medium,
                )
              }
            }
          },
          bottomBar = {
            OneClickBottomNavigationBar(
              currentTab = currentTab,
              onTabSelected = { tab ->
                when (tab) {
                  AppBottomTab.HOME -> setCurrentScreen(AppScreen.HOME)
                  AppBottomTab.PLANS -> openPlans(isRenewal = false, from = currentScreen)
                  AppBottomTab.LIVE_TV -> {
                    setPreviousScreen(currentScreen)
                    setCurrentScreen(AppScreen.ULKA_TV)
                  }
                  AppBottomTab.BILLS -> openViewBill(currentScreen, subTab = 0)
                  AppBottomTab.SUPPORT -> openSupport(currentScreen)
                  AppBottomTab.ACCOUNT -> {
                    if (activeSession != null) setCurrentScreen(AppScreen.DASHBOARD)
                    else {
                      loginViewModel.resetAll()
                      setCurrentScreen(AppScreen.LOGIN)
                    }
                  }
                }
              }
            )
          }
        ) { innerPadding ->
          Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            val activeInAppSession = plansUiState.inAppCheckoutSession ?: bookingUiState.inAppCheckoutSession
            if (activeInAppSession != null) {
              InAppPaymentScreen(
                gatewayTitle = activeInAppSession.title,
                amount = activeInAppSession.amount,
                htmlFormContent = activeInAppSession.htmlContent,
                checkoutUrl = activeInAppSession.checkoutUrl,
                baseUrl = activeInAppSession.baseUrl,
                onSuccess = { callbackUrl ->
                  plansViewModel.clearInAppCheckoutSession()
                  bookingViewModel.clearInAppCheckoutSession()
                  val rawParsedPayload = PayUReturnHandler.parseReturnUrl(callbackUrl)
                  val isRazorpaySession =
                    activeInAppSession.gateway == PaymentGateway.RAZORPAY ||
                      rawParsedPayload?.razorpaySignature?.isNotBlank() == true ||
                      rawParsedPayload?.razorpayPaymentId?.isNotBlank() == true

                  fun handleUnverifiedAsNotProcessed(reason: String, isFailure: Boolean = false) {
                    if (isFailure) {
                      if (activeInAppSession.isBooking) {
                        bookingViewModel.handleCheckoutFailed(activeInAppSession, reason)
                      } else {
                        plansViewModel.handleCheckoutFailed(activeInAppSession, reason)
                      }
                    } else {
                      if (activeInAppSession.isBooking) {
                        bookingViewModel.handleCheckoutCancelled(activeInAppSession, reason)
                      } else {
                        plansViewModel.handleCheckoutCancelled(activeInAppSession, reason)
                      }
                    }
                    val rec = activeInAppSession.paymentRecord
                    customerLogTracker.logAction(
                      intent = "Payment ${if (isFailure) "Failed" else "Not Processed"} (${rec?.displayTrackId.orEmpty()})",
                      screenName = "InApp Checkout",
                      typedText = reason,
                      selectedPlan = rec?.planName?.ifBlank { null },
                      userIdOverride = rec?.userId?.ifBlank { null },
                      customerNameOverride = rec?.customerName?.ifBlank { null },
                      mobileOverride = rec?.mobile?.ifBlank { null },
                      trackIdOverride = rec?.displayTrackId,
                      isTestPaymentOverride = rec?.isStrictTestTransaction,
                    )
                  }

                  appScope.launch {
                    val parsedPayload: PayUReturnPayload? =
                      if (isRazorpaySession) {
                        val rzpPayload = rawParsedPayload
                        if (rzpPayload == null) {
                          handleUnverifiedAsNotProcessed("Missing Razorpay payment details")
                          noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                          noticeDownloadSnackbarHostState.showSnackbar("Payment Not Processed: missing Razorpay payment details.")
                          return@launch
                        }
                        noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                        noticeDownloadSnackbarHostState.showSnackbar("Verifying Razorpay payment securely…")
                        val verifyResult =
                          RazorpayCheckoutClient.verifyPaymentSignature(
                            verifyEndpoint =
                              activeInAppSession.razorpayVerifyEndpoint
                                ?: RazorpayCheckoutClient.DEFAULT_VERIFY_ENDPOINT,
                            payload = rzpPayload,
                            fallbackOrderId = activeInAppSession.razorpayOrderId,
                          )
                        val verified = verifyResult.getOrNull()
                        if (verified == null) {
                          val errMsg =
                            verifyResult.exceptionOrNull()?.localizedMessage
                              ?: "Signature verification failed."
                          handleUnverifiedAsNotProcessed("Razorpay verification failed: $errMsg", isFailure = true)
                          noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                          noticeDownloadSnackbarHostState.showSnackbar("Payment not verified: $errMsg")
                          return@launch
                        }
                        rzpPayload.copy(
                          utr = verified.utr,
                          razorpayPaymentId = verified.paymentId,
                          razorpayOrderId = verified.orderId,
                          paymentMode = verified.paymentMethod,
                          status = verified.status,
                          invoiceNo = verified.invoiceNo ?: rzpPayload.invoiceNo,
                          trackId = verified.trackId ?: rzpPayload.trackId,
                        )
                      } else {
                        rawParsedPayload
                      }

                    if (!PlansAndPaymentsRepository.hasVerifiedGatewayProof(parsedPayload)) {
                      val isExplicitFail = parsedPayload?.status?.uppercase(Locale.US)?.contains("FAIL") == true
                      handleUnverifiedAsNotProcessed(
                        reason = if (isExplicitFail) "Gateway payment failed" else "Payment cancelled / no verified gateway UTR",
                        isFailure = isExplicitFail,
                      )
                      noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                      noticeDownloadSnackbarHostState.showSnackbar(
                        if (isExplicitFail) "Payment Failed — please try again."
                        else "Payment Not Processed — cancelled before completion."
                      )
                      return@launch
                    }

                    val confirmedPayload = parsedPayload!!
                    if (activeInAppSession.isBooking) {
                      val savedRecord =
                        plansAndPaymentsRepository.upsertVerifiedPayUReturnPayment(
                          payload = confirmedPayload,
                          fallbackSession = activeSession,
                        )
                      val verifiedRecord =
                        bookingViewModel.markConfirmationPaid(
                          payload = confirmedPayload,
                          fallbackRecord = savedRecord,
                        )
                      if (verifiedRecord != null && !verifiedRecord.isPendingStatus) {
                        receiptViewModel.recordVerifiedPayment(verifiedRecord)
                        compactReceiptPayment = verifiedRecord
                        customerLogTracker.logAction(
                          intent = "Booking Payment Completed (${verifiedRecord.displayTrackId})",
                          screenName = "InApp Checkout",
                          typedText = verifiedRecord.displayInvoiceNo,
                          selectedPlan = verifiedRecord.planName.ifBlank { null },
                          userIdOverride = verifiedRecord.userId.ifBlank { null },
                          customerNameOverride = verifiedRecord.customerName.ifBlank { null },
                          mobileOverride = verifiedRecord.mobile.ifBlank { null },
                          trackIdOverride = verifiedRecord.displayTrackId,
                          isTestPaymentOverride = verifiedRecord.isStrictTestTransaction,
                        )
                        launch { ReceiptAlertClient.sendReceiptAlert(verifiedRecord) }
                        NotificationHelper.showHighPriorityAlert(
                          context = appInstance,
                          title = "Payment Received: ${verifiedRecord.displayTrackId}",
                          body = "${verifiedRecord.displayAmountFormatted} verified • Invoice ${verifiedRecord.displayInvoiceNo} generated • UTR: ${verifiedRecord.displayUtr}",
                          notificationKey = "payment_${verifiedRecord.id}",
                          wakeScreen = true,
                        )
                      }
                      setCurrentScreen(AppScreen.CONFIRM)
                    } else {
                      val verifiedRecord =
                        plansAndPaymentsRepository.upsertVerifiedPayUReturnPayment(
                          payload = confirmedPayload,
                          fallbackSession = activeSession,
                        )
                      if (!verifiedRecord.isPendingStatus) {
                        plansViewModel.markRenewalPaid(verifiedRecord)
                        openViewBill(AppScreen.RENEW)
                        receiptViewModel.recordVerifiedPayment(verifiedRecord)
                        compactReceiptPayment = verifiedRecord
                        customerLogTracker.logAction(
                          intent = "Renewal Payment Completed (${verifiedRecord.displayTrackId})",
                          screenName = "InApp Checkout",
                          typedText = verifiedRecord.displayInvoiceNo,
                          selectedPlan = verifiedRecord.planName.ifBlank { null },
                          userIdOverride = verifiedRecord.userId.ifBlank { null },
                          customerNameOverride = verifiedRecord.customerName.ifBlank { null },
                          mobileOverride = verifiedRecord.mobile.ifBlank { null },
                          trackIdOverride = verifiedRecord.displayTrackId,
                          isTestPaymentOverride = verifiedRecord.isStrictTestTransaction,
                        )
                        launch { ReceiptAlertClient.sendReceiptAlert(verifiedRecord) }
                        NotificationHelper.showHighPriorityAlert(
                          context = appInstance,
                          title = "Payment Received: ${verifiedRecord.displayTrackId}",
                          body = "${verifiedRecord.displayAmountFormatted} verified • Invoice ${verifiedRecord.displayInvoiceNo} generated • UTR: ${verifiedRecord.displayUtr}",
                          notificationKey = "payment_${verifiedRecord.id}",
                          wakeScreen = true,
                        )
                      }
                    }
                  }
                },
                onFailure = { failureUrl ->
                  val lowerUrl = failureUrl.lowercase(Locale.US)
                  val isCancelUrl =
                    lowerUrl.contains("cancel") ||
                      lowerUrl.contains("not_process") ||
                      lowerUrl.contains("abort")
                  if (isCancelUrl) {
                    if (activeInAppSession.isBooking) {
                      bookingViewModel.handleCheckoutCancelled(activeInAppSession)
                    } else {
                      plansViewModel.handleCheckoutCancelled(activeInAppSession)
                    }
                  } else {
                    if (activeInAppSession.isBooking) {
                      bookingViewModel.handleCheckoutFailed(activeInAppSession, "Gateway payment failed")
                    } else {
                      plansViewModel.handleCheckoutFailed(activeInAppSession, "Gateway payment failed")
                    }
                  }
                  val rec = activeInAppSession.paymentRecord
                  customerLogTracker.logAction(
                    intent = if (isCancelUrl) "Payment Not Processed (${rec?.displayTrackId.orEmpty()})" else "Payment Failed (${rec?.displayTrackId.orEmpty()})",
                    screenName = "InApp Checkout",
                    typedText = failureUrl.take(180),
                    selectedPlan = rec?.planName?.ifBlank { null },
                    userIdOverride = rec?.userId?.ifBlank { null },
                    customerNameOverride = rec?.customerName?.ifBlank { null },
                    mobileOverride = rec?.mobile?.ifBlank { null },
                    trackIdOverride = rec?.displayTrackId,
                    isTestPaymentOverride = rec?.isStrictTestTransaction,
                  )
                  appScope.launch {
                    noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                    noticeDownloadSnackbarHostState.showSnackbar(
                      if (isCancelUrl) "Payment Not Processed — cancelled before completion."
                      else "Payment was not completed. Please try again."
                    )
                  }
                },
                onCancel = {
                  if (activeInAppSession.isBooking) {
                    bookingViewModel.handleCheckoutCancelled(activeInAppSession)
                  } else {
                    plansViewModel.handleCheckoutCancelled(activeInAppSession)
                  }
                  val rec = activeInAppSession.paymentRecord
                  customerLogTracker.logAction(
                    intent = "Payment Not Processed (${rec?.displayTrackId.orEmpty()})",
                    screenName = "InApp Checkout",
                    typedText = "User pressed Back / exited before payment",
                    selectedPlan = rec?.planName?.ifBlank { null },
                    userIdOverride = rec?.userId?.ifBlank { null },
                    customerNameOverride = rec?.customerName?.ifBlank { null },
                    mobileOverride = rec?.mobile?.ifBlank { null },
                    trackIdOverride = rec?.displayTrackId,
                    isTestPaymentOverride = rec?.isStrictTestTransaction,
                  )
                  appScope.launch {
                    noticeDownloadSnackbarHostState.currentSnackbarData?.dismiss()
                    noticeDownloadSnackbarHostState.showSnackbar("Payment Not Processed — cancelled before completion.")
                  }
                },
              )
            } else {
              AnimatedContent(
                targetState = targetKey,
                transitionSpec = { fadeIn(tween(110)) togetherWith fadeOut(tween(80)) },
                label = "app_screen_transition",
              ) { target ->
              when (target) {
                "SUPPORT" -> {
                  SupportTicketScreen(
                    uiState = supportUiState,
                    onBackClick = ::navigateBack,
                    onCategorySelected = supportViewModel::selectCategory,
                    onNameChange = supportViewModel::onNameChange,
                    onMobileChange = supportViewModel::onMobileChange,
                    onDescriptionChange = supportViewModel::onDescriptionChange,
                    onSubmitClick = supportViewModel::submitTicket,
                    submittingComplaintCategory = submittingComplaintCategory,
                    onInstantComplaintClick = ::submitInstantComplaint,
                    onOpenSpeedTestClick = {
                      setPreviousScreen(AppScreen.SUPPORT)
                      setCurrentScreen(AppScreen.SPEED_TEST)
                    },
                    onOpenRouterPasswordClick = {
                      setPreviousScreen(AppScreen.SUPPORT)
                      setCurrentScreen(AppScreen.ROUTER_PASSWORD)
                    },
                  )
                }

                "SPEED_TEST" -> {
                  OoklaSpeedTestScreen(
                    onBackClick = ::navigateBack,
                  )
                }

                "ROUTER_PASSWORD" -> {
                  RouterPasswordChangerScreen(
                    onBackClick = ::navigateBack,
                  )
                }

                "WIFI_RADAR" -> {
                  val summary = dashboardUiState.summary
                  val session = activeSession
                  val resolvedUserId =
                    summary.userId.ifBlank { session?.customerId.orEmpty() }.trim()
                  val resolvedCustomerName = summary.customerName.trim()
                  val resolvedMobile =
                    summary.mobile
                      .ifBlank {
                        if (session != null && session.channel != OtpChannel.EMAIL) {
                          session.identifier
                        } else {
                          ""
                        }
                      }
                      .trim()
                  WifiRadarScreen(
                    uiState = wifiRadarUiState,
                    customerUserId = resolvedUserId,
                    customerName = resolvedCustomerName,
                    customerMobile = resolvedMobile,
                    onStartMonitoring = wifiRadarViewModel::startMonitoring,
                    onStopMonitoring = wifiRadarViewModel::stopMonitoring,
                    onRefreshNow = wifiRadarViewModel::refreshImmediately,
                    onScanRoomClick = wifiRadarViewModel::scanRoom,
                    onClearRoomScansClick = wifiRadarViewModel::clearRoomScans,
                    onRequestMeshExtenderClick = wifiRadarViewModel::requestMeshExtenderInstallation,
                    onBackClick = ::navigateBack,
                  )
                }

                "SMART_CCTV" -> {
                  SmartCctvScreen(
                    cameras = dashboardUiState.cctvCameras,
                    forwardCommands = dashboardUiState.cameraForwardCommands,
                    defaultWifiSsid =
                      dashboardUiState.matchedGenieAcsDevice?.wifiSsid
                        ?.ifBlank { dashboardUiState.liveOpticalPower.wifiSsid }
                        .orEmpty(),
                    connectedRouterHosts = dashboardUiState.connectedWifiDevices,
                    isSavingCamera = dashboardUiState.isSavingCctvCamera,
                    cctvError = dashboardUiState.cctvError,
                    onSaveFromWizard = dashboardViewModel::saveCameraFromWizard,
                    onDeleteCamera = dashboardViewModel::deleteCctvCamera,
                    onClearCctvError = dashboardViewModel::clearCctvError,
                    onBackClick = ::navigateBack,
                  )
                }

                "ULKA_TV" -> {
                  UlkaTvHubScreen(
                    uiState = ulkaTvUiState,
                    activeSession = activeSession,
                    customerSummary = dashboardUiState.summary,
                    onBackClick = ::navigateBack,
                    onLoginClick = {
                      pendingPostLoginScreenName = AppScreen.ULKA_TV.name
                      setPreviousScreen(AppScreen.ULKA_TV)
                      loginViewModel.resetAll()
                      setCurrentScreen(AppScreen.LOGIN)
                    },
                    onRequestActivationClick = {
                      ulkaTvViewModel.requestUlkaTvActivation(
                        session = activeSession,
                        summary = dashboardUiState.summary,
                      )
                    },
                    onClearActivationFeedback = ulkaTvViewModel::clearActivationFeedback,
                    onSelectCategory = ulkaTvViewModel::selectCategory,
                    onSelectChannel = ulkaTvViewModel::selectChannel,
                    onStepChannel = ulkaTvViewModel::stepChannel,
                    onRefreshInstallStatus = { ulkaTvViewModel.refreshAppInstallStatus(appInstance) },
                  )
                }

                "TRACKER" -> {
                  InstallationTrackerScreen(
                    uiState = trackerUiState,
                    onBackClick = ::navigateBack,
                    onSearchQueryChange = trackerViewModel::onSearchQueryChange,
                    onSearchClick = { trackerViewModel.search(activeSession) },
                  )
                }

                "HELP_REFER" -> {
                  val summary = dashboardUiState.summary
                  val session = activeSession
                  val personalReferralCode =
                    summary.referralCode.ifBlank {
                      if (session != null) {
                        CustomerAccountSummary.computeReferralCode(
                          userId = session.customerId.orEmpty(),
                          customerName = summary.customerName,
                          mobile = if (session.channel != OtpChannel.EMAIL) session.identifier else "",
                        )
                      } else {
                        ""
                      }
                    }
                  RouterHelpAndReferralScreen(
                    referralCode = personalReferralCode,
                    onBackClick = ::navigateBack,
                    onReferralShared = { channel ->
                      if (session != null) {
                        appScope.launch {
                          activityRepository.logActivity(
                            type = "REFERRAL_SHARED",
                            customerName = summary.customerName,
                            userId = summary.userId.ifBlank { session.customerId.orEmpty() },
                            mobile =
                              if (session.channel != OtpChannel.EMAIL) session.identifier
                              else summary.mobile,
                            email = if (session.channel == OtpChannel.EMAIL) session.identifier else "",
                            details = "Shared referral code $personalReferralCode via $channel (${CustomerAccountSummary.buildReferralShareUrl(personalReferralCode)})",
                            status = "Logged",
                          )
                        }
                      }
                    },
                    onRaiseSupportTicketClick = { openSupport(AppScreen.HELP_REFER) },
                  )
                }

                "PROFILE" -> {
                  val session = activeSession
                  if (session != null) {
                    CustomerProfileScreen(
                      uiState = profileUiState,
                      onBackClick = ::navigateBack,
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
                      onPreviewDocument = { vaultDoc ->
                        previewNoticeAttachment =
                          DocumentPreviewPayload(
                            title = vaultDoc.displayTitle,
                            fileName = vaultDoc.fileName,
                            mimeType = if (vaultDoc.isPdf) "application/pdf" else null,
                            remoteUrl = vaultDoc.fileUrl,
                            subtitleExtra = "${vaultDoc.categoryLabel} • ${vaultDoc.uploaderLabel}",
                            requireHttps = true,
                          )
                      },
                    )
                  }
                }

                "VIEW_BILL" -> {
                  ReceiptScreen(
                    session = activeSession,
                    uiState = receiptUiState,
                    onBackClick = ::navigateBack,
                    onPrintClick = { activity, bill ->
                      receiptViewModel.downloadAndPrintBill(activity, bill)
                    },
                    onDownloadPdfClick = { ctx, bill ->
                      receiptViewModel.openBillPdf(ctx, bill)
                    },
                    onShareClick = { ctx, bill -> receiptViewModel.openBillPdf(ctx, bill) },
                    onOpenPdfClick = { ctx, bill -> receiptViewModel.openBillPdf(ctx, bill) },
                    onWhatsAppReceiptClick = receiptViewModel::sendWhatsAppReceipt,
                    selectedSubTab = billsSubTab,
                    onSubTabSelected = { newTab ->
                      billsSubTab = newTab
                      if (newTab == 1 && activeSession != null && trackerUiState.unifiedItems.isEmpty() && !trackerUiState.isLoading) {
                        trackerViewModel.trackForSessionOrPrefill(session = activeSession)
                      }
                    },
                    onLookupQueryChange = receiptViewModel::onLookupQueryChange,
                    onLookupBillsClick = receiptViewModel::lookupBillsByQuery,
                    onClearLookupClick = receiptViewModel::clearLookup,
                    onInvoiceSearchQueryChange = receiptViewModel::onInvoiceSearchQueryChange,
                    onInvoiceSearchSubmit = { receiptViewModel.searchOwnInvoiceByNumber(activeSession) },
                    onLoginClick = {
                      pendingPostLoginScreenName = AppScreen.VIEW_BILL.name
                      setPreviousScreen(AppScreen.VIEW_BILL)
                      loginViewModel.resetAll()
                      setCurrentScreen(AppScreen.LOGIN)
                    },
                    trackerUiState = trackerUiState,
                    onTrackerQueryChange = trackerViewModel::onSearchQueryChange,
                    onTrackerSearchClick = { trackerViewModel.search(activeSession) },
                  )
                }

                "PLANS" -> {
                  FiberPlansScreen(
                    uiState = plansUiState,
                    onBackClick = ::navigateBack,
                    onTabSelected = plansViewModel::selectTab,
                    onDurationSelected = plansViewModel::selectDuration,
                    onIptvCategorySelected = plansViewModel::selectIptvCategory,
                    onLockFiberPlan = plansViewModel::lockFiberPlanForRenewal,
                    onLockIptvPlan = plansViewModel::lockIptvPlanForRenewal,
                    onUnlockPlan = plansViewModel::unlockPlanSelection,
                    onDropdownPlanSelected = plansViewModel::selectRenewalPlanFromDropdown,
                    onBrowsePlansClick = plansViewModel::switchToBrowsePlans,
                    onIdentifierInputChange = plansViewModel::onIdentifierInputChange,
                    onVerifyDetails = plansViewModel::verifyCustomerDetails,
                    onPayNowClick = { plansViewModel.payNowLockedPlan(context) },
                    onOpenInvoicePdf = { ctx ->
                      val lastRecord = plansUiState.lastPaymentRecord
                      if (lastRecord != null) {
                        receiptViewModel.openBillPdf(ctx, lastRecord)
                      } else {
                        plansViewModel.openLastInvoicePdf(ctx)
                      }
                    },
                    onBookConnectionWithPlan = { _, _ ->
                      bookingViewModel.resetForm()
                      setCurrentScreen(AppScreen.BOOKING)
                    },
                    onOpenReceiptLookup = { _ -> openViewBill(currentScreen) },
                    onGatewaySelected = plansViewModel::selectGateway,
                    onPaymentOtpChange = plansViewModel::onPaymentOtpChange,
                    onSendPaymentOtpClick = { plansViewModel.sendPaymentOtp(context) },
                    onVerifyPaymentOtpClick = { plansViewModel.verifyPaymentOtp(context) },
                  )
                }

                "DASHBOARD" -> {
                  val session = activeSession
                  if (session != null) {
                    CustomerDashboardScreen(
                      session = session,
                      firestoreDatabaseId = FirebaseProvider.DEFAULT_DATABASE_ID,
                      dashboardState = dashboardUiState,
                      onBackClick = ::navigateBack,
                      onBookNewConnectionClick = {
                        bookingViewModel.resetForm()
                        setCurrentScreen(AppScreen.BOOKING)
                      },
                      onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.DASHBOARD) },
                      onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.DASHBOARD) },
                      onRenewSamePlanClick = { summary ->
                        openPlans(
                          isRenewal = true,
                          from = AppScreen.DASHBOARD,
                          prefillOverride = summary.userId.ifBlank { session.identifier },
                          preselectDays = summary.validityDays.takeIf { it > 0 },
                          preselectSpeedMbps = summary.speedMbps.takeIf { it > 0 },
                          preselectPlanId = summary.matchingPlanId,
                        )
                      },
                      onViewReceiptClick = { openViewBill(AppScreen.DASHBOARD) },
                      onProfileClick = {
                        profileViewModel.bindSession(session)
                        setCurrentScreen(AppScreen.PROFILE)
                      },
                      onSupportClick = { openSupport(AppScreen.DASHBOARD) },
                      onTrackBookingClick = { openTracker(AppScreen.DASHBOARD) },
                      onHelpAndReferClick = { openHelpAndRefer(AppScreen.DASHBOARD) },
                      onShareReferralWhatsApp = { channel ->
                        val summary = dashboardUiState.summary
                        val personalCode =
                          summary.referralCode.ifBlank {
                            CustomerAccountSummary.computeReferralCode(
                              userId = session.customerId.orEmpty(),
                              customerName = summary.customerName,
                              mobile =
                                if (session.channel != OtpChannel.EMAIL) session.identifier else "",
                            )
                          }
                        customerLogTracker.logAction(
                          intent = "Shared Neighbor Referral ($channel)",
                          screenName = "Dashboard",
                          typedText = personalCode,
                        )
                        appScope.launch {
                          activityRepository.logActivity(
                            type = SupportRepository.TYPE_REFERRAL_SHARED,
                            customerName = summary.customerName.ifBlank { session.identifier },
                            userId = summary.userId.ifBlank { session.customerId.orEmpty() },
                            mobile =
                              if (session.channel != OtpChannel.EMAIL) session.identifier
                              else summary.mobile,
                            email =
                              if (session.channel == OtpChannel.EMAIL) session.identifier
                              else summary.email,
                            details =
                              "Shared Neighbor Rewards referral code $personalCode via $channel (${CustomerAccountSummary.buildReferralShareUrl(personalCode)})",
                            status = "Logged",
                          )
                        }
                      },
                      onRefreshOnuStatusClick = dashboardViewModel::refreshOnuStatus,
                      onBookOnuTechnicianClick = { onuStatus ->
                        submitInstantComplaint(
                          category = "Critical / Fiber Break",
                          priority = "Urgent",
                          description = onuStatus.buildTechnicianTicketDescription(),
                        )
                      },
                      onBookFiberTechnicianClick = { reading ->
                        submitInstantComplaint(
                          category = reading.ticketCategory,
                          priority = reading.ticketPriority,
                          description = reading.buildTechnicianTicketDescription(),
                        )
                      },
                      onSubmitWifiChange = dashboardViewModel::submitWifiChange,
                      onClearWifiCommandFeedback = dashboardViewModel::clearWifiCommandFeedback,
                      onSelectKycImage = dashboardViewModel::selectKycImage,
                      onClearKycImage = dashboardViewModel::clearKycImage,
                      onSubmitKycClick = dashboardViewModel::submitBroadbandKyc,
                      onRefreshWifiDevicesClick = dashboardViewModel::refreshConnectedDevices,
                      onAskAiEngineer = dashboardViewModel::askAiFiberEngineer,
                      onSelectAiSymptom = dashboardViewModel::diagnoseSymptom,
                      onSubmitAiRebootRouter = dashboardViewModel::submitAiRebootRouter,
                      onToggleGamingMode = dashboardViewModel::toggleGamingMode,
                      onMeasurePingClick = dashboardViewModel::measureLivePing,
                      onAddCctvCamera = dashboardViewModel::addCctvCamera,
                      onDeleteCctvCamera = dashboardViewModel::deleteCctvCamera,
                      onClearCctvError = dashboardViewModel::clearCctvError,
                      onOpenWifiRadarClick = {
                        setPreviousScreen(AppScreen.DASHBOARD)
                        setCurrentScreen(AppScreen.WIFI_RADAR)
                      },
                      onOpenCctvScreenClick = {
                        setPreviousScreen(AppScreen.DASHBOARD)
                        setCurrentScreen(AppScreen.SMART_CCTV)
                      },
                      onPayRemainingBalance = dashboardViewModel::payRemainingBalance,
                      onRetryBillingLedger = dashboardViewModel::retryBillingLedger,
                      onLogoutClick = {
                        performFullLogout(
                          departingSession = activeSession,
                          clearRemoteFirestoreSession = true,
                        )
                      },
                    )
                  }
                }

                "LOGIN" -> {
                  val completeVerifiedLogin: (VerifiedCustomerSession) -> Unit = { rawSession ->
                    val (session, _) = SingleDeviceSessionManager.ensureSessionWithId(rawSession)
                    SingleDeviceSessionManager.markRegistrationPending(session.sessionId)
                    needsLegacySessionSync = false
                    runCatching { SessionStorage.save(appInstance, session) }
                    activeSession = session
                    appScope.launch {
                      SingleDeviceSessionManager.registerSessionInFirestore(
                        firestore = firestoreDb,
                        session = session,
                        onlyIfRemoteBlankOrMatching = false,
                      )
                    }
                    val postLogin = pendingPostLoginScreenName
                    pendingPostLoginScreenName = null
                    if (postLogin != null) {
                      runCatching {
                        val targetEnum = AppScreen.valueOf(postLogin)
                        if (targetEnum == AppScreen.VIEW_BILL) {
                          receiptViewModel.resetFeedback()
                          receiptViewModel.bindSession(session)
                        }
                        val withoutLogin = navStack.filterNot { it == AppScreen.LOGIN || it == targetEnum }
                        val base = if (withoutLogin.isEmpty()) listOf(AppScreen.HOME) else withoutLogin
                        navStackSerialized = (base + targetEnum).distinct().joinToString(",") { it.name }
                      }.onFailure {
                        navStackSerialized = "${AppScreen.HOME.name},${AppScreen.DASHBOARD.name}"
                      }
                    } else {
                      val withoutLogin = navStack.filterNot { it == AppScreen.LOGIN || it == AppScreen.DASHBOARD }
                      val base = if (withoutLogin.isEmpty()) listOf(AppScreen.HOME) else withoutLogin
                      navStackSerialized = (base + AppScreen.DASHBOARD).distinct().joinToString(",") { it.name }
                    }
                  }
                  CustomerLoginScreen(
                    uiState = loginUiState,
                    showBackButton = navStack.size > 1,
                    onBackClick = ::navigateBack,
                    onLoginModeSelect = loginViewModel::selectLoginMode,
                    onChannelSelect = loginViewModel::selectChannel,
                    onIdentifierChange = loginViewModel::onIdentifierChange,
                    onIdentifierFocusChange = loginViewModel::onIdentifierFocusChange,
                    onSendOtp = {
                      loginViewModel.sendOtp(
                        activity = this@MainActivity,
                        onAutoVerified = completeVerifiedLogin,
                      )
                    },
                    onResendOtp = {
                      loginViewModel.resendOtp(
                        activity = this@MainActivity,
                        onAutoVerified = completeVerifiedLogin,
                      )
                    },
                    onOtpChange = loginViewModel::onOtpChange,
                    onOtpFocusChange = loginViewModel::onOtpFocusChange,
                    onVerifyOtp = { loginViewModel.verifyOtp(completeVerifiedLogin) },
                    onEditIdentifier = loginViewModel::editIdentifier,
                    onBookNewConnectionClick = {
                      bookingViewModel.resetForm()
                      setCurrentScreen(AppScreen.BOOKING)
                    },
                  )
                }

                "CONFIRM" -> {
                  val confirmation = bookingUiState.confirmation
                  if (confirmation != null) {
                    BookingConfirmationScreen(
                      confirmation = confirmation,
                      isRetryingPayment = bookingUiState.isRetryingPayment,
                      enabledGateways = bookingUiState.enabledGateways,
                      selectedGateway = bookingUiState.selectedGateway,
                      gatewayConfig = bookingUiState.gatewayConfig,
                      onGatewaySelected = bookingViewModel::selectGateway,
                      onRetryPayUClick = { bookingViewModel.retryPayUCheckout(context) },
                      onDoneHomeClick = ::closeBookingConfirmation,
                      onViewReceiptClick = { openViewBill(AppScreen.HOME) },
                      onWhatsAppReceiptClick = { conf ->
                        ReceiptAlertClient.openWhatsAppReceipt(context, conf.toPaymentRecord())
                      },
                    )
                  }
                }

                "BOOKING" -> {
                  BookingScreen(
                    uiState = bookingUiState,
                    onBackClick = ::navigateBack,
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
                    onReferralCodeChange = bookingViewModel::onReferralCodeChange,
                    onGatewaySelected = bookingViewModel::selectGateway,
                    onSubmitBooking = { bookingViewModel.submitBookingAndPay(context) },
                  )
                }

                else -> {
                  val sessionSnapshot = activeSession
                  val homeSummary = dashboardUiState.summary
                  val personalReferralCode =
                    homeSummary.referralCode.ifBlank {
                      if (sessionSnapshot != null) {
                        CustomerAccountSummary.computeReferralCode(
                          userId = sessionSnapshot.customerId.orEmpty(),
                          customerName = homeSummary.customerName,
                          mobile =
                            if (sessionSnapshot.channel != OtpChannel.EMAIL) {
                              sessionSnapshot.identifier
                            } else {
                              ""
                            },
                        )
                      } else {
                        ""
                      }
                    }
                  OneClickHomeScreen(
                    versionName = BuildConfig.VERSION_NAME,
                    notices = homeHubState.notices,
                    marqueeNotices = homeHubState.marqueeNotices,
                    unreadNoticeCount = homeHubState.unreadCount,
                    activeAreaOutages = homeHubState.activeAreaOutages,
                    activeSession = activeSession,
                    availableUpdate = homeHubState.availableUpdate,
                    onUpdateBannerClick = homeHubViewModel::openUpdateDialog,
                    onBellClick = {
                      customerLogTracker.logAction(intent = "Opened Notices Sheet", screenName = "Home")
                      homeHubViewModel.openNoticeSheet()
                    },
                    onBookNowClick = {
                      bookingViewModel.resetForm(preserveReferralCode = true)
                      setCurrentScreen(AppScreen.BOOKING)
                    },
                    onCustomerLoginClick = {
                      pendingPostLoginScreenName = null
                      loginViewModel.resetAll()
                      setCurrentScreen(AppScreen.LOGIN)
                    },
                    onOpenDashboardClick = { setCurrentScreen(AppScreen.DASHBOARD) },
                    onFiberPlansClick = { openPlans(isRenewal = false, from = AppScreen.HOME, initialTab = 0) },
                    promoBanner = homeHubState.promoBanner,
                    onFlagshipOfferClick = {
                      val banner = homeHubState.promoBanner
                      val actionKey =
                        if (banner.shouldUseRemotePoster) {
                          banner.actionType.trim().uppercase(Locale.US)
                        } else {
                          PromoBannerConfig.ACTION_BOOK_CONNECTION
                        }
                      val selectedLabel =
                        if (banner.shouldUseRemotePoster) "Promo Banner ($actionKey)"
                        else "200 Mbps Unlimited Fiber @ ₹400/mo*"
                      customerLogTracker.updateSelectedPlan(selectedLabel)
                      customerLogTracker.logAction(
                        intent = "Tapped Home Hero Poster ($actionKey)",
                        screenName = "Home",
                        selectedPlan = selectedLabel,
                      )
                      when (actionKey) {
                        "PLANS", "FIBER_PLANS", "INTERNET_PLANS", "ONLY_INTERNET" ->
                          openPlans(isRenewal = false, from = AppScreen.HOME, initialTab = 0)
                        "RENEW", "RENEW_PLAN" ->
                          openPlans(isRenewal = true, from = AppScreen.HOME, initialTab = 0)
                        "IPTV", "IPTV_PLANS", "OTT" ->
                          openPlans(isRenewal = false, from = AppScreen.HOME, initialTab = 1)
                        "ULKA", "ULKA_TV", "LIVE_TV", "TV" -> {
                          setPreviousScreen(AppScreen.HOME)
                          setCurrentScreen(AppScreen.ULKA_TV)
                        }
                        "SUPPORT", "COMPLAINT", "TICKET" ->
                          openSupport(AppScreen.HOME)
                        "VIEW_BILL", "BILL", "RECEIPT", "INVOICE" ->
                          openViewBill(AppScreen.HOME)
                        "TRACK", "TRACK_ID", "TRACK_CONNECTION" ->
                          openTracker(AppScreen.HOME)
                        "WIFI_RADAR", "RADAR", "SPEED_TEST" -> {
                          setPreviousScreen(AppScreen.HOME)
                          setCurrentScreen(AppScreen.WIFI_RADAR)
                        }
                        "LOGIN", "ACCOUNT", "DASHBOARD" -> {
                          if (activeSession != null) {
                            setCurrentScreen(AppScreen.DASHBOARD)
                          } else {
                            pendingPostLoginScreenName = null
                            loginViewModel.resetAll()
                            setCurrentScreen(AppScreen.LOGIN)
                          }
                        }
                        else -> {
                          bookingViewModel.resetForm()
                          setCurrentScreen(AppScreen.BOOKING)
                        }
                      }
                    },
                    onOpenInternetPlansClick = { openPlans(isRenewal = false, from = AppScreen.HOME, initialTab = 0) },
                    onOpenIptvPlansClick = { openPlans(isRenewal = false, from = AppScreen.HOME, initialTab = 1) },
                    onRenewPlanClick = { openPlans(isRenewal = true, from = AppScreen.HOME, initialTab = 0) },
                    onViewReceiptClick = { openViewBill(AppScreen.HOME) },
                    onTrackConnectionClick = { openTracker(AppScreen.HOME) },
                    onWifiRadarClick = {
                      setPreviousScreen(AppScreen.HOME)
                      setCurrentScreen(AppScreen.WIFI_RADAR)
                    },
                    onSupportClick = { openSupport(AppScreen.HOME) },
                    customerDisplayName = dashboardUiState.summary.customerName,
                    referralCode = personalReferralCode,
                    onShareReferralWhatsApp = { channel ->
                      val session = activeSession
                      val summary = dashboardUiState.summary
                      customerLogTracker.logAction(
                        intent = "Shared Neighbor Referral ($channel)",
                        screenName = "Home",
                        typedText = personalReferralCode,
                      )
                      appScope.launch {
                        activityRepository.logActivity(
                          type = SupportRepository.TYPE_REFERRAL_SHARED,
                          customerName = summary.customerName.ifBlank { session?.identifier ?: "Customer" },
                          userId = summary.userId.ifBlank { session?.customerId.orEmpty() },
                          mobile =
                            if (session != null && session.channel != OtpChannel.EMAIL) {
                              session.identifier
                            } else {
                              summary.mobile
                            },
                          email =
                            if (session?.channel == OtpChannel.EMAIL) session.identifier
                            else summary.email,
                          details =
                            "Shared Neighbor Rewards referral code $personalReferralCode via $channel (${CustomerAccountSummary.buildReferralShareUrl(personalReferralCode)})",
                          status = "Logged",
                        )
                      }
                    },
                    submittingComplaintCategory = submittingComplaintCategory,
                    instantTicketResult = instantTicketResult,
                    instantTicketError = instantTicketError,
                    onInstantComplaintClick = ::submitInstantComplaint,
                    onDismissInstantTicketDialog = { instantTicketResult = null },
                    onConsumeInstantTicketError = { instantTicketError = null },
                    opticalPower = dashboardUiState.liveOpticalPower,
                    isLoadingOpticalPower =
                      dashboardUiState.isLoadingSummary || dashboardUiState.isLoadingOltOnu,
                    onBookFiberTechnicianClick = { reading ->
                      submitInstantComplaint(
                        category = reading.ticketCategory,
                        priority = reading.ticketPriority,
                        description = reading.buildTechnicianTicketDescription(),
                      )
                    },
                    latestWifiCommand = dashboardUiState.latestWifiCommand,
                    isSubmittingWifiCommand = dashboardUiState.isSubmittingWifiCommand,
                    wifiCommandError = dashboardUiState.wifiCommandError,
                    wifiCommandSubmittedId = dashboardUiState.wifiCommandSubmittedId,
                    onSubmitWifiChange = dashboardViewModel::submitWifiChange,
                    onClearWifiCommandFeedback = dashboardViewModel::clearWifiCommandFeedback,
                    customerSummary = dashboardUiState.summary,
                    enabledGateways = paymentGatewaysConfig.enabledGateways(),
                    onuStatus = dashboardUiState.onuStatus,
                    isLoadingOnuStatus = dashboardUiState.isLoadingOnuStatus,
                    onuStatusError = dashboardUiState.onuStatusError,
                    onRefreshOnuStatusClick = dashboardViewModel::refreshOnuStatus,
                    activeAreaOutage = dashboardUiState.activeAreaOutage,
                    billingLedgerRecords = dashboardUiState.billingLedgerRecords,
                    isLoadingBillingLedger = dashboardUiState.isLoadingBillingLedger,
                    billingLedgerError = dashboardUiState.billingLedgerError,
                    isOffline = dashboardUiState.isOffline,
                    onRetryBillingLedger = dashboardViewModel::retryBillingLedger,
                    isSubmittingLedgerPayment = dashboardUiState.isSubmittingLedgerPayment,
                    ledgerPaymentError = dashboardUiState.ledgerPaymentError,
                    onPayRemainingBalance = dashboardViewModel::payRemainingBalance,
                    onViewLedgerInvoiceClick = { paymentRecord ->
                      receiptViewModel.openBillPdf(context, paymentRecord)
                    },
                    shouldShowKycCard = dashboardUiState.shouldShowKycCard,
                    kycDraft = dashboardUiState.kycDraft,
                    isUploadingKyc = dashboardUiState.isUploadingKyc,
                    kycUploadError = dashboardUiState.kycUploadError,
                    kycUploadSuccess = dashboardUiState.kycUploadSuccess,
                    onSelectKycImage = dashboardViewModel::selectKycImage,
                    onClearKycImage = dashboardViewModel::clearKycImage,
                    onSubmitKycClick = dashboardViewModel::submitBroadbandKyc,
                    connectedWifiDevices = dashboardUiState.connectedWifiDevices,
                    connectedWifiDeviceCount = dashboardUiState.connectedWifiDeviceCount,
                    hasMatchedGenieAcsRouter = dashboardUiState.matchedGenieAcsDevice != null,
                    genieAcsLastUpdatedAt =
                      dashboardUiState.matchedGenieAcsDevice?.updatedAt
                        ?: dashboardUiState.genieAcsDevicesState.docUpdatedAt,
                    latestRefreshCommand = dashboardUiState.latestRefreshCommand,
                    isSubmittingRefreshCommand = dashboardUiState.isSubmittingRefreshCommand,
                    refreshCommandError = dashboardUiState.refreshCommandError,
                    onRefreshWifiDevicesClick = dashboardViewModel::refreshConnectedDevices,
                    telemetrySnapshot = dashboardUiState.telemetrySnapshot,
                    aiEngineerState = dashboardUiState.aiEngineerState,
                    latestRebootCommand = dashboardUiState.latestRebootCommand,
                    isSubmittingAiAutoFix = dashboardUiState.isSubmittingAiAutoFix,
                    aiAutoFixError = dashboardUiState.aiAutoFixError,
                    onAskAiEngineer = dashboardViewModel::askAiFiberEngineer,
                    onSelectAiSymptom = dashboardViewModel::diagnoseSymptom,
                    onSubmitAiRebootRouter = dashboardViewModel::submitAiRebootRouter,
                    isGamingModeEnabled = dashboardUiState.isGamingModeEnabled,
                    isSubmittingGamingMode = dashboardUiState.isSubmittingGamingMode,
                    latestGamingModeCommand = dashboardUiState.latestGamingModeCommand,
                    gamingModeError = dashboardUiState.gamingModeError,
                    pingResult = dashboardUiState.pingResult,
                    isMeasuringPing = dashboardUiState.isMeasuringPing,
                    onToggleGamingMode = dashboardViewModel::toggleGamingMode,
                    onMeasurePingClick = dashboardViewModel::measureLivePing,
                    cctvCameras = dashboardUiState.cctvCameras,
                    isSavingCctvCamera = dashboardUiState.isSavingCctvCamera,
                    cctvError = dashboardUiState.cctvError,
                    onAddCctvCamera = dashboardViewModel::addCctvCamera,
                    onDeleteCctvCamera = dashboardViewModel::deleteCctvCamera,
                    onClearCctvError = dashboardViewModel::clearCctvError,
                    onOpenCctvScreenClick = {
                      setPreviousScreen(AppScreen.HOME)
                      setCurrentScreen(AppScreen.SMART_CCTV)
                    },
                    isUlkaTvActive = dashboardUiState.summary.isUlkaTvActive,
                    liveTvChannelCount = ulkaTvUiState.channels.size,
                    onOpenUlkaTvHubClick = {
                      setPreviousScreen(AppScreen.HOME)
                      setCurrentScreen(AppScreen.ULKA_TV)
                    },
                  )
                }
              }
            }
          }
        }
      }

      val pendingReceipt = compactReceiptPayment
      if (pendingReceipt != null) {
        CompactPaymentReceiptDialog(
          payment = pendingReceipt,
          onOpenFullInvoice = {
            compactReceiptPayment = null
            receiptViewModel.openBillPdf(context, pendingReceipt)
          },
          onDismiss = {
            compactReceiptPayment = null
          },
        )
      }

      val activeInvoicePreview = receiptUiState.activeInvoicePreview
      if (activeInvoicePreview != null) {
        A4InvoiceViewerModal(
          payment = activeInvoicePreview.first,
          pdfFile = activeInvoicePreview.second,
          onBackClick = receiptViewModel::dismissInvoicePreview,
          onDownloadPdfClick = receiptViewModel::downloadPdfToDownloadsFolder,
          onPrintClick = receiptViewModel::downloadAndPrintBill,
          onShareClick = receiptViewModel::shareBillPdf,
          onOpenExternalClick = receiptViewModel::openExternalPdf,
          onWhatsAppReceiptClick = receiptViewModel::sendWhatsAppReceipt,
        )
      }

      val noticeAttachmentPreview = previewNoticeAttachment
      if (noticeAttachmentPreview != null) {
        DocumentPreviewModal(
          payload = noticeAttachmentPreview,
          onDismiss = { previewNoticeAttachment = null },
        )
      }

      if (homeHubState.isNoticeSheetOpen) {
          NoticeCenterSheet(
            notices = homeHubState.notices,
            onDismiss = homeHubViewModel::closeNoticeSheet,
            onNoticeClick = { selectedNotice ->
              homeHubViewModel.closeNoticeSheet()
              homeHubViewModel.showPopupNotice(selectedNotice)
            },
          )
        }

        val popupNotice = homeHubState.activePopupNotice
        val availableUpdate = homeHubState.availableUpdate
        val isCheckoutActive =
          plansUiState.inAppCheckoutSession != null || bookingUiState.inAppCheckoutSession != null
        if (homeHubState.isUpdateDialogVisible && availableUpdate != null) {
          AppUpdateDialog(
            installedVersionName = BuildConfig.VERSION_NAME,
            updateConfig = availableUpdate,
            downloadState = homeHubState.updateDownloadState,
            onUpdateNow = homeHubViewModel::startUpdateDownload,
            onInstallNow = homeHubViewModel::installReadyUpdate,
            onDismiss = homeHubViewModel::dismissUpdateDialog,
          )
        } else if (popupNotice != null && !isCheckoutActive) {
          BilingualNoticeDialog(
            notice = popupNotice,
            onGotItClick = { homeHubViewModel.dismissPopupNotice(popupNotice.id) },
            onRenewOrViewOfferClick = {
              customerLogTracker.logAction(
                intent = "Tapped Bilingual Notice CTA",
                screenName = "Home",
                typedText = popupNotice.displayTitleEn,
              )
              homeHubViewModel.dismissPopupNotice(popupNotice.id)
              val isIptvNotice =
                popupNotice.type.contains("iptv", ignoreCase = true) ||
                  popupNotice.category.contains("iptv", ignoreCase = true) ||
                  popupNotice.displayTitleEn.contains("iptv", ignoreCase = true)
              openPlans(
                isRenewal = activeSession != null && !isIptvNotice,
                from = currentScreen,
                initialTab = if (isIptvNotice) 1 else 0,
              )
            },
            onDownloadAttachmentClick = {
              val targetFileName = popupNotice.resolvedAttachmentName
              previewNoticeAttachment =
                DocumentPreviewPayload(
                  title = "Notice Attachment",
                  fileName = targetFileName,
                  remoteUrl = popupNotice.attachmentUrl,
                  subtitleExtra = popupNotice.displayTitleEn.takeIf { it.isNotBlank() },
                )
            },
            snackbarHostState = noticeDownloadSnackbarHostState,
          )
        } else if (showBatteryOptDialog) {
          AlertDialog(
            onDismissRequest = { showBatteryOptDialog = false },
            title = {
              Text(
                text = stringResource(id = R.string.battery_opt_dialog_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            },
            text = {
              Text(
                text = stringResource(id = R.string.battery_opt_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
              )
            },
            confirmButton = {
              Button(
                onClick = {
                  showBatteryOptDialog = false
                  NotificationHelper.requestIgnoreBatteryOptimizations(context)
                },
                modifier = Modifier.testTag("battery_opt_allow_button"),
              ) {
                Text(stringResource(id = R.string.battery_opt_allow_button))
              }
            },
            dismissButton = {
              TextButton(
                onClick = { showBatteryOptDialog = false },
                modifier = Modifier.testTag("battery_opt_later_button"),
              ) {
                Text(stringResource(id = R.string.battery_opt_later_button))
              }
            },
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
    if (NotificationHelper.shouldOpenUpdate(intent)) {
      openUpdateOnLaunch.value = true
    }
    if (OneClickExpiryWidgetProvider.shouldOpenRenew(intent)) {
      openRenewOnLaunch.value = true
    }
    PayUReturnHandler.parseReturnIntent(intent)?.let {
      pendingPayUReturn.value = it
    }
    CustomerAccountSummary.extractReferralCodeFromUri(intent?.data)?.let { code ->
      pendingReferralCode.value = code
    }
  }
}
