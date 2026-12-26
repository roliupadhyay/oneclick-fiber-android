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
    val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      Log.e(TAG, "Uncaught exception on thread ${thread.name}", throwable)
      try {
        // Prevent crash termination where possible
      } catch (_: Throwable) {}
      defaultHandler?.uncaughtException(thread, throwable)
    }

    // Minimal synchronous setup needed before any notification/Firebase call
    try {
      FirebaseProvider.ensureInitialized(this) ?: FirebaseApp.initializeApp(this)
    } catch (e: Throwable) {
      Log.e(TAG, "Firebase init error (handled safely): ${e.message}", e)
    }

    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (e: Throwable) {
      Log.e(TAG, "Notification channel init error (handled safely): ${e.message}", e)
    }

    registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
      override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) { currentActivity = activity }
      override fun onActivityStarted(activity: android.app.Activity) { currentActivity = activity }
      override fun onActivityResumed(activity: android.app.Activity) { currentActivity = activity }
      override fun onActivityPaused(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
      override fun onActivityStopped(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
      override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
      override fun onActivityDestroyed(activity: android.app.Activity) { if (currentActivity == activity) currentActivity = null }
    })

    // Offload Firestore persistent cache warmup, Keystore session decryption, FCM topics,
    // PDF asset decoding, and WorkManager scheduling onto Dispatchers.IO for instant cold startup.
    startupScope.launch {
      runCatching {
        FirebaseProvider.firestoreOrNull(this@OneClickApplication)
        FirebaseProvider.prewarmFirestoreCache(this@OneClickApplication)
      }.onFailure { error ->
        Log.e(TAG, "Firestore warmup error (handled safely): ${error.message}", error)
      }

      runCatching {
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
      }.onFailure { error ->
        Log.e(TAG, "Background identity/topic warmup error: ${error.message}", error)
      }

      runCatching {
        NotificationHealthWorker.schedulePeriodicHealthCheck(this@OneClickApplication)
      }.onFailure { error ->
        Log.e(TAG, "Background notification scheduler error (handled safely): ${error.message}", error)
      }

      runCatching {
        PdfReceiptGenerator.prewarmAssets(this@OneClickApplication)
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
