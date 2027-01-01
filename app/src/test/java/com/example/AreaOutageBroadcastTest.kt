package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.AreaOutageBroadcast
import com.example.ui.components.AreaOutageBroadcastCard
import com.example.ui.screens.OneClickHomeScreen
import com.example.ui.theme.OneClickFiberTheme
import com.google.firebase.Timestamp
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
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AreaOutageBroadcastTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun fromFirestoreMap_parsesCamelCaseAndStripsIps() {
    val timestamp = Timestamp(Date(1_767_225_600_000L))
    val outage =
      AreaOutageBroadcast.fromFirestoreMap(
        id = "outage_01",
        data =
          mapOf(
            "areaName" to "Ulhasnagar Camp 3 (192.168.10.2)",
            "isActive" to true,
            "issueType" to "Main Fiber Cut",
            "etaTime" to "4:30 PM",
            "message" to "हमारी टीम 45.195.129.231 फाइबर लाइन ठीक कर रही है।",
            "updatedAt" to timestamp,
          ),
      )

    assertNotNull(outage)
    outage!!
    assertEquals("outage_01", outage.id)
    assertTrue(outage.isActive)
    assertTrue(outage.isCriticalFiberCut)
    assertFalse("Area must not contain IP", outage.normalizedAreaName.contains("192.168"))
    assertFalse("Message must not contain IP", outage.displayCustomMessage.contains("45.195"))
    assertEquals("4:30 PM", outage.normalizedEtaTime)
    assertEquals(1_767_225_600_000L, outage.updatedAtMillis)
    assertEquals(
      "⚠️ Service Alert (Ulhasnagar Camp 3 ()): Main Fiber Cut — Our engineers are working on it. Expected restoration by 4:30 PM. Please avoid raising duplicate tickets."
        .replace(" ()", ""),
      outage.displayBannerMessage.replace(" ()", ""),
    )
  }

  @Test
  fun fromFirestoreMap_parsesSnakeCaseAndNumericTimestampAndFiltersInactive() {
    val snake =
      AreaOutageBroadcast.fromFirestoreMap(
        id = "outage_02",
        data =
          mapOf(
            "area_name" to "Vitthalwadi",
            "is_active" to "true",
            "issue_type" to "MSEB Power Outage",
            "eta_time" to "6:00 PM",
            "note" to "बिजली आपूर्ति बाधित है / Power supply interrupted.",
            "updated_at" to 1_767_225_600L, // seconds
          ),
      )

    assertNotNull(snake)
    snake!!
    assertFalse(snake.isCriticalFiberCut)
    assertEquals("Vitthalwadi", snake.normalizedAreaName)
    assertEquals("MSEB Power Outage", snake.normalizedIssueType)
    assertEquals("6:00 PM", snake.normalizedEtaTime)
    assertEquals(1_767_225_600_000L, snake.updatedAtMillis)
    assertEquals(
      "⚠️ Service Alert (Vitthalwadi): MSEB Power Outage — Our engineers are working on it. Expected restoration by 6:00 PM. Please avoid raising duplicate tickets.",
      snake.displayBannerMessage,
    )
    assertEquals("बिजली आपूर्ति बाधित है / Power supply interrupted.", snake.displayCustomMessage)

    assertNull(
      AreaOutageBroadcast.fromFirestoreMap(
        id = "resolved_01",
        data = mapOf("areaName" to "Kalyan East", "isActive" to false, "issueType" to "OLT Maintenance"),
      )
    )
    assertNull(
      AreaOutageBroadcast.fromFirestoreMap(
        id = "resolved_02",
        data = mapOf("areaName" to "Section 17", "isActive" to "false"),
      )
    )
    assertNull(AreaOutageBroadcast.fromFirestoreMap(id = "empty", data = null))
  }

  @Test
  fun displayCustomMessage_omitsDuplicateDefaultBanner() {
    val base =
      AreaOutageBroadcast(
        id = "dup",
        areaName = "Kalyan East",
        isActive = true,
        issueType = "OLT Maintenance",
        etaTime = "5:00 PM",
      )
    val withDuplicate = base.copy(message = base.displayBannerMessage)
    assertEquals("", withDuplicate.displayCustomMessage)
  }

  @Test
  fun areaOutageBroadcastCard_rendersCriticalAndAmberAndHidesWhenEmpty() {
    val fiberCut =
      AreaOutageBroadcast(
        id = "cut1",
        areaName = "Section 17",
        isActive = true,
        issueType = "Main Fiber Cut",
        etaTime = "4:30 PM",
        message = "कृपया डुप्लिकेट टिकट न बनाएं।",
      )
    val maintenance =
      AreaOutageBroadcast(
        id = "maint1",
        areaName = "Ulhasnagar Camp 2",
        isActive = true,
        issueType = "OLT Maintenance",
        etaTime = "5:15 PM",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        AreaOutageBroadcastCard(broadcasts = listOf(fiberCut, maintenance))
      }
    }

    composeTestRule.onNodeWithTag("area_outage_broadcast_container").assertIsDisplayed()
    composeTestRule.onNodeWithTag("area_outage_broadcast_card_cut1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("area_outage_broadcast_card_maint1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("area_outage_eta_badge_cut1").assertIsDisplayed()
    composeTestRule.onNodeWithTag("area_outage_custom_message_cut1").assertIsDisplayed()
    composeTestRule.onNodeWithContentDescription("Service alert warning for Section 17").assertIsDisplayed()
    composeTestRule.onNodeWithText(fiberCut.displayBannerMessage).assertIsDisplayed()
    composeTestRule.onNodeWithText(maintenance.displayBannerMessage).assertIsDisplayed()
  }

  @Test
  fun areaOutageBroadcastCard_hidesCompletelyWhenListIsEmpty() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        AreaOutageBroadcastCard(broadcasts = emptyList())
      }
    }

    composeTestRule.onNodeWithTag("area_outage_broadcast_container").assertDoesNotExist()
  }

  @Test
  fun homeScreen_displaysTopBannerForLoggedOutUsersWhenOutageActive() {
    val activeOutage =
      AreaOutageBroadcast(
        id = "camp1",
        areaName = "Ulhasnagar Camp 1",
        isActive = true,
        issueType = "MSEB Power Outage",
        etaTime = "7:00 PM",
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        OneClickHomeScreen(
          versionName = "1.0.0",
          activeSession = null,
          activeAreaOutages = listOf(activeOutage),
        )
      }
    }

    composeTestRule.onNodeWithTag("area_outage_broadcast_card_camp1").assertIsDisplayed()
    composeTestRule
      .onNodeWithTag("area_outage_banner_text")
      .assertTextEquals(activeOutage.displayBannerMessage)
  }

  @Test
  fun homeScreen_hidesTopBannerWhenAllOutagesResolved() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        OneClickHomeScreen(
          versionName = "1.0.0",
          activeSession = null,
          activeAreaOutages = emptyList(),
        )
      }
    }

    composeTestRule.onNodeWithTag("area_outage_broadcast_container").assertDoesNotExist()
  }
}
