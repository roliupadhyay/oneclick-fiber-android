package com.example.firebase

import android.content.Context
import android.util.Log
import com.example.data.OneClickLinks
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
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

    return try {
      FirebaseApp.getApps(appContext).firstOrNull() ?: FirebaseApp.initializeApp(appContext)
    } catch (e: Throwable) {
      Log.e(TAG, "FirebaseApp initialization failed safely: ${e.message}", e)
      null
    }
  }

  fun firestoreOrNull(context: Context? = null): FirebaseFirestore? {
    try {
      (context ?: cachedAppContext)?.let { ensureInitialized(it) }
      return Firebase.firestore
    } catch (e: Throwable) {
      Log.e(TAG, "Firestore unavailable: ${e.message}")
      return null
    }
  }

  fun storageOrNull(context: Context? = null): FirebaseStorage? {
    try {
      (context ?: cachedAppContext)?.let { ensureInitialized(it) }
      return Firebase.storage
    } catch (e: Throwable) {
      Log.e(TAG, "Firebase Storage unavailable: ${e.message}")
      return null
    }
  }

  fun authOrNull(context: Context? = null): FirebaseAuth? {
    try {
      (context ?: cachedAppContext)?.let { ensureInitialized(it) }
      return Firebase.auth
    } catch (e: Throwable) {
      Log.e(TAG, "Firebase Auth unavailable: ${e.message}")
      return null
    }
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
    try {
      FirebaseMessaging.getInstance()
        .subscribeToTopic(OneClickLinks.FCM_TOPIC_ALL_CUSTOMERS)
        .addOnFailureListener { error ->
          Log.w(TAG, "FCM topic subscription skipped: ${error.message}")
        }
    } catch (e: Throwable) {
      Log.w(TAG, "FCM topic subscription unavailable: ${e.message}")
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
