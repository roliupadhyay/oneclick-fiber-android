package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.auth.VerifiedCustomerSession
import com.example.firebase.FirebaseProvider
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
  fun `main activity launches cleanly and renders primary and new feature actions`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("brand_header").assertIsDisplayed()
    composeTestRule.onNodeWithTag("book_now_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("customer_login_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_renew_plan_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_fiber_plans_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_view_receipt_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_track_connection_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_support_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_router_help_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("whatsapp_support_button").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun `tapping view bill or support when logged out opens customer login cleanly`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_view_receipt_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("otp_channel_selector").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_form_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("login_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_support_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("otp_channel_selector").assertIsDisplayed()
  }

  @Test
  fun `tapping track connection and router help screens navigate cleanly`() {
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_track_connection_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("tracker_search_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tracker_search_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("tracker_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("home_router_help_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("referral_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("referral_code_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("router_guide_item_0").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("help_back_button").performClick()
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
