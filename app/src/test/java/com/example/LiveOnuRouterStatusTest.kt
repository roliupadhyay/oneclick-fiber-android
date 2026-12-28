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
import com.example.data.OnuRouterStatus
import com.example.data.OnuSignalHealth
import com.example.data.OnuStatusRepository
import com.example.ui.components.LiveOnuRouterStatusCard
import com.example.ui.theme.OneClickFiberTheme
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
class LiveOnuRouterStatusTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun classifyHealth_matchesExactVpsThresholds() {
    assertEquals(OnuSignalHealth.EXCELLENT, OnuRouterStatus.classifyHealth(-8.0, "ONLINE"))
    assertEquals(OnuSignalHealth.EXCELLENT, OnuRouterStatus.classifyHealth(-18.73, "ONLINE"))
    assertEquals(OnuSignalHealth.EXCELLENT, OnuRouterStatus.classifyHealth(-24.99, "ONLINE"))

    assertEquals(OnuSignalHealth.WEAK, OnuRouterStatus.classifyHealth(-25.0, "ONLINE"))
    assertEquals(OnuSignalHealth.WEAK, OnuRouterStatus.classifyHealth(-26.4, "ONLINE"))
    assertEquals(OnuSignalHealth.WEAK, OnuRouterStatus.classifyHealth(-27.99, "ONLINE"))

    assertEquals(OnuSignalHealth.CRITICAL, OnuRouterStatus.classifyHealth(-28.0, "ONLINE"))
    assertEquals(OnuSignalHealth.CRITICAL, OnuRouterStatus.classifyHealth(-31.2, "ONLINE"))
    assertEquals(OnuSignalHealth.CRITICAL, OnuRouterStatus.classifyHealth(-18.73, "OFFLINE"))
  }

  @Test
  fun fetchOnuStatus_requestsCorrectEndpointAndParsesVpsJson() = runBlocking {
    var requestedUrl = ""
    val interceptor = Interceptor { chain ->
      requestedUrl = chain.request().url.toString()
      val json =
        """
        {
          "status": "ONLINE",
          "rxPower": -18.73,
          "olt": "OLT-KALYAN-01",
          "onuId": "0/1/4:12"
        }
        """.trimIndent()
      Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(json.toResponseBody("application/json".toMediaType()))
        .build()
    }
    val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
    val repository = OnuStatusRepository(baseUrl = "http://45.195.129.231:8000", client = client)

    val result = repository.fetchOnuStatus("84:F9:49:52:71:D8")
    assertTrue(result.isSuccess)
    assertEquals("http://45.195.129.231:8000/api/onu/84:F9:49:52:71:D8", requestedUrl)

    val parsed = result.getOrThrow()
    assertTrue(parsed.isOnline)
    assertEquals("ONLINE", parsed.statusBadgeLabel)
    assertEquals(-18.73, parsed.rxPower!!, 0.001)
    assertEquals("-18.73 dBm", parsed.formattedRxPower)
    assertEquals("OLT-KALYAN-01", parsed.olt)
    assertEquals("0/1/4:12", parsed.onuId)
    assertEquals(OnuSignalHealth.EXCELLENT, parsed.health)
    assertFalse(parsed.needsTechnician)
  }

  @Test
  fun card_rendersOnlineExcellentAndRefreshSignal() {
    var refreshed = false
    val status =
      OnuRouterStatus(
        onuMac = "84:F9:49:52:71:D8",
        status = "ONLINE",
        rxPower = -18.73,
        olt = "OLT-KALYAN-01",
        onuId = "GPON0/2/1:8",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOnuRouterStatusCard(
            onuMac = "84:F9:49:52:71:D8",
            onuStatus = status,
            isLoading = false,
            errorMessage = null,
            onRefreshClick = { refreshed = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("live_onu_router_status_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("ONLINE").assertIsDisplayed()
    composeTestRule.onNodeWithText("-18.73 dBm").assertIsDisplayed()
    composeTestRule.onNodeWithText("Excellent Signal").assertIsDisplayed()
    composeTestRule.onNodeWithText("OLT-KALYAN-01").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("GPON0/2/1:8").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("onu_status_book_technician_button").assertDoesNotExist()
    composeTestRule
      .onNodeWithTag("onu_status_refresh_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(refreshed)
  }

  @Test
  fun card_rendersWeakSignalAmberState() {
    val status =
      OnuRouterStatus(
        onuMac = "84:F9:49:52:71:D8",
        status = "ONLINE",
        rxPower = -26.25,
        olt = "OLT-KALYAN-01",
        onuId = "GPON0/2/1:8",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOnuRouterStatusCard(
            onuMac = "84:F9:49:52:71:D8",
            onuStatus = status,
            isLoading = false,
            errorMessage = null,
            onRefreshClick = {},
          )
        }
      }
    }

    composeTestRule.onNodeWithText("Weak Signal").assertIsDisplayed()
    composeTestRule.onNodeWithText("-26.25 dBm").assertIsDisplayed()
    composeTestRule.onNodeWithTag("onu_status_book_technician_button").assertDoesNotExist()
  }

  @Test
  fun card_rendersOfflineCriticalAndTriggersBookTechnician() {
    var booked = false
    val status =
      OnuRouterStatus(
        onuMac = "84:F9:49:52:71:D8",
        status = "OFFLINE",
        rxPower = -30.5,
        olt = "OLT-KALYAN-01",
        onuId = "GPON0/2/1:8",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          LiveOnuRouterStatusCard(
            onuMac = "84:F9:49:52:71:D8",
            onuStatus = status,
            isLoading = false,
            errorMessage = null,
            onRefreshClick = {},
            onBookTechnicianClick = { booked = true },
          )
        }
      }
    }

    composeTestRule.onNodeWithText("OFFLINE").assertIsDisplayed()
    composeTestRule.onNodeWithText("Critical / Fiber Break - Book Technician").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("onu_status_book_technician_button")
      .performScrollTo()
      .assertIsDisplayed()
      .performClick()
    assertTrue(booked)
  }
}
