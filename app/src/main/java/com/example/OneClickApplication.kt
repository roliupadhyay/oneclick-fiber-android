package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.auth.OtpChannel
import com.example.auth.SessionStorage
import com.example.data.CustomerLogTracker
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHealthWorker
import com.example.notifications.NotificationHelper
import com.example.receipt.PdfReceiptGenerator
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class OneClickApplication : Application(), ImageLoaderFactory {

  private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onCreate() {
    super.onCreate()
    try {
      val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        try {
          Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
          // Safely report to Crashlytics if linked in the runtime classpath
          val crashlyticsClass =
            runCatching { Class.forName("com.google.firebase.crashlytics.FirebaseCrashlytics") }
              .getOrNull()
          val instance = crashlyticsClass?.getMethod("getInstance")?.invoke(null)
          crashlyticsClass?.getMethod("recordException", Throwable::class.java)?.invoke(instance, throwable)
        } catch (_: Throwable) {}
        defaultHandler?.uncaughtException(thread, throwable)
      }
    } catch (t: Throwable) {
      Log.w(TAG, "Crash handler init skipped safely: ${t.message}")
    }

    // Minimal synchronous setup needed before any notification/Firebase call
    try {
      FirebaseProvider.ensureInitialized(this) ?: FirebaseApp.initializeApp(this)
    } catch (t: Throwable) {
      Log.e(TAG, "Firebase init error (handled safely): ${t.message}", t)
    }

    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (t: Throwable) {
      Log.e(TAG, "Notification channel init error (handled safely): ${t.message}", t)
    }

    try {
      registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) { currentActivity = activity }
        override fun onActivityStarted(activity: android.app.Activity) { currentActivity = activity }
        override fun onActivityResumed(activity: android.app.Activity) { currentActivity = activity }
        override fun onActivityPaused(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
        override fun onActivityStopped(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
        override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
        override fun onActivityDestroyed(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
      })
    } catch (t: Throwable) {
      Log.w(TAG, "ActivityLifecycleCallbacks skipped safely: ${t.message}")
    }

    // Offload Firestore persistent cache warmup, Keystore session decryption, FCM topics,
    // PDF asset decoding, and WorkManager scheduling onto Dispatchers.IO for instant cold startup.
    startupScope.launch {
      try {
        FirebaseProvider.firestoreOrNull(this@OneClickApplication)
        FirebaseProvider.prewarmFirestoreCache(this@OneClickApplication)
      } catch (t: Throwable) {
        Log.e(TAG, "Firestore warmup error (handled safely): ${t.message}", t)
      }

      try {
        val savedSession = SessionStorage.load(this@OneClickApplication)
        val tracker = CustomerLogTracker.getInstance(this@OneClickApplication)
        if (savedSession != null) {
          val mobile =
            if (savedSession.channel != OtpChannel.EMAIL) savedSession.identifier else ""
          tracker.updateIdentity(
            userId = savedSession.customerId?.takeIf { it.isNotBlank() } ?: savedSession.identifier,
            mobile = mobile,
          )
        }
        tracker.logAppOpenedIfNeeded()

        val userId =
          savedSession?.customerId?.takeIf { it.isNotBlank() } ?: savedSession?.identifier
        FirebaseProvider.syncCustomerTopics(this@OneClickApplication, userId = userId)
      } catch (t: Throwable) {
        Log.e(TAG, "Background identity/topic warmup error: ${t.message}", t)
      }

      try {
        NotificationHealthWorker.schedulePeriodicHealthCheck(this@OneClickApplication)
      } catch (t: Throwable) {
        Log.e(TAG, "Background notification scheduler error (handled safely): ${t.message}", t)
      }

      try {
        PdfReceiptGenerator.prewarmAssets(this@OneClickApplication)
      } catch (t: Throwable) {
        Log.w(TAG, "PDF prewarm skipped safely: ${t.message}")
      }
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .fetcherDispatcher(Dispatchers.IO)
      .decoderDispatcher(Dispatchers.IO)
      .transformationDispatcher(Dispatchers.Default)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(0.20)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("coil_image_cache"))
          .maxSizeBytes(25L * 1024L * 1024L)
          .build()
      }
      .crossfade(true)
      .build()
  }

  companion object {
    private const val TAG = "OneClickInit"

    @Volatile
    var currentActivity: android.app.Activity? = null
  }
}
