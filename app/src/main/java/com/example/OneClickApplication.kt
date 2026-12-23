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
    try {
      FirebaseProvider.ensureInitialized(this) ?: FirebaseApp.initializeApp(this)
      FirebaseFirestore.getInstance()
      FirebaseProvider.subscribeToCustomerTopicSafely(this)
    } catch (e: Exception) {
      Log.w(TAG, "Firebase init warning: ${e.message}")
    }

    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (e: Exception) {
      Log.w(TAG, "Notification channel init warning: ${e.message}")
    }
  }

  companion object {
    private const val TAG = "OneClickInit"
  }
}
