package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.cctv.CameraPairingMethod
import com.example.cctv.CameraStickerQrParser
import com.example.cctv.CctvApHotspotHelper
import com.example.cctv.CctvBrand
import com.example.cctv.CctvLanDiscoveryHelper
import com.example.cctv.CctvQrAndSnapshotHelper
import com.example.cctv.LensQrFormat
import com.example.data.CctvCamera
import com.example.data.ConnectedWifiDevice
import com.example.data.RouterCommandRepository
import com.example.data.WifiRouterCommandStatus
import com.example.ui.components.CameraWizardSaveRequest
import com.example.ui.screens.SmartCctvEntryCard
import com.example.ui.screens.SmartCctvScreen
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
class SmartCctvSuiteTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun lensQrFormats_andZxingBitmap_generateAllThreeValidPayloads() {
    val wpa = LensQrFormat.WIFI_STANDARD.formatPayload("OneClick_5G", "Fiber@123")
    assertEquals("WIFI:T:WPA;S:OneClick_5G;P:Fiber@123;;", wpa)

    val json = LensQrFormat.JSON_COMPACT.formatPayload("OneClick_5G", "Fiber@123")
    assertTrue(json.contains("\"s\":\"OneClick_5G\""))
    assertTrue(json.contains("\"p\":\"Fiber@123\""))

    val kv = LensQrFormat.KV_SSID_PWD.formatPayload("OneClick_5G", "Fiber@123")
    assertEquals("SSID:OneClick_5G;PWD:Fiber@123", kv)

    val bmp = CctvQrAndSnapshotHelper.generateQrBitmap(wpa, sizePx = 300)
    assertNotNull(bmp)
    assertEquals(300, bmp!!.width)
    assertEquals(300, bmp.height)
  }

  @Test
  fun cameraStickerParser_extractsSerialVerifyCodeAndBrand() {
    val hik = CameraStickerQrParser.parse("SN:DS-2CD2043G2-123456\nVC:ABCDEF\nMAC:aa:bb:cc:dd:ee:ff")
    assertEquals(CctvBrand.HIKVISION, hik.brand)
    assertEquals("DS-2CD2043G2-123456", hik.serialNumber)
    assertEquals("ABCDEF", hik.verifyCode)
    assertEquals("AA:BB:CC:DD:EE:FF", hik.macAddress)

    val json = CameraStickerQrParser.parse("""{"brand":"CP Plus","sn":"CPP998877","vc":"XY1234"}""")
    assertEquals(CctvBrand.CP_PLUS, json.brand)
    assertEquals("CPP998877", json.serialNumber)
    assertEquals("XY1234", json.verifyCode)

    val tapo = CameraStickerQrParser.parse("TAPO_C200 1234567890")
    assertEquals(CctvBrand.TAPO, tapo.brand)
  }

  @Test
  fun apHotspotMatcher_detectsAllSixCameraPrefixes() {
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("Tapo_C200_12AB"))
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("CP_E21A_99"))
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("IPC_12345"))
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("MV4920188"))
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("Qubo_SmartCam"))
    assertTrue(CctvApHotspotHelper.isCameraHotspotSsid("Cam_Outdoor"))
    assertFalse(CctvApHotspotHelper.isCameraHotspotSsid("OneClick_Home_5G"))
    assertEquals(CctvBrand.TAPO, CctvApHotspotHelper.guessBrandFromHotspotSsid("Tapo_C200"))
    assertEquals(CctvBrand.CP_PLUS, CctvApHotspotHelper.guessBrandFromHotspotSsid("CP_Plus_12"))
    assertEquals(CctvBrand.V380, CctvApHotspotHelper.guessBrandFromHotspotSsid("MV12345"))
  }

  @Test
  fun brandPresets_andForwardCameraPayload_matchSpec() {
    assertEquals(
      "rtsp://admin:pass123@192.168.1.50:554/cam/realmonitor?channel=4&subtype=0",
      CctvBrand.CP_PLUS.buildRtspUrl("192.168.1.50", "admin", "pass123", 554, channel = 4),
    )
    assertEquals(
      "rtsp://admin:pass123@192.168.1.60:554/Streaming/Channels/201",
      CctvBrand.HIKVISION.buildRtspUrl("192.168.1.60", "admin", "pass123", 554, channel = 2),
    )
    assertEquals(
      "rtsp://admin:pass123@192.168.1.70:554/stream1",
      CctvBrand.TAPO.buildRtspUrl("192.168.1.70", "admin", "pass123"),
    )

    val extPort = RouterCommandRepository.computeExternalPort(emptySet(), "192.168.1.55")
    assertEquals("10555", extPort)
    val payload =
      RouterCommandRepository.buildForwardCameraPayload(
        userId = "dinesh_click",
        ontSerial = "HWTC12345678",
        cameraIp = "192.168.1.55",
        extPort = extPort,
        intPort = "554",
        cameraName = "Shop DVR",
      )
    assertEquals("forward_camera", payload["action"])
    assertEquals("HWTC12345678", payload["ontSerial"])
    assertEquals("192.168.1.55", payload["cameraIp"])
    assertEquals("10555", payload["extPort"])
    assertEquals("554", payload["intPort"])
    assertEquals("pending", payload["status"])
  }

  @Test
  fun genieAcsHostDiscovery_prioritizesCamerasAndDvrs() {
    val hosts =
      listOf(
        ConnectedWifiDevice(name = "Galaxy-Phone", ip = "192.168.1.12", mac = "11:22:33:44:55:66"),
        ConnectedWifiDevice(name = "CPPlus-DVR-Shop", ip = "192.168.1.88", mac = "AA:BB:CC:11:22:33"),
      )
    val found = CctvLanDiscoveryHelper.discoverFromGenieAcsHosts(hosts)
    assertEquals(2, found.size)
    assertEquals("192.168.1.88", found.first().ip)
    assertEquals(CctvBrand.CP_PLUS, found.first().brand)
    assertEquals(4, found.first().suggestedChannels)
  }

  @Test
  fun smartCctvEntryCard_opensDedicatedScreen() {
    var opened = false
    composeTestRule.setContent {
      OneClickFiberTheme {
        SmartCctvEntryCard(
          cameraCount = 2,
          remoteReadyCount = 2,
          onOpenCctvScreenClick = { opened = true },
        )
      }
    }
    composeTestRule.onNodeWithTag("dashboard_cctv_entry_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_smart_cctv_screen_button").performClick()
    assertTrue(opened)
  }

  @Test
  fun smartCctvScreen_rendersLiveWallAndSixMethodWizard() {
    val cameras =
      listOf(
        CctvCamera(
          id = "c1",
          userId = "dinesh_click",
          cameraName = "Shop Gate",
          location = "Entrance",
          streamUrl = "https://example.com/gate.m3u8",
          brand = "CP Plus",
          cameraIp = "192.168.1.55",
          extPort = "10555",
          remoteAccessEnabled = true,
        ),
        CctvCamera(
          id = "c2",
          userId = "dinesh_click",
          cameraName = "Billing Desk",
          location = "Inside",
          streamUrl = "https://example.com/desk.m3u8",
          brand = "TP-Link Tapo",
          cameraIp = "192.168.1.56",
        ),
      )
    val fwdCmds =
      listOf(
        WifiRouterCommandStatus(
          id = "cmd1",
          userId = "dinesh_click",
          action = "forward_camera",
          cameraIp = "192.168.1.55",
          extPort = "10555",
          intPort = "554",
          status = "completed",
        )
      )

    var backPressed = false
    var savedRequest: CameraWizardSaveRequest? = null

    composeTestRule.setContent {
      OneClickFiberTheme {
        SmartCctvScreen(
          cameras = cameras,
          forwardCommands = fwdCmds,
          defaultWifiSsid = "OneClick_Home_5G",
          connectedRouterHosts = emptyList(),
          onSaveFromWizard = { req -> savedRequest = req },
          onDeleteCamera = {},
          onBackClick = { backPressed = true },
        )
      }
    }

    composeTestRule.onNodeWithTag("smart_cctv_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("smart_cctv_live_grid").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_wall_tile_c1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_wall_tile_c2").assertIsDisplayed()
    composeTestRule.onNodeWithText("4G/5G READY").assertIsDisplayed()

    // Open 6-method wizard
    composeTestRule.onNodeWithTag("cctv_open_wizard_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("cctv_add_wizard_dialog").assertIsDisplayed()

    // Check Method 1 Lens QR auto-filled SSID, 3 QR formats, and beep button
    composeTestRule.onNodeWithTag("cctv_qr_format_wifi_standard").assertIsDisplayed()
    composeTestRule.onNodeWithTag("cctv_qr_format_json_compact").performClick()
    composeTestRule.onNodeWithTag("cctv_qr_format_kv_ssid_pwd").performClick()
    composeTestRule.onNodeWithTag("cctv_heard_beep_button").performScrollTo().assertIsDisplayed()

    // Verify all 6 wizard method tabs exist
    CameraPairingMethod.entries.forEach { method ->
      composeTestRule.onNodeWithTag("cctv_method_tab_${method.storageKey}").performScrollTo().assertIsDisplayed()
    }

    // Switch to Method 6 Brand Preset & save 4-Ch CP Plus DVR
    composeTestRule.onNodeWithTag("cctv_method_tab_brand_preset").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("cctv_wizard_name_input").performScrollTo().performTextInput("Shop DVR")
    composeTestRule.onNodeWithTag("cctv_wizard_ip_input").performScrollTo().performTextClearance()
    composeTestRule.onNodeWithTag("cctv_wizard_ip_input").performTextInput("192.168.1.90")
    composeTestRule.onNodeWithTag("cctv_dvr_ch_4").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("cctv_wizard_save_button").performClick()

    assertNotNull(savedRequest)
    assertEquals("Shop DVR", savedRequest!!.cameraName)
    assertEquals(4, savedRequest!!.streamUrls.size)
    assertEquals("192.168.1.90", savedRequest!!.cameraIp)

    // Close wizard & verify TopAppBar Back button
    composeTestRule.onNodeWithTag("cctv_wizard_close_button").performClick()
    composeTestRule.onNodeWithTag("smart_cctv_back_button").performClick()
    assertTrue(backPressed)
  }
}
