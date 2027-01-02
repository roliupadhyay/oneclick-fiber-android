package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountRepository
import com.example.data.CustomerAccountSummary
import com.example.data.LiveTvChannel
import com.example.data.UlkaTvRepository
import com.example.ui.screens.UlkaTvHubScreen
import com.example.ui.theme.OneClickFiberTheme
import com.example.ui.ulkatv.UlkaTvUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UlkaTvHubTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun parseCustomerDocInfo_parsesUlkaTvFieldsWithoutConfusingBroadbandStatus() {
    val broadbandOnly =
      CustomerAccountRepository.parseCustomerDocInfo(
        docId = "cust_1",
        data = mapOf("fullName" to "Amit", "status" to "active", "mobile" to "9876543210"),
      )
    assertEquals("", broadbandOnly.ulkaTvStatus)
    assertFalse(broadbandOnly.ulkaTvActive)
    assertEquals("", broadbandOnly.ulkaSubscriberId)

    val withUlka =
      CustomerAccountRepository.parseCustomerDocInfo(
        docId = "cust_2",
        data =
          mapOf(
            "fullName" to "Dinesh",
            "mobile" to "+919876543210",
            "ulkaTvStatus" to "Active",
            "ulkaSubscriberId" to "ULKA-88412",
            "ulkaBoxMac" to "AA:BB:CC:DD:EE:FF",
            "ulkaTvPlan" to "Ulka Family HD 350+",
          ),
      )
    assertEquals("Active", withUlka.ulkaTvStatus)
    assertEquals("ULKA-88412", withUlka.ulkaSubscriberId)
    assertEquals("AA:BB:CC:DD:EE:FF", withUlka.ulkaBoxMac)
    assertEquals("Ulka Family HD 350+", withUlka.ulkaTvPlanName)

    val nested =
      CustomerAccountRepository.parseCustomerDocInfo(
        docId = "cust_3",
        data =
          mapOf(
            "fullName" to "Rohan",
            "ulkaTv" to
              mapOf(
                "active" to true,
                "status" to "activated",
                "subscriberId" to "ULKA-NEST-1",
                "boxMac" to "11:22:33:44:55:66",
                "planName" to "Ulka Starter",
              ),
          ),
      )
    assertTrue(nested.ulkaTvActive)
    assertEquals("activated", nested.ulkaTvStatus)
  }

  @Test
  fun liveTvChannel_validatesActiveAndSafeHttpUrls() {
    assertNull(
      LiveTvChannel.fromFirestoreMap(
        id = "c_inactive",
        data = mapOf("name" to "DD", "streamUrl" to "https://example.com/a.m3u8", "active" to false),
      )
    )
    assertNull(
      LiveTvChannel.fromFirestoreMap(
        id = "c_bad_scheme",
        data = mapOf("name" to "Evil", "streamUrl" to "javascript:alert(1)", "active" to true),
      )
    )
    assertNull(
      LiveTvChannel.fromFirestoreMap(
        id = "c_file_scheme",
        data = mapOf("name" to "Local", "streamUrl" to "file:///etc/passwd", "active" to true),
      )
    )

    val valid =
      LiveTvChannel.fromFirestoreMap(
        id = "c_dd",
        data =
          mapOf(
            "name" to "DD Sahyadri",
            "streamUrl" to "https://stream.example.com/dd.m3u8",
            "category" to "Regional",
            "language" to "Marathi",
            "channelNumber" to 5,
            "active" to true,
          ),
      )
    assertNotNull(valid)
    assertTrue(valid!!.isHlsStream)
    assertEquals("05", valid.displayNumber)
    assertEquals("Regional", valid.category)
  }

  @Test
  fun buildActivationRequestPayload_setsExpectedTypeAndOwnershipFields() {
    val payload =
      UlkaTvRepository.buildActivationRequestPayload(
        customerUid = "uid_123",
        userId = "dinesh_click",
        customerName = "Dinesh Kumar",
        mobile10 = "9876543210",
        phoneE164 = "+919876543210",
        email = "dinesh@example.com",
        ulkaSubscriberId = "ULKA-001",
        ulkaBoxMac = "AA:BB:CC:11:22:33",
      )
    assertEquals("ulkatv_activation", payload["type"])
    assertEquals("uid_123", payload["customerUid"])
    assertEquals("dinesh_click", payload["userId"])
    assertEquals("9876543210", payload["mobile"])
    assertEquals("+919876543210", payload["phone"])
    assertEquals("ULKA-001", payload["ulkaSubscriberId"])
    assertEquals("AA:BB:CC:11:22:33", payload["ulkaBoxMac"])
    assertEquals("pending", payload["status"])
  }

  @Test
  fun ulkaTvHubScreen_displaysNotActivatedStateLauncherButtonsAndEmptyFta() {
    var activationClicks = 0
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "9876543210",
        customerId = "dinesh_click",
        token = "tok",
      )
    val summary =
      CustomerAccountSummary(
        customerName = "Dinesh",
        userId = "dinesh_click",
        mobile = "9876543210",
        ulkaTvStatus = "",
        ulkaSubscriberId = "ULKA-9001",
        ulkaBoxMac = "AA:BB:CC:DD:EE:01",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        UlkaTvHubScreen(
          uiState = UlkaTvUiState(isLoadingChannels = false, channels = emptyList()),
          activeSession = session,
          customerSummary = summary,
          onBackClick = {},
          onLoginClick = {},
          onRequestActivationClick = { activationClicks++ },
          onClearActivationFeedback = {},
          onSelectCategory = {},
          onSelectChannel = {},
          onStepChannel = {},
          onRefreshInstallStatus = {},
        )
      }
    }

    composeTestRule.onNodeWithText("NOT ACTIVATED").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("ulka_request_activation_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(1, activationClicks)
    composeTestRule
      .onNodeWithTag("launch_ulka_lite_button")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("launch_my_ulka_button")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("ulka_fta_empty_state")
      .performScrollTo()
      .assertIsDisplayed()
  }

  @Test
  fun ulkaTvHubScreen_displaysActiveBadgeAndHidesActivationButton() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "9876543210",
        customerId = "amit_click",
        token = "tok",
      )
    val summary =
      CustomerAccountSummary(
        customerName = "Amit",
        userId = "amit_click",
        mobile = "9876543210",
        ulkaTvStatus = "Active",
        ulkaTvActive = true,
        ulkaSubscriberId = "ULKA-5555",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        UlkaTvHubScreen(
          uiState = UlkaTvUiState(isLoadingChannels = false, channels = emptyList()),
          activeSession = session,
          customerSummary = summary,
          onBackClick = {},
          onLoginClick = {},
          onRequestActivationClick = {},
          onClearActivationFeedback = {},
          onSelectCategory = {},
          onSelectChannel = {},
          onStepChannel = {},
          onRefreshInstallStatus = {},
        )
      }
    }

    composeTestRule.onNodeWithText("ACTIVE").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ulka_request_activation_button").assertDoesNotExist()
  }
}
