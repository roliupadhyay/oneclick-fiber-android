package com.example.notifications

import android.util.Log
import com.example.firebase.FirebaseProvider
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class OneClickMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    Log.d(TAG, "FCM token refreshed")
    FirebaseProvider.subscribeToCustomerTopicSafely(
      context = applicationContext,
      forceRetry = true,
    )
  }

  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    super.onMessageReceived(remoteMessage)
    val title =
      remoteMessage.notification?.title?.takeIf { it.isNotBlank() }
        ?: remoteMessage.data["title"]
        ?: getString(com.example.R.string.app_name)
    val body =
      remoteMessage.notification?.body?.takeIf { it.isNotBlank() }
        ?: remoteMessage.data["body"]
        ?: remoteMessage.data["message"]
        ?: return

    val notificationKey =
      remoteMessage.messageId ?: remoteMessage.data["noticeId"] ?: "$title:$body"

    NotificationHelper.showHighPriorityAlert(
      context = applicationContext,
      title = title,
      body = body,
      notificationKey = notificationKey,
    )
  }

  companion object {
    private const val TAG = "OneClickFCM"
  }
}
