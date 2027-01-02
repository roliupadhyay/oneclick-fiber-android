package com.example.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.annotation.Keep
import com.example.auth.OtpAuthClient
import com.example.auth.VerifiedCustomerSession
import com.example.firebase.FirebaseProvider
import com.example.security.PiiRedactor
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale

@Keep
@IgnoreExtraProperties
data class LiveTvChannel(
  val id: String = "",
  val name: String = "",
  val streamUrl: String = "",
  val logoUrl: String = "",
  val category: String = "General",
  val language: String = "",
  val channelNumber: Int = 0,
  val active: Boolean = false,
) {
  val isValidPlayableUrl: Boolean
    get() {
      val trimmed = streamUrl.trim()
      if (trimmed.isBlank()) return false
      val lower = trimmed.lowercase(Locale.US)
      return lower.startsWith("https://") || lower.startsWith("http://")
    }

  val isHlsStream: Boolean
    get() {
      val lower = streamUrl.trim().lowercase(Locale.US)
      return lower.contains(".m3u8") || lower.contains(".m3u") || lower.contains("hls")
    }

  val displayNumber: String
    get() = if (channelNumber > 0) channelNumber.toString().padStart(2, '0') else "TV"

  companion object {
    fun fromFirestoreMap(id: String, data: Map<String, Any?>): LiveTvChannel? {
      fun firstNonBlank(vararg keys: String): String {
        for (key in keys) {
          val value = data[key]?.toString()?.trim().orEmpty()
          if (value.isNotBlank()) return value
        }
        return ""
      }

      val isActive =
        when (val raw = data["active"] ?: data["isActive"] ?: data["is_active"] ?: data["enabled"]) {
          is Boolean -> raw
          is String -> raw.trim().equals("true", ignoreCase = true)
          else -> false
        }
      if (!isActive) return null

      val name = firstNonBlank("name", "title", "channelName", "channel_name")
      val streamUrl = firstNonBlank("streamUrl", "stream_url", "m3uUrl", "m3u_url", "hlsUrl", "url")
      if (name.isBlank() || streamUrl.isBlank()) return null

      val channel =
        LiveTvChannel(
          id = id,
          name = name,
          streamUrl = streamUrl,
          logoUrl = firstNonBlank("logoUrl", "logo_url", "logo", "iconUrl"),
          category = firstNonBlank("category", "genre", "group").ifBlank { "General" },
          language = firstNonBlank("language", "lang"),
          channelNumber =
            when (val num = data["channelNumber"] ?: data["channel_number"] ?: data["number"] ?: data["sortOrder"]) {
              is Number -> num.toInt()
              is String -> num.trim().toIntOrNull() ?: 0
              else -> 0
            },
          active = true,
        )
      return channel.takeIf { it.isValidPlayableUrl }
    }
  }
}

sealed class UlkaLaunchOutcome {
  data class LaunchedApp(val packageName: String) : UlkaLaunchOutcome()
  data class OpenedPlayStore(val url: String) : UlkaLaunchOutcome()
  data class Failed(val message: String) : UlkaLaunchOutcome()
}

object UlkaAppLauncher {
  const val ULKA_LITE_PACKAGE = "tv.ulka.ulkalite"
  const val ULKA_LITE_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=tv.ulka.ulkalite"

  const val MY_ULKA_PACKAGE = "com.ulkatv.ulka"
  const val MY_ULKA_PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.ulkatv.ulka"

  fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return try {
      context.packageManager.getLaunchIntentForPackage(packageName) != null
    } catch (_: Throwable) {
      false
    }
  }

  fun launchAppOrPlayStore(
    context: Context,
    packageName: String,
    playStoreUrl: String,
  ): UlkaLaunchOutcome {
    return try {
      val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
      if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        UlkaLaunchOutcome.LaunchedApp(packageName)
      } else {
        openPlayStoreUrl(context, playStoreUrl)
      }
    } catch (_: ActivityNotFoundException) {
      openPlayStoreUrl(context, playStoreUrl)
    } catch (t: Throwable) {
      Log.w("UlkaAppLauncher", "Failed launching $packageName: ${PiiRedactor.redact(t.message)}")
      openPlayStoreUrl(context, playStoreUrl)
    }
  }

  private fun openPlayStoreUrl(context: Context, playStoreUrl: String): UlkaLaunchOutcome {
    return try {
      val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(playStoreUrl)).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(intent)
      UlkaLaunchOutcome.OpenedPlayStore(playStoreUrl)
    } catch (t: Throwable) {
      UlkaLaunchOutcome.Failed(
        "Unable to open Play Store link right now. Please install from Google Play."
      )
    }
  }
}

data class UlkaActivationStatus(
  val requestId: String,
  val status: String,
) {
  val isPending: Boolean
    get() = status.trim().lowercase(Locale.US) in setOf("pending", "open", "submitted", "in_review")
}

class UlkaTvRepository(
  private val db: FirebaseFirestore?,
) {
  fun observeActiveChannels(): Flow<List<LiveTvChannel>> = callbackFlow {
    val firestore = db
    if (firestore == null) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    var registration: ListenerRegistration? = null
    try {
      registration =
        firestore
          .collection(COLLECTION_LIVE_TV_CHANNELS)
          .whereEqualTo("active", true)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                Log.w(TAG, "live_tv_channels listener error: ${PiiRedactor.redact(error.message)}")
                trySend(emptyList())
                return@addSnapshotListener
              }
              val parsed =
                snapshot?.documents
                  .orEmpty()
                  .mapNotNull { doc ->
                    try {
                      doc.data?.let { LiveTvChannel.fromFirestoreMap(doc.id, it) }
                    } catch (_: Throwable) {
                      null
                    }
                  }
                  .sortedWith(
                    compareBy<LiveTvChannel>(
                      { if (it.channelNumber > 0) it.channelNumber else Int.MAX_VALUE },
                      { it.name.lowercase(Locale.US) },
                    )
                  )
              trySend(parsed)
            } catch (t: Throwable) {
              Log.w(TAG, "live_tv_channels parse error: ${PiiRedactor.redact(t.message)}")
              trySend(emptyList())
            }
          }
    } catch (t: Throwable) {
      Log.w(TAG, "live_tv_channels listener registration skipped: ${PiiRedactor.redact(t.message)}")
      trySend(emptyList())
    }

    awaitClose {
      runCatching { registration?.remove() }
    }
  }

  fun observeLatestActivationRequest(customerUid: String?): Flow<UlkaActivationStatus?> = callbackFlow {
    val firestore = db
    val uid = customerUid?.trim().orEmpty()
    if (firestore == null || uid.isBlank()) {
      trySend(null)
      awaitClose {}
      return@callbackFlow
    }

    var registration: ListenerRegistration? = null
    try {
      registration =
        firestore
          .collection(COLLECTION_SERVICE_REQUESTS)
          .whereEqualTo("customerUid", uid)
          .whereEqualTo("type", TYPE_ULKA_ACTIVATION)
          .limit(5)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                Log.w(TAG, "ULKA activation status listener skipped: ${PiiRedactor.redact(error.message)}")
                trySend(null)
                return@addSnapshotListener
              }
              val latest =
                snapshot?.documents
                  .orEmpty()
                  .sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
                  .firstOrNull()
              if (latest == null) {
                trySend(null)
              } else {
                trySend(
                  UlkaActivationStatus(
                    requestId = latest.id,
                    status = latest.getString("status").orEmpty().ifBlank { "pending" },
                  )
                )
              }
            } catch (_: Throwable) {
              trySend(null)
            }
          }
    } catch (_: Throwable) {
      trySend(null)
    }

    awaitClose {
      runCatching { registration?.remove() }
    }
  }

  suspend fun submitUlkaActivationRequest(
    context: Context,
    session: VerifiedCustomerSession?,
    summary: CustomerAccountSummary,
  ): Result<String> {
    val firestore = db ?: FirebaseProvider.firestoreOrNull(context)
      ?: return Result.failure(IllegalStateException("Unable to connect to OneClick servers. Please try again."))

    val authUid = runCatching { FirebaseProvider.authOrNull(context)?.currentUser?.uid }.getOrNull().orEmpty()
    val resolvedUserId =
      summary.userId.ifBlank { session?.customerId.orEmpty() }.ifBlank { authUid }.trim()
    val resolvedCustomerUid = authUid.ifBlank { resolvedUserId }
    if (resolvedCustomerUid.isBlank()) {
      return Result.failure(IllegalStateException("Please login with your customer account to request ULKA TV activation."))
    }

    val mobile10 =
      OtpAuthClient.extractIndianMobile10(summary.mobile)
        .ifBlank {
          if (session != null && session.channel != com.example.auth.OtpChannel.EMAIL) {
            OtpAuthClient.extractIndianMobile10(session.identifier)
          } else {
            ""
          }
        }
    val phoneE164 = OtpAuthClient.normalizeIndianPhoneE164(mobile10)

    val payload =
      buildActivationRequestPayload(
        customerUid = resolvedCustomerUid,
        userId = resolvedUserId,
        customerName = summary.customerName,
        mobile10 = mobile10,
        phoneE164 = phoneE164,
        email = summary.email,
        ulkaSubscriberId = summary.ulkaSubscriberId,
        ulkaBoxMac = summary.ulkaBoxMac,
      )

    return try {
      val docRef = firestore.collection(COLLECTION_SERVICE_REQUESTS).add(payload).await()
      Result.success(docRef.id)
    } catch (t: Throwable) {
      Log.w(TAG, "ULKA activation request failed: ${PiiRedactor.redact(t.message)}")
      Result.failure(
        IllegalStateException("Could not submit ULKA TV activation request. Please try again or call +91 7208749934.")
      )
    }
  }

  companion object {
    private const val TAG = "UlkaTvRepository"
    const val COLLECTION_LIVE_TV_CHANNELS = "live_tv_channels"
    const val COLLECTION_SERVICE_REQUESTS = "service_requests"
    const val TYPE_ULKA_ACTIVATION = "ulkatv_activation"

    internal fun buildActivationRequestPayload(
      customerUid: String,
      userId: String,
      customerName: String,
      mobile10: String,
      phoneE164: String,
      email: String,
      ulkaSubscriberId: String,
      ulkaBoxMac: String,
    ): Map<String, Any> =
      hashMapOf(
        "type" to TYPE_ULKA_ACTIVATION,
        "category" to "ULKA TV Activation",
        "title" to "Free / Add-On ULKA TV Activation Request",
        "description" to "Customer requested Free / Add-On ULKA TV activation from the OneClick Fiber Android app.",
        "customerUid" to customerUid,
        "userId" to userId,
        "customerName" to customerName.ifBlank { "OneClick Subscriber" },
        "mobile" to mobile10,
        "phone" to phoneE164.ifBlank { mobile10 },
        "email" to email,
        "ulkaSubscriberId" to ulkaSubscriberId,
        "ulkaBoxMac" to ulkaBoxMac,
        "status" to "pending",
        "source" to "android_app",
        "createdAt" to FieldValue.serverTimestamp(),
      )
  }
}
