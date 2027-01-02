package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.auth.OtpAuthClient
import com.example.data.CustomerAccountSummary
import com.example.data.OpticalPowerReading
import com.example.data.PaymentRecord
import com.example.data.PlanHealthStatus
import com.example.payment.PaymentGateway
import com.example.payment.ReceiptAlertClient
import com.example.ui.auth.CustomerLoginMode
import com.example.ui.auth.CustomerLoginUiState
import com.example.ui.components.LiveOpticalPowerCard
import com.example.ui.components.QuickPlanRechargeHomeCard
import com.example.ui.screens.CustomerLoginScreen
import com.example.ui.theme.OneClickFiberTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Date
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class CustomerLoginAndDashboardUpgradeTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun customerLoginScreen_showsTwoModesAndBookNewConnectionButton() {
    var selectedMode: CustomerLoginMode? = null
    var bookedNew = false

    composeTestRule.setContent {
      OneClickFiberTheme {
        CustomerLoginScreen(
          uiState = CustomerLoginUiState(loginMode = CustomerLoginMode.MOBILE),
          onBackClick = {},
          onLoginModeSelect = { selectedMode = it },
          onIdentifierChange = {},
          onIdentifierFocusChange = {},
          onSendOtp = {},
          onResendOtp = {},
          onOtpChange = {},
          onOtpFocusChange = {},
          onVerifyOtp = {},
          onEditIdentifier = {},
          onBookNewConnectionClick = { bookedNew = true },
          showBackButton = false,
        )
      }
    }

    composeTestRule.onNodeWithTag("login_mode_mobile").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_mode_email").assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_mode_userid").performScrollTo().performClick()
    assertEquals(CustomerLoginMode.USER_ID, selectedMode)
    composeTestRule.onNodeWithTag("login_mode_email").performScrollTo().performClick()
    assertEquals(CustomerLoginMode.EMAIL, selectedMode)

    composeTestRule.onNodeWithTag("switch_to_email_otp_button").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("login_book_new_connection_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(bookedNew)
  }

  @Test
  fun customerLoginScreen_showsResolvedAccountBannerWithMaskedMobileAfterOtpSent() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        CustomerLoginScreen(
          uiState = CustomerLoginUiState(
            loginMode = CustomerLoginMode.USER_ID,
            identifier = "dinesh_click",
            otpSent = true,
            resolvedCustomerName = "Dinesh Kumar",
            resolvedUserId = "dinesh_click",
            resolvedMaskedMobile = OtpAuthClient.maskMobile("9876543210"),
          ),
          onBackClick = {},
          onLoginModeSelect = {},
          onIdentifierChange = {},
          onIdentifierFocusChange = {},
          onSendOtp = {},
          onResendOtp = {},
          onOtpChange = {},
          onOtpFocusChange = {},
          onVerifyOtp = {},
          onEditIdentifier = {},
          showBackButton = false,
        )
      }
    }

    composeTestRule.onNodeWithTag("login_resolved_account_banner").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Dinesh Kumar").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("ID: dinesh_click • +91 ••••••3210").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun oltOnusV2Parsing_mergesFieldsAndStripsIpAddresses() {
    val base = OpticalPowerReading(
      ontSerial = "HWTC12345678",
      wifiSsid = "OneClick_Home_5G",
    )
    val oltDoc = OpticalPowerReading.fromFirestoreMap(
      data = mapOf(
        "mac" to "84:F9:49:52:71:D8",
        "rxPower" to -19.2,
        "txPower" to 2.1,
        "status" to "Online",
        "pon" to "0/1/2 (192.168.1.10)",
        "onuId" to 7,
        "oltIp" to "45.195.129.231",
      ),
      sourceCollection = "olt_onus_v2",
    )

    val merged = base.mergeOltOnu(oltDoc)
    assertEquals(-19.2, merged.rxPower!!, 0.01)
    assertEquals(2.1, merged.txPower!!, 0.01)
    assertEquals("Online", merged.ponStatus)
    assertEquals("7", merged.onuId)
    assertEquals("OneClick_Home_5G", merged.wifiSsid)
    assertEquals("84:F9:49:52:71:D8", merged.onuMac)
    assertFalse("OLT IP must never be exposed in PON field", merged.pon.contains("192.168"))
    assertFalse("Server IP must never appear in ticket description", merged.buildTechnicianTicketDescription().contains("45.195"))
  }

  @Test
  fun liveOpticalPowerCard_displaysPonPortAndOnuId() {
    val reading = OpticalPowerReading(
      rxPower = -18.5,
      txPower = 2.0,
      ponStatus = "Online",
      ontSerial = "HWTC12345678",
      pon = "PON 0/2/1",
      onuId = "12",
      wifiSsid = "OneClick_5G",
      sourceCollection = "olt_onus_v2",
    )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOpticalPowerCard(reading = reading)
        }
      }
    }

    composeTestRule.onNodeWithTag("optical_power_pon_port_value").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("optical_power_onu_id_value").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("PON 0/2/1").assertIsDisplayed()
    composeTestRule.onNodeWithText("12").assertIsDisplayed()
  }

  @Test
  fun quickPlanRechargeCard_showsCurrentPlanExpiryAndRemainingDays() {
    val expiry = Date(System.currentTimeMillis() + TimeUnit.DAYS.toMillis(14))
    val summary = CustomerAccountSummary(
      customerName = "Dinesh Kumar",
      userId = "dinesh_click",
      mobile = "9876543210",
      activePlanName = "100 Mbps Unlimited",
      speedMbps = 100,
      expiryDate = expiry,
      daysRemaining = 14,
      status = PlanHealthStatus.ACTIVE,
    )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          QuickPlanRechargeHomeCard(
            summary = summary,
            enabledGateways = listOf(PaymentGateway.PAYU, PaymentGateway.RAZORPAY),
            onStartRechargeClick = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("quick_recharge_current_plan_text").assertIsDisplayed()
    composeTestRule.onNodeWithText("100 Mbps Unlimited").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_recharge_days_remaining_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("14 days left").assertIsDisplayed()
    composeTestRule.onNodeWithTag("quick_recharge_expiry_date_text").assertIsDisplayed()
  }

  @Test
  fun receiptWording_containsNoWordExtra() {
    val payment = PaymentRecord(
      id = "inv_1",
      invoiceNo = "OCF-INV-1001",
      customerName = "Dinesh Kumar",
      userId = "dinesh_click",
      mobile = "9876543210",
      planName = "100 Mbps Unlimited",
      amount = 650.0,
      status = "PAID",
      isExtraBill = true,
    )

    val whatsappMessage = ReceiptAlertClient.buildWhatsAppReceiptMessage(payment)
    assertFalse("WhatsApp receipt must not contain word Extra", whatsappMessage.contains("extra", ignoreCase = true))
    assertFalse("Bill category label must not contain word Extra", payment.displayBillCategoryLabel.contains("extra", ignoreCase = true))
    assertTrue(whatsappMessage.contains("All-Inclusive"))
  }
}
