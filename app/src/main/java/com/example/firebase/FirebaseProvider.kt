package com.example.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.OneClickLinks
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage

/**
 * Real runtime metadata about the compiled OneClick Fiber Android shell.
 * Contains zero mock or placeholder customer records.
 */
data class NativeEnvironmentInfo(
  val packageName: String,
  val versionName: String,
  val versionCode: Int,
  val firebaseInitialized: Boolean,
  val firebaseProjectId: String?,
  val firestoreDatabaseId: String,
)

/**
 * Central Firebase accessor for OneClick Fiber.
 * Strictly connects Firestore to the `(default)` database in project `oneclick-internet`
 * so bookings, payments, notices, and updates sync directly with the live website and AdminSync app.
 */
object FirebaseProvider {
  const val DEFAULT_DATABASE_ID = "(default)"
  private const val TAG = "FirebaseProvider"

  @Volatile
  private var cachedAppContext: Context? = null

  @Synchronized
  fun ensureInitialized(context: Context): FirebaseApp? {
    val appContext = context.applicationContext ?: context
    cachedAppContext = appContext

    runCatching { FirebaseApp.getApps(appContext).firstOrNull() }.getOrNull()?.let { existing ->
      return existing
    }

    runCatching { FirebaseApp.initializeApp(appContext) }.getOrNull()?.let { initialized ->
      return initialized
    }

    // Fallback: explicitly construct FirebaseOptions from compiled string resources
    // in case StringResourceValueReader fails on dual-app/cloned environments or namespace vs applicationId splits.
    val options = buildOptionsFromCompiledResources(appContext) ?: return null
    return runCatching { FirebaseApp.initializeApp(appContext, options) }
      .onFailure { error -> Log.e(TAG, "Fallback FirebaseApp initialization failed", error) }
      .getOrNull()
  }

  private fun buildOptionsFromCompiledResources(context: Context): FirebaseOptions? {
    val appId = safeString(context, R.string.google_app_id)
    val apiKey = safeString(context, R.string.google_api_key)
    if (appId.isBlank() || apiKey.isBlank()) {
      Log.w(TAG, "Missing compiled google_app_id or google_api_key resources")
      return null
    }
    val projectId = safeString(context, R.string.project_id)
    val gcmSenderId = safeString(context, R.string.gcm_defaultSenderId)
    val storageBucket = safeString(context, R.string.google_storage_bucket)

    return FirebaseOptions.Builder()
      .setApplicationId(appId)
      .setApiKey(apiKey)
      .apply {
        if (projectId.isNotBlank()) setProjectId(projectId)
        if (gcmSenderId.isNotBlank()) setGcmSenderId(gcmSenderId)
        if (storageBucket.isNotBlank()) setStorageBucket(storageBucket)
      }
      .build()
  }

  private fun safeString(context: Context, resId: Int): String {
    return runCatching { context.getString(resId).trim() }.getOrDefault("")
  }

  fun firestoreOrNull(context: Context? = null): FirebaseFirestore? {
    (context ?: cachedAppContext)?.let { ensureInitialized(it) }
    return runCatching { Firebase.firestore }
      .onFailure { error -> Log.e(TAG, "Firestore unavailable: ${error.message}") }
      .getOrNull()
  }

  fun storageOrNull(context: Context? = null): FirebaseStorage? {
    (context ?: cachedAppContext)?.let { ensureInitialized(it) }
    return runCatching { Firebase.storage }
      .onFailure { error -> Log.e(TAG, "Firebase Storage unavailable: ${error.message}") }
      .getOrNull()
  }

  fun authOrNull(context: Context? = null): FirebaseAuth? {
    (context ?: cachedAppContext)?.let { ensureInitialized(it) }
    return runCatching { Firebase.auth }
      .onFailure { error -> Log.e(TAG, "Firebase Auth unavailable: ${error.message}") }
      .getOrNull()
  }

  fun firestore(): FirebaseFirestore {
    cachedAppContext?.let { ensureInitialized(it) }
    return Firebase.firestore
  }

  fun storage(): FirebaseStorage {
    cachedAppContext?.let { ensureInitialized(it) }
    return Firebase.storage
  }

  fun auth(): FirebaseAuth {
    cachedAppContext?.let { ensureInitialized(it) }
    return Firebase.auth
  }

  @Volatile
  private var topicSubscriptionAttempted = false

  fun isPlayServicesAvailable(context: Context): Boolean {
    return runCatching {
      GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) ==
        ConnectionResult.SUCCESS
    }.getOrDefault(false)
  }

  fun subscribeToCustomerTopicSafely(context: Context, forceRetry: Boolean = false) {
    val appContext = context.applicationContext ?: context
    if (!forceRetry && topicSubscriptionAttempted) return
    val firebaseApp = ensureInitialized(appContext) ?: return
    if (!isPlayServicesAvailable(appContext)) {
      Log.w(TAG, "Play Services unavailable; skipping FCM topic subscription for ${firebaseApp.options.projectId}")
      return
    }
    topicSubscriptionAttempted = true
    runCatching {
      FirebaseMessaging.getInstance()
        .subscribeToTopic(OneClickLinks.FCM_TOPIC_ALL_CUSTOMERS)
        .addOnFailureListener { error ->
          Log.w(TAG, "FCM topic subscription skipped: ${error.message}")
        }
    }.onFailure { error ->
      Log.w(TAG, "FCM topic subscription unavailable: ${error.message}")
    }
  }

  fun readEnvironmentInfo(
    context: Context,
    packageName: String,
    versionName: String,
    versionCode: Int,
  ): NativeEnvironmentInfo {
    val firebaseApp = ensureInitialized(context)
    return NativeEnvironmentInfo(
      packageName = packageName,
      versionName = versionName,
      versionCode = versionCode,
      firebaseInitialized = firebaseApp != null,
      firebaseProjectId = firebaseApp?.options?.projectId,
      firestoreDatabaseId = DEFAULT_DATABASE_ID,
    )
  }
}
