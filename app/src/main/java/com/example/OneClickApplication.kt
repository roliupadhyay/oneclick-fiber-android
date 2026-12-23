package com.example

import android.app.Application
import com.example.firebase.FirebaseProvider
import com.example.notifications.NotificationHelper

class OneClickApplication : Application() {
  override fun onCreate() {
    super.onCreate()
    runCatching { FirebaseProvider.ensureInitialized(this) }
    runCatching { NotificationHelper.ensureHighPriorityChannel(this) }
  }
}
