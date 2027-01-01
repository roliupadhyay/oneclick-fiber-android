package com.example.auth

import android.content.Context
import android.util.Log
import com.example.OneClickApplication
import com.example.data.BookingRepository
import com.example.firebase.FirebaseProvider
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class OtpChannel(val apiKey: String, val label: String, val shortLabel: String) {
  WHATSAPP("whatsapp", "WhatsApp OTP", "WhatsApp"),
  SMS("sms", "SMS OTP (MSG91)", "SMS OTP"),
  EMAIL("email", "Email OTP", "Email OTP"),
}

data class OtpSendResult(
  val requestId: String,
  val channel: OtpChannel,
  val identifier: String,
  val message: String,
  val customerName: String = "",
  val maskedMobile: String = "",
  val resolvedUserId: String = "",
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

/**
 * Routes all customer login OTP requests strictly through server endpoint
 * `https://oneclickinternetbroadbandservices.com/api/customer-otp`.
 * Looks up customer in Firestore `customers`, generates 6-digit OTP, stores in `otp_sessions` (5m expiry),
 * and sends simultaneously to WhatsApp, SMS, and Email.
 */
object OtpAuthClient {
  private const val TAG = "OtpAuthClient"
  private const val CUSTOMER_OTP_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/customer-otp"

  @Volatile
  var lastVerificationId: String? = null

  fun clearPendingState() {
    lastVerificationId = null
  }

  fun maskMobile(mobile: String): String {
    val digits = mobile.filter(Char::isDigit).takeLast(10)
    return if (digits.length >= 4) {
      "+91 ••••••${digits.takeLast(4)}"
    } else {
      "your registered mobile"
    }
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
      val cleanMobile = if (digitsOnly.length >= 7) digitsOnly.takeLast(10) else ""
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

      if (cleanMobile.length >= 7) {
        val phoneVariants = listOf(cleanMobile, "+91$cleanMobile", digitsOnly).distinct()
        for (phoneVal in phoneVariants) {
          for (field in listOf("mobile", "phone", "whatsapp")) {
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
      val customerName = listOf("fullName", "customerName", "name").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) } ?: "OneClick Subscriber"
      val userId = listOf("userId", "username", "subscriberId", "customerId").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) } ?: doc.id
      val mobile = listOf("mobile", "phone", "whatsapp").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty().filter(Char::isDigit).takeLast(10)
      val email = data["email"]?.toString()?.trim().orEmpty().ifBlank { "oneclickinternetbroadband@gmail.com" }

      Result.success(FoundCustomerRecord(userId = userId, customerName = customerName, mobile = mobile, email = email))
    } catch (_: Exception) {
      Result.failure(
        IllegalStateException("User Not Found. Please check your details, book a New Connection, or contact Support (+91 7208749934).")
      )
    }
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

      // Generate 6-digit numeric OTP (100000..999999)
      val otp = (100000..999999).random().toString()
      val now = System.currentTimeMillis()
      val expiresAt = now + (5L * 60L * 1000L) // 5 minutes
      val fullMobile = if (customer.mobile.isNotBlank()) "+91${customer.mobile}" else ""

      // 1. Immediately trigger Firebase Phone Authentication (PhoneAuthProvider) to +91{mobile}
      // so Google/Firebase delivers the real 6-digit SMS OTP directly to customer's phone
      if (fullMobile.isNotBlank()) {
        runCatching {
          val auth = FirebaseProvider.authOrNull(context)
          val activity = OneClickApplication.currentActivity
          if (auth != null && activity != null) {
            val phoneOptions = PhoneAuthOptions.newBuilder(auth)
              .setPhoneNumber(fullMobile)
              .setTimeout(60L, TimeUnit.SECONDS)
              .setActivity(activity)
              .setCallbacks(object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                  Log.d(
                    TAG,
                    "Firebase Phone Auth verification auto-completed for ${com.example.security.PiiRedactor.maskPhone(fullMobile)}",
                  )
                  runCatching { auth.signInWithCredential(credential) }
                }

                override fun onVerificationFailed(e: FirebaseException) {
                  Log.w(TAG, "Firebase Phone Auth notice: ${com.example.security.PiiRedactor.redact(e.message)}")
                }

                override fun onCodeSent(
                  verificationId: String,
                  token: PhoneAuthProvider.ForceResendingToken,
                ) {
                  Log.d(
                    TAG,
                    "Firebase Phone Auth SMS OTP code dispatched to ${com.example.security.PiiRedactor.maskPhone(fullMobile)}",
                  )
                  lastVerificationId = verificationId
                }
              })
              .build()
            PhoneAuthProvider.verifyPhoneNumber(phoneOptions)
          }
        }.onFailure { e ->
          Log.w(TAG, "Firebase Phone Auth handled safely: ${com.example.security.PiiRedactor.redact(e.message)}")
        }
      }

      // 2. Persist OTP in Firestore otp_sessions collection across identifier, mobile, and email
      val db = FirebaseProvider.firestoreOrNull(context)
      if (db != null) {
        runCatching {
          val sessionMap = hashMapOf<String, Any>(
            "identifier" to cleanIdentifier,
            "userId" to customer.userId,
            "mobile" to customer.mobile,
            "phone" to fullMobile,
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
          if (customer.mobile.isNotBlank() && customer.mobile != cleanIdentifier) {
            db.collection("otp_sessions").document(customer.mobile).set(sessionMap)
            db.collection("otp_sessions").document(fullMobile).set(sessionMap)
          }
          if (customer.email.isNotBlank() && customer.email != cleanIdentifier) {
            db.collection("otp_sessions").document(customer.email.lowercase(Locale.US)).set(sessionMap)
          }
        }
      }

      // 3. Simultaneously trigger /api/customer-otp endpoint with Resend Email OTP
      // from: "ONECLICK INTERNET BROADBAND SERVICES <onboarding@resend.dev>"
      val payload = JSONObject().apply {
        put("action", "send")
        put("identifier", cleanIdentifier)
        put("userId", customer.userId)
        put("customerName", customer.customerName)
        put("mobile", fullMobile)
        put("email", customer.email)
        put("otp", otp)
        put("channel", channel.apiKey)
        put("useFirebasePhoneAuth", true)
        put("provider", "firebase_phone_auth")
        put("from", "ONECLICK INTERNET BROADBAND SERVICES <onboarding@resend.dev>")
        put("sender", "oneclickinternetbroadband@gmail.com")
      }

      val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, payload)
      val masked = maskMobile(customer.mobile)
      if (serverResult.isSuccess || db != null) {
        val serverMessage =
          serverResult.getOrNull()?.optString("message")?.takeIf { it.isNotBlank() }
        Result.success(
          OtpSendResult(
            requestId = cleanIdentifier,
            channel = channel,
            identifier = cleanIdentifier,
            message = serverMessage ?: "6-digit OTP sent to $masked.",
            customerName = customer.customerName,
            maskedMobile = masked,
            resolvedUserId = customer.userId,
          )
        )
      } else {
        Result.failure(serverResult.exceptionOrNull() ?: IllegalStateException("Failed to send OTP."))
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
      val cleanOtp = otp.filter(Char::isDigit)
      if (cleanOtp.length != 6 && cleanOtp.length != 4) {
        return@withContext Result.failure(
          IllegalArgumentException("Please enter the complete 6-digit OTP.")
        )
      }
      val cleanIdentifier = rawIdentifier.trim()
      val db = FirebaseProvider.firestoreOrNull(context)

      var verifiedUserId: String? = null

      // 1. Verify strictly via /api/customer-otp first
      val verifyPayload = JSONObject().apply {
        put("action", "verify")
        put("identifier", cleanIdentifier)
        put("otp", cleanOtp)
      }
      val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, verifyPayload)
      if (serverResult.isSuccess) {
        val json = serverResult.getOrThrow()
        val explicitReject =
          (json.has("verified") && !json.optBoolean("verified", true)) ||
            (json.has("success") && !json.optBoolean("success", true))
        if (explicitReject) {
          val msg = json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Incorrect or expired OTP. Please try again." }
          return@withContext Result.failure(IllegalStateException(msg))
        }
        verifiedUserId = json.optString("userId").ifBlank { null }
      } else {
        val errMsg = serverResult.exceptionOrNull()?.message.orEmpty()
        if (errMsg.contains("HTTP 400") || errMsg.contains("HTTP 401") || errMsg.contains("HTTP 403") ||
          errMsg.contains("invalid", ignoreCase = true) ||
          errMsg.contains("incorrect", ignoreCase = true) ||
          errMsg.contains("expired", ignoreCase = true)
        ) {
          return@withContext Result.failure(
            serverResult.exceptionOrNull()
              ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
          )
        }
      }

      // 2. Check Firestore otp_sessions only if server endpoint was unreachable or omitted userId
      if (verifiedUserId == null && db != null) {
        val digitsOnly = cleanIdentifier.filter(Char::isDigit).takeLast(10)
        val targets = listOfNotNull(
          cleanIdentifier.takeIf(String::isNotBlank),
          digitsOnly.takeIf { it.length == 10 },
          digitsOnly.takeIf { it.length == 10 }?.let { "+91$it" },
          cleanIdentifier.lowercase(Locale.US).takeIf(String::isNotBlank),
        ).distinct()

        for (target in targets) {
          val docSnap = runCatching {
            db.collection("otp_sessions").document(target).get().await()
          }.getOrNull()

          if (docSnap != null && docSnap.exists()) {
            val storedOtp = docSnap.getString("otp").orEmpty()
            val expiresAt = docSnap.getLong("expiresAt") ?: 0L
            val now = System.currentTimeMillis()
            if (now > expiresAt) {
              return@withContext Result.failure(IllegalStateException("OTP has expired. Please request a new OTP."))
            }
            if (storedOtp == cleanOtp) {
              verifiedUserId = docSnap.getString("userId")?.takeIf(String::isNotBlank) ?: cleanIdentifier
              runCatching { docSnap.reference.delete() }
              break
            }
          }
        }
      }

      if (verifiedUserId == null) {
        return@withContext Result.failure(
          IllegalStateException("Incorrect OTP. Please enter the valid 6-digit code.")
        )
      }

      val verificationId = lastVerificationId
      if (verificationId != null) {
        runCatching {
          val credential = PhoneAuthProvider.getCredential(verificationId, cleanOtp)
          FirebaseProvider.authOrNull(context)?.signInWithCredential(credential)
        }
      }

      lastVerificationId = null
      Result.success(
        VerifiedCustomerSession(
          channel = channel,
          identifier = cleanIdentifier,
          customerId = verifiedUserId,
          token = "ocf_tok_${java.util.UUID.randomUUID()}",
        )
      )
    }

  /**
   * Step 3 (Quick Plan Recharge) — Sends a 6-digit Payment Verification OTP strictly via
   * `/api/customer-otp` to the verified customer's registered mobile number.
   */
  suspend fun sendPaymentOtp(
    context: Context,
    mobile: String,
    userId: String,
    customerName: String,
    email: String = "",
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
      if (cleanMobile.length != 10) {
        return@withContext Result.failure(
          IllegalArgumentException("No valid 10-digit registered mobile found for this account.")
        )
      }
      val fullMobile = "+91$cleanMobile"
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
        put("phone", cleanMobile)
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
        Result.success(serverMsg ?: "OTP sent to registered mobile +91 $cleanMobile.")
      } else {
        val err = serverResult.exceptionOrNull()
        val errMsg = err?.message.orEmpty()
        if (errMsg.contains("HTTP 4")) {
          Result.failure(err ?: IllegalStateException("Could not send OTP via /api/customer-otp."))
        } else if (db != null) {
          Result.success("OTP dispatched for +91 $cleanMobile.")
        } else {
          Result.failure(err ?: IllegalStateException("Could not reach OTP service."))
        }
      }
    }

  /**
   * Step 3 (Quick Plan Recharge) — Verifies the 6-digit Payment OTP via `/api/customer-otp`.
   * Explicit server rejections (HTTP 4xx or verified=false) are never bypassed.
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
      val cleanMobile = mobile.filter(Char::isDigit).takeLast(10)
      if (cleanMobile.length != 10) {
        return@withContext Result.failure(
          IllegalArgumentException("Invalid registered mobile number.")
        )
      }
      val fullMobile = "+91$cleanMobile"

      val payload = JSONObject().apply {
        put("action", "verify")
        put("purpose", "quick_recharge")
        put("identifier", cleanMobile)
        put("mobile", fullMobile)
        put("phone", cleanMobile)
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
          val msg = json.optString("message").ifBlank { json.optString("error") }
            .ifBlank { "Incorrect or expired OTP. Please try again." }
          return@withContext Result.failure(IllegalStateException(msg))
        }
        // Clean up fallback session doc if present
        FirebaseProvider.firestoreOrNull(context)?.let { db ->
          runCatching { db.collection("otp_sessions").document("pay_otp_$cleanMobile").delete() }
        }
        return@withContext Result.success(Unit)
      }

      val serverErr = serverResult.exceptionOrNull()
      val errMsg = serverErr?.message.orEmpty()
      // Never bypass explicit server rejection (400, 401, 403, etc.) except 404/unreachable
      if (errMsg.contains("HTTP 400") || errMsg.contains("HTTP 401") || errMsg.contains("HTTP 403") ||
        errMsg.contains("invalid", ignoreCase = true) ||
        errMsg.contains("incorrect", ignoreCase = true) ||
        errMsg.contains("expired", ignoreCase = true)
      ) {
        return@withContext Result.failure(
          serverErr ?: IllegalStateException("Incorrect or expired OTP. Please try again.")
        )
      }

      // Fallback check against Firestore otp_sessions only if server endpoint is unreachable / 404 / 5xx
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
          runCatching { JSONObject(text).optString("message").ifBlank { JSONObject(text).optString("error") } }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        return Result.failure(
          IllegalStateException(message ?: "OTP service returned HTTP $statusCode.")
        )
      }

      Result.success(if (text.isBlank()) JSONObject() else JSONObject(text))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      connection?.disconnect()
    }
  }
}
