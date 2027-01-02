package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.AppUpdateConfig
import com.example.data.NoticeAndUpdateRepository
import com.example.data.OneClickLinks
import com.example.ui.components.AppUpdateDialog
import com.example.ui.theme.OneClickFiberTheme
import com.example.update.ApkUpdateDownloader
import com.example.update.UpdateDownloadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ApkUpdateDownloaderTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun splitIntoByteRanges_coversTotalBytesContiguouslyWithoutGapsOrOverlap() {
    val total = 10_000_003L // Non-divisible by 4
    val ranges = ApkUpdateDownloader.splitIntoByteRanges(totalBytes = total, threadCount = 4)

    assertEquals(4, ranges.size)
    assertEquals(0L, ranges.first().first)
    assertEquals(total - 1L, ranges.last().last)

    var covered = 0L
    for (i in ranges.indices) {
      val r = ranges[i]
      covered += (r.last - r.first) + 1L
      if (i > 0) {
        assertEquals(ranges[i - 1].last + 1L, r.first)
      }
    }
    assertEquals(total, covered)
  }

  @Test
  fun parseTotalBytesFromContentRange_extractsTotalSize() {
    assertEquals(31_457_280L, ApkUpdateDownloader.parseTotalBytesFromContentRange("bytes 0-0/31457280"))
    assertEquals(123_456L, ApkUpdateDownloader.parseTotalBytesFromContentRange("bytes 0-1023/123456"))
    assertEquals(-1L, ApkUpdateDownloader.parseTotalBytesFromContentRange("bytes 0-0/*"))
    assertEquals(-1L, ApkUpdateDownloader.parseTotalBytesFromContentRange(null))
  }

  @Test
  fun computeSpeedMbPerSec_returnsAccurateRate() {
    // 5 MiB in 1000 ms == 5.0 MB/s
    val fiveMiB = 5L * 1024L * 1024L
    assertEquals(5.0, ApkUpdateDownloader.computeSpeedMbPerSec(fiveMiB, 1_000L), 0.01)
    assertEquals(0.0, ApkUpdateDownloader.computeSpeedMbPerSec(0L, 1_000L), 0.001)
    assertEquals(0.0, ApkUpdateDownloader.computeSpeedMbPerSec(1024L, 0L), 0.001)
  }

  @Test
  fun appUpdateDialog_displaysLiveSpeedBadgeDuringParallelDownload() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        AppUpdateDialog(
          installedVersionName = "v9",
          updateConfig =
            AppUpdateConfig(
              versionCode = 10,
              versionLabel = "v10",
              apkUrl = "https://oneclickinternetbroadbandservices.com/OneClickFiber.apk",
            ),
          downloadState =
            UpdateDownloadState.Downloading(
              progressPercent = 64,
              downloadedMb = 16.0,
              totalMb = 25.0,
              speedMbPerSec = 4.8,
              activeThreads = 4,
            ),
          onUpdateNow = {},
          onInstallNow = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("update_speed_badge").assertIsDisplayed()
    composeTestRule.onNodeWithText("⚡ 4.8 MB/s • 4x").assertIsDisplayed()
    composeTestRule.onNodeWithText("64%").assertIsDisplayed()
  }

  @Test
  fun appUpdateDialog_displaysNewUpdateAvailableAndDownloadAndInstallButtonWhenIdle() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        AppUpdateDialog(
          installedVersionName = "v9",
          updateConfig =
            AppUpdateConfig(
              versionCode = 15,
              versionLabel = "v15",
              apkUrl = "${OneClickLinks.WEBSITE_URL}/api/app-update/download?app=customer",
              releaseNotes = "Faster OTA updates from private release proxy.",
            ),
          downloadState = UpdateDownloadState.Idle,
          onUpdateNow = {},
          onInstallNow = {},
          onDismiss = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("update_available_dialog").assertIsDisplayed()
    composeTestRule.onNodeWithText("New App Update Available").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_now_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Download & Install").assertIsDisplayed()
  }

  @Test
  fun parseAppUpdateApiJson_supportsPrivateReleaseProxyAndFlexibleSchemas() {
    val directJson =
      """
      {
        "app": "customer",
        "versionCode": 42,
        "versionName": "v42",
        "apkUrl": "/api/app-update/download?app=customer&tag=v42",
        "releaseNotes": "Instant OTA update"
      }
      """.trimIndent()

    val parsedDirect = NoticeAndUpdateRepository.parseAppUpdateApiJson(directJson)
    assertNotNull(parsedDirect)
    assertEquals(42, parsedDirect?.versionCode)
    assertEquals("v42", parsedDirect?.versionLabel)
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/api/app-update/download?app=customer&tag=v42",
      parsedDirect?.apkUrl,
    )
    assertEquals("Instant OTA update", parsedDirect?.releaseNotes)

    val nestedSnakeCase =
      """
      {
        "ok": true,
        "data": {
          "version_code": "43",
          "tag_name": "v43",
          "download_url": "https://oneclickinternetbroadbandservices.com/api/app-update/apk/v43.apk",
          "release_notes": "Bug fixes"
        }
      }
      """.trimIndent()

    val parsedNested = NoticeAndUpdateRepository.parseAppUpdateApiJson(nestedSnakeCase)
    assertNotNull(parsedNested)
    assertEquals(43, parsedNested?.versionCode)
    assertEquals("v43", parsedNested?.versionLabel)
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/api/app-update/apk/v43.apk",
      parsedNested?.apkUrl,
    )

    assertNull(NoticeAndUpdateRepository.parseAppUpdateApiJson("""{"ok":false}"""))
    assertNull(NoticeAndUpdateRepository.parseAppUpdateApiJson("""{"versionCode":10,"active":false}"""))
    assertNull(NoticeAndUpdateRepository.parseAppUpdateApiJson("not-json"))
  }

  @Test
  fun mergeUpdateConfigs_fallsBackToFirestoreAndPrefersProxyUrlWhenEqualVersion() {
    val firestoreFallback =
      AppUpdateConfig(
        versionCode = 20,
        versionLabel = "v20",
        apkUrl = OneClickLinks.DEFAULT_APK_UPDATE_URL,
        releaseNotes = "Firestore release",
      )
    val apiProxy =
      AppUpdateConfig(
        versionCode = 20,
        versionLabel = "v20",
        apkUrl = "https://oneclickinternetbroadbandservices.com/api/app-update/download?app=customer",
        releaseNotes = "",
      )

    // When API fails -> Firestore fallback
    assertEquals(
      firestoreFallback,
      NoticeAndUpdateRepository.mergeUpdateConfigs(apiConfig = null, firestoreConfig = firestoreFallback),
    )

    // When both match version -> prefers API proxy URL (works for Private repos) + keeps Firestore notes fallback
    val mergedSameVersion =
      NoticeAndUpdateRepository.mergeUpdateConfigs(apiConfig = apiProxy, firestoreConfig = firestoreFallback)
    assertEquals(apiProxy.apkUrl, mergedSameVersion?.apkUrl)
    assertEquals("Firestore release", mergedSameVersion?.releaseNotes)

    // When API has higher version -> picks API
    val newerApi = apiProxy.copy(versionCode = 25, versionLabel = "v25")
    val mergedNewer =
      NoticeAndUpdateRepository.mergeUpdateConfigs(apiConfig = newerApi, firestoreConfig = firestoreFallback)
    assertEquals(25, mergedNewer?.versionCode)
    assertEquals(apiProxy.apkUrl, mergedNewer?.apkUrl)
  }

  @Test
  fun buildAppUpdateApiUrl_appendsCacheBusterTimestamp() {
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/api/app-update?app=customer&t=1767366268000",
      NoticeAndUpdateRepository.buildAppUpdateApiUrl(1767366268000L),
    )
    assertEquals("android_update", OneClickLinks.UPDATE_CONFIG_FALLBACK_DOCUMENT)
  }

  @Test
  fun resolveEffectiveRemoteVersionCode_handlesMonotonicBuildNumberOffsetSafely() {
    // Raw GH run number in both fields -> normalized to 100 + run_number
    assertEquals(172, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(72, 72))
    // Explicit versionCode already ahead or equal -> keeps max
    assertEquals(172, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(172, 72))
    // Build number newer than stale versionCode -> upgrades via 100 + buildNumber
    assertEquals(172, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(171, 72))
    // Only buildNumber present -> 100 + buildNumber
    assertEquals(172, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(0, 72))
    // Server mirrors offset versionCode (>= 100) verbatim into buildNumber -> no double offset loop
    assertEquals(171, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(171, 171))
    // No buildNumber present -> keeps versionCode untouched
    assertEquals(42, NoticeAndUpdateRepository.resolveEffectiveRemoteVersionCode(42, 0))

    val rawBuildJson =
      """
      {
        "app": "customer",
        "versionCode": 72,
        "buildNumber": 72,
        "versionName": "v72",
        "apkUrl": "https://oneclickinternetbroadbandservices.com/api/app-update/download?app=customer"
      }
      """.trimIndent()
    val parsed = NoticeAndUpdateRepository.parseAppUpdateApiJson(rawBuildJson)
    assertNotNull(parsed)
    assertEquals(172, parsed?.versionCode)
    assertEquals(72, parsed?.buildNumber)
    assertEquals(172, parsed?.effectiveVersionCode)
    assertEquals("v72", parsed?.versionLabel)
  }
}
