package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.OltOutageAlertState
import com.example.data.OpticalPowerReading
import com.example.data.PonOutageEntry
import com.example.ui.components.AreaFiberMaintenanceCard
import com.example.ui.theme.OneClickFiberTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AreaFiberMaintenanceTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun parseAndMatchOutage_matchesExactOltAndPonWithNormalizationAndStripsIps() {
    val state =
      OltOutageAlertState.fromFirestoreMap(
        mapOf(
          "hasOutage" to true,
          "outagesJson" to
            """
            [
              {
                "olt": "OLT-Kalyan-01 (192.168.10.5)",
                "pon": "PON 0/1/2",
                "message": "Splicing fiber near 45.195.129.231 hub"
              },
              {
                "olt": "OLT-Ulhas-02",
                "pon": "0/2/4",
                "message": "Scheduled maintenance"
              }
            ]
            """.trimIndent(),
        )
      )

    val matched = state.findAffectedOutage(customerOlt = "olt_kalyan_01", customerPon = "GPON0/1/2")
    assertNotNull(matched)
    assertFalse("OLT IP must be stripped", matched!!.olt.contains("192.168"))
    assertFalse("VPS IP must be stripped", matched.message.contains("45.195"))
    assertEquals("PON 0/1/2", matched.displayPonLabel)

    assertNull(
      "Different OLT with same PON must not match",
      state.findAffectedOutage(customerOlt = "OLT-Ulhas-02", customerPon = "0/1/2"),
    )
    assertNull(
      "Different PON on same OLT must not match",
      state.findAffectedOutage(customerOlt = "OLT-Kalyan-01", customerPon = "0/1/9"),
    )
  }

  @Test
  fun parseWrappedOutagesJsonAndDisabledFlag() {
    val disabled =
      OltOutageAlertState.fromFirestoreMap(
        mapOf(
          "hasOutage" to false,
          "outagesJson" to """[{"olt":"OLT-1","pon":"0/1/1"}]""",
        )
      )
    assertNull(disabled.findAffectedOutage("OLT-1", "0/1/1"))

    val wrapped =
      OltOutageAlertState.fromFirestoreMap(
        mapOf(
          "hasOutage" to true,
          "outagesJson" to """{"outages":[{"pon":"0/3/2","message":"Cable restoration"}]}""",
        )
      )
    val match = wrapped.findAffectedOutage(customerOlt = "OLT-1", customerPon = "0/3/2")
    assertNotNull(match)
    assertEquals("Cable restoration", match!!.message)
  }

  @Test
  fun opticalPowerReading_parsesOltWithoutExposingIp() {
    val reading =
      OpticalPowerReading.fromFirestoreMap(
        data =
          mapOf(
            "olt" to "OLT-Kalyan-01 10.0.0.5",
            "pon" to "0/1/2",
            "onuId" to 14,
            "rxPower" to -29.0,
            "status" to "Offline",
          ),
        sourceCollection = "olt_onus_v2",
      )
    assertEquals("OLT-Kalyan-01", reading.olt)
    assertFalse(reading.olt.contains("10.0.0.5"))
  }

  @Test
  fun areaFiberMaintenanceCard_displaysRequestedNoticeMessage() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        AreaFiberMaintenanceCard(
          outage =
            PonOutageEntry(
              olt = "OLT-Kalyan-01",
              pon = "0/1/2",
              message = "Fiber splicing underway in your sector.",
            )
        )
      }
    }

    composeTestRule.onNodeWithTag("area_fiber_maintenance_card").assertIsDisplayed()
    composeTestRule
      .onNodeWithText(
        "⚠️ Area Fiber Maintenance in Progress — Our field team is already restoring connectivity on your line."
      )
      .assertIsDisplayed()
    composeTestRule.onNodeWithText("Affected Line: PON 0/1/2").assertIsDisplayed()
    composeTestRule.onNodeWithText("Fiber splicing underway in your sector.").assertIsDisplayed()
  }
}
