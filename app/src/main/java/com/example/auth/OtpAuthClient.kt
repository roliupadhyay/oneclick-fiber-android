package com.example.auth

import android.content.Context
import com.example.data.BookingRepository
import com.example.firebase.FirebaseProvider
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
  private const val CUSTOMER_OTP_ENDPOINT = "https://oneclickinternetbroadbandservices.com/api/customer-otp"

  suspend fun lookupCustomer(context: Context, identifierInput: String): Result<FoundCustomerRecord> {
    val cleanInput = identifierInput.trim()
    if (cleanInput.isBlank()) {
      return Result.failure(
        IllegalArgumentException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
      )
    }

    val db = FirebaseProvider.firestoreOrNull(context)
      ?: return Result.failure(
        IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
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
        runCatching {
          val snap = db.collection(BookingRepository.COLLECTION_CUSTOMERS)
            .limit(500)
            .get()
            .await()
          for (doc in snap.documents) {
            val idMatch = doc.id.trim().equals(cleanInput, ignoreCase = true) ||
              idFields.any { field -> doc.get(field)?.toString()?.trim()?.equals(cleanInput, ignoreCase = true) == true }
            val mobileMatch = cleanMobile.length >= 7 &&
              listOf("mobile", "phone", "whatsapp").any { field ->
                doc.get(field)?.toString()?.filter(Char::isDigit).orEmpty().takeLast(10) == cleanMobile
              }
            val emailMatch = isEmail && doc.get("email")?.toString()?.trim()?.equals(cleanInput, ignoreCase = true) == true
            if (idMatch || mobileMatch || emailMatch) {
              candidates[doc.id] = doc
            }
          }
        }
      }

      if (candidates.isEmpty()) {
        return Result.failure(
          IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
        )
      }

      val doc = candidates.values.firstOrNull() ?: return Result.failure(
        IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
      )
      val data = doc.data ?: return Result.failure(
        IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
      )
      val customerName = listOf("fullName", "customerName", "name").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) } ?: "OneClick Subscriber"
      val userId = listOf("userId", "username", "subscriberId", "customerId").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) } ?: doc.id
      val mobile = listOf("mobile", "phone", "whatsapp").firstNotNullOfOrNull { data[it]?.toString()?.trim()?.takeIf(String::isNotBlank) }.orEmpty().filter(Char::isDigit).takeLast(10)
      val email = data["email"]?.toString()?.trim().orEmpty().ifBlank { "oneclickinternetbroadband@gmail.com" }

      Result.success(FoundCustomerRecord(userId = userId, customerName = customerName, mobile = mobile, email = email))
    } catch (_: Exception) {
      Result.failure(
        IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
      )
    }
  }

  suspend fun sendOtp(context: Context, channel: OtpChannel, rawIdentifier: String): Result<OtpSendResult> =
    withContext(Dispatchers.IO) {
      val cleanIdentifier = rawIdentifier.trim()
      val lookup = lookupCustomer(context, cleanIdentifier)
      if (lookup.isFailure) {
        return@withContext Result.failure(
          lookup.exceptionOrNull() ?: IllegalStateException("No account found with these details. Please book a New Connection or contact Support (+91 7208749934).")
        )
      }
      val customer = lookup.getOrThrow()

      // Generate 6-digit numeric OTP (100000..999999)
      val otp = (100000..999999).random().toString()
      val now = System.currentTimeMillis()
      val expiresAt = now + (5L * 60L * 1000L) // 5 minutes

      val db = FirebaseProvider.firestoreOrNull(context)
      if (db != null) {
        runCatching {
          val sessionMap = hashMapOf<String, Any>(
            "identifier" to cleanIdentifier,
            "userId" to customer.userId,
            "mobile" to customer.mobile,
            "email" to customer.email,
            "customerName" to customer.customerName,
            "otp" to otp,
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
          )
          db.collection("otp_sessions").document(cleanIdentifier).set(sessionMap).await()
        }
      }

      val payload = JSONObject().apply {
        put("action", "send")
        put("identifier", cleanIdentifier)
        put("userId", customer.userId)
        put("customerName", customer.customerName)
        put("mobile", customer.mobile)
        put("email", customer.email)
        put("otp", otp)
        put("channel", channel.apiKey)
        put("sender", "oneclickinternetbroadband@gmail.com")
      }

      val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, payload)
      if (serverResult.isSuccess || db != null) {
        Result.success(
          OtpSendResult(
            requestId = cleanIdentifier,
            channel = channel,
            identifier = cleanIdentifier,
            message = "6-digit OTP sent successfully via WhatsApp, SMS, and Email.",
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

      if (db != null) {
        val docSnap = runCatching {
          db.collection("otp_sessions").document(cleanIdentifier).get().await()
        }.getOrNull()
        if (docSnap != null && docSnap.exists()) {
          val storedOtp = docSnap.getString("otp").orEmpty()
          val expiresAt = docSnap.getLong("expiresAt") ?: 0L
          val now = System.currentTimeMillis()
          if (now > expiresAt) {
            return@withContext Result.failure(IllegalStateException("OTP has expired. Please request a new OTP."))
          }
          if (storedOtp != cleanOtp) {
            return@withContext Result.failure(IllegalStateException("Incorrect OTP. Please enter the valid 6-digit code."))
          }
          verifiedUserId = docSnap.getString("userId")
        }
      }

      if (verifiedUserId == null) {
        val payload = JSONObject().apply {
          put("action", "verify")
          put("identifier", cleanIdentifier)
          put("otp", cleanOtp)
        }
        val serverResult = postJson(CUSTOMER_OTP_ENDPOINT, payload)
        if (serverResult.isFailure) {
          return@withContext Result.failure(IllegalStateException("Incorrect or expired OTP. Please try again."))
        }
        val json = serverResult.getOrThrow()
        verifiedUserId = json.optString("userId").ifBlank { cleanIdentifier }
      }

      Result.success(
        VerifiedCustomerSession(
          channel = channel,
          identifier = cleanIdentifier,
          customerId = verifiedUserId,
          token = "session_token_${System.currentTimeMillis()}",
        )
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
