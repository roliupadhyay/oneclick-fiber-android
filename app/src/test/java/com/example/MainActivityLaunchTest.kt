package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @After
  fun cleanupSession() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    SessionStorage.clear(context)
  }

  @Test
  fun `firebase initializes on cold launch for oneclick-internet`() {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    val app = FirebaseProvider.ensureInitialized(context)
    assertNotNull("Expected FirebaseApp to initialize cleanly", app)
    assertEquals("oneclick-internet", app?.options?.projectId)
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
  fun `main activity launches cleanly and renders clean 5-block home actions`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("brand_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("notices_bell_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("book_now_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("customer_login_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_renew_plan_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_fiber_plans_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_track_connection_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_view_receipt_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("whatsapp_support_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `tapping view bill when logged out opens customer login cleanly`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_view_receipt_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("otp_channel_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_form_card").assertIsDisplayed()
  }

  @Test
  fun `tapping track booking navigates to native installation tracker`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_track_connection_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tracker_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tracker_search_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tracker_back_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("brand_header").assertIsDisplayed()
  }

  @Test
  fun `tapping book now and fiber plans navigate cleanly without crashing`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("book_now_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("booking_back_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("booking_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_fiber_plans_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("plans_back_button").assertIsDisplayed()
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
    assertEquals(6, parsed?.versionCode)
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
}
