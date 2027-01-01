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
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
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
 * so bookings, payments, notices, and updates sync directly with the live website and OneClickAdmin_Sync app.
 */
object FirebaseProvider {
  const val DEFAULT_DATABASE_ID = "(default)"
  private const val TAG = "FirebaseProvider"

  @Volatile
  private var cachedAppContext: Context? = null

  @Volatile
  private var firestoreSettingsApplied = false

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

  private fun configureFirestoreSettings(db: FirebaseFirestore) {
    if (firestoreSettingsApplied) return
    firestoreSettingsApplied = true
    runCatching {
      val settings =
        FirebaseFirestoreSettings.Builder()
          .setLocalCacheSettings(
            PersistentCacheSettings.newBuilder()
              .setSizeBytes(50L * 1024L * 1024L)
              .build()
          )
          .build()
      db.firestoreSettings = settings
    }
  }

  fun firestoreOrNull(context: Context? = null): FirebaseFirestore? {
    try {
      (context ?: cachedAppContext)?.let { ensureInitialized(it) }
      val db = Firebase.firestore
      configureFirestoreSettings(db)
      return db
    } catch (e: Throwable) {
      Log.e(TAG, "Firestore unavailable: ${e.message}")
      return null
    }
  }

  /**
   * Warms the local Firestore persistent disk cache & SDK engine off the UI thread so
   * notices, promo banner, and update configs hydrate immediately on first frame.
   */
  fun prewarmFirestoreCache(context: Context) {
    val db = firestoreOrNull(context) ?: return
    runCatching {
      db.collection(OneClickLinks.NOTICES_COLLECTION)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(10)
        .get(Source.CACHE)
    }
    runCatching {
      db.collection(OneClickLinks.UPDATE_CONFIG_COLLECTION)
        .document(OneClickLinks.PROMO_BANNERS_DOCUMENT)
        .get(Source.CACHE)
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

  private const val TOPICS_PREFS = "oneclick_fcm_topics_prefs"
  private const val KEY_LAST_USER_TOPIC = "last_user_topic"

  private fun sanitizeCustomerTopic(rawUserId: String?): String? {
    val clean =
      rawUserId
        ?.trim()
        ?.uppercase()
        ?.replace(Regex("[^A-Z0-9._-]"), "_")
        ?.trim('_')
        ?.take(60)
        .orEmpty()
    return if (clean.isBlank()) null else "customer_$clean"
  }

  fun subscribeToCustomerTopicSafely(context: Context, forceRetry: Boolean = false) {
    val savedSession = runCatching { com.example.auth.SessionStorage.load(context) }.getOrNull()
    val savedUserId =
      savedSession?.customerId?.takeIf { it.isNotBlank() }
        ?: savedSession?.identifier?.takeIf { it.isNotBlank() }
    syncCustomerTopics(context = context, userId = savedUserId, forceRetry = forceRetry)
  }

  /**
   * Automatically subscribes to `"all_customers"` and, when logged in, `"customer_{userId}"`.
   * Unsubscribes any previous user-specific topic on account switch or logout.
   */
  fun syncCustomerTopics(
    context: Context,
    userId: String?,
    forceRetry: Boolean = false,
  ) {
    val appContext = context.applicationContext ?: context
    val firebaseApp = ensureInitialized(appContext) ?: return
    if (!isPlayServicesAvailable(appContext)) {
      Log.w(TAG, "Play Services unavailable; skipping FCM topic sync for ${firebaseApp.options.projectId}")
      return
    }

    val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return
    val prefs = runCatching { appContext.getSharedPreferences(TOPICS_PREFS, Context.MODE_PRIVATE) }.getOrNull()

    if (forceRetry || !topicSubscriptionAttempted) {
      topicSubscriptionAttempted = true
      runCatching {
        messaging
          .subscribeToTopic(OneClickLinks.FCM_TOPIC_ALL_CUSTOMERS)
          .addOnFailureListener { error ->
            Log.w(TAG, "FCM all_customers subscription skipped: ${error.message}")
          }
      }
    }

    val targetUserTopic = sanitizeCustomerTopic(userId)
    val lastUserTopic = runCatching { prefs?.getString(KEY_LAST_USER_TOPIC, null) }.getOrNull()

    if (!lastUserTopic.isNullOrBlank() && lastUserTopic != targetUserTopic) {
      runCatching { messaging.unsubscribeFromTopic(lastUserTopic) }
    }

    if (targetUserTopic != null && (forceRetry || targetUserTopic != lastUserTopic)) {
      runCatching {
        messaging
          .subscribeToTopic(targetUserTopic)
          .addOnSuccessListener {
            runCatching { prefs?.edit()?.putString(KEY_LAST_USER_TOPIC, targetUserTopic)?.apply() }
          }
          .addOnFailureListener { error ->
            Log.w(TAG, "FCM $targetUserTopic subscription skipped: ${error.message}")
          }
      }
    } else if (targetUserTopic == null && lastUserTopic != null) {
      runCatching { prefs?.edit()?.remove(KEY_LAST_USER_TOPIC)?.commit() }
    }
  }

  /**
   * Immediately unsubscribes this device from the previous customer's private `customer_{oldUserId}`
   * FCM topic(s) on explicit logout or forced session termination and clears the saved topic pref.
   */
  fun unsubscribeCustomerTopic(
    context: Context,
    previousUserId: String? = null,
    previousIdentifier: String? = null,
  ) {
    val appContext = context.applicationContext ?: context
    val prefs = runCatching { appContext.getSharedPreferences(TOPICS_PREFS, Context.MODE_PRIVATE) }.getOrNull()
    val topicsToRemove = linkedSetOf<String>()
    runCatching { prefs?.getString(KEY_LAST_USER_TOPIC, null) }
      .getOrNull()
      ?.takeIf { it.isNotBlank() }
      ?.let { topicsToRemove.add(it) }
    sanitizeCustomerTopic(previousUserId)?.let { topicsToRemove.add(it) }
    sanitizeCustomerTopic(previousIdentifier)?.let { topicsToRemove.add(it) }

    runCatching { prefs?.edit()?.remove(KEY_LAST_USER_TOPIC)?.commit() }

    if (topicsToRemove.isEmpty()) return
    ensureInitialized(appContext) ?: return
    if (!isPlayServicesAvailable(appContext)) return
    val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return
    topicsToRemove.forEach { topic ->
      runCatching {
        messaging
          .unsubscribeFromTopic(topic)
          .addOnFailureListener { error ->
            Log.w(TAG, "FCM unsubscribe skipped: ${com.example.security.PiiRedactor.redact(error.message)}")
          }
      }
    }
  }

  /**
   * Deletes the active FCM registration token on logout so the signed-out device stops
   * receiving any targeted notifications for the previous account.
   */
  fun deleteActiveFcmToken(context: Context) {
    val appContext = context.applicationContext ?: context
    runCatching {
      ensureInitialized(appContext) ?: return
      if (!isPlayServicesAvailable(appContext)) return
      FirebaseMessaging.getInstance().deleteToken().addOnFailureListener { error ->
        Log.w(TAG, "FCM token delete skipped: ${com.example.security.PiiRedactor.redact(error.message)}")
      }
    }
  }

  /**
   * Wipes local cached user documents (receipt PDFs, KYC photos, CCTV snapshots, attachments)
   * and account-specific SharedPreferences on explicit logout.
   */
  fun clearLocalAccountCaches(context: Context) {
    val appContext = context.applicationContext ?: context
    listOf("receipts", "kyc", "attachments").forEach { dirName ->
      runCatching {
        java.io.File(appContext.cacheDir, dirName).takeIf { it.exists() }?.deleteRecursively()
      }
    }
    runCatching {
      appContext.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)
        ?.let { java.io.File(it, "OneClickCCTV") }
        ?.takeIf { it.exists() }
        ?.deleteRecursively()
    }
    listOf(
      TOPICS_PREFS,
      "oneclick_dashboard_alerts",
      "oneclick_home_hub_prefs",
    ).forEach { prefsName ->
      runCatching {
        appContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
      }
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
