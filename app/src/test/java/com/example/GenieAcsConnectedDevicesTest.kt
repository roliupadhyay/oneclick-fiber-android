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
import com.example.data.ConnectedWifiDevice
import com.example.data.GenieAcsDevicesState
import com.example.data.WifiRouterCommandStatus
import com.example.ui.components.ConnectedWifiDevicesCard
import com.example.ui.theme.OneClickFiberTheme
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
class GenieAcsConnectedDevicesTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun parseGenieAcsDevicesJson_matchesCustomerBySerialOrMacOnly() {
    val state =
      GenieAcsDevicesState.fromFirestoreMap(
        mapOf(
          "devicesJson" to
            """
            [
              {
                "_id": "84F949-HG6145F-48575443AABB1122",
                "ontSerial": "48575443AABB1122",
                "mac": "84:f9:49:52:71:d8",
                "wifiSsid": "OneClick_Dinesh_5G",
                "connectedDevices": [
                  { "name": "iPhone 15", "ip": "192.168.1.102", "mac": "aa:bb:cc:11:22:33", "interfaceType": "5GHz" },
                  { "name": "Samsung Smart TV", "ip": "192.168.1.108", "mac": "dd:ee:ff:44:55:66" }
                ]
              },
              {
                "_id": "001122-ONT-OTHER999999",
                "ontSerial": "OTHER999999",
                "mac": "11:22:33:44:55:66",
                "connectedDevices": [
                  { "name": "Neighbor Laptop", "ip": "192.168.1.50", "mac": "99:88:77:66:55:44" }
                ]
              }
            ]
            """.trimIndent(),
        )
      )

    val bySerial = state.findMatchedDevice(ontSerial = "48575443aabb1122", onuMac = "")
    assertNotNull(bySerial)
    assertEquals("OneClick_Dinesh_5G", bySerial!!.wifiSsid)
    assertEquals(2, bySerial.connectedDevices.size)
    assertEquals("iPhone 15", bySerial.connectedDevices[0].displayName)
    assertEquals("192.168.1.102", bySerial.connectedDevices[0].displayIp)
    assertEquals("AA:BB:CC:11:22:33", bySerial.connectedDevices[0].displayMac)

    val byMac = state.findMatchedDevice(ontSerial = "", onuMac = "84F9495271D8")
    assertNotNull(byMac)
    assertEquals(2, byMac!!.totalDeviceCount)

    val unknown = state.findMatchedDevice(ontSerial = "UNASSIGNED99", onuMac = "00:00:00:00:00:01")
    assertNull("Unrelated customer ONT/MAC must never match", unknown)
  }

  @Test
  fun parseRouterCommand_distinguishesRefreshRouterAndUpdateWifi() {
    val refreshDoc =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_refresh_1",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "ontSerial" to "48575443AABB1122",
            "action" to "refresh_router",
            "status" to "pending",
          ),
        expectedAction = WifiRouterCommandStatus.ACTION_REFRESH_ROUTER,
      )
    assertNotNull(refreshDoc)
    assertEquals("PENDING", refreshDoc!!.statusBadgeLabel)

    val ignoredAsWifi =
      WifiRouterCommandStatus.fromFirestoreDoc(
        id = "cmd_refresh_1",
        data =
          mapOf(
            "userId" to "dinesh_click",
            "action" to "refresh_router",
            "status" to "pending",
          ),
        expectedAction = WifiRouterCommandStatus.ACTION_UPDATE_WIFI,
      )
    assertNull("refresh_router docs must not clobber update_wifi status", ignoredAsWifi)
  }

  @Test
  fun connectedWifiDevicesCard_displaysDevicesCountAndTriggersActions() {
    var refreshClicks = 0
    var changeWifiClicks = 0

    val devices =
      listOf(
        ConnectedWifiDevice(name = "Pixel 9", ip = "192.168.1.12", mac = "aa:11:22:33:44:55"),
        ConnectedWifiDevice(name = "Work MacBook", ip = "192.168.1.24", mac = "bb:11:22:33:44:66"),
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          ConnectedWifiDevicesCard(
            devices = devices,
            totalDeviceCount = 2,
            hasMatchedRouter = true,
            latestRefreshCommand =
              WifiRouterCommandStatus(
                id = "r1",
                action = WifiRouterCommandStatus.ACTION_REFRESH_ROUTER,
                status = "completed",
              ),
            onRefreshDevicesClick = { refreshClicks++ },
            onChangeWifiClick = { changeWifiClicks++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("whos_on_wifi_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("📱 Who's On My Wi-Fi?").assertIsDisplayed()
    composeTestRule.onNodeWithText("2 Connected").assertIsDisplayed()
    composeTestRule.onNodeWithText("Pixel 9").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("IP: 192.168.1.12  •  MAC: AA:11:22:33:44:55").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("Work MacBook").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("whos_on_wifi_refresh_status").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("refresh_wifi_devices_button").performScrollTo().performClick()
    composeTestRule.onNodeWithTag("whos_on_wifi_change_password_button").performScrollTo().performClick()

    assertEquals(1, refreshClicks)
    assertEquals(1, changeWifiClicks)
  }
}
