package com.example.notifications

import android.util.Log
import com.example.R
import com.example.auth.SessionStorage
import com.example.firebase.FirebaseProvider
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * High-priority Firebase Messaging Service handling BOTH data-only payloads
 * (delivered to onMessageReceived even when the app is killed / swiped away)
 * AND notification payloads for lock-screen pop-up alerts.
 */
class OneClickFirebaseMessagingService : FirebaseMessagingService() {

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    Log.d(TAG, "FCM token refreshed")
    val savedSession = runCatching { SessionStorage.load(applicationContext) }.getOrNull()
    val userId = savedSession?.customerId?.takeIf { it.isNotBlank() } ?: savedSession?.identifier
    FirebaseProvider.syncCustomerTopics(
      context = applicationContext,
      userId = userId,
      forceRetry = true,
    )
  }

  override fun onMessageReceived(remoteMessage: RemoteMessage) {
    super.onMessageReceived(remoteMessage)
    val data = remoteMessage.data

    val titleEn = data["titleEn"]?.trim().orEmpty()
    val titleMr = data["titleMr"]?.trim().orEmpty()
    val title =
      when {
        titleEn.isNotBlank() && titleMr.isNotBlank() -> "$titleEn | $titleMr"
        titleEn.isNotBlank() -> titleEn
        titleMr.isNotBlank() -> titleMr
        else ->
          data["title"]?.trim()?.takeIf { it.isNotBlank() }
            ?: remoteMessage.notification?.title?.trim()?.takeIf { it.isNotBlank() }
            ?: getString(R.string.app_name)
      }

    val messageEn = data["messageEn"]?.trim().orEmpty()
    val messageMr = data["messageMr"]?.trim().orEmpty()
    val attachmentName =
      (data["attachmentName"] ?: data["fileName"] ?: data["documentName"])?.trim().orEmpty()
    val body =
      when {
        messageEn.isNotBlank() && messageMr.isNotBlank() -> "$messageEn\n$messageMr"
        messageEn.isNotBlank() -> messageEn
        messageMr.isNotBlank() -> messageMr
        else ->
          data["body"]?.trim()?.takeIf { it.isNotBlank() }
            ?: data["message"]?.trim()?.takeIf { it.isNotBlank() }
            ?: data["text"]?.trim()?.takeIf { it.isNotBlank() }
            ?: remoteMessage.notification?.body?.trim()?.takeIf { it.isNotBlank() }
            ?: attachmentName.takeIf { it.isNotBlank() }?.let { "📎 $it" }
            ?: title.takeIf { it != getString(R.string.app_name) }
            ?: return
      }

    val notificationKey =
      remoteMessage.messageId
        ?: data["noticeId"]?.takeIf { it.isNotBlank() }
        ?: data["id"]?.takeIf { it.isNotBlank() }
        ?: "$title:$body"

    NotificationHelper.showHighPriorityAlert(
      context = applicationContext,
      title = title,
      body = body,
      notificationKey = notificationKey,
      wakeScreen = true,
    )
  }

  companion object {
    private const val TAG = "OneClickFCM"
  }
}
