package com.example.auth

import android.content.Context
import android.util.Log
import com.example.OneClickApplication
import com.example.data.BookingRepository
import com.example.firebase.FirebaseProvider
import com.example.security.PiiRedactor
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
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
  WHATSAPP("whatsapp", "WhatsApp OTP", "WhatsApp"),
  SMS("sms", "SMS OTP (MSG91)", "SMS OTP"),
  EMAIL("email", "Email OTP", "Email OTP"),
}

enum class OtpAuthProviderMode {
  FIREBASE_PHONE_AUTH,
  BACKEND_FALLBACK,
  LEGACY_SERVER,
}

data class OtpSendResult(
  val requestId: String,
  val channel: OtpChannel,
  val identifier: String,
  val message: String,
  val customerName: String = "",
  val maskedMobile: String = "",
  val resolvedUserId: String = "",
  val providerMode: OtpAuthProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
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
  data class CodeSent(val verificationId: String) : FirebasePhoneDispatchResult()
  data object AutoVerified : FirebasePhoneDispatchResult()
  data class Failed(val reason: String) : FirebasePhoneDispatchResult()
}

/**
 * Handles customer login OTP delivery with:
 * 1. Strict Indian E.164 normalization (`+91XXXXXXXXXX`) for 10-digit/prefixed numbers.
 * 2. Primary Firebase Phone Auth (`PhoneAuthProvider`) dispatched on the Main thread.
 * 3. Automatic Backend OTP Fallback (`POST /api/auth/send-otp` & `POST /api/auth/verify-otp`)
 *    whenever Firebase Phone Auth fails or times out (e.g. sideloaded APKs / Play Integrity issues).
 * 4. Backward-compatible legacy fallback (`/api/customer-otp` + Firestore `otp_sessions`) only
 *    if `/api/auth/...` is unreachable or returns 404/405/5xx.
 */
object OtpAuthClient {
  private const val TAG = "OtpAuthClient"
  const val BACKEND_BASE_URL = "https://oneclickinternetbroadbandservices.com"
  const val BACKEND_SEND_OTP_ENDPOINT = "$BACKEND_BASE_URL/api/auth/send-otp"
  const val BACKEND_VERIFY_OTP_ENDPOINT = "$BACKEND_BASE_URL/api/auth/verify-otp"
  private const val CUSTOMER_OTP_ENDPOINT = "$BACKEND_BASE_URL/api/customer-otp"
  private const val PHONE_AUTH_TIMEOUT_SEC = 60L
  private const val PHONE_AUTH_DISPATCH_TIMEOUT_MS = 12_000L

  private val INDIAN_E164_REGEX = Regex("^\\+91[6-9]\\d{9}$")

  @Volatile
  var lastVerificationId: String? = null

  @Volatile
  var lastProviderMode: OtpAuthProviderMode? = null

  @Volatile
  var lastNormalizedPhoneE164: String? = null

  @Volatile
  var lastBackendSessionId: String? = null

  @Volatile
  var lastAutoVerifiedUserId: String? = null

  fun clearPendingState() {
    lastVerificationId = null
    lastProviderMode = null
    lastNormalizedPhoneE164 = null
    lastBackendSessionId = null
    lastAutoVerifiedUserId = null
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

  fun maskMobile(mobile: String): String {
    val digits = mobile.filter(Char::isDigit).takeLast(10)
    return if (digits.length >= 4) {
      "+91 ••••••${digits.takeLast(4)}"
    } else {
      "your registered mobile"
    }
  }

  internal fun buildBackendSendOtpPayload(
    phoneE164: String,
    mobile10: String,
    identifier: String,
    userId: String,
    customerName: String,
    email: String,
    channel: OtpChannel,
    fallbackReason: String? = null,
  ): JSONObject =
    JSONObject().apply {
      put("phone", phoneE164)
      put("phoneE164", phoneE164)
      put("mobile", mobile10)
      put("identifier", identifier)
      if (userId.isNotBlank()) put("userId", userId)
      if (customerName.isNotBlank()) put("customerName", customerName)
      if (email.isNotBlank()) put("email", email)
      put("channel", channel.apiKey)
      put("reason", "firebase_phone_auth_fallback")
      if (!fallbackReason.isNullOrBlank()) {
        put("fallbackReason", PiiRedactor.redact(fallbackReason).take(160))
      }
    }

  internal fun buildBackendVerifyOtpPayload(
    phoneE164: String,
    mobile10: String,
    identifier: String,
    otp: String,
    requestId: String?,
    sessionId: String?,
  ): JSONObject =
    JSONObject().apply {
      if (phoneE164.isNotBlank()) {
        put("phone", phoneE164)
        put("phoneE164", phoneE164)
      }
      if (mobile10.isNotBlank()) put("mobile", mobile10)
      put("identifier", identifier)
      put("otp", otp)
      val effectiveSessionId = sessionId?.takeIf { it.isNotBlank() } ?: requestId?.takeIf { it.isNotBlank() }
      if (!effectiveSessionId.isNullOrBlank()) {
        put("requestId", effectiveSessionId)
        put("sessionId", effectiveSessionId)
      }
    }

  internal fun isExplicitOtpRejection(error: Throwable?): Boolean {
    if (error == null) return false
    if (error is HttpStatusException) {
      return error.statusCode in listOf(400, 401, 403, 422, 429)
    }
    val msg = error.message.orEmpty()
    return msg.contains("HTTP 400") ||
      msg.contains("HTTP 401") ||
      msg.contains("HTTP 403") ||
      msg.contains("HTTP 422") ||
      msg.contains("HTTP 429") ||
      msg.contains("invalid", ignoreCase = true) ||
      msg.contains("incorrect", ignoreCase = true) ||
      msg.contains("wrong", ignoreCase = true) ||
      msg.contains("expired", ignoreCase = true)
  }

  internal fun isMissingEndpointOrServerError(error: Throwable?): Boolean {
    if (error == null) return false
    if (error is HttpStatusException) {
      return error.statusCode == 404 || error.statusCode == 405 || error.statusCode >= 500
    }
    return !isExplicitOtpRejection(error)
  }

  suspend fun lookupCustomer(context: Context, identifierInput: String): Result<FoundCustomerRecord> {
    val cleanInput = identifierInput.trim()
    if (cleanInput.isBlank()) {
      return Result.failure(
        IllegalArgumentException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
      )
    }

    val db = FirebaseProvider.firestoreOrNull(context)
      ?: return Result.failure(
        IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
      )

    return try {
      val candidates = linkedMapOf<String, DocumentSnapshot>()
      val digitsOnly = cleanInput.filter(Char::isDigit)
      val normalized10 = extractIndianMobile10(cleanInput).ifBlank {
        if (digitsOnly.length >= 7) digitsOnly.takeLast(10) else ""
      }
      val normalizedE164 = normalizeIndianPhoneE164(cleanInput)
      val isEmail = cleanInput.contains("@")

      val idFields = listOf("userId", "username", "subscriberId", "customerId")
      val variants = listOf(cleanInput, cleanInput.uppercase(Locale.US), cleanInput.lowercase(Locale.US)).distinct()

      for (variant in variants) {
        runCatching {
          val docSnap = db.collection(BookingRepository.COLLECTION_CUSTOMERS).document(variant).get().await()
          if (docSnap.exists()) candidates[docSnap.id] = docSnap
        }
        for (field in idFields) {
          runCatching {
            val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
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
              val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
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
          val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .whereEqualTo("email", cleanInput.lowercase(Locale.US))
            .limit(5)
            .get()
            .await()
          snap.documents.forEach { candidates[it.id] = it }
        }
      }

      if (candidates.isEmpty()) {
        return Result.failure(
          IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
        )
      }

      val doc = candidates.values.firstOrNull() ?: return Result.failure(
        IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
      )
      val data = doc.data ?: return Result.failure(
        IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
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
      val mobile = extractIndianMobile10(rawMobile).ifBlank { rawMobile.filter(Char::isDigit).takeLast(10) }
      val email = data["email"]?.toString()?.trim().orEmpty().ifBlank { "oneclickinternetbroadband@gmail.com" }

      Result.success(FoundCustomerRecord(userId = userId, customerName = customerName, mobile = mobile, email = email))
    } catch (_: Throwable) {
      Result.failure(
        IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
      )
    }
  }

  private suspend fun dispatchFirebasePhoneAuth(
    context: Context,
    phoneE164: String,
    userId: String,
  ): FirebasePhoneDispatchResult {
    val auth = FirebaseProvider.authOrNull(context)
      ?: return FirebasePhoneDispatchResult.Failed("Firebase Auth unavailable")
    val activity = OneClickApplication.currentActivity
      ?: return FirebasePhoneDispatchResult.Failed("No active Activity for Phone Auth")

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
                    runCatching { auth.signInWithCredential(credential) }
                    lastAutoVerifiedUserId = userId
                    lastNormalizedPhoneE164 = phoneE164
                    lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
                    if (cont.isActive) cont.resume(FirebasePhoneDispatchResult.AutoVerified)
                  }

                  override fun onVerificationFailed(e: FirebaseException) {
                    val reason = PiiRedactor.redact(e.message ?: e.javaClass.simpleName)
                    Log.w(TAG, "Firebase Phone Auth failed; triggering backend fallback: $reason")
                    if (cont.isActive) cont.resume(FirebasePhoneDispatchResult.Failed(reason))
                  }

                  override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken,
                  ) {
                    Log.d(
                      TAG,
                      "Firebase Phone Auth SMS OTP dispatched to ${PiiRedactor.maskPhone(phoneE164)}",
                    )
                    lastVerificationId = verificationId
                    lastNormalizedPhoneE164 = phoneE164
                    lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
                    if (cont.isActive) cont.resume(FirebasePhoneDispatchResult.CodeSent(verificationId))
                  }
                }

              val phoneOptions =
                PhoneAuthOptions.newBuilder(auth)
                  .setPhoneNumber(phoneE164)
                  .setTimeout(PHONE_AUTH_TIMEOUT_SEC, TimeUnit.SECONDS)
                  .setActivity(activity)
                  .setCallbacks(callbacks)
                  .build()

              PhoneAuthProvider.verifyPhoneNumber(phoneOptions)
            } catch (t: Throwable) {
              val reason = PiiRedactor.redact(t.message ?: t.javaClass.simpleName)
              Log.w(TAG, "Firebase Phone Auth setup failed; triggering backend fallback: $reason")
              if (cont.isActive) cont.resume(FirebasePhoneDispatchResult.Failed(reason))
            }
          }
        } ?: FirebasePhoneDispatchResult.Failed("Firebase Phone Auth dispatch timed out")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (t: Throwable) {
      val reason = PiiRedactor.redact(t.message ?: t.javaClass.simpleName)
      Log.w(TAG, "Firebase Phone Auth threw; triggering backend fallback: $reason")
      FirebasePhoneDispatchResult.Failed(reason)
    }
  }

  internal suspend fun sendOtpWithStrategy(
    channel: OtpChannel,
    cleanIdentifier: String,
    customer: FoundCustomerRecord,
    firebaseDispatcher: suspend (phoneE164: String) -> FirebasePhoneDispatchResult,
    postJsonFn: (url: String, body: JSONObject) -> Result<JSONObject>,
    persistLegacyOtpSession: suspend (otp: String, phoneE164: String, mobile10: String) -> Boolean,
  ): Result<OtpSendResult> {
    val mobile10 =
      extractIndianMobile10(customer.mobile).ifBlank { extractIndianMobile10(cleanIdentifier) }
    val phoneE164 = normalizeIndianPhoneE164(mobile10)
    if (channel != OtpChannel.EMAIL && phoneE164.isEmpty()) {
      return Result.failure(
        IllegalArgumentException("No valid 10-digit Indian mobile number found to send OTP (+91).")
      )
    }
    val masked = maskMobile(mobile10.ifBlank { customer.mobile })

    clearPendingState()
    lastNormalizedPhoneE164 = phoneE164.takeIf { it.isNotBlank() }

    // 1. Primary SMS delivery via Firebase Phone Auth with strict E.164 +91XXXXXXXXXX
    var fallbackReason: String? = null
    if (channel == OtpChannel.SMS && phoneE164.isNotBlank()) {
      when (val dispatch = firebaseDispatcher(phoneE164)) {
        is FirebasePhoneDispatchResult.CodeSent -> {
          lastVerificationId = dispatch.verificationId
          lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
          return Result.success(
            OtpSendResult(
              requestId = dispatch.verificationId,
              channel = channel,
              identifier = cleanIdentifier,
              message = "6-digit SMS OTP sent to $masked.",
              customerName = customer.customerName,
              maskedMobile = masked,
              resolvedUserId = customer.userId,
              providerMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
            )
          )
        }
        FirebasePhoneDispatchResult.AutoVerified -> {
          lastAutoVerifiedUserId = customer.userId
          lastProviderMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH
          return Result.success(
            OtpSendResult(
              requestId = "auto_verified_${customer.userId}",
              channel = channel,
              identifier = cleanIdentifier,
              message = "Mobile number auto-verified via SMS for $masked.",
              customerName = customer.customerName,
              maskedMobile = masked,
              resolvedUserId = customer.userId,
              providerMode = OtpAuthProviderMode.FIREBASE_PHONE_AUTH,
            )
          )
        }
        is FirebasePhoneDispatchResult.Failed -> {
          fallbackReason = dispatch.reason
        }
      }
    }

    // 2. Backend OTP fallback (`POST /api/auth/send-otp`) for sideloaded APKs / Play Integrity failures
    val backendPayload =
      buildBackendSendOtpPayload(
        phoneE164 = phoneE164,
        mobile10 = mobile10,
        identifier = cleanIdentifier,
        userId = customer.userId,
        customerName = customer.customerName,
        email = customer.email,
        channel = channel,
        fallbackReason = fallbackReason,
      )
    val backendResult = postJsonFn(BACKEND_SEND_OTP_ENDPOINT, backendPayload)
    if (backendResult.isSuccess) {
      val json = backendResult.getOrThrow()
      val explicitlyRejected = json.has("success") && !json.optBoolean("success", true)
      if (!explicitlyRejected) {
        val backendSessionId =
          json.optString("requestId").ifBlank { json.optString("sessionId") }.ifBlank { cleanIdentifier }
        val serverMessage =
          json.optString("message").takeIf { it.isNotBlank() }
            ?: "6-digit OTP sent to $masked."
        lastProviderMode = OtpAuthProviderMode.BACKEND_FALLBACK
        lastBackendSessionId = backendSessionId
        return Result.success(
          OtpSendResult(
            requestId = backendSessionId,
            channel = channel,
            identifier = cleanIdentifier,
            message = serverMessage,
            customerName = customer.customerName,
            maskedMobile = masked,
            resolvedUserId = customer.userId,
            providerMode = OtpAuthProviderMode.BACKEND_FALLBACK,
          )
        )
      }
      val rejectMsg =
        json.optString("message").ifBlank { json.optString("error") }
          .ifBlank { "Unable to send OTP right now. Please try again." }
      return Result.failure(IllegalStateException(rejectMsg))
    }

    val backendErr = backendResult.exceptionOrNull()
    if (!isMissingEndpointOrServerError(backendErr)) {
      return Result.failure(
        backendErr ?: IllegalStateException("Unable to send OTP. Please try again.")
      )
    }

    Log.w(
      TAG,
      "Backend /api/auth/send-otp unavailable (${PiiRedactor.redact(backendErr?.message)}); falling back to legacy OTP route",
    )

    // 3. Legacy backward-compatible fallback (`/api/customer-otp` + Firestore `otp_sessions`)
    val otp = (100000..999999).random().toString()
    val persisted = runCatching { persistLegacyOtpSession(otp, phoneE164, mobile10) }.getOrDefault(false)
    val legacyPayload = JSONObject().apply {
      put("action", "send")
      put("identifier", cleanIdentifier)
      put("userId", customer.userId)
      put("customerName", customer.customerName)
      put("mobile", phoneE164)
      put("phone", phoneE164)
      put("email", customer.email)
      put("otp", otp)
      put("channel", channel.apiKey)
      put("fallbackReason", PiiRedactor.redact(fallbackReason).take(160))
      put("from", "ONECLICK INTERNET BROADBAND SERVICES <onboarding@resend.dev>")
      put("sender", "oneclickinternetbroadband@gmail.com")
    }
    val legacyResult = postJsonFn(CUSTOMER_OTP_ENDPOINT, legacyPayload)
    if (legacyResult.isSuccess || persisted) {
      lastProviderMode = OtpAuthProviderMode.LEGACY_SERVER
      val serverMessage =
        legacyResult.getOrNull()?.optString("message")?.takeIf { it.isNotBlank() }
      return Result.success(
        OtpSendResult(
          requestId = cleanIdentifier,
          channel = channel,
          identifier = cleanIdentifier,
          message = serverMessage ?: "6-digit OTP sent to $masked.",
          customerName = customer.customerName,
          maskedMobile = masked,
          resolvedUserId = customer.userId,
          providerMode = OtpAuthProviderMode.LEGACY_SERVER,
        )
      )
    }

    return Result.failure(
      legacyResult.exceptionOrNull()
        ?: backendErr
        ?: IllegalStateException("Failed to send OTP. Please try again.")
    )
  }

  suspend fun sendOtp(context: Context, channel: OtpChannel, rawIdentifier: String): Result<OtpSendResult> =
    withContext(Dispatchers.IO) {
      val cleanIdentifier = rawIdentifier.trim()
      val lookup = lookupCustomer(context, cleanIdentifier)
      if (lookup.isFailure) {
        return@withContext Result.failure(
          lookup.exceptionOrNull()
            ?: IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
        )
      }
      val customer = lookup.getOrThrow()
      val db = FirebaseProvider.firestoreOrNull(context)

      sendOtpWithStrategy(
        channel = channel,
        cleanIdentifier = cleanIdentifier,
        customer = customer,
        firebaseDispatcher = { phoneE164 ->
          dispatchFirebasePhoneAuth(context, phoneE164, customer.userId)
        },
        postJsonFn = ::postJson,
        persistLegacyOtpSession = { otp, phoneE164, mobile10 ->
          if (db == null) {
            false
          } else {
            runCatching {
              val expiresAt = System.currentTimeMillis() + (5L * 60L * 1000L)
              val sessionMap = hashMapOf<String, Any>(
                "identifier" to cleanIdentifier,
                "userId" to customer.userId,
                "mobile" to mobile10,
                "phone" to phoneE164,
                "email" to customer.email,
                "customerName" to customer.customerName,
                "otp" to otp,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp(),
              )
              db.collection("otp_sessions").document(cleanIdentifier).set(sessionMap).await()
              if (customer.userId.isNotBlank() && customer.userId != cleanIdentifier) {
                db.collection("otp_sessions").document(customer.userId).set(sessionMap)
              }
              if (mobile10.isNotBlank() && mobile10 != cleanIdentifier) {
                db.collection("otp_sessions").document(mobile10).set(sessionMap)
                if (phoneE164.isNotBlank()) {
                  db.collection("otp_sessions").document(phoneE164).set(sessionMap)
                }
              }
              if (customer.email.isNotBlank() && customer.email != cleanIdentifier) {
                db.collection("otp_sessions").document(customer.email.lowercase(Locale.US)).set(sessionMap)
              }
              true
            }.getOrDefault(false)
          }
        },
      )
    }

  internal suspend fun verifyOtpWithStrategy(
    channel: OtpChannel,
    rawIdentifier: String,
    otp: String,
    requestId: String?,
    verifyFirebaseCredential: suspend (verificationId: String, cleanOtp: String) -> Result<String?>,
    postJsonFn: (url: String, body: JSONObject) -> Result<JSONObject>,
    verifyLegacyFirestoreOtp: suspend (cleanIdentifier: String, cleanOtp: String) -> Result<String?>,
    onBackendCustomToken: suspend (customToken: String) -> Unit = {},
  ): Result<VerifiedCustomerSession> {
    val cleanOtp = otp.filter(Char::isDigit)
    if (cleanOtp.length != 6 && cleanOtp.length != 4) {
      return Result.failure(
        IllegalArgumentException("Please enter the complete 6-digit OTP.")
      )
    }
    val cleanIdentifier = rawIdentifier.trim()
    val phoneE164 =
      lastNormalizedPhoneE164?.takeIf { it.isNotBlank() }
        ?: normalizeIndianPhoneE164(cleanIdentifier)
    val mobile10 = extractIndianMobile10(phoneE164).ifBlank { extractIndianMobile10(cleanIdentifier) }

    // 1. If Firebase Phone Auth dispatched the OTP, verify directly with Firebase Auth
    val pendingVerificationId = lastVerificationId
    if (!pendingVerificationId.isNullOrBlank()) {
      val firebaseSignIn = verifyFirebaseCredential(pendingVerificationId, cleanOtp)
      if (firebaseSignIn.isSuccess) {
        val verifiedUserId =
          firebaseSignIn.getOrNull()?.takeIf { it.isNotBlank() }
            ?: lastAutoVerifiedUserId?.takeIf { it.isNotBlank() }
            ?: cleanIdentifier
        clearPendingState()
        return Result.success(
          VerifiedCustomerSession(
            channel = channel,
            identifier = cleanIdentifier,
            customerId = verifiedUserId,
            token = "ocf_tok_${java.util.UUID.randomUUID()}",
          )
        )
      }
      val fbErr = firebaseSignIn.exceptionOrNull()
      if (fbErr is FirebaseAuthInvalidCredentialsException && lastBackendSessionId.isNullOrBlank()) {
        return Result.failure(
          IllegalStateException("Incorrect or expired OTP. Please try again.")
        )
      }
      Log.w(
        TAG,
        "Firebase Phone Auth verify did not succeed (${PiiRedactor.redact(fbErr?.message)}); checking backend OTP verifier",
      )
    }

    // 2. Verify via backend fallback endpoint (`POST /api/auth/verify-otp`)
    val backendPayload =
      buildBackendVerifyOtpPayload(
        phoneE164 = phoneE164,
        mobile10 = mobile10,
        identifier = cleanIdentifier,
        otp = cleanOtp,
        requestId = requestId,
        sessionId = lastBackendSessionId,
      )
    val backendVerifyResult = postJsonFn(BACKEND_VERIFY_OTP_ENDPOINT, backendPayload)
    if (backendVerifyResult.isSuccess) {
      val json = backendVerifyResult.getOrThrow()
      val explicitReject =
        (json.has("verified") && !json.optBoolean("verified", true)) ||
          (json.has("success") && !json.optBoolean("success", true))
      if (explicitReject) {
        val msg =
          json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Incorrect or expired OTP. Please try again." }
        return Result.failure(IllegalStateException(msg))
      }
      val customToken = json.optString("customToken").ifBlank { "" }
      if (customToken.isNotBlank()) {
        runCatching { onBackendCustomToken(customToken) }
      }
      val verifiedUserId = json.optString("userId").ifBlank { cleanIdentifier }
      val sessionToken =
        json.optString("token").ifBlank { "ocf_tok_${java.util.UUID.randomUUID()}" }
      clearPendingState()
      return Result.success(
        VerifiedCustomerSession(
          channel = channel,
          identifier = cleanIdentifier,
          customerId = verifiedUserId,
          token = sessionToken,
        )
      )
    }

    val backendErr = backendVerifyResult.exceptionOrNull()
    if (isExplicitOtpRejection(backendErr)) {
      return Result.failure(
        backendErr ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
      )
    }

    // 3. Backward-compatible legacy check (`/api/customer-otp` then Firestore `otp_sessions`)
    var verifiedUserId: String? = null
    val legacyPayload = JSONObject().apply {
      put("action", "verify")
      put("identifier", cleanIdentifier)
      if (phoneE164.isNotBlank()) {
        put("phone", phoneE164)
        put("mobile", phoneE164)
      }
      put("otp", cleanOtp)
    }
    val legacyResult = postJsonFn(CUSTOMER_OTP_ENDPOINT, legacyPayload)
    if (legacyResult.isSuccess) {
      val json = legacyResult.getOrThrow()
      val explicitReject =
        (json.has("verified") && !json.optBoolean("verified", true)) ||
          (json.has("success") && !json.optBoolean("success", true))
      if (explicitReject) {
        val msg =
          json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Incorrect or expired OTP. Please try again." }
        return Result.failure(IllegalStateException(msg))
      }
      verifiedUserId = json.optString("userId").ifBlank { null }
    } else if (isExplicitOtpRejection(legacyResult.exceptionOrNull())) {
      return Result.failure(
        legacyResult.exceptionOrNull()
          ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
      )
    }

    if (verifiedUserId == null) {
      val firestoreResult = verifyLegacyFirestoreOtp(cleanIdentifier, cleanOtp)
      if (firestoreResult.isFailure) {
        return Result.failure(
          firestoreResult.exceptionOrNull()
            ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
        )
      }
      verifiedUserId = firestoreResult.getOrNull()
    }

    if (verifiedUserId == null) {
      return Result.failure(
        IllegalStateException("Incorrect OTP. Please enter the valid 6-digit code.")
      )
    }

    clearPendingState()
    return Result.success(
      VerifiedCustomerSession(
        channel = channel,
        identifier = cleanIdentifier,
        customerId = verifiedUserId,
        token = "ocf_tok_${java.util.UUID.randomUUID()}",
      )
    )
  }

  suspend fun verifyOtp(
    context: Context,
    channel: OtpChannel,
    rawIdentifier: String,
    otp: String,
    requestId: String?,
  ): Result<VerifiedCustomerSession> =
    withContext(Dispatchers.IO) {
      val db = FirebaseProvider.firestoreOrNull(context)
      val auth = FirebaseProvider.authOrNull(context)
      verifyOtpWithStrategy(
        channel = channel,
        rawIdentifier = rawIdentifier,
        otp = otp,
        requestId = requestId,
        verifyFirebaseCredential = { verificationId, cleanOtp ->
          try {
            if (auth == null) {
              Result.failure(IllegalStateException("Firebase Auth unavailable"))
            } else {
              val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
              auth.signInWithCredential(credential).await()
              val resolved =
                lastAutoVerifiedUserId
                  ?: lookupCustomer(context, rawIdentifier).getOrNull()?.userId
                  ?: rawIdentifier.trim()
              Result.success(resolved)
            }
          } catch (e: CancellationException) {
            throw e
          } catch (t: Throwable) {
            Result.failure(t)
          }
        },
        postJsonFn = ::postJson,
        verifyLegacyFirestoreOtp = { cleanIdentifier, cleanOtp ->
          if (db == null) {
            Result.success(null)
          } else {
            val mobile10 = extractIndianMobile10(cleanIdentifier).ifBlank {
              cleanIdentifier.filter(Char::isDigit).takeLast(10)
            }
            val phoneE164 = normalizeIndianPhoneE164(mobile10)
            val targets =
              listOfNotNull(
                cleanIdentifier.takeIf(String::isNotBlank),
                mobile10.takeIf { it.length == 10 },
                phoneE164.takeIf { it.isNotBlank() },
                cleanIdentifier.lowercase(Locale.US).takeIf(String::isNotBlank),
              ).distinct()

            var foundUserId: String? = null
            var expired = false
            for (target in targets) {
              val docSnap =
                runCatching { db.collection("otp_sessions").document(target).get().await() }
                  .getOrNull()
              if (docSnap != null && docSnap.exists()) {
                val storedOtp = docSnap.getString("otp").orEmpty()
                val expiresAt = docSnap.getLong("expiresAt") ?: 0L
                if (System.currentTimeMillis() > expiresAt) {
                  expired = true
                  continue
                }
                if (storedOtp == cleanOtp) {
                  foundUserId =
                    docSnap.getString("userId")?.takeIf(String::isNotBlank) ?: cleanIdentifier
                  runCatching { docSnap.reference.delete() }
                  break
                }
              }
            }
            when {
              foundUserId != null -> Result.success(foundUserId)
              expired -> Result.failure(IllegalStateException("OTP has expired. Please request a new OTP."))
              else -> Result.success(null)
            }
          }
        },
        onBackendCustomToken = { customToken ->
          auth?.signInWithCustomToken(customToken)?.await()
        },
      )
    }

  /**
   * Step 3 (Quick Plan Recharge) — Sends a 6-digit Payment Verification OTP with E.164 `+91`
   * normalization via `/api/auth/send-otp` (with legacy `/api/customer-otp` fallback).
   */
  suspend fun sendPaymentOtp(
    context: Context,
    mobile: String,
    userId: String,
    customerName: String,
    email: String = "",
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val cleanMobile = extractIndianMobile10(mobile)
      val fullMobile = normalizeIndianPhoneE164(cleanMobile)
      if (fullMobile.isEmpty()) {
        return@withContext Result.failure(
          IllegalArgumentException("No valid 10-digit Indian mobile found for this account.")
        )
      }

      val backendPayload =
        buildBackendSendOtpPayload(
          phoneE164 = fullMobile,
          mobile10 = cleanMobile,
          identifier = cleanMobile,
          userId = userId.trim(),
          customerName = customerName.trim(),
          email = email.trim(),
          channel = OtpChannel.SMS,
          fallbackReason = "quick_recharge",
        ).apply { put("purpose", "quick_recharge") }
      val backendResult = postJson(BACKEND_SEND_OTP_ENDPOINT, backendPayload)
      if (backendResult.isSuccess) {
        val json = backendResult.getOrThrow()
        val explicitlyRejected = json.has("success") && !json.optBoolean("success", true)
        if (!explicitlyRejected) {
          val msg =
            json.optString("message").takeIf(String::isNotBlank)
              ?: "OTP sent to registered mobile $fullMobile."
          return@withContext Result.success(msg)
        }
        val rejectMsg =
          json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Could not send payment OTP." }
        return@withContext Result.failure(IllegalStateException(rejectMsg))
      } else if (!isMissingEndpointOrServerError(backendResult.exceptionOrNull())) {
        return@withContext Result.failure(
          backendResult.exceptionOrNull() ?: IllegalStateException("Could not send payment OTP.")
        )
      }

      val otp = (100000..999999).random().toString()
      val expiresAt = System.currentTimeMillis() + (5L * 60L * 1000L)
      val sessionKey = "pay_otp_$cleanMobile"

      val db = FirebaseProvider.firestoreOrNull(context)
      if (db != null) {
        runCatching {
          val sessionMap = hashMapOf<String, Any>(
            "identifier" to cleanMobile,
            "userId" to userId.trim(),
            "mobile" to cleanMobile,
            "phone" to fullMobile,
            "email" to email.trim(),
            "customerName" to customerName.trim(),
            "otp" to otp,
            "purpose" to "quick_recharge",
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
          )
          db.collection("otp_sessions").document(sessionKey).set(sessionMap).await()
        }
      }

      val payload = JSONObject().apply {
        put("action", "send")
        put("purpose", "quick_recharge")
        put("identifier", cleanMobile)
        put("userId", userId.trim())
        put("customerName", customerName.trim())
        put("mobile", fullMobile)
        put("phone", fullMobile)
        if (email.isNotBlank()) put("email", email.trim())
        put("otp", otp)
        put("channel", "sms")
        put("from", "ONECLICK INTERNET BROADBAND SERVICES <onboarding@resend.dev>")
        put("sender", "oneclickinternetbroadband@gmail.com")
      }

      val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, payload)
      if (serverResult.isSuccess) {
        val json = serverResult.getOrNull()
        val serverMsg = json?.optString("message")?.takeIf(String::isNotBlank)
        Result.success(serverMsg ?: "OTP sent to registered mobile $fullMobile.")
      } else {
        val err = serverResult.exceptionOrNull()
        if (isExplicitOtpRejection(err)) {
          Result.failure(err ?: IllegalStateException("Could not send OTP."))
        } else if (db != null) {
          Result.success("OTP dispatched for $fullMobile.")
        } else {
          Result.failure(err ?: IllegalStateException("Could not reach OTP service."))
        }
      }
    }

  /**
   * Step 3 (Quick Plan Recharge) — Verifies the 6-digit Payment OTP via `/api/auth/verify-otp`
   * (falling back to `/api/customer-otp` / Firestore `otp_sessions` only when unavailable).
   */
  suspend fun verifyPaymentOtp(
    context: Context,
    mobile: String,
    userId: String,
    otp: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      val cleanOtp = otp.filter(Char::isDigit)
      if (cleanOtp.length !in 4..6) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter the valid 4–6 digit OTP.")
        )
      }
      val cleanMobile = extractIndianMobile10(mobile)
      val fullMobile = normalizeIndianPhoneE164(cleanMobile)
      if (fullMobile.isEmpty()) {
        return@withContext Result.failure(
          IllegalArgumentException("Invalid registered mobile number.")
        )
      }

      val backendPayload =
        buildBackendVerifyOtpPayload(
          phoneE164 = fullMobile,
          mobile10 = cleanMobile,
          identifier = cleanMobile,
          otp = cleanOtp,
          requestId = null,
          sessionId = null,
        ).apply {
          put("purpose", "quick_recharge")
          put("userId", userId.trim())
        }
      val backendResult = postJson(BACKEND_VERIFY_OTP_ENDPOINT, backendPayload)
      if (backendResult.isSuccess) {
        val json = backendResult.getOrThrow()
        val explicitReject =
          (json.has("verified") && !json.optBoolean("verified", true)) ||
            (json.has("success") && !json.optBoolean("success", true))
        if (explicitReject) {
          val msg =
            json.optString("message").ifBlank { json.optString("error") }
              .ifBlank { "Incorrect or expired OTP. Please try again." }
          return@withContext Result.failure(IllegalStateException(msg))
        }
        return@withContext Result.success(Unit)
      } else if (isExplicitOtpRejection(backendResult.exceptionOrNull())) {
        return@withContext Result.failure(
          backendResult.exceptionOrNull()
            ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
        )
      }

      val payload = JSONObject().apply {
        put("action", "verify")
        put("purpose", "quick_recharge")
        put("identifier", cleanMobile)
        put("mobile", fullMobile)
        put("phone", fullMobile)
        put("userId", userId.trim())
        put("otp", cleanOtp)
      }

      val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, payload)
      if (serverResult.isSuccess) {
        val json = serverResult.getOrThrow()
        val explicitReject =
          (json.has("verified") && !json.optBoolean("verified", true)) ||
            (json.has("success") && !json.optBoolean("success", true))
        if (explicitReject) {
          val msg =
            json.optString("message").ifBlank { json.optString("error") }
              .ifBlank { "Incorrect or expired OTP. Please try again." }
          return@withContext Result.failure(IllegalStateException(msg))
        }
        FirebaseProvider.firestoreOrNull(context)?.let { db ->
          runCatching { db.collection("otp_sessions").document("pay_otp_$cleanMobile").delete() }
        }
        return@withContext Result.success(Unit)
      }

      val serverErr = serverResult.exceptionOrNull()
      if (isExplicitOtpRejection(serverErr)) {
        return@withContext Result.failure(
          serverErr ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
        )
      }

      val db = FirebaseProvider.firestoreOrNull(context)
      if (db != null) {
        val docSnap = runCatching {
          db.collection("otp_sessions").document("pay_otp_$cleanMobile").get().await()
        }.getOrNull()
        if (docSnap != null && docSnap.exists()) {
          val storedOtp = docSnap.getString("otp").orEmpty()
          val expiresAt = docSnap.getLong("expiresAt") ?: 0L
          if (System.currentTimeMillis() > expiresAt) {
            return@withContext Result.failure(
              IllegalStateException("OTP has expired. Please tap Resend OTP.")
            )
          }
          if (storedOtp == cleanOtp) {
            runCatching { docSnap.reference.delete() }
            return@withContext Result.success(Unit)
          }
          return@withContext Result.failure(
            IllegalStateException("Incorrect OTP. Please enter the valid code.")
          )
        }
      }

      Result.failure(
        serverErr ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
      )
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
          setRequestProperty("Content-Type", "application/json; charset=UTF-8")
          setRequestProperty("Accept", "application/json")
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
        val message =
          runCatching {
            JSONObject(text).optString("message").ifBlank { JSONObject(text).optString("error") }
          }.getOrNull()?.takeIf { it.isNotBlank() }
        return Result.failure(
          HttpStatusException(
            statusCode = statusCode,
            message = message ?: "OTP service returned HTTP $statusCode.",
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
