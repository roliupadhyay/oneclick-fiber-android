package com.example

import android.app.Application
import android.util.Log
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore

class OneClickApplication : Application() {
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

    try {
      FirebaseProvider.ensureInitialized(this) ?: FirebaseApp.initializeApp(this)
      FirebaseFirestore.getInstance()
      FirebaseProvider.subscribeToCustomerTopicSafely(this)
      val savedSession = runCatching { com.example.auth.SessionStorage.load(this) }.getOrNull()
      val tracker = com.example.data.CustomerLogTracker.getInstance(this)
      if (savedSession != null) {
        val mobile =
          if (savedSession.channel != com.example.auth.OtpChannel.EMAIL) savedSession.identifier
          else ""
        tracker.updateIdentity(
          userId = savedSession.customerId?.takeIf { it.isNotBlank() } ?: savedSession.identifier,
          mobile = mobile,
        )
      }
      tracker.logAppOpenedIfNeeded()
    } catch (e: Throwable) {
      Log.e(TAG, "Firebase init error (handled safely): ${e.message}", e)
    }

    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (e: Throwable) {
      Log.e(TAG, "Notification channel init error (handled safely): ${e.message}", e)
    }

    try {
      val savedSession = runCatching { com.example.auth.SessionStorage.load(this) }.getOrNull()
      val userId =
        savedSession?.customerId?.takeIf { it.isNotBlank() } ?: savedSession?.identifier
      FirebaseProvider.syncCustomerTopics(this, userId = userId)
      com.example.notifications.NotificationHealthWorker.schedulePeriodicHealthCheck(this)
    } catch (e: Throwable) {
      Log.e(TAG, "Background notification scheduler error (handled safely): ${e.message}", e)
    }
  }

  companion object {
    private const val TAG = "OneClickInit"
  }
}
