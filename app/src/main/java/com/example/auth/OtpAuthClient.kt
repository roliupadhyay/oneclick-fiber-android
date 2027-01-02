package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.example.OneClickApplication
import com.example.data.BookingRepository
import com.example.firebase.FirebaseProvider
import com.example.security.PiiRedactor
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

enum class OtpChannel(val apiKey: String, val label: String, val shortLabel: String) {
  WHATSAPP("whatsapp", "SMS OTP", "SMS OTP"),
  SMS("sms", "SMS OTP (Firebase)", "SMS OTP"),
  EMAIL("email", "Email OTP", "Email OTP"),
}

enum class OtpAuthProviderMode {
  FIREBASE_PHONE_AUTH,
  EMAIL_BACKEND,
}

data class OtpSendResult(
  val requestId: String,
  val channel: OtpChannel,
  val identifier: String,
  val message: String,
  val customerName: String = "",
  val maskedMobile: String = "",
  val maskedEmail: String = "",
  val resolvedUserId: String = "",
  val providerMode: OtpAuthProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
  val autoVerifiedSession: VerifiedCustomerSession? = null,
)

data class VerifiedCustomerSession(
  val channel: OtpChannel,
  val identifier: String,
  val customerId: String?,
  val token: String?,
  val sessionId: String = "",
)

data class FoundCustomerRecord(
  val userId: String,
  val customerName: String,
  val mobile: String,
  val email: String,
)

internal class HttpStatusException(
  val statusCode: Int,
  override val message: String,
) : IllegalStateException(message)

internal sealed class FirebasePhoneDispatchResult {
  data class CodeSent(
    val verificationId: String,
    val resendToken: PhoneAuthProvider.ForceResendingToken? = null,
  ) : FirebasePhoneDispatchResult()

  data class AutoVerified(val credential: PhoneAuthCredential) : FirebasePhoneDispatchResult()

  data class Failed(val reason: String) : FirebasePhoneDispatchResult()
}

/**
 * Handles strict, tamper-proof customer OTP authentication:
 * 1. SMS OTP via Firebase Phone Auth (`PhoneAuthProvider.verifyPhoneNumber` +
 *    `FirebaseAuth.getInstance().signInWithCredential`) using strict `+91XXXXXXXXXX` E.164
 *    normalization and the active `Activity`.
 * 2. Verified Email OTP Alternate Flow via Cloudflare backend endpoints
 *    (`POST /api/auth/customer-send-email-otp` & `POST /api/auth/customer-verify-email-otp`)
 *    backed by Resend + SHA-256 `otp_sessions` (10-minute TTL, 5-attempt lockout) and Firebase
 *    custom-token sign-in.
 *
 * Zero offline, random, mock, or client-side bypass OTPs are ever generated or accepted.
 */
object OtpAuthClient {
  private const val TAG = "OtpAuthClient"
  const val BACKEND_BASE_URL = "https://oneclickinternetbroadbandservices.com"
  const val EMAIL_SEND_OTP_ENDPOINT = "$BACKEND_BASE_URL/api/auth/customer-send-email-otp"
  const val EMAIL_VERIFY_OTP_ENDPOINT = "$BACKEND_BASE_URL/api/auth/customer-verify-email-otp"
  private const val PHONE_AUTH_TIMEOUT_SEC = 60L
  private const val PHONE_AUTH_DISPATCH_TIMEOUT_MS = 25_000L

  private val INDIAN_E164_REGEX = Regex("^\\+91[6-9]\\d{9}$")
  private val EMAIL_REGEX = Regex("^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$")
  private val STRICT_6_DIGIT_OTP_REGEX = Regex("^\\d{6}$")

  @Volatile
  var lastVerificationId: String? = null

  @Volatile
  var lastProviderMode: OtpAuthProviderMode? = null

  @Volatile
  var lastNormalizedPhoneE164: String? = null

  @Volatile
  var lastEmailAddress: String? = null

  @Volatile
  var lastEmailSessionId: String? = null

  @Volatile
  var lastAutoVerifiedUserId: String? = null

  @Volatile
  private var lastForceResendingToken: PhoneAuthProvider.ForceResendingToken? = null

  @Volatile
  private var lastResendPhoneE164: String? = null

  @Volatile
  private var lastPaymentVerificationId: String? = null

  @Volatile
  private var lastPaymentForceResendingToken: PhoneAuthProvider.ForceResendingToken? = null

  @Volatile
  private var lastPaymentPhoneE164: String? = null

  @Volatile
  private var paymentAutoVerified: Boolean = false

  fun clearPendingState() {
    lastVerificationId = null
    lastProviderMode = null
    lastNormalizedPhoneE164 = null
    lastEmailAddress = null
    lastEmailSessionId = null
    lastAutoVerifiedUserId = null
    lastForceResendingToken = null
    lastResendPhoneE164 = null
    clearPendingPaymentState()
  }

  fun clearPendingPaymentState() {
    lastPaymentVerificationId = null
    lastPaymentForceResendingToken = null
    lastPaymentPhoneE164 = null
    paymentAutoVerified = false
  }

  /**
   * Extracts a clean 10-digit Indian mobile number from raw inputs like
   * `9876543210`, `09876543210`, `919876543210`, `00919876543210`, or `+91 98765-43210`.
   * Returns an empty string when input is not a valid Indian mobile number.
   */
  fun extractIndianMobile10(raw: String?): String {
    val digits = raw.orEmpty().filter(Char::isDigit)
    val ten =
      when {
        digits.length == 10 -> digits
        digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
        digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
        digits.length == 14 && digits.startsWith("0091") -> digits.drop(4)
        else -> ""
      }
    return if (ten.length == 10 && ten.first() in '6'..'9') ten else ""
  }

  /**
   * Normalizes a 10-digit or prefixed Indian mobile number to strict E.164 format `+91XXXXXXXXXX`.
   * Returns an empty string when input cannot be normalized to a valid Indian E.164 number.
   */
  fun normalizeIndianPhoneE164(raw: String?): String {
    val ten = extractIndianMobile10(raw)
    if (ten.isEmpty()) return ""
    val e164 = "+91$ten"
    return if (INDIAN_E164_REGEX.matches(e164)) e164 else ""
  }

  fun normalizeEmail(raw: String?): String = raw.orEmpty().trim().lowercase(Locale.US)

  fun isValidEmail(raw: String?): Boolean {
    val normalized = normalizeEmail(raw)
    return normalized.isNotEmpty() && EMAIL_REGEX.matches(normalized)
  }

  fun isStrictSixDigitOtp(raw: String?): Boolean {
    return STRICT_6_DIGIT_OTP_REGEX.matches(raw.orEmpty().trim())
  }

  fun maskMobile(mobile: String): String {
    val digits = mobile.filter(Char::isDigit).takeLast(10)
    return if (digits.length >= 4) {
      "+91 ••••••${digits.takeLast(4)}"
    } else {
      "your registered mobile"
    }
  }

  fun maskEmail(email: String): String {
    val normalized = normalizeEmail(email)
    return if (normalized.contains("@")) PiiRedactor.maskEmail(normalized) else "your registered email"
  }

  internal fun resolveActiveActivity(context: Context, explicitActivity: Activity? = null): Activity? {
    explicitActivity?.takeUnless { it.isFinishing || it.isDestroyed }?.let { return it }
    var cursor: Context? = context
    while (cursor is ContextWrapper) {
      if (cursor is Activity && !cursor.isFinishing && !cursor.isDestroyed) {
        return cursor
      }
      cursor = cursor.baseContext
    }
    return OneClickApplication.currentActivity?.takeUnless { it.isFinishing || it.isDestroyed }
  }

  internal fun buildSendEmailOtpPayload(
    email: String,
    identifier: String,
    userId: String,
    customerName: String,
  ): JSONObject =
    JSONObject().apply {
      if (email.isNotBlank()) put("email", email)
      put("identifier", identifier)
      if (userId.isNotBlank()) put("userId", userId)
      if (customerName.isNotBlank()) put("customerName", customerName)
      put("channel", OtpChannel.EMAIL.apiKey)
    }

  internal fun buildVerifyEmailOtpPayload(
    email: String,
    identifier: String,
    otp: String,
    requestId: String?,
    sessionId: String?,
  ): JSONObject =
    JSONObject().apply {
      val cleanOtp = otp.trim()
      if (email.isNotBlank()) put("email", email)
      put("identifier", identifier)
      put("otp", cleanOtp)
      put("code", cleanOtp)
      val effectiveSessionId = sessionId?.takeIf { it.isNotBlank() } ?: requestId?.takeIf { it.isNotBlank() }
      if (!effectiveSessionId.isNullOrBlank()) {
        put("requestId", effectiveSessionId)
        put("sessionId", effectiveSessionId)
      }
    }

  internal fun mapFirebaseVerificationError(error: Throwable?): String {
    if (error is FirebaseAuthInvalidCredentialsException) {
      return when (error.errorCode) {
        "ERROR_SESSION_EXPIRED" ->
          "This OTP code has expired. Please tap Resend OTP to receive a new 6-digit code."
        "ERROR_INVALID_VERIFICATION_CODE" ->
          "Incorrect 6-digit OTP code. Please check your SMS and try again."
        "ERROR_INVALID_PHONE_NUMBER" ->
          "Please enter a valid 10-digit Indian mobile number (+91)."
        else ->
          "Invalid or expired OTP code. Please check the code or tap Resend OTP."
      }
    }
    if (error is FirebaseTooManyRequestsException) {
      return "Too many SMS verification attempts right now. Please wait a few minutes or log in with Email OTP."
    }
    if (error is FirebaseAuthException) {
      return when (error.errorCode) {
        "ERROR_SESSION_EXPIRED" ->
          "This OTP code has expired. Please tap Resend OTP to receive a new code."
        "ERROR_QUOTA_EXCEEDED" ->
          "SMS delivery quota temporarily reached. Please use Email OTP to log in."
        "ERROR_APP_NOT_AUTHORIZED", "ERROR_MISSING_CLIENT_IDENTIFIER" ->
          "SMS verification could not verify app integrity on this device. Please use Email OTP or install the official release APK."
        "ERROR_CAPTCHA_CHECK_FAILED", "ERROR_WEB_CONTEXT_CANCELED" ->
          "Verification check was cancelled. Please try again or use Email OTP."
        else -> {
          val msg = PiiRedactor.redact(error.localizedMessage ?: error.message)
          msg.ifBlank { "SMS verification failed. Please retry or use Email OTP." }
        }
      }
    }
    val raw = PiiRedactor.redact(error?.localizedMessage ?: error?.message)
    return when {
      raw.contains("network", ignoreCase = true) ->
        "Network error during OTP verification. Please check your internet connection."
      raw.isNotBlank() -> raw
      else -> "Incorrect or expired OTP. Please try again."
    }
  }

  suspend fun lookupCustomer(context: Context, identifierInput: String): Result<FoundCustomerRecord> {
    val cleanInput = identifierInput.trim()
    if (cleanInput.isBlank()) {
      return Result.failure(
        IllegalArgumentException(
          "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
        )
      )
    }

    val db =
      FirebaseProvider.firestoreOrNull(context)
        ?: return Result.failure(
          IllegalStateException(
            "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
          )
        )

    return try {
      val candidates = linkedMapOf<String, DocumentSnapshot>()
      val digitsOnly = cleanInput.filter(Char::isDigit)
      val normalized10 =
        extractIndianMobile10(cleanInput).ifBlank {
          if (digitsOnly.length >= 7) digitsOnly.takeLast(10) else ""
        }
      val normalizedE164 = normalizeIndianPhoneE164(cleanInput)
      val isEmail = cleanInput.contains("@")

      val idFields = listOf("userId", "username", "subscriberId", "customerId")
      val variants =
        listOf(cleanInput, cleanInput.uppercase(Locale.US), cleanInput.lowercase(Locale.US)).distinct()

      for (variant in variants) {
        runCatching {
          val docSnap =
            db.collection(BookingRepository.COLLECTION_CUSTOMERS).document(variant).get().await()
          if (docSnap.exists()) candidates[docSnap.id] = docSnap
        }
        for (field in idFields) {
          runCatching {
            val snap =
              db.collection(BookingRepository.COLLECTION_CUSTOMERS)
                .whereEqualTo(field, variant)
                .limit(5)
                .get()
                .await()
            snap.documents.forEach { candidates[it.id] = it }
          }
        }
      }

      if (normalized10.length >= 7) {
        val phoneVariants =
          listOfNotNull(
            normalized10,
            normalizedE164.takeIf { it.isNotBlank() },
            "+91 $normalized10".takeIf { normalized10.length == 10 },
            "0$normalized10".takeIf { normalized10.length == 10 },
            "91$normalized10".takeIf { normalized10.length == 10 },
            digitsOnly.takeIf { it.isNotBlank() },
          ).distinct()
        for (phoneVal in phoneVariants) {
          for (field in listOf("mobile", "phone", "whatsapp", "mobile_no", "phone_number")) {
            runCatching {
              val snap =
                db.collection(BookingRepository.COLLECTION_CUSTOMERS)
                  .whereEqualTo(field, phoneVal)
                  .limit(5)
                  .get()
                  .await()
              snap.documents.forEach { candidates[it.id] = it }
            }
          }
        }
      }

      if (isEmail) {
        runCatching {
          val snap =
            db.collection(BookingRepository.COLLECTION_CUSTOMERS)
              .whereEqualTo("email", cleanInput.lowercase(Locale.US))
              .limit(5)
              .get()
              .await()
          snap.documents.forEach { candidates[it.id] = it }
        }
      }

      if (candidates.isEmpty()) {
        return Result.failure(
          IllegalStateException(
            "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
          )
        )
      }

      val doc =
        candidates.values.firstOrNull()
          ?: return Result.failure(
            IllegalStateException(
              "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
            )
          )
      val data =
        doc.data
          ?: return Result.failure(
            IllegalStateException(
              "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
            )
          )
      val customerName =
        listOf("fullName", "customerName", "name")
          .firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) }
          ?: "OneClick Subscriber"
      val userId =
        listOf("userId", "username", "subscriberId", "customerId")
          .firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) }
          ?: doc.id
      val rawMobile =
        listOf("mobile", "phone", "whatsapp", "mobile_no", "phone_number")
          .firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) }
          .orEmpty()
      val mobile =
        extractIndianMobile10(rawMobile).ifBlank { rawMobile.filter(Char::isDigit).takeLast(10) }
      // Never substitute a hardcoded fallback email if customer has no email registered
      val email =
        listOf("email", "emailId", "customerEmail")
          .firstNotNullOfOrNull { key ->
            data[key]?.toString()?.trim()?.lowercase(Locale.US)?.takeIf { isValidEmail(it) }
          }
          .orEmpty()

      Result.success(
        FoundCustomerRecord(
          userId = userId,
          customerName = customerName,
          mobile = mobile,
          email = email,
        )
      )
    } catch (_: Throwable) {
      Result.failure(
        IllegalStateException(
          "User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934)."
        )
      )
    }
  }

  private suspend fun dispatchFirebasePhoneAuth(
    context: Context,
    phoneE164: String,
    activity: Activity?,
    resendToken: PhoneAuthProvider.ForceResendingToken?,
  ): FirebasePhoneDispatchResult {
    if (!INDIAN_E164_REGEX.matches(phoneE164)) {
      return FirebasePhoneDispatchResult.Failed(
        "Please enter a valid 10-digit Indian mobile number (+91)."
      )
    }
    FirebaseProvider.ensureInitialized(context)
    val auth =
      runCatching { FirebaseAuth.getInstance() }.getOrNull()
        ?: return FirebasePhoneDispatchResult.Failed("Firebase Auth is unavailable on this device.")
    val activeActivity =
      resolveActiveActivity(context, activity)
        ?: return FirebasePhoneDispatchResult.Failed(
          "Unable to verify SMS without an active screen. Please try again."
        )

    return try {
      withContext(Dispatchers.Main.immediate) {
        withTimeoutOrNull(PHONE_AUTH_DISPATCH_TIMEOUT_MS) {
          suspendCancellableCoroutine<FirebasePhoneDispatchResult> { cont ->
            try {
              val callbacks =
                object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                  override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    Log.d(
                      TAG,
                      "Firebase Phone Auth auto-completed for ${PiiRedactor.maskPhone(phoneE164)}",
                    )
                    if (cont.isActive) {
                      cont.resume(FirebasePhoneDispatchResult.AutoVerified(credential))
                    }
                  }

                  override fun onVerificationFailed(e: FirebaseException) {
                    val friendly = mapFirebaseVerificationError(e)
                    Log.w(TAG, "Firebase Phone Auth failed: $friendly")
                    if (cont.isActive) {
                      cont.resume(FirebasePhoneDispatchResult.Failed(friendly))
                    }
                  }

                  override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken,
                  ) {
                    Log.d(
                      TAG,
                      "Firebase Phone Auth SMS OTP sent to ${PiiRedactor.maskPhone(phoneE164)}",
                    )
                    if (cont.isActive) {
                      cont.resume(
                        FirebasePhoneDispatchResult.CodeSent(
                          verificationId = verificationId,
                          resendToken = token,
                        )
                      )
                    }
                  }
                }

              val optionsBuilder =
                PhoneAuthOptions.newBuilder(auth)
                  .setPhoneNumber(phoneE164)
                  .setTimeout(PHONE_AUTH_TIMEOUT_SEC, TimeUnit.SECONDS)
                  .setActivity(activeActivity)
                  .setCallbacks(callbacks)
              if (resendToken != null) {
                optionsBuilder.setForceResendingToken(resendToken)
              }

              PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
            } catch (t: Throwable) {
              val reason = mapFirebaseVerificationError(t)
              Log.w(TAG, "Firebase Phone Auth setup failed: $reason")
              if (cont.isActive) cont.resume(FirebasePhoneDispatchResult.Failed(reason))
            }
          }
        }
          ?: FirebasePhoneDispatchResult.Failed(
            "SMS OTP request timed out. Please check your signal, retry, or use Email OTP."
          )
      }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      val reason = mapFirebaseVerificationError(t)
      Log.w(TAG, "Firebase Phone Auth threw: $reason")
      FirebasePhoneDispatchResult.Failed(reason)
    }
  }

  internal suspend fun sendOtpWithStrategy(
    channel: OtpChannel,
    cleanIdentifier: String,
    customer: FoundCustomerRecord?,
    firebaseDispatcher: suspend (phoneE164: String) -> FirebasePhoneDispatchResult,
    signInAutoVerifiedCredential: suspend (credential: PhoneAuthCredential) -> Result<String?>,
    postJsonFn: (url: String, body: JSONObject) -> Result<JSONObject>,
  ): Result<OtpSendResult> {
    if (channel == OtpChannel.EMAIL) {
      val targetEmail =
        customer?.email?.takeIf { isValidEmail(it) }?.let(::normalizeEmail)
          ?: cleanIdentifier.takeIf { isValidEmail(it) }?.let(::normalizeEmail)
          ?: ""

      if (customer != null && targetEmail.isEmpty()) {
        return Result.failure(
          IllegalStateException(
            "No registered email address found for this account. Please log in with Mobile SMS OTP or contact Support (+91 7208749934)."
          )
        )
      }
      if (targetEmail.isEmpty() && customer == null && !cleanIdentifier.contains("@")) {
        return Result.failure(
          IllegalArgumentException(
            "Please enter a valid registered email address to receive an Email OTP."
          )
        )
      }
      if (targetEmail.isEmpty() || !isValidEmail(targetEmail)) {
        return Result.failure(
          IllegalArgumentException("Please enter a valid registered email address.")
        )
      }

      clearPendingState()
      val payload =
        buildSendEmailOtpPayload(
          email = targetEmail,
          identifier = cleanIdentifier,
          userId = customer?.userId.orEmpty(),
          customerName = customer?.customerName.orEmpty(),
        )
      val response = postJsonFn(EMAIL_SEND_OTP_ENDPOINT, payload)
      if (response.isFailure) {
        val err = response.exceptionOrNull()
        return Result.failure(
          err ?: IllegalStateException("Unable to send Email OTP right now. Please try again.")
        )
      }

      val json = response.getOrThrow()
      val explicitlyRejected =
        (json.has("success") && !json.optBoolean("success", true)) ||
          (json.has("ok") && !json.optBoolean("ok", true))
      if (explicitlyRejected) {
        val rejectMsg =
          json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Unable to send Email OTP to ${maskEmail(targetEmail)}." }
        return Result.failure(IllegalStateException(rejectMsg))
      }

      val sessionId =
        json.optString("requestId").ifBlank { json.optString("sessionId") }.ifBlank { targetEmail }
      val resolvedUserId =
        json.optString("userId").ifBlank { customer?.userId.orEmpty() }
      val resolvedName =
        json.optString("customerName").ifBlank { customer?.customerName.orEmpty() }
      val maskedEmail =
        json.optString("maskedEmail").takeIf { it.isNotBlank() } ?: maskEmail(targetEmail)
      val maskedMobile =
        customer?.mobile?.takeIf { it.isNotBlank() }?.let(::maskMobile).orEmpty()
      val serverMessage =
        json.optString("message").takeIf { it.isNotBlank() }
          ?: "6-digit Email OTP sent to $maskedEmail (valid for 10 minutes)."

      lastProviderMode = OtpAuthProviderMode.EMAIL_BACKEND
      lastEmailAddress = targetEmail
      lastEmailSessionId = sessionId
      lastAutoVerifiedUserId = resolvedUserId.takeIf { it.isNotBlank() }

      return Result.success(
        OtpSendResult(
          requestId = sessionId,
          channel = OtpChannel.EMAIL,
          identifier = targetEmail,
          message = serverMessage,
          customerName = resolvedName,
          maskedMobile = maskedMobile,
          maskedEmail = maskedEmail,
          resolvedUserId = resolvedUserId,
          providerMode = OtpAuthProviderMode.EMAIL_BACKEND,
        )
      )
    }

    // Strict SMS / Phone Auth flow: normalize Indian mobile to E.164 +91XXXXXXXXXX
    val mobile10 =
      customer?.mobile?.let(::extractIndianMobile10)?.takeIf { it.isNotBlank() }
        ?: extractIndianMobile10(cleanIdentifier)
    val phoneE164 = normalizeIndianPhoneE164(mobile10)
    if (phoneE164.isEmpty()) {
      return Result.failure(
        IllegalArgumentException(
          if (customer == null && !cleanIdentifier.any(Char::isDigit)) {
            "User Not Found. Please log in with your registered 10-digit Mobile Number or Email address."
          } else {
            "No valid 10-digit Indian mobile number found to send SMS OTP (+91)."
          }
        )
      )
    }
    val masked = maskMobile(mobile10)

    val previousResendToken =
      if (lastResendPhoneE164 == phoneE164) lastForceResendingToken else null
    clearPendingState()
    lastNormalizedPhoneE164 = phoneE164

    return when (val dispatch = firebaseDispatcher(phoneE164)) {
      is FirebasePhoneDispatchResult.CodeSent -> {
        lastVerificationId = dispatch.verificationId
        lastForceResendingToken = dispatch.resendToken ?: previousResendToken
        lastResendPhoneE164 = phoneE164
        lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
        lastAutoVerifiedUserId = customer?.userId?.takeIf { it.isNotBlank() }
        Result.success(
          OtpSendResult(
            requestId = dispatch.verificationId,
            channel = OtpChannel.SMS,
            identifier = cleanIdentifier,
            message = "6-digit SMS OTP sent to $masked via Firebase Phone Auth.",
            customerName = customer?.customerName.orEmpty(),
            maskedMobile = masked,
            maskedEmail = customer?.email?.takeIf { isValidEmail(it) }?.let(::maskEmail).orEmpty(),
            resolvedUserId = customer?.userId.orEmpty(),
            providerMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
          )
        )
      }

      is FirebasePhoneDispatchResult.AutoVerified -> {
        val signInResult = signInAutoVerifiedCredential(dispatch.credential)
        if (signInResult.isFailure) {
          return Result.failure(
            signInResult.exceptionOrNull()
              ?: IllegalStateException("Firebase Phone Auth verification failed. Please try again.")
          )
        }
        val resolvedUid =
          signInResult.getOrNull()?.takeIf { it.isNotBlank() }
            ?: customer?.userId?.takeIf { it.isNotBlank() }
            ?: mobile10
        val autoSession =
          VerifiedCustomerSession(
            channel = OtpChannel.SMS,
            identifier = cleanIdentifier,
            customerId = resolvedUid,
            token = "fb_phone_${java.util.UUID.randomUUID()}",
          )
        lastAutoVerifiedUserId = resolvedUid
        lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
        Result.success(
          OtpSendResult(
            requestId = "auto_verified_$resolvedUid",
            channel = OtpChannel.SMS,
            identifier = cleanIdentifier,
            message = "Mobile number verified automatically via SMS for $masked.",
            customerName = customer?.customerName.orEmpty(),
            maskedMobile = masked,
            maskedEmail = customer?.email?.takeIf { isValidEmail(it) }?.let(::maskEmail).orEmpty(),
            resolvedUserId = resolvedUid,
            providerMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
            autoVerifiedSession = autoSession,
          )
        )
      }

      is FirebasePhoneDispatchResult.Failed -> {
        Result.failure(
          IllegalStateException(
            dispatch.reason.ifBlank {
              "Could not send SMS OTP to $masked. Please check your number or use Email OTP."
            }
          )
        )
      }
    }
  }

  suspend fun sendOtp(
    context: Context,
    channel: OtpChannel,
    rawIdentifier: String,
    activity: Activity? = null,
  ): Result<OtpSendResult> =
    withContext(Dispatchers.IO) {
      val cleanIdentifier = rawIdentifier.trim()
      if (cleanIdentifier.isBlank()) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter your registered mobile number, User ID, or email address.")
        )
      }

      val customer = lookupCustomer(context, cleanIdentifier).getOrNull()
      val effectiveChannel = if (channel == OtpChannel.EMAIL) OtpChannel.EMAIL else OtpChannel.SMS
      val targetPhoneForResend =
        customer?.mobile?.let(::normalizeIndianPhoneE164)?.takeIf { it.isNotBlank() }
          ?: normalizeIndianPhoneE164(cleanIdentifier)
      val resendToken =
        if (lastResendPhoneE164 == targetPhoneForResend) lastForceResendingToken else null

      sendOtpWithStrategy(
        channel = effectiveChannel,
        cleanIdentifier = cleanIdentifier,
        customer = customer,
        firebaseDispatcher = { phoneE164 ->
          dispatchFirebasePhoneAuth(
            context = context,
            phoneE164 = phoneE164,
            activity = activity,
            resendToken = resendToken,
          )
        },
        signInAutoVerifiedCredential = { credential ->
          signInStrictlyWithPhoneCredential(context, credential, cleanIdentifier)
        },
        postJsonFn = ::postJson,
      )
    }

  internal suspend fun verifyOtpWithStrategy(
    channel: OtpChannel,
    rawIdentifier: String,
    otp: String,
    requestId: String?,
    verifyFirebaseCredential: suspend (verificationId: String, cleanOtp: String) -> Result<String?>,
    postJsonFn: (url: String, body: JSONObject) -> Result<JSONObject>,
    signInWithEmailCustomToken: suspend (customToken: String) -> Result<Unit>,
    resolveAuthenticatedUserId: suspend (fallbackIdentifier: String) -> String?,
  ): Result<VerifiedCustomerSession> {
    val cleanOtp = otp.trim()
    if (!isStrictSixDigitOtp(cleanOtp)) {
      return Result.failure(
        IllegalArgumentException("Please enter the complete 6-digit OTP.")
      )
    }
    val cleanIdentifier = rawIdentifier.trim()

    // 1. Verified Email OTP Flow -> POST /api/auth/customer-verify-email-otp -> Firebase custom token sign-in
    if (channel == OtpChannel.EMAIL || lastProviderMode == OtpAuthProviderMode.EMAIL_BACKEND) {
      val targetEmail =
        lastEmailAddress?.takeIf { isValidEmail(it) }
          ?: cleanIdentifier.takeIf { isValidEmail(it) }?.let(::normalizeEmail).orEmpty()

      if (targetEmail.isBlank() && lastEmailSessionId.isNullOrBlank() && requestId.isNullOrBlank()) {
        return Result.failure(
          IllegalStateException("Email OTP session expired. Please request a new Email OTP.")
        )
      }

      val emailPayload =
        buildVerifyEmailOtpPayload(
          email = targetEmail,
          identifier = cleanIdentifier,
          otp = cleanOtp,
          requestId = requestId,
          sessionId = lastEmailSessionId,
        )
      val verifyResult = postJsonFn(EMAIL_VERIFY_OTP_ENDPOINT, emailPayload)
      if (verifyResult.isFailure) {
        val err = verifyResult.exceptionOrNull()
        return Result.failure(
          err ?: IllegalStateException("Incorrect, expired, or locked Email OTP. Please try again.")
        )
      }

      val json = verifyResult.getOrThrow()
      val explicitReject =
        (json.has("verified") && !json.optBoolean("verified", true)) ||
          (json.has("success") && !json.optBoolean("success", true)) ||
          (json.has("ok") && !json.optBoolean("ok", true))
      if (explicitReject) {
        val msg =
          json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Incorrect or expired Email OTP. Please try again." }
        return Result.failure(IllegalStateException(msg))
      }

      val customToken =
        listOf("customToken", "firebaseCustomToken", "firebase_custom_token")
          .firstNotNullOfOrNull { key ->
            json.optString(key, "").trim().takeIf { it.isNotBlank() && it != "null" }
          }
          .orEmpty()

      val explicitConfirmed =
        json.optBoolean("verified", false) ||
          json.optBoolean("success", false) ||
          json.optBoolean("ok", false) ||
          customToken.isNotBlank()
      if (!explicitConfirmed) {
        return Result.failure(
          IllegalStateException("Server did not confirm Email OTP verification. Please try again.")
        )
      }

      if (customToken.isNotBlank()) {
        val firebaseSignIn = signInWithEmailCustomToken(customToken)
        if (firebaseSignIn.isFailure) {
          val fbErr = firebaseSignIn.exceptionOrNull()
          return Result.failure(
            fbErr ?: IllegalStateException("Unable to complete Firebase sign-in after Email OTP verification.")
          )
        }
      }

      val resolvedUserId =
        json.optString("userId").trim().takeIf { it.isNotBlank() && it != "null" }
          ?: lastAutoVerifiedUserId?.takeIf { it.isNotBlank() }
          ?: resolveAuthenticatedUserId(targetEmail.ifBlank { cleanIdentifier })
          ?: targetEmail.ifBlank { cleanIdentifier }
      val sessionToken =
        json.optString("token").trim().takeIf { it.isNotBlank() && it != "null" }
          ?: "ocf_email_${java.util.UUID.randomUUID()}"
      clearPendingState()
      return Result.success(
        VerifiedCustomerSession(
          channel = OtpChannel.EMAIL,
          identifier = targetEmail.ifBlank { cleanIdentifier },
          customerId = resolvedUserId,
          token = sessionToken,
        )
      )
    }

    // 2. Strict Firebase Phone Auth SMS OTP verification (NO offline/client/legacy fallback)
    val verificationId =
      lastVerificationId?.takeIf { it.isNotBlank() }
        ?: requestId?.takeIf { it.isNotBlank() && !it.startsWith("auto_verified_") }
    if (verificationId.isNullOrBlank()) {
      return Result.failure(
        IllegalStateException("SMS OTP session not found or expired. Please tap Resend OTP.")
      )
    }

    val firebaseSignIn = verifyFirebaseCredential(verificationId, cleanOtp)
    if (firebaseSignIn.isFailure) {
      val fbErr = firebaseSignIn.exceptionOrNull()
      return Result.failure(IllegalStateException(mapFirebaseVerificationError(fbErr)))
    }

    val verifiedUserId =
      firebaseSignIn.getOrNull()?.takeIf { it.isNotBlank() }
        ?: lastAutoVerifiedUserId?.takeIf { it.isNotBlank() }
        ?: resolveAuthenticatedUserId(cleanIdentifier)
        ?: cleanIdentifier
    clearPendingState()
    return Result.success(
      VerifiedCustomerSession(
        channel = OtpChannel.SMS,
        identifier = cleanIdentifier,
        customerId = verifiedUserId,
        token = "fb_phone_${java.util.UUID.randomUUID()}",
      )
    )
  }

  private suspend fun signInStrictlyWithPhoneCredential(
    context: Context,
    credential: PhoneAuthCredential,
    rawIdentifier: String,
  ): Result<String?> {
    return try {
      FirebaseProvider.ensureInitialized(context)
      val auth = FirebaseAuth.getInstance()
      val authResult = auth.signInWithCredential(credential).await()
      val uid = authResult.user?.uid?.takeIf { it.isNotBlank() }
      val resolvedCustomerId =
        lastAutoVerifiedUserId?.takeIf { it.isNotBlank() }
          ?: lookupCustomer(context, rawIdentifier).getOrNull()?.userId
          ?: uid
          ?: rawIdentifier.trim()
      Result.success(resolvedCustomerId)
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      Result.failure(IllegalStateException(mapFirebaseVerificationError(t), t))
    }
  }

  suspend fun verifyOtp(
    context: Context,
    channel: OtpChannel,
    rawIdentifier: String,
    otp: String,
    requestId: String?,
  ): Result<VerifiedCustomerSession> =
    withContext(Dispatchers.IO) {
      verifyOtpWithStrategy(
        channel = channel,
        rawIdentifier = rawIdentifier,
        otp = otp,
        requestId = requestId,
        verifyFirebaseCredential = { verificationId, cleanOtp ->
          try {
            val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
            signInStrictlyWithPhoneCredential(context, credential, rawIdentifier)
          } catch (e: CancellationException) {
            throw e
          } catch (t: Throwable) {
            Result.failure(t)
          }
        },
        postJsonFn = ::postJson,
        signInWithEmailCustomToken = { customToken ->
          try {
            FirebaseProvider.ensureInitialized(context)
            FirebaseAuth.getInstance().signInWithCustomToken(customToken).await()
            Result.success(Unit)
          } catch (e: CancellationException) {
            throw e
          } catch (t: Throwable) {
            Result.failure(
              IllegalStateException(
                PiiRedactor.redact(t.localizedMessage ?: t.message)
                  .ifBlank { "Firebase sign-in failed after Email OTP verification." },
                t,
              )
            )
          }
        },
        resolveAuthenticatedUserId = { fallbackIdentifier ->
          lookupCustomer(context, fallbackIdentifier).getOrNull()?.userId
            ?: runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull()
        },
      )
    }

  /**
   * Step 3 (Quick Plan Recharge) — Dispatches a real 6-digit SMS OTP strictly via Firebase
   * Phone Auth (`PhoneAuthProvider.verifyPhoneNumber` with `+91` E.164 normalization).
   */
  suspend fun sendPaymentOtp(
    context: Context,
    mobile: String,
    userId: String,
    customerName: String,
    email: String = "",
    activity: Activity? = null,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val cleanMobile = extractIndianMobile10(mobile)
      val fullMobile = normalizeIndianPhoneE164(cleanMobile)
      if (fullMobile.isEmpty()) {
        return@withContext Result.failure(
          IllegalArgumentException("No valid 10-digit Indian mobile found for this account.")
        )
      }

      val resendToken =
        if (lastPaymentPhoneE164 == fullMobile) lastPaymentForceResendingToken else null
      paymentAutoVerified = false
      lastPaymentPhoneE164 = fullMobile

      when (
        val dispatch =
          dispatchFirebasePhoneAuth(
            context = context,
            phoneE164 = fullMobile,
            activity = activity,
            resendToken = resendToken,
          )
      ) {
        is FirebasePhoneDispatchResult.CodeSent -> {
          lastPaymentVerificationId = dispatch.verificationId
          lastPaymentForceResendingToken = dispatch.resendToken ?: resendToken
          Result.success("6-digit SMS OTP sent to ${maskMobile(cleanMobile)}.")
        }
        is FirebasePhoneDispatchResult.AutoVerified -> {
          val signIn = signInStrictlyWithPhoneCredential(context, dispatch.credential, userId)
          if (signIn.isSuccess) {
            paymentAutoVerified = true
            lastPaymentVerificationId = "auto_verified_payment"
            Result.success("Mobile number verified automatically via SMS for ${maskMobile(cleanMobile)}.")
          } else {
            Result.failure(
              signIn.exceptionOrNull()
                ?: IllegalStateException("Could not verify SMS credential. Please retry.")
            )
          }
        }
        is FirebasePhoneDispatchResult.Failed -> {
          Result.failure(IllegalStateException(dispatch.reason))
        }
      }
    }

  /**
   * Step 3 (Quick Plan Recharge) — Verifies the 6-digit Payment OTP strictly via
   * `FirebaseAuth.getInstance().signInWithCredential(PhoneAuthProvider.getCredential(verificationId, otp))`.
   */
  suspend fun verifyPaymentOtp(
    context: Context,
    mobile: String,
    userId: String,
    otp: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      if (paymentAutoVerified) {
        clearPendingPaymentState()
        return@withContext Result.success(Unit)
      }
      val cleanOtp = otp.trim()
      if (!isStrictSixDigitOtp(cleanOtp)) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter the complete 6-digit OTP.")
        )
      }
      val cleanMobile = extractIndianMobile10(mobile)
      val fullMobile = normalizeIndianPhoneE164(cleanMobile)
      if (fullMobile.isEmpty()) {
        return@withContext Result.failure(
          IllegalArgumentException("Invalid registered mobile number.")
        )
      }
      val verificationId = lastPaymentVerificationId?.takeIf { it.isNotBlank() }
        ?: return@withContext Result.failure(
          IllegalStateException("OTP session expired. Please tap Resend OTP.")
        )

      val signIn =
        try {
          val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
          signInStrictlyWithPhoneCredential(context, credential, userId)
        } catch (e: CancellationException) {
          throw e
        } catch (t: Throwable) {
          Result.failure(t)
        }

      if (signIn.isSuccess) {
        clearPendingPaymentState()
        Result.success(Unit)
      } else {
        Result.failure(
          IllegalStateException(mapFirebaseVerificationError(signIn.exceptionOrNull()))
        )
      }
    }

  private fun postJson(url: String, body: JSONObject): Result<JSONObject> {
    var connection: HttpURLConnection? = null
    return try {
      connection =
        (URL(url).openConnection() as HttpURLConnection).apply {
          requestMethod = "POST"
          connectTimeout = 12_000
          readTimeout = 18_000
          doOutput = true
          useCaches = false
          setRequestProperty("Content-Type", "application/json; charset=UTF-8")
          setRequestProperty("Accept", "application/json")
          setRequestProperty("Cache-Control", "no-cache")
        }

      OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
        writer.write(body.toString())
        writer.flush()
      }

      val statusCode = connection.responseCode
      val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
      val text =
        stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use(BufferedReader::readText) }
          .orEmpty()

      if (statusCode !in 200..299) {
        val serverMsg =
          runCatching {
            JSONObject(text).optString("message").ifBlank { JSONObject(text).optString("error") }
          }.getOrNull()?.takeIf { it.isNotBlank() }
        val fallbackMsg =
          when (statusCode) {
            400, 401 -> "Incorrect OTP code. Please check and try again."
            404 -> "Account or OTP session not found. Please check your registered email and try again."
            410 -> "This OTP code has expired. Please tap Resend OTP."
            429 -> "Too many incorrect attempts (limit reached). Please request a new OTP."
            else -> "OTP service returned HTTP $statusCode."
          }
        return Result.failure(
          HttpStatusException(
            statusCode = statusCode,
            message = serverMsg ?: fallbackMsg,
          )
        )
      }

      Result.success(if (text.isBlank()) JSONObject() else JSONObject(text))
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      Result.failure(t)
    } finally {
      runCatching { connection?.disconnect() }
    }
  }
}
