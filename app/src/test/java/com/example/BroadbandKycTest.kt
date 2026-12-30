package com.example

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.auth.OtpChannel
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountSummary
import com.example.data.CustomerKycDraft
import com.example.data.CustomerKycRepository
import com.example.data.KycDocumentSlot
import com.example.ui.components.BroadbandKycCard
import com.example.ui.dashboard.CustomerDashboardUiState
import com.example.ui.theme.OneClickFiberTheme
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
class BroadbandKycTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun dashboardState_shouldShowKycCardRespectsVerifiedAndLoadingStates() {
    val loadingInitial = CustomerDashboardUiState(isLoadingSummary = true)
    assertFalse("Avoid flashing KYC card before summary resolves", loadingInitial.shouldShowKycCard)

    val verifiedUpper =
      CustomerDashboardUiState(
        isLoadingSummary = false,
        summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = "Verified"),
      )
    assertFalse("Hide KYC card when kycStatus is Verified", verifiedUpper.shouldShowKycCard)

    val pendingUser =
      CustomerDashboardUiState(
        isLoadingSummary = false,
        summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = "pending"),
      )
    assertTrue("Show KYC card when kycStatus is pending", pendingUser.shouldShowKycCard)

    val blankStatusUser =
      CustomerDashboardUiState(
        isLoadingSummary = false,
        summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = ""),
      )
    assertTrue("Show KYC card when kycStatus is blank", blankStatusUser.shouldShowKycCard)

    val submittedUser =
      CustomerDashboardUiState(
        isLoadingSummary = false,
        summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = "submitted"),
      )
    assertTrue("Show submitted status card when kycStatus is submitted", submittedUser.shouldShowKycCard)
  }

  @Test
  fun submittedPayloadAndOwnerKey_enforceExpectedFields() {
    val session =
      VerifiedCustomerSession(
        channel = OtpChannel.WHATSAPP,
        identifier = "9876543210",
        customerId = "dinesh_click",
        token = "tok_test_123",
      )
    val summary = CustomerAccountSummary(userId = "dinesh_click", mobile = "9876543210")

    assertEquals("dinesh_click", CustomerKycRepository.resolveSafeOwnerKey(session, summary))

    val payload =
      CustomerKycRepository.buildSubmittedKycUpdatePayload(
        livePhotoUrl = "https://firebasestorage.googleapis.com/v0/b/oneclick/live.jpg",
        idFrontUrl = "https://firebasestorage.googleapis.com/v0/b/oneclick/front.jpg",
        idBackUrl = "https://firebasestorage.googleapis.com/v0/b/oneclick/back.jpg",
        userId = "dinesh_click",
        mobile = "+91 9876543210",
      )
    assertEquals("submitted", payload["kycStatus"])
    assertEquals("submitted", payload["kyc_status"])
    assertEquals("dinesh_click", payload["userId"])
    assertEquals("9876543210", payload["mobile"])
    assertEquals(
      "https://firebasestorage.googleapis.com/v0/b/oneclick/live.jpg",
      payload["kycLivePhotoUrl"],
    )
    assertEquals(
      "https://firebasestorage.googleapis.com/v0/b/oneclick/front.jpg",
      payload["kycIdFrontUrl"],
    )
    assertEquals(
      "https://firebasestorage.googleapis.com/v0/b/oneclick/back.jpg",
      payload["kycIdBackUrl"],
    )
  }

  @Test
  fun broadbandKycCard_requiresAllThreeImagesBeforeEnablingSubmit() {
    var submitCount = 0
    val partialDraft =
      CustomerKycDraft(
        livePhotoUri = Uri.parse("content://media/live.jpg"),
        idFrontUri = Uri.parse("content://media/front.jpg"),
        idBackUri = null,
      )

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          BroadbandKycCard(
            summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = "pending"),
            draft = partialDraft,
            isUploading = false,
            uploadError = null,
            uploadSuccess = false,
            onSelectImage = { _, _ -> },
            onClearImage = {},
            onSubmitKyc = { submitCount++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("broadband_kyc_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("🪪 Complete Your Broadband KYC").assertIsDisplayed()
    composeTestRule.onNodeWithText("Live Photo").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("ID Proof Front").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("ID Proof Back").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("kyc_submit_button").performScrollTo().assertIsNotEnabled()
    assertEquals(0, submitCount)
  }

  @Test
  fun broadbandKycCard_enablesAndTriggersSubmitWhenAllThreeSelected() {
    var submitCount = 0
    val completeDraft =
      CustomerKycDraft()
        .withUri(KycDocumentSlot.LIVE_PHOTO, Uri.parse("content://media/live.jpg"))
        .withUri(KycDocumentSlot.ID_FRONT, Uri.parse("content://media/front.jpg"))
        .withUri(KycDocumentSlot.ID_BACK, Uri.parse("content://media/back.jpg"))

    assertTrue(completeDraft.isComplete)
    assertEquals(3, completeDraft.selectedCount)

    composeTestRule.setContent {
      OneClickFiberTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          BroadbandKycCard(
            summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = ""),
            draft = completeDraft,
            isUploading = false,
            uploadError = null,
            uploadSuccess = false,
            onSelectImage = { _, _ -> },
            onClearImage = {},
            onSubmitKyc = { submitCount++ },
          )
        }
      }
    }

    composeTestRule
      .onNodeWithTag("kyc_submit_button")
      .performScrollTo()
      .assertIsEnabled()
      .performClick()
    assertEquals(1, submitCount)
  }

  @Test
  fun broadbandKycCard_showsSubmittedReviewBannerWhenStatusIsSubmitted() {
    composeTestRule.setContent {
      OneClickFiberTheme {
        BroadbandKycCard(
          summary = CustomerAccountSummary(userId = "dinesh_click", kycStatus = "submitted"),
          draft = CustomerKycDraft(),
          isUploading = false,
          uploadError = null,
          uploadSuccess = true,
          onSelectImage = { _, _ -> },
          onClearImage = {},
          onSubmitKyc = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("broadband_kyc_submitted_banner").assertIsDisplayed()
    composeTestRule.onNodeWithText("KYC Submitted for Verification").assertIsDisplayed()
    composeTestRule.onNodeWithTag("kyc_reupload_button").assertIsDisplayed()
  }
}
