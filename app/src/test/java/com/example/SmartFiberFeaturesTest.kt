package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AiDiagnosisSeverity
import com.example.data.AiEngineerDiagnosis
import com.example.data.AiEngineerUiState
import com.example.data.AiFiberEngineerRepository
import com.example.data.AiRecommendedAction
import com.example.data.CctvCamera
import com.example.data.CctvStreamType
import com.example.data.FiberEngineerTelemetrySnapshot
import com.example.data.FiberSymptomPreset
import com.example.data.LatencyTier
import com.example.data.PingMeasurementResult
import com.example.data.WifiRouterCommandStatus
import com.example.ui.components.AiFiberEngineerCard
import com.example.ui.components.SmartCctvHubCard
import com.example.ui.components.TurboGamingModeCard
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
class SmartFiberFeaturesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun buildTelemetryPrompt_includesLiveMetricsAndStripsIps() {
    val snapshot =
      FiberEngineerTelemetrySnapshot(
        userId = "dinesh_click",
        rxPowerText = "-28.4 dBm",
        rxPowerDbm = -28.4,
        txPowerText = "+2.1 dBm",
        ponStatus = "LOS",
        signalHealthLabel = "CRITICAL • LOW",
        isLosOrWeakSignal = true,
        ponPort = "PON 0/2",
        onuId = "14",
        ontSerial = "HWTC99887766",
        wifiSsid = "OneClick_Home_5G",
        connectedDeviceCount = 6,
        connectedDeviceNames = listOf("Pixel 9 (5GHz)", "Smart TV"),
        planName = "200 Mbps Superfast",
        speedMbps = 200,
        planStatusLabel = "ACTIVE",
        expiryDateLabel = "15 Nov 2026",
        daysRemaining = 19,
        gamingModeEnabled = false,
        livePingMs = 42,
      )

    val prompt =
      AiFiberEngineerRepository.buildTelemetryPrompt(
        question = "Why is my router 10.20.30.40 blinking red?",
        snapshot = snapshot,
      )

    assertTrue(prompt.contains("-28.4 dBm"))
    assertTrue(prompt.contains("6 (Pixel 9 (5GHz), Smart TV)"))
    assertTrue(prompt.contains("Days Remaining: 19"))
    assertTrue(prompt.contains("42 ms"))
    assertFalse("IP addresses must be stripped before reaching Gemini prompt", prompt.contains("10.20.30.40"))
  }

  @Test
  fun parseDiagnosisJson_mapsBilingualTextAndRecommendedAction() {
    val raw =
      """
      {
        "severity": "CRITICAL",
        "rootCauseTitle": "Optical Fiber Signal Drop (-29.1 dBm)",
        "explanationEn": "Your router Rx power is -29.1 dBm which indicates a fiber bend or cut.",
        "explanationHi": "Aapke fiber wire mein signal kam aa raha hai (-29.1 dBm). Technician check karega.",
        "recommendedAction": "RAISE_TECH_TICKET",
        "actionButtonLabel": "Book Fiber Technician",
        "quickTips": ["Check yellow fiber patch cord", "Avoid tight bends"]
      }
      """.trimIndent()

    val parsed = AiFiberEngineerRepository.parseDiagnosisJson(raw)

    assertEquals(AiDiagnosisSeverity.CRITICAL, parsed.severity)
    assertEquals("Optical Fiber Signal Drop (-29.1 dBm)", parsed.rootCauseTitle)
    assertTrue(parsed.explanationHi.contains("Technician"))
    assertEquals(AiRecommendedAction.RAISE_TECH_TICKET, parsed.recommendedAction)
    assertEquals("Book Fiber Technician", parsed.actionButtonLabel)
    assertEquals(2, parsed.quickTips.size)
  }

  @Test
  fun parseRouterCommands_distinguishesRebootAndGamingModeActions() {
    val gamingDoc =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_game_1",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "ontSerial" to "48575443AABB1122",
            "action" to "set_gaming_mode",
            "enabled" to true,
            "status" to "pending",
          ),
        expectedAction = WifiRouterCommandStatus.ACTION_SET_GAMING_MODE,
      )
    assertNotNull(gamingDoc)
    assertEquals(true, gamingDoc!!.enabled)
    assertEquals("PENDING", gamingDoc.statusBadgeLabel)

    val rebootDoc =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_reboot_1",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "ontSerial" to "48575443AABB1122",
            "action" to "reboot_router",
            "status" to "completed",
          ),
        expectedAction = WifiRouterCommandStatus.ACTION_REBOOT_ROUTER,
      )
    assertNotNull(rebootDoc)
    assertEquals("COMPLETED", rebootDoc!!.statusBadgeLabel)

    val mismatch =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_reboot_1",
        data = mapOf("action" to "reboot_router", "status" to "pending"),
        expectedAction = WifiRouterCommandStatus.ACTION_SET_GAMING_MODE,
      )
    assertNull(mismatch)
  }

  @Test
  fun pingMeasurementResult_classifiesLatencyTiersCorrectly() {
    assertEquals(LatencyTier.IDLE, PingMeasurementResult().tier)
    assertEquals(LatencyTier.ULTRA_LOW, PingMeasurementResult(avgMs = 14).tier)
    assertEquals(LatencyTier.GOOD_WFH, PingMeasurementResult(avgMs = 38).tier)
    assertEquals(LatencyTier.HIGH, PingMeasurementResult(avgMs = 95).tier)
    assertEquals(
      LatencyTier.UNREACHABLE,
      PingMeasurementResult(errorMessage = "Network unreachable").tier,
    )
  }

  @Test
  fun cctvCamera_validatesInputsAndClassifiesStreamTypes() {
    assertNotNull(CctvCamera.validateInputs("A", "Gate", "rtsp://192.168.1.55:554/stream1"))
    assertNotNull(CctvCamera.validateInputs("Main Gate", "Outside", "ftp://bad-scheme/live"))
    assertNull(CctvCamera.validateInputs("Shop Counter", "Ulhasnagar Shop", "rtsp://192.168.1.88:554/h264"))
    assertNull(CctvCamera.validateInputs("Porch Cam", "Home", "https://cam.oneclick.local/live.m3u8"))

    val rtspCam =
      CctvCamera.fromFirestoreDoc(
        id = "cam_1",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "cameraName" to "Front Gate",
            "location" to "Main Entrance",
            "streamUrl" to "rtsp://192.168.1.50:554/live",
          ),
      )
    val hlsCam =
      CctvCamera.fromFirestoreDoc(
        id = "cam_2",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "cameraName" to "Shop Cam",
            "location" to "Counter",
            "streamUrl" to "https://cdn.example.com/cam/index.m3u8",
          ),
      )
    assertNotNull(rtspCam)
    assertEquals(CctvStreamType.RTSP, rtspCam!!.streamType)
    assertNotNull(hlsCam)
    assertEquals(CctvStreamType.HLS, hlsCam!!.streamType)
  }

  @Test
  fun aiFiberEngineerCard_displaysDiagnosisAndTriggersSymptomAndAutoFix() {
    var selectedSymptom: FiberSymptomPreset? = null
    var triggeredAction: AiRecommendedAction? = null

    val diagnosis =
      AiEngineerDiagnosis(
        severity = AiDiagnosisSeverity.ATTENTION,
        rootCauseTitle = "Router Cache Congestion Detected",
        explanationEn = "Optical signal is strong (-18.4 dBm), but 11 Wi-Fi devices are active.",
        explanationHi = "Aapka fiber signal bilkul sahi hai (-18.4 dBm). Router reboot karne se speed fast ho jayegi.",
        recommendedAction = AiRecommendedAction.REBOOT_ROUTER,
        actionButtonLabel = "Auto-Fix: Reboot Router",
        quickTips = listOf("Wait 60 seconds after reboot", "Reconnect to 5GHz Wi-Fi"),
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          AiFiberEngineerCard(
            telemetry =
              FiberEngineerTelemetrySnapshot(
                rxPowerText = "-18.4 dBm",
                connectedDeviceCount = 11,
                daysRemaining = 24,
              ),
            aiState = AiEngineerUiState.Success("Net Slow / Buffering", diagnosis),
            onAskQuestion = {},
            onSelectSymptom = { selectedSymptom = it },
            onTriggerAutoFix = { triggeredAction = it },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("ai_fiber_engineer_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("Router Cache Congestion Detected").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("ai_symptom_high_ping").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("ai_engineer_autofix_button").performScrollTo().performClick()

    assertEquals(FiberSymptomPreset.HIGH_PING, selectedSymptom)
    assertEquals(AiRecommendedAction.REBOOT_ROUTER, triggeredAction)
  }

  @Test
  fun turboGamingModeCard_displaysPingAndTogglesSwitch() {
    var toggledTo: Boolean? = null
    var pingChecks = 0

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          TurboGamingModeCard(
            isGamingModeEnabled = false,
            isSubmittingToggle = false,
            pingResult = PingMeasurementResult(minMs = 12, avgMs = 16, maxMs = 21, jitterMs = 3),
            isMeasuringPing = false,
            onToggleGamingMode = { toggledTo = it },
            onMeasurePingClick = { pingChecks++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("turbo_gaming_mode_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("16 ms").assertIsDisplayed()
    composeTestRule.onNodeWithText("ULTRA LOW PING").assertIsDisplayed()
    composeTestRule.onNodeWithTag("turbo_gaming_mode_switch").performClick()
    composeTestRule.onNodeWithTag("turbo_gaming_test_ping_button").performClick()

    assertEquals(true, toggledTo)
    assertEquals(1, pingChecks)
  }

  @Test
  fun smartCctvHubCard_rendersCamerasGridAndOpensAddDialog() {
    val cameras =
      listOf(
        CctvCamera(
          id = "c1",
          userId = "dinesh_click",
          cameraName = "Main Gate Cam",
          location = "Home Entrance",
          streamUrl = "rtsp://192.168.1.40:554/stream1",
        ),
        CctvCamera(
          id = "c2",
          userId = "dinesh_click",
          cameraName = "Shop Counter",
          location = "Kalyan Shop",
          streamUrl = "https://example.com/shop.m3u8",
        ),
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SmartCctvHubCard(
            cameras = cameras,
            onAddCamera = { _, _, _ -> },
            onDeleteCamera = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("smart_cctv_hub_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cctv_camera_grid").assertIsDisplayed()
    composeTestRule.onNodeWithText("Main Gate Cam").assertIsDisplayed()
    composeTestRule.onNodeWithText("Shop Counter").assertIsDisplayed()

    composeTestRule.onNodeWithTag("cctv_add_camera_button").performClick()
    composeTestRule.onNodeWithTag("cctv_input_name").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cctv_save_button").assertIsDisplayed()
  }
}
