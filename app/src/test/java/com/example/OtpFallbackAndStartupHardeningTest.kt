package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.auth.FirebasePhoneDispatchResult
import com.example.auth.FoundCustomerRecord
import com.example.auth.HttpStatusException
import com.example.auth.OtpAuthClient
import com.example.auth.OtpAuthProviderMode
import com.example.auth.OtpChannel
import com.example.ui.auth.CustomerLoginMode
import com.example.ui.auth.CustomerLoginViewModel
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OtpFallbackAndStartupHardeningTest {

  @After
  fun tearDown() {
    OtpAuthClient.clearPendingState()
  }

  @Test
  fun normalizeIndianPhoneE164_handlesAllValidFormatsAndRejectsInvalid() {
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("9876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("09876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("919876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("00919876543210"))
    assertEquals("+919876543210", OtpAuthClient.normalizeIndianPhoneE164("+91 98765-43210"))
    assertEquals("+917208749934", OtpAuthClient.normalizeIndianPhoneE164(" +91-72087 49934 "))

    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164(""))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("12345"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("5551234567"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("987654321099"))
    assertEquals("", OtpAuthClient.normalizeIndianPhoneE164("user_id_abc"))
  }

  @Test
  fun strictSixDigitOtpAndEmailValidators_rejectWeakOrMalformedInputs() {
    assertTrue(OtpAuthClient.isStrictSixDigitOtp("123456"))
    assertTrue(OtpAuthClient.isStrictSixDigitOtp("  654321 "))
    assertFalse(OtpAuthClient.isStrictSixDigitOtp("1234"))
    assertFalse(OtpAuthClient.isStrictSixDigitOtp("12345"))
    assertFalse(OtpAuthClient.isStrictSixDigitOtp("12345a"))
    assertFalse(OtpAuthClient.isStrictSixDigitOtp(""))

    assertTrue(OtpAuthClient.isValidEmail(" Customer@Example.com "))
    assertFalse(OtpAuthClient.isValidEmail("not-an-email"))
    assertFalse(OtpAuthClient.isValidEmail(""))
  }

  @Test
  fun loginViewModel_pastingPlus91NumberStripsPrefixCleanlyAndSupportsEmailMode() {
    val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    val vm = CustomerLoginViewModel(app)
    vm.selectLoginMode(CustomerLoginMode.MOBILE)
    vm.onIdentifierChange("+91 98765-43210")
    assertEquals("9876543210", vm.uiState.value.identifier)

    vm.onIdentifierChange("09876543210")
    assertEquals("9876543210", vm.uiState.value.identifier)

    vm.selectLoginMode(CustomerLoginMode.EMAIL)
    assertEquals(OtpChannel.EMAIL, vm.uiState.value.selectedChannel)
    vm.onIdentifierChange("  Dinesh.User@Gmail.com ")
    assertEquals("Dinesh.User@Gmail.com", vm.uiState.value.identifier)
  }

  @Test
  fun sendOtp_smsUsesStrictFirebasePhoneAuthWithNormalizedE164AndNoOfflineFallback() = runTest {
    val postedCalls = mutableListOf<String>()

    // Even when pre-login Firestore lookup returns null, valid mobile triggers Firebase Phone Auth directly
    val successResult =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.SMS,
        cleanIdentifier = "9876543210",
        customer = null,
        firebaseDispatcher = { phoneE164 ->
          assertEquals("+919876543210", phoneE164)
          FirebasePhoneDispatchResult.CodeSent("fb_ver_strict_123")
        },
        signInAutoVerifiedCredential = { Result.failure(IllegalStateException("unused")) },
        postJsonFn = { url, _ ->
          postedCalls.add(url)
          Result.success(JSONObject())
        },
      )

    assertTrue(successResult.isSuccess)
    assertEquals(OtpAuthProviderMode.FIREBASE_PHONE_AUTH, successResult.getOrThrow().providerMode)
    assertEquals("fb_ver_strict_123", OtpAuthClient.lastVerificationId)
    assertTrue("SMS OTP must not call backend or generate offline OTP", postedCalls.isEmpty())

    // If Firebase Phone Auth fails, must fail cleanly with zero random/bypass fallback
    val failedResult =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.SMS,
        cleanIdentifier = "9876543210",
        customer =
          FoundCustomerRecord(
            userId = "dinesh_click",
            customerName = "Dinesh Kumar",
            mobile = "09876543210",
            email = "dinesh@example.com",
          ),
        firebaseDispatcher = {
          FirebasePhoneDispatchResult.Failed("SMS delivery quota temporarily reached.")
        },
        signInAutoVerifiedCredential = { Result.failure(IllegalStateException("unused")) },
        postJsonFn = { url, _ ->
          postedCalls.add(url)
          Result.success(JSONObject().put("success", true))
        },
      )

    assertTrue("Failed Firebase Phone Auth must return failure instead of client OTP", failedResult.isFailure)
    assertTrue("No fallback endpoint should be called when SMS dispatch fails", postedCalls.isEmpty())
  }

  @Test
  fun verifyOtp_smsRequiresFirebaseCredentialAndRejectsInvalidOrFourDigitOtp() = runTest {
    OtpAuthClient.lastVerificationId = "fb_ver_strict_99"
    OtpAuthClient.lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
    var capturedCredentialArgs: Pair<String, String>? = null

    val fourDigitRejected =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.SMS,
        rawIdentifier = "9876543210",
        otp = "1234",
        requestId = "fb_ver_strict_99",
        verifyFirebaseCredential = { _, _ ->
          throw AssertionError("4-digit OTP must be rejected before calling FirebaseAuth")
        },
        postJsonFn = { _, _ -> Result.failure(AssertionError("Must not hit HTTP")) },
        signInWithEmailCustomToken = { Result.success(Unit) },
        resolveAuthenticatedUserId = { null },
      )
    assertTrue(fourDigitRejected.isFailure)

    val validSmsResult =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.SMS,
        rawIdentifier = "9876543210",
        otp = " 482910 ",
        requestId = "fb_ver_strict_99",
        verifyFirebaseCredential = { verificationId, cleanOtp ->
          capturedCredentialArgs = verificationId to cleanOtp
          Result.success("dinesh_click")
        },
        postJsonFn = { _, _ -> Result.failure(AssertionError("Must not hit HTTP")) },
        signInWithEmailCustomToken = { Result.success(Unit) },
        resolveAuthenticatedUserId = { "dinesh_click" },
      )
    assertTrue(validSmsResult.isSuccess)
    assertEquals("fb_ver_strict_99" to "482910", capturedCredentialArgs)
    assertEquals("dinesh_click", validSmsResult.getOrThrow().customerId)

    // Re-arm pending state and test invalid code rejection with zero bypass
    OtpAuthClient.lastVerificationId = "fb_ver_strict_99"
    OtpAuthClient.lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
    val invalidCodeRejected =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.SMS,
        rawIdentifier = "9876543210",
        otp = "000000",
        requestId = "fb_ver_strict_99",
        verifyFirebaseCredential = { _, _ ->
          Result.failure(IllegalStateException("Incorrect 6-digit OTP code."))
        },
        postJsonFn = { _, _ -> Result.success(JSONObject().put("verified", true)) },
        signInWithEmailCustomToken = { Result.success(Unit) },
        resolveAuthenticatedUserId = { "should_not_bypass" },
      )
    assertTrue(invalidCodeRejected.isFailure)
  }

  @Test
  fun emailOtpFlow_usesCustomerEmailEndpointsAndVerifiesStrictlyBeforeFirebaseSignIn() = runTest {
    val postedCalls = mutableListOf<Pair<String, JSONObject>>()

    // Customer record without registered email must fail before calling send endpoint
    val missingEmail =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.EMAIL,
        cleanIdentifier = "dinesh_click",
        customer = FoundCustomerRecord("dinesh_click", "Dinesh", "9876543210", email = ""),
        firebaseDispatcher = { throw AssertionError("Email OTP must not call Phone Auth") },
        signInAutoVerifiedCredential = { Result.failure(AssertionError("unused")) },
        postJsonFn = { url, body ->
          postedCalls.add(url to body)
          Result.success(JSONObject())
        },
      )
    assertTrue(missingEmail.isFailure)
    assertTrue(postedCalls.isEmpty())

    // Registered email (even when pre-login lookupCustomer returned null) hits customer-send-email-otp
    val sentEmail =
      OtpAuthClient.sendOtpWithStrategy(
        channel = OtpChannel.EMAIL,
        cleanIdentifier = "  Dinesh.Kumar@Example.com ",
        customer = null,
        firebaseDispatcher = { throw AssertionError("Email OTP must not call Phone Auth") },
        signInAutoVerifiedCredential = { Result.failure(AssertionError("unused")) },
        postJsonFn = { url, body ->
          postedCalls.add(url to body)
          Result.success(
            JSONObject()
              .put("success", true)
              .put("sessionId", "email_sess_77")
              .put("userId", "dinesh_click")
              .put("message", "Email OTP dispatched via Resend.")
          )
        },
      )
    assertTrue(sentEmail.isSuccess)
    assertEquals(1, postedCalls.size)
    assertEquals(OtpAuthClient.EMAIL_SEND_OTP_ENDPOINT, postedCalls[0].first)
    assertEquals("dinesh.kumar@example.com", postedCalls[0].second.getString("email"))
    assertEquals(OtpAuthProviderMode.EMAIL_BACKEND, sentEmail.getOrThrow().providerMode)

    // Verify hits /api/auth/customer-verify-email-otp with trimmed 6-digit OTP and signs customToken into Firebase
    var signedInCustomToken = ""
    val verifyOk =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.EMAIL,
        rawIdentifier = "dinesh.kumar@example.com",
        otp = " 739204 ",
        requestId = "email_sess_77",
        verifyFirebaseCredential = { _, _ -> throw AssertionError("Email OTP must not use PhoneAuth") },
        postJsonFn = { url, body ->
          postedCalls.add(url to body)
          assertEquals("739204", body.getString("otp"))
          assertEquals("dinesh.kumar@example.com", body.getString("email"))
          Result.success(
            JSONObject()
              .put("verified", true)
              .put("userId", "dinesh_click")
              .put("customToken", "firebase_ct_999")
          )
        },
        signInWithEmailCustomToken = { token ->
          signedInCustomToken = token
          Result.success(Unit)
        },
        resolveAuthenticatedUserId = { null },
      )
    assertTrue(verifyOk.isSuccess)
    assertEquals(OtpAuthClient.EMAIL_VERIFY_OTP_ENDPOINT, postedCalls[1].first)
    assertEquals("firebase_ct_999", signedInCustomToken)
    assertEquals("dinesh_click", verifyOk.getOrThrow().customerId)

    // Unconfirmed 200 {} or 429 lockout rejection must NEVER log user in
    OtpAuthClient.lastProviderMode = OtpAuthProviderMode.EMAIL_BACKEND
    OtpAuthClient.lastEmailAddress = "dinesh.kumar@example.com"
    val empty200Rejected =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.EMAIL,
        rawIdentifier = "dinesh.kumar@example.com",
        otp = "111111",
        requestId = "email_sess_77",
        verifyFirebaseCredential = { _, _ -> Result.failure(AssertionError("unused")) },
        postJsonFn = { _, _ -> Result.success(JSONObject()) },
        signInWithEmailCustomToken = { Result.success(Unit) },
        resolveAuthenticatedUserId = { null },
      )
    assertTrue("Empty JSON 200 must never bypass Email OTP", empty200Rejected.isFailure)

    val lockoutRejected =
      OtpAuthClient.verifyOtpWithStrategy(
        channel = OtpChannel.EMAIL,
        rawIdentifier = "dinesh.kumar@example.com",
        otp = "222222",
        requestId = "email_sess_77",
        verifyFirebaseCredential = { _, _ -> Result.failure(AssertionError("unused")) },
        postJsonFn = { _, _ ->
          Result.failure(HttpStatusException(429, "Maximum 5 verification attempts exceeded."))
        },
        signInWithEmailCustomToken = { Result.success(Unit) },
        resolveAuthenticatedUserId = { null },
      )
    assertTrue(lockoutRejected.isFailure)
    assertTrue(lockoutRejected.exceptionOrNull()?.message?.contains("5 verification attempts") == true)
  }
}
