package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.BookingRepository
import com.example.ui.screens.WifiRadarScreen
import com.example.ui.theme.OneClickFiberTheme
import com.example.ui.wifi.WifiDeadZoneUiState
import com.example.wifi.RoomSignalStatus
import com.example.wifi.RoomWifiScanResult
import com.example.wifi.WifiScanRoom
import com.example.wifi.WifiSignalReading
import com.example.wifi.WifiSignalTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WifiDeadZoneDetectorTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun roomSignalThreshold_flagsWeakBelowMinus72DbmOrBelow50Percent() {
    assertTrue(RoomWifiScanResult.isDeadZoneSignal(rssiDbm = -73, signalPercent = 54))
    assertTrue(RoomWifiScanResult.isDeadZoneSignal(rssiDbm = -68, signalPercent = 49))
    assertFalse(RoomWifiScanResult.isDeadZoneSignal(rssiDbm = -72, signalPercent = 50))
    assertFalse(RoomWifiScanResult.isDeadZoneSignal(rssiDbm = -70, signalPercent = 60))
    assertFalse(RoomWifiScanResult.isDeadZoneSignal(rssiDbm = -52, signalPercent = 96))

    val strongRoom =
      RoomWifiScanResult(
        room = WifiScanRoom.LIVING_ROOM,
        rssiDbm = -52,
        signalPercent = 96,
        linkSpeedMbps = 866,
        bandLabel = "5 GHz Ultra-Fast",
        frequencyMhz = 5180,
      )
    assertEquals(RoomSignalStatus.STRONG, strongRoom.status)
    assertFalse(strongRoom.isWeakOrDeadZone)

    val fairRoom =
      RoomWifiScanResult(
        room = WifiScanRoom.MASTER_BEDROOM,
        rssiDbm = -70,
        signalPercent = 60,
        linkSpeedMbps = 260,
        bandLabel = "5 GHz Ultra-Fast",
        frequencyMhz = 5200,
      )
    assertEquals(RoomSignalStatus.FAIR, fairRoom.status)
    assertFalse(fairRoom.isWeakOrDeadZone)

    val weakRoom =
      RoomWifiScanResult(
        room = WifiScanRoom.BALCONY,
        rssiDbm = -78,
        signalPercent = 44,
        linkSpeedMbps = 72,
        bandLabel = "2.4 GHz Long-Range",
        frequencyMhz = 2437,
      )
    assertEquals(RoomSignalStatus.WEAK_DEAD_ZONE, weakRoom.status)
    assertTrue(weakRoom.isWeakOrDeadZone)
  }

  @Test
  fun wifiDeadZoneUiState_capturesAllFiveRoomsAndTracksWeakRooms() {
    val strongSignal =
      WifiSignalReading(
        isWifiEnabled = true,
        isConnected = true,
        ssid = "OneClick_5G",
        hasLocationPermission = true,
        frequencyMhz = 5180,
        bandLabel = "5 GHz Ultra-Fast",
        linkSpeedMbps = 650,
        rssiDbm = -54,
        signalPercent = 92,
        qualityTier = WifiSignalTier.EXCELLENT,
      )
    val fairSignal =
      strongSignal.copy(
        linkSpeedMbps = 240,
        rssiDbm = -69,
        signalPercent = 62,
        qualityTier = WifiSignalTier.MODERATE,
      )
    val weakKitchenSignal =
      strongSignal.copy(
        frequencyMhz = 2412,
        bandLabel = "2.4 GHz Long-Range",
        linkSpeedMbps = 65,
        rssiDbm = -75,
        signalPercent = 48,
        qualityTier = WifiSignalTier.WEAK,
      )
    val weakBalconySignal =
      weakKitchenSignal.copy(
        rssiDbm = -81,
        signalPercent = 38,
      )

    var state = WifiDeadZoneUiState(signal = strongSignal)
    state = state.withCapturedRoom(WifiScanRoom.LIVING_ROOM, strongSignal)
    state = state.withCapturedRoom(WifiScanRoom.MASTER_BEDROOM, fairSignal)
    state = state.withCapturedRoom(WifiScanRoom.BEDROOM_2, fairSignal)
    assertFalse(state.hasWeakRooms)
    assertEquals(3, state.orderedScannedRooms.size)

    state = state.withCapturedRoom(WifiScanRoom.KITCHEN, weakKitchenSignal)
    state = state.withCapturedRoom(WifiScanRoom.BALCONY, weakBalconySignal)

    assertEquals(5, state.orderedScannedRooms.size)
    assertEquals(
      listOf(
        WifiScanRoom.LIVING_ROOM,
        WifiScanRoom.MASTER_BEDROOM,
        WifiScanRoom.BEDROOM_2,
        WifiScanRoom.KITCHEN,
        WifiScanRoom.BALCONY,
      ),
      state.orderedScannedRooms.map { it.room },
    )
    assertTrue(state.hasWeakRooms)
    assertEquals(
      listOf(WifiScanRoom.KITCHEN, WifiScanRoom.BALCONY),
      state.weakRoomScans.map { it.room },
    )

    val disconnectedState =
      state.withCapturedRoom(
        room = WifiScanRoom.LIVING_ROOM,
        reading = WifiSignalReading(isWifiEnabled = false, isConnected = false),
      )
    assertTrue(disconnectedState.scanNotice?.contains("Connect to your OneClick Wi-Fi") == true)
  }

  @Test
  fun buildMeshExtenderPayload_includesRequiredFirestoreFields() {
    val weakScans =
      listOf(
        RoomWifiScanResult(
          room = WifiScanRoom.BALCONY,
          rssiDbm = -79,
          signalPercent = 42,
          linkSpeedMbps = 54,
          bandLabel = "2.4 GHz Long-Range",
          frequencyMhz = 2437,
        ),
        RoomWifiScanResult(
          room = WifiScanRoom.BEDROOM_2,
          rssiDbm = -74,
          signalPercent = 49,
          linkSpeedMbps = 72,
          bandLabel = "2.4 GHz Long-Range",
          frequencyMhz = 2412,
        ),
      )

    val payload =
      BookingRepository.buildMeshExtenderPayload(
        userId = "dinesh_click",
        customerName = "Dinesh Kumar",
        mobile = "9876543210",
        weakRoomScans = weakScans,
        connectedSsid = "OneClick_Home_5G",
        trackId = "OCF-MESH-1234",
      )

    assertEquals("mesh_extender", payload["type"])
    assertEquals("dinesh_click", payload["userId"])
    assertEquals("Dinesh Kumar", payload["customerName"])
    assertEquals("9876543210", payload["mobile"])
    assertEquals("pending", payload["status"])
    assertEquals("OneClick_Home_5G", payload["ssid"])
    assertEquals("OCF-MESH-1234", payload["trackId"])
    @Suppress("UNCHECKED_CAST")
    val weakRooms = payload["weakRooms"] as List<String>
    assertEquals(2, weakRooms.size)
    assertTrue(weakRooms[0].contains("Balcony"))
    assertTrue(weakRooms[1].contains("Bedroom 2"))
  }

  @Test
  fun wifiRadarScreen_displaysLiveGaugeRoomScansAndMeshRecommendation() {
    val liveReading =
      WifiSignalReading(
        isWifiEnabled = true,
        isConnected = true,
        ssid = "OneClick_Fiber_5G",
        hasLocationPermission = false,
        needsLocationPermissionForSsid = true,
        frequencyMhz = 5180,
        bandLabel = "5 GHz Ultra-Fast",
        linkSpeedMbps = 433,
        rssiDbm = -61,
        signalPercent = 78,
        qualityTier = WifiSignalTier.MODERATE,
        adviceText = "🟡 Moderate (-56 to -70 dBm)",
      )

    var uiState by mutableStateOf(WifiDeadZoneUiState(signal = liveReading))
    var meshRequestedArgs: Triple<String, String, String>? = null

    composeTestRule.setContent {
      OneClickFiberTheme {
        WifiRadarScreen(
          uiState = uiState,
          customerUserId = "dinesh_click",
          customerName = "Dinesh Kumar",
          customerMobile = "9876543210",
          onStartMonitoring = {},
          onStopMonitoring = {},
          onRefreshNow = {},
          onScanRoomClick = { room ->
            val scanReading =
              if (room == WifiScanRoom.BALCONY) {
                liveReading.copy(
                  rssiDbm = -78,
                  signalPercent = 44,
                  linkSpeedMbps = 65,
                  frequencyMhz = 2437,
                  bandLabel = "2.4 GHz Long-Range",
                  qualityTier = WifiSignalTier.WEAK,
                )
              } else {
                liveReading
              }
            uiState = uiState.withCapturedRoom(room = room, reading = scanReading)
          },
          onClearRoomScansClick = {},
          onRequestMeshExtenderClick = { userId, name, mobile ->
            meshRequestedArgs = Triple(userId, name, mobile)
          },
          onBackClick = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("wifi_radar_gauge_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("78%").assertIsDisplayed()
    composeTestRule.onAllNodesWithText("-61 dBm").onFirst().assertIsDisplayed()
    composeTestRule.onNodeWithText("5 GHz • 433 Mbps").assertIsDisplayed()

    composeTestRule.onNodeWithTag("wifi_radar_location_prompt").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wifi_radar_grant_location_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("wifi_scan_room_living_room").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wifi_scan_room_master_bedroom").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wifi_scan_room_bedroom_2").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wifi_scan_room_kitchen").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("wifi_scan_room_balcony").performScrollTo().assertIsDisplayed()

    // Before weak room is scanned, Mesh recommendation is hidden
    composeTestRule.onNodeWithTag("wifi_mesh_recommendation_card").assertDoesNotExist()

    // Scan Balcony (weak signal -78 dBm, 44%) -> builds Coverage Report + shows Mesh recommendation
    composeTestRule.onNodeWithTag("wifi_scan_room_balcony").performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule
      .onNodeWithTag("wifi_coverage_summary_banner")
      .performScrollTo()
      .assertIsDisplayed()
    composeTestRule
      .onNodeWithText("1/5 rooms scanned • 1 dead-zone(s)")
      .assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("wifi_mesh_recommendation_card")
      .performScrollTo()
      .assertIsDisplayed()

    composeTestRule
      .onNodeWithTag("wifi_request_mesh_button")
      .performScrollTo()
      .performClick()

    assertEquals(Triple("dinesh_click", "Dinesh Kumar", "9876543210"), meshRequestedArgs)
  }
}
