package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.CustomerAccountSummary
import com.example.data.OpticalPowerReading
import com.example.data.OpticalSignalHealth
import com.example.data.RouterCommandStatus
import com.example.data.WifiRouterCommandStatus
import com.example.payment.PaymentGateway
import com.example.ui.components.ChangeWifiSettingsDialog
import com.example.ui.components.LiveOpticalPowerCard
import com.example.ui.components.QuickPlanRechargeHomeCard
import com.example.ui.theme.OneClickFiberTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LiveOpticalPowerCardTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun classifyHealth_matchesExactDbmBandsAndLos() {
    assertEquals(OpticalSignalHealth.OPTIMAL, OpticalPowerReading.classifyHealth(-8.0, "Online"))
    assertEquals(OpticalSignalHealth.OPTIMAL, OpticalPowerReading.classifyHealth(-18.4, "UP"))
    assertEquals(OpticalSignalHealth.OPTIMAL, OpticalPowerReading.classifyHealth(-24.0, "Online"))

    assertEquals(OpticalSignalHealth.WARNING, OpticalPowerReading.classifyHealth(-24.1, "Online"))
    assertEquals(OpticalSignalHealth.WARNING, OpticalPowerReading.classifyHealth(-26.3, "Online"))
    assertEquals(OpticalSignalHealth.WARNING, OpticalPowerReading.classifyHealth(-27.5, "Online"))

    assertEquals(OpticalSignalHealth.CRITICAL, OpticalPowerReading.classifyHealth(-27.6, "Online"))
    assertEquals(OpticalSignalHealth.CRITICAL, OpticalPowerReading.classifyHealth(-31.2, "Online"))
    assertEquals(OpticalSignalHealth.CRITICAL, OpticalPowerReading.classifyHealth(-19.0, "LOS"))
    assertEquals(OpticalSignalHealth.CRITICAL, OpticalPowerReading.classifyHealth(null, "LOS"))
    assertEquals(OpticalSignalHealth.UNKNOWN, OpticalPowerReading.classifyHealth(null, ""))
  }

  @Test
  fun fromFirestoreMap_parsesWifiSsidAndOpticalFieldsSafely() {
    val reading =
      OpticalPowerReading.fromFirestoreMap(
        mapOf(
          "rxPower" to "-25.4 dBm",
          "txPower" to 2.35,
          "ponStatus" to "Online",
          "ontSerial" to "HWTC9988AA11",
          "wifiSsid" to "OneClick_Home_5G",
          "powerUpdatedAt" to System.currentTimeMillis() - 120_000L,
        ),
      )

    assertEquals(-25.4, reading.rxPower!!, 0.001)
    assertEquals(2.35, reading.txPower!!, 0.001)
    assertEquals("Online", reading.ponStatus)
    assertEquals("HWTC9988AA11", reading.ontSerial)
    assertEquals("OneClick_Home_5G", reading.wifiSsid)
    assertNotNull(reading.powerUpdatedAt)
    assertEquals(OpticalSignalHealth.WARNING, reading.health)
    assertTrue(reading.needsTechnician)
  }

  @Test
  fun wifiRouterCommand_validatesInputsAndRedactsAnyIpInStatusMessage() {
    assertNotNull(WifiRouterCommandStatus.validateWifiInputs("", "Password123"))
    assertNotNull(WifiRouterCommandStatus.validateWifiInputs("A".repeat(33), "Password123"))
    assertNotNull(WifiRouterCommandStatus.validateWifiInputs("HomeWiFi", "short"))
    assertNull(WifiRouterCommandStatus.validateWifiInputs("OneClick_5G", "StrongPass#2026"))

    val cmd =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_101",
        data =
          mapOf(
            "userId" to "OCF_1001",
            "ontSerial" to "HWTC9988AA11",
            "action" to "update_wifi",
            "newSsid" to "OneClick_5G",
            "newPassword" to "SuperSecretPass!",
            "status" to "failed",
            "statusMessage" to "Timeout reaching 192.168.100.1:7547",
          ),
      )
    assertNotNull(cmd)
    assertEquals(RouterCommandStatus.FAILED, cmd?.normalizedStatus)
    assertEquals("OneClick_5G", cmd?.newSsid)
    assertFalse(cmd?.statusMessage.orEmpty().contains("192.168"))
    assertTrue(cmd?.statusMessage.orEmpty().contains("[server]"))
  }

  @Test
  fun optimalSignal_showsWifiSsidAndHidesFiberCutButton() {
    val reading =
      OpticalPowerReading(
        rxPower = -18.2,
        txPower = 2.4,
        ponStatus = "Online",
        ontSerial = "HWTC12345678",
        wifiSsid = "OneClick_Flat304",
      )
    assertFalse(reading.needsTechnician)

    var wifiClicked = false
    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOpticalPowerCard(
            reading = reading,
            onChangeWifiClick = { wifiClicked = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("live_optical_power_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("optical_power_meter_bar").assertIsDisplayed()
    composeTestRule.onNodeWithText("-18.2 dBm").assertIsDisplayed()
    composeTestRule.onNodeWithText("GOOD SIGNAL").assertIsDisplayed()
    composeTestRule.onNodeWithText("HWTC12345678").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("OneClick_Flat304").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("optical_power_raise_ticket_button").assertDoesNotExist()
    composeTestRule
      .onNodeWithTag("change_wifi_settings_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(wifiClicked)
  }

  @Test
  fun amberAndLosSignals_showRaiseFiberCutTicketAndLiveWifiCommandTransitions() {
    val commandState =
      mutableStateOf(
        WifiRouterCommandStatus(
          id = "cmd_1",
          userId = "OCF_1001",
          ontSerial = "ZTEG55443322",
          newSsid = "MyNewFiber5G",
          status = "pending",
        ),
      )
    var clickedReading: OpticalPowerReading? = null
    val reading =
      OpticalPowerReading(
        rxPower = -25.8,
        txPower = 1.9,
        ponStatus = "Online",
        ontSerial = "ZTEG55443322",
        wifiSsid = "OldWiFi",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOpticalPowerCard(
            reading = reading,
            latestWifiCommand = commandState.value,
            onBookTechnicianClick = { clickedReading = it },
          )
        }
      }
    }

    composeTestRule.onNodeWithText("WEAK SIGNAL").assertIsDisplayed()
    composeTestRule.onNodeWithText("PENDING").performScrollTo().assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("optical_power_raise_ticket_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertEquals(reading, clickedReading)

    commandState.value = commandState.value.copy(status = "completed")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("COMPLETED").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun losStatus_showsCriticalAlertAndRaisesFiberCutTicket() {
    var clicked = false
    val reading =
      OpticalPowerReading(
        rxPower = null,
        txPower = null,
        ponStatus = "LOS",
        ontSerial = "GPON00112233",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOpticalPowerCard(
            reading = reading,
            onBookTechnicianClick = { clicked = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithText("LOS • NO SIGNAL").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("optical_power_raise_ticket_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(clicked)
    assertTrue(reading.buildTechnicianTicketDescription().contains("GPON00112233"))
  }

  @Test
  fun changeWifiDialog_validatesPasswordLengthThenSubmitsCleanValues() {
    var submittedSsid: String? = null
    var submittedPassword: String? = null

    composeTestRule.setContent {
      OneClickFiberTheme {
        ChangeWifiSettingsDialog(
          currentSsid = "OldHomeWiFi",
          ontSerial = "HWTC12345678",
          latestCommand = null,
          isSubmitting = false,
          submitError = null,
          submittedCommandId = null,
          onSubmit = { ssid, pass ->
            submittedSsid = ssid
            submittedPassword = pass
          },
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("wifi_dialog_password_input").performTextInput("1234")
    composeTestRule.onNodeWithTag("wifi_dialog_submit_button").performClick()
    composeTestRule.onNodeWithTag("wifi_dialog_error").assertIsDisplayed()
    assertNull(submittedSsid)

    composeTestRule.onNodeWithTag("wifi_dialog_ssid_input").performTextClearance()
    composeTestRule.onNodeWithTag("wifi_dialog_ssid_input").performTextInput("OneClick_New_5G")
    composeTestRule.onNodeWithTag("wifi_dialog_password_input").performTextClearance()
    composeTestRule.onNodeWithTag("wifi_dialog_password_input").performTextInput("FiberFast2026")
    composeTestRule.onNodeWithTag("wifi_dialog_submit_button").performClick()

    assertEquals("OneClick_New_5G", submittedSsid)
    assertEquals("FiberFast2026", submittedPassword)
  }

  @Test
  fun quickPlanRechargeCard_showsVerifiedAccountAndOnlyEnabledGateways() {
    var ctaClicked = false
    val summary =
      CustomerAccountSummary(
        customerName = "Roshan Upadhyay",
        userId = "OCF_1001",
        mobile = "9876543210",
        expiryDate = java.util.Date(1_800_000_000_000L),
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          QuickPlanRechargeHomeCard(
            summary = summary,
            enabledGateways = listOf(PaymentGateway.PAYU, PaymentGateway.UPI_QR),
            onStartRechargeClick = { ctaClicked = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("quick_plan_recharge_home_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Roshan Upadhyay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_gateway_chip_payu").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_gateway_chip_upi_qr").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_gateway_chip_razorpay").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_gateway_chip_easebuzz").assertDoesNotExist()
    composeTestRule
      .onNodeWithTag("quick_plan_recharge_cta_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(ctaClicked)
  }
}
