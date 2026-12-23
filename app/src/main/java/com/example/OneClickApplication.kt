package com.example

import android.app.Application
import android.util.Log
import com.example.data.OneClickLinks
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging

class OneClickApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    try {
      FirebaseProvider.ensureInitialized(this) ?: FirebaseApp.initializeApp(this)
      FirebaseFirestore.getInstance()
      FirebaseMessaging.getInstance()
        .subscribeToTopic(OneClickLinks.FCM_TOPIC_ALL_CUSTOMERS)
        .addOnFailureListener { error ->
          Log.e(TAG, "FCM topic subscription error", error)
        }
    } catch (e: Exception) {
      Log.e(TAG, "Firebase init error", e)
    }

    try {
      NotificationHelper.ensureHighPriorityChannel(this)
    } catch (e: Exception) {
      Log.e(TAG, "Notification channel init error", e)
    }
  }

  companion object {
    private const val TAG = "OneClickInit"
  }
}
