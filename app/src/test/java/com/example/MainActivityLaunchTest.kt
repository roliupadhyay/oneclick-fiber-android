package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.auth.VerifiedCustomerSession
import com.example.data.AppUpdateConfig
import com.example.firebase.FirebaseProvider
import com.example.ui.components.AppUpdateDialog
import com.example.ui.screens.RouterHelpAndReferralScreen
import com.example.ui.theme.OneClickFiberTheme
import com.example.update.UpdateDownloadState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

  @get:Rule
  val composeTestRule = createEmptyComposeRule()

  @Before
  fun clearExistingSession() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.clear(context)
  }

  @After
  fun cleanupSession() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.clear(context)
  }

  @Test
  fun `firebase initializes on cold launch for oneclick-internet`() {
    ActivityScenario.launch(MainActivity::class.java).use {
      val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
      val app = FirebaseProvider.ensureInitialized(context)
      assertNotNull("Expected FirebaseApp to initialize cleanly", app)
      assertEquals("oneclick-internet", app?.options?.projectId)
      FirebaseProvider.subscribeToCustomerTopicSafely(context, forceRetry = true)
    }
  }

  @Test
  fun `session storage saves loads and clears verified session cleanly`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.clear(context)
    assertNull(SessionStorage.load(context))

    val expected =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_1001",
        token = "otp-verified-token",
      )
    SessionStorage.save(context, expected)

    val loaded = SessionStorage.load(context)
    assertEquals(expected, loaded)

    SessionStorage.clear(context)
    assertNull(SessionStorage.load(context))
  }

  @Test
  fun `fresh unauthenticated launch opens clean customer login screen`() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("login_mode_selector").assertIsDisplayed()
      composeTestRule.onNodeWithTag("login_mode_mobile").assertIsDisplayed()
      composeTestRule.onNodeWithTag("login_mode_userid").assertIsDisplayed()
      composeTestRule.onNodeWithTag("login_form_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("login_back_button").assertDoesNotExist()
      composeTestRule.onNodeWithTag("brand_header").assertDoesNotExist()
    }
  }

  @Test
  fun `main activity launches cleanly and renders clean home actions when signed in`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.save(
      context,
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_1001",
        token = "otp-verified-token",
        sessionId = SessionStorage.generateNewSessionId(),
      ),
    )
    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("brand_header").assertIsDisplayed()
      composeTestRule.onNodeWithTag("notices_bell_button").assertIsDisplayed()
      composeTestRule.onNodeWithTag("quick_grid_book_300_row").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("card_internet_plans").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("card_iptv_plans").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("home_version_footer").performScrollTo().assertIsDisplayed()
    }
  }

  @Test
  fun `tapping book now and fiber plans navigate cleanly without crashing`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.save(
      context,
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_1001",
        token = "otp-verified-token",
        sessionId = SessionStorage.generateNewSessionId(),
      ),
    )
    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("card_internet_plans").performScrollTo().performClick()
      composeTestRule.waitForIdle()
    }
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReferralAndUpdateDialogTest {

  @get:Rule
  val composeTestRule = androidx.compose.ui.test.junit4.createComposeRule()

  @Test
  fun `referral screen highlights 1 month free internet offer`() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        RouterHelpAndReferralScreen(
          referralCode = "OCF-TEST1",
          onBackClick = {},
          onReferralShared = {},
          onRaiseSupportTicketClick = {},
        )
      }
    }
    composeTestRule.onNodeWithText("1 MONTH FREE").assertIsDisplayed()
    composeTestRule.onNodeWithTag("referral_code_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("router_guide_item_0").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `app update dialog renders live downloading state and install button`() {
    val config =
      AppUpdateConfig(
        versionCode = 99,
        versionLabel = "v2.5",
        apkUrl = "https://oneclickinternetbroadbandservices.com/OneClickFiber.apk",
        releaseNotes = "Faster bill loading and 1 Month Free referral.",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        AppUpdateDialog(
          installedVersionName = "2.4",
          updateConfig = config,
          downloadState =
            UpdateDownloadState.Downloading(
              progressPercent = 45,
              downloadedMb = 12.4,
              totalMb = 27.5,
            ),
          onUpdateNow = {},
          onInstallNow = {},
          onDismiss = {},
        )
      }
    }
    composeTestRule.onNodeWithTag("update_downloading_card").assertIsDisplayed()
  }

  @Test
  fun `github release parser extracts version code and apk asset cleanly without crashing on invalid json`() {
    val validJson =
      """
      {
        "tag_name": "v6",
        "draft": false,
        "prerelease": false,
        "body": "Latest native update",
        "assets": [
          {
            "name": "OneClickFiber-v6.apk",
            "browser_download_url": "https://github.com/roliupadhyay/oneclick-fiber-android/releases/download/v6/OneClickFiber-v6.apk"
          },
          {
            "name": "OneClickFiber-latest.apk",
            "browser_download_url": "https://github.com/roliupadhyay/oneclick-fiber-android/releases/download/v6/OneClickFiber-latest.apk"
          }
        ]
      }
      """.trimIndent()

    val parsed = com.example.data.NoticeAndUpdateRepository.parseGitHubReleaseJson(validJson)
    assertNotNull(parsed)
    assertEquals(106, parsed?.versionCode)
    assertEquals("v6", parsed?.versionLabel)
    assertEquals(
      "https://github.com/roliupadhyay/oneclick-fiber-android/releases/download/v6/OneClickFiber-latest.apk",
      parsed?.apkUrl,
    )

    assertNull(com.example.data.NoticeAndUpdateRepository.parseGitHubReleaseJson("<html>error</html>"))
    assertNull(
      com.example.data.NoticeAndUpdateRepository.parseGitHubReleaseJson("""{"tag_name":"v7","draft":true}""")
    )
  }

  @Test
  fun `notification helper safely skips alerts without crashing when notification permission is denied`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    com.example.notifications.NotificationHelper.ensureHighPriorityChannel(context)
    com.example.notifications.NotificationHelper.showUpdateAvailableNotification(
      context = context,
      versionLabel = "v6",
      versionCode = 6,
    )
    com.example.notifications.NotificationHelper.showHighPriorityAlert(
      context = context,
      title = "Fiber Maintenance",
      body = "Scheduled upgrade at 2 AM",
      notificationKey = "test_notice_1",
    )
    com.example.notifications.NotificationHelper.showUpdateDownloadProgress(
      context = context,
      progressPercent = 50,
      completed = false,
    )
    com.example.notifications.NotificationHelper.cancelUpdateDownloadNotification(context)
  }

  @Test
  fun `lottie verification badge renders safely across scanning error and success states`() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        androidx.compose.foundation.layout.Column {
          com.example.ui.components.LottieVerificationBadge(
            state = com.example.ui.components.VerificationBadgeState.SCANNING,
            testTag = "badge_scan",
          )
          com.example.ui.components.LottieVerificationBadge(
            state = com.example.ui.components.VerificationBadgeState.ERROR,
            testTag = "badge_error",
          )
          com.example.ui.components.LottieVerificationBadge(
            state = com.example.ui.components.VerificationBadgeState.SUCCESS,
            testTag = "badge_success",
          )
        }
      }
    }
    composeTestRule.onNodeWithTag("badge_scan").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("badge_success").assertIsDisplayed()
  }

  @Test
  fun `wifi radar helper computes percentage, frequency bands, and signal advice cleanly`() {
    assertEquals(100, com.example.wifi.WifiRadarHelper.calculateSignalPercent(-45))
    assertEquals(90, com.example.wifi.WifiRadarHelper.calculateSignalPercent(-55))
    assertEquals(60, com.example.wifi.WifiRadarHelper.calculateSignalPercent(-70))
    assertEquals(0, com.example.wifi.WifiRadarHelper.calculateSignalPercent(-100))

    assertEquals(
      com.example.wifi.WifiSignalTier.EXCELLENT,
      com.example.wifi.WifiRadarHelper.classifySignalTier(-48, isConnected = true),
    )
    assertEquals(
      com.example.wifi.WifiSignalTier.MODERATE,
      com.example.wifi.WifiRadarHelper.classifySignalTier(-65, isConnected = true),
    )
    assertEquals(
      com.example.wifi.WifiSignalTier.WEAK,
      com.example.wifi.WifiRadarHelper.classifySignalTier(-78, isConnected = true),
    )
    assertEquals(
      "5 GHz Ultra-Fast",
      com.example.wifi.WifiRadarHelper.classifyFrequencyBand(5180),
    )
    assertEquals(
      "2.4 GHz Long-Range",
      com.example.wifi.WifiRadarHelper.classifyFrequencyBand(2437),
    )
    assertEquals(
      "🟢 Excellent Signal (-30 to -55 dBm) — Best for 4K & Gaming",
      com.example.wifi.WifiRadarHelper.buildAdviceForTier(
        com.example.wifi.WifiSignalTier.EXCELLENT,
        isWifiEnabled = true,
      ),
    )
    assertEquals(
      "🔴 Weak (-71 dBm & below) — Move closer to router or switch to 2.4 GHz",
      com.example.wifi.WifiRadarHelper.buildAdviceForTier(
        com.example.wifi.WifiSignalTier.WEAK,
        isWifiEnabled = true,
      ),
    )
  }

  @Test
  fun `expiry widget storage and formatter render zero-dummy-data countdown states and renew intent`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    com.example.widget.ExpiryWidgetStorage.clearOnLogout(context)

    val loggedOutSnapshot = com.example.widget.ExpiryWidgetStorage.load(context)
    assertEquals(false, loggedOutSnapshot.isLoggedIn)
    assertEquals(
      "Login to Sync Plan",
      com.example.widget.OneClickExpiryWidgetProvider.formatCountdownText(loggedOutSnapshot).first,
    )

    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_2025",
        token = "tok",
      )
    val futureExpiry =
      java.util.Date(System.currentTimeMillis() + java.util.concurrent.TimeUnit.DAYS.toMillis(14) + 3_600_000L)
    val summary =
      com.example.data.CustomerAccountSummary(
        userId = "OCF_2025",
        activePlanName = "100 Mbps Fiber",
        speedMbps = 100,
        expiryDate = futureExpiry,
        daysRemaining = 14,
      )

    com.example.widget.ExpiryWidgetStorage.syncFromSessionAndSummary(context, session, summary)
    val syncedSnapshot = com.example.widget.ExpiryWidgetStorage.load(context)
    assertEquals(true, syncedSnapshot.isLoggedIn)
    assertEquals("100 Mbps Fiber", syncedSnapshot.planName)
    assertEquals(
      "14 Days Left",
      com.example.widget.OneClickExpiryWidgetProvider.formatCountdownText(syncedSnapshot).first,
    )

    val oneDaySnapshot = syncedSnapshot.copy(expiryDateMillis = null, storedDaysRemaining = 1)
    assertEquals(
      "1 Day Left",
      com.example.widget.OneClickExpiryWidgetProvider.formatCountdownText(oneDaySnapshot).first,
    )

    val zeroDaySnapshot = syncedSnapshot.copy(expiryDateMillis = null, storedDaysRemaining = 0)
    assertEquals(
      "Expires Today",
      com.example.widget.OneClickExpiryWidgetProvider.formatCountdownText(zeroDaySnapshot).first,
    )

    val renewIntent =
      android.content.Intent(context, MainActivity::class.java).apply {
        action = com.example.widget.OneClickExpiryWidgetProvider.ACTION_OPEN_RENEW
        putExtra(com.example.widget.OneClickExpiryWidgetProvider.EXTRA_WIDGET_OPEN_RENEW, true)
      }
    assertEquals(true, com.example.widget.OneClickExpiryWidgetProvider.shouldOpenRenew(renewIntent))
    assertEquals(false, com.example.widget.OneClickExpiryWidgetProvider.shouldOpenRenew(null))

    com.example.widget.ExpiryWidgetStorage.clearOnLogout(context)
  }

  @Test
  fun `customer dashboard displays 1-tap pin home screen widget button`() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_9911",
        token = "tok",
      )
    composeTestRule.setContent {
      OneClickFiberTheme {
        com.example.ui.screens.CustomerDashboardScreen(
          session = session,
          firestoreDatabaseId = "(default)",
          onBookNewConnectionClick = {},
          onLogoutClick = {},
        )
      }
    }
    composeTestRule.onNodeWithTag("dashboard_pin_widget_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `technician tracking helper generates 4-digit numeric otp and derives steps cleanly`() {
    repeat(10) {
      val otp = com.example.data.TechnicianTrackingHelper.generateCompletionOtp()
      org.junit.Assert.assertTrue(Regex("^[0-9]{4}$").matches(otp))
    }

    assertEquals(
      1,
      com.example.data.TechnicianTrackingHelper.deriveBookingStep(
        status = "Pending Payment",
        paymentStatus = "Pending Payment",
        technicianStatus = "Awaiting Technician",
        technicianName = "",
      ),
    )
    assertEquals(
      2,
      com.example.data.TechnicianTrackingHelper.deriveBookingStep(
        status = "Paid",
        paymentStatus = "Paid",
        technicianStatus = "Technician Assigned",
        technicianName = "Rahul Verma",
      ),
    )
    assertEquals(
      3,
      com.example.data.TechnicianTrackingHelper.deriveBookingStep(
        status = "Installed & Verified",
        paymentStatus = "Paid",
        technicianStatus = "Installed & Verified",
        technicianName = "Rahul Verma",
      ),
    )
    assertEquals(
      3,
      com.example.data.TechnicianTrackingHelper.deriveTicketStep(
        status = "Resolved",
        technicianStatus = "Resolved",
        technicianName = "Amit Patil",
      ),
    )
  }

  @Test
  fun `dashboard technician tracker shows assigned technician and safe otp then hides otp once verified`() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_9911",
        token = "tok",
      )
    val activeJob =
      com.example.data.LiveTechnicianJob(
        id = "booking_1",
        type = com.example.data.TechnicianJobType.BOOKING,
        referenceCode = "BK-4829",
        title = "₹300 New Fiber Connection",
        subtitle = "304, Sai Krupa Apt, Katemanivali",
        status = "Paid",
        technicianStatus = "Technician Assigned",
        technicianName = "Rahul Verma",
        technicianPhone = "9876501234",
        completionOtp = "4829",
        step = 2,
        timestampMillis = 1_700_000_000_000L,
      )
    val completedJob =
      activeJob.copy(
        status = "Installed & Verified",
        technicianStatus = "Installed & Verified",
        step = 3,
      )

    val showCompleted = androidx.compose.runtime.mutableStateOf(false)
    composeTestRule.setContent {
      OneClickFiberTheme {
        val currentJobs = if (showCompleted.value) listOf(completedJob) else listOf(activeJob)
        com.example.ui.screens.CustomerDashboardScreen(
          session = session,
          firestoreDatabaseId = "(default)",
          dashboardState =
            com.example.ui.dashboard.CustomerDashboardUiState(
              technicianJobs = currentJobs,
            ),
          onBookNewConnectionClick = {},
          onLogoutClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("dashboard_technician_tracker_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("2. Technician Assigned (Rahul Verma)").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_safe_otp_box").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("🔐 Safe Completion OTP: 4829").assertIsDisplayed()

    showCompleted.value = true
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("dashboard_safe_otp_box").assertDoesNotExist()
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WifiRadarNavigationTest {

  @get:Rule
  val composeTestRule = createEmptyComposeRule()

  @Before
  fun seedSession() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.save(
      context,
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "OCF_1001",
        token = "otp-verified-token",
        sessionId = SessionStorage.generateNewSessionId(),
      ),
    )
  }

  @After
  fun cleanupSession() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.clear(context)
  }

  @Test
  fun `tapping wifi signal radar card opens live analyzer and returns to home`() {
    ActivityScenario.launch(MainActivity::class.java).use {
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("home_wifi_radar_button").performScrollTo().performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("wifi_radar_gauge_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("wifi_radar_advice_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("wifi_radar_back_button").performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("brand_header").assertIsDisplayed()
    }
  }
}

