package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.AppUpdateConfig
import com.example.ui.components.AppUpdateDialog
import com.example.ui.theme.OneClickFiberTheme
import com.example.update.ApkUpdateDownloader
import com.example.update.UpdateDownloadState
import org.junit.Assert.assertEquals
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
}
