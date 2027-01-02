package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.AreaOutageBroadcast
import com.example.data.BillingLedgerRecord
import com.example.data.BookingRepository
import com.example.data.CustomerLogTracker
import com.example.data.PaymentRecord
import com.example.data.RouterCommandRepository
import com.example.data.WifiRouterCommandStatus
import com.example.security.PiiRedactor
import com.example.wifi.RoomWifiScanResult
import com.example.wifi.WifiScanRoom
import kotlinx.coroutines.runBlocking
import com.example.ui.components.BillingLedgerCard
import com.example.ui.screens.OneClickHomeScreen
import com.example.ui.theme.OneClickFiberTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditHardeningTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun piiRedactor_masksPhonesEmailsOtpsAndCameraCredentials() {
    val raw =
      "Dispatching otp=482910 to +919876543210 (roshan.test@gmail.com) for rtsp://admin:SuperSecret@192.168.1.55:554/stream1"
    val redacted = PiiRedactor.redact(raw)

    assertFalse("OTP must be redacted", redacted.contains("482910"))
    assertFalse("Phone must be redacted", redacted.contains("9876543210"))
    assertFalse("Email local part must be redacted", redacted.contains("roshan.test@"))
    assertFalse("Camera password must be redacted", redacted.contains("SuperSecret"))
    assertTrue("Masked phone suffix kept", redacted.contains("******3210"))
    assertTrue("Masked email domain kept", redacted.contains("r***@gmail.com"))
    assertTrue("RTSP host kept without credentials", redacted.contains("rtsp://***:***@192.168.1.55:554"))
  }

  @Test
  fun billingLedgerRecord_mapsPlanBonusAndBalanceDueStatusCorrectly() {
    val dueRecord =
      BillingLedgerRecord(
        id = "led_1",
        invoiceNo = "OCI-2027-0042",
        customerUid = "dinesh_click",
        customerPhone = "9876543210",
        customerName = "Dinesh Kumar",
        speedMbps = 200,
        baseMonths = 6,
        extraFreeMonths = 3,
        totalAmount = 3000.0,
        paidAmount = 1000.0,
        balanceDue = 2000.0,
        promiseDate = "15 Jan 2027",
        status = "Partial",
      )

    assertEquals("BALANCE DUE", dueRecord.displayStatus)
    assertTrue(dueRecord.hasBalanceDue)
    assertTrue(dueRecord.displayPlanWithBonus.contains("200 Mbps"))
    assertTrue(dueRecord.displayPlanWithBonus.contains("6 Mo + 3 Free Mo"))

    val mapped = dueRecord.toPaymentRecord()
    assertEquals("BALANCE DUE", mapped.displayStatusLabel)
    assertTrue(mapped.isPendingStatus)
    assertEquals(2000.0, mapped.balanceDue, 0.001)
    assertEquals(1000.0, mapped.paidAmount, 0.001)
    assertEquals("15 Jan 2027", mapped.promiseDate)
    assertEquals(6, mapped.baseMonths)
    assertEquals(3, mapped.extraFreeMonths)

    val paidRecord = dueRecord.copy(paidAmount = 3000.0, balanceDue = 0.0, status = "Paid")
    assertEquals("PAID", paidRecord.displayStatus)
    assertFalse(paidRecord.hasBalanceDue)
    assertEquals("PAID", paidRecord.toPaymentRecord().displayStatusLabel)
    assertFalse(paidRecord.toPaymentRecord().isPendingStatus)
  }

  @Test
  fun billingLedgerCard_validatesTwelveDigitUtrAndOpensBalanceDuePdfRecord() {
    var viewedPayment: PaymentRecord? = null
    var submittedArgs: Pair<String, String>? = null

    val record =
      BillingLedgerRecord(
        id = "inv_99",
        invoiceNo = "OCI-2027-0099",
        customerUid = "dinesh_click",
        speedMbps = 100,
        baseMonths = 3,
        extraFreeMonths = 1,
        totalAmount = 1500.0,
        paidAmount = 500.0,
        balanceDue = 1000.0,
        promiseDate = "20 Jan 2027",
        status = "Partial",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        BillingLedgerCard(
          ledgerRecords = listOf(record),
          onPayRemainingBalance = { ledgerId, _, utr, _ ->
            submittedArgs = ledgerId to utr
          },
          onViewInvoiceClick = { viewedPayment = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("billing_ledger_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("billing_ledger_status_inv_99").assertIsDisplayed()
    composeTestRule.onNodeWithText("Due Date: 20 Jan 2027").assertIsDisplayed()

    composeTestRule.onNodeWithTag("view_invoice_button_inv_99").performClick()
    val captured = viewedPayment
    assertNotNull(captured)
    assertEquals("BALANCE DUE", captured?.displayStatusLabel)
    assertEquals(1000.0, captured?.balanceDue ?: 0.0, 0.001)

    composeTestRule.onNodeWithTag("pay_balance_button_inv_99").performClick()
    composeTestRule.onNodeWithTag("pay_utr_input").performTextInput("12345")
    composeTestRule.onNodeWithTag("confirm_pay_balance_button").performClick()
    composeTestRule.onNodeWithTag("pay_balance_error_text").assertIsDisplayed()
    assertEquals(null, submittedArgs)

    composeTestRule.onNodeWithTag("pay_utr_input").performTextInput("6789012")
    composeTestRule.onNodeWithTag("confirm_pay_balance_button").performClick()
    assertEquals("inv_99" to "123456789012", submittedArgs)
  }

  @Test
  fun homeScreen_showsPendingBalanceAndOutageBannerForLoggedInUser() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = "9876543210",
        customerId = "dinesh_click",
        token = "tok_test",
      )
    val ledger =
      BillingLedgerRecord(
        id = "due_home",
        invoiceNo = "OCI-2027-0105",
        customerUid = "dinesh_click",
        speedMbps = 200,
        baseMonths = 10,
        extraFreeMonths = 7,
        totalAmount = 5000.0,
        paidAmount = 2000.0,
        balanceDue = 3000.0,
        promiseDate = "25 Jan 2027",
        status = "Partial",
      )
    val outage =
      AreaOutageBroadcast(
        id = "out_home",
        areaName = "Ulhasnagar Camp 4",
        isActive = true,
        issueType = "Main Fiber Cut",
        etaTime = "5:00 PM",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        OneClickHomeScreen(
          versionName = "1.0.0",
          activeSession = session,
          activeAreaOutages = listOf(outage),
          billingLedgerRecords = listOf(ledger),
        )
      }
    }

    composeTestRule.onNodeWithTag("area_outage_broadcast_card_out_home").assertIsDisplayed()
    composeTestRule.onNodeWithTag("billing_ledger_card").assertExists()
    composeTestRule.onNodeWithTag("billing_ledger_balance_due_home").assertExists()
  }

  @Test
  fun routerCommandRepository_rejectsDisallowedActions() = runBlocking {
    assertEquals(
      setOf("update_wifi", "refresh_router", "reboot_router", "set_gaming_mode", "forward_camera"),
      WifiRouterCommandStatus.ALLOWED_ACTIONS,
    )
    val repo = RouterCommandRepository(firestore = null)
    val result =
      repo.submitSimpleActionCommand(
        userId = "cust_1",
        ontSerial = "ONT123",
        action = "wipe_factory_reset",
      )
    assertTrue("Unknown router action must fail", result.isFailure)
    assertTrue(
      result.exceptionOrNull()?.message?.contains("Unsupported") == true,
    )
  }

  @Test
  fun billingLedgerCard_rendersLoadingOfflineErrorRetryAndEmptyStates() {
    var retried = false
    composeTestRule.setContent {
      OneClickFiberTheme {
        BillingLedgerCard(
          ledgerRecords = emptyList(),
          isLoading = false,
          loadError = "Unable to sync billing ledger right now. Please try again.",
          isOffline = true,
          onRetryClick = { retried = true },
          onPayRemainingBalance = { _, _, _, _ -> },
          onViewInvoiceClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("billing_ledger_offline_banner").assertIsDisplayed()
    composeTestRule.onNodeWithTag("billing_ledger_error").assertIsDisplayed()
    composeTestRule.onNodeWithTag("billing_ledger_retry_button").performClick()
    assertTrue("Retry callback must fire", retried)
  }

  @Test
  fun billingLedgerCard_rendersLoadingAndEmptyStates() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        BillingLedgerCard(
          ledgerRecords = emptyList(),
          isLoading = true,
          showEmptyState = true,
          onPayRemainingBalance = { _, _, _, _ -> },
          onViewInvoiceClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("billing_ledger_loading").assertIsDisplayed()
  }

  @Test
  fun billingLedgerCard_rendersEmptyStateWhenHealthy() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        BillingLedgerCard(
          ledgerRecords = emptyList(),
          isLoading = false,
          showEmptyState = true,
          onPayRemainingBalance = { _, _, _, _ -> },
          onViewInvoiceClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("billing_ledger_empty").assertIsDisplayed()
  }

  @Test
  fun customerLogTracker_skipsFirestoreWriteWhenUnauthenticated() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<OneClickApplication>()
    var firestoreProviderCalls = 0
    val tracker =
      CustomerLogTracker(
        appContext = context,
        firestoreProvider = {
          firestoreProviderCalls++
          null
        },
        authUserProvider = { null },
      )

    val wrote =
      tracker.writeLogDocument(
        intent = "App Opened",
        screenName = "Home",
        typedText = "",
        selectedPlan = null,
        userIdOverride = null,
        customerNameOverride = null,
        mobileOverride = null,
        locationOverride = null,
      )

    assertFalse("Unauthenticated customer_logs write must be skipped", wrote)
    assertEquals("Firestore provider must not be invoked while unauthenticated", 0, firestoreProviderCalls)
  }

  @Test
  fun buildMeshExtenderPayload_includesRequiredNameAndPhoneForFirestoreRules() {
    val payload =
      BookingRepository.buildMeshExtenderPayload(
        userId = "OCF_1001",
        customerName = "Rohan Sharma",
        mobile = "9876543210",
        weakRoomScans =
          listOf(
            RoomWifiScanResult(
              room = WifiScanRoom.BALCONY,
              rssiDbm = -79,
              signalPercent = 42,
              linkSpeedMbps = 39,
              bandLabel = "2.4 GHz Long-Range",
              frequencyMhz = 2412,
            )
          ),
      )

    assertEquals("Rohan Sharma", payload["name"])
    assertEquals("9876543210", payload["phone"])
    assertEquals("mesh_extender", payload["type"])
  }
}
