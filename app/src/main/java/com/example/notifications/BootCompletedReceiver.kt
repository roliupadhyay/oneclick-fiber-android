package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.auth.SessionStorage
import com.example.firebase.FirebaseProvider

/**
 * Restores high-priority notification channel, FCM topic subscriptions, and
 * periodic WorkManager health check immediately after device reboot or app upgrade.
 */
class BootCompletedReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != Intent.ACTION_BOOT_COMPLETED &&
        action != Intent.ACTION_MY_PACKAGE_REPLACED &&
        action != ACTION_QUICKBOOT_POWERON
    ) {
      return
    }

    Log.d(TAG, "Boot/update event received ($action); restoring OneClick alerts")
    runCatching {
      val appContext = context.applicationContext ?: context
      NotificationHelper.ensureHighPriorityChannel(appContext)
      FirebaseProvider.ensureInitialized(appContext)
      val savedSession = runCatching { SessionStorage.load(appContext) }.getOrNull()
      val userId =
        savedSession?.customerId?.takeIf { it.isNotBlank() } ?: savedSession?.identifier
      FirebaseProvider.syncCustomerTopics(
        context = appContext,
        userId = userId,
        forceRetry = true,
      )
      NotificationHealthWorker.schedulePeriodicHealthCheck(appContext)
    }.onFailure { error ->
      Log.w(TAG, "Boot alert restore failed safely: ${error.message}")
    }
  }

  companion object {
    private const val TAG = "BootCompletedReceiver"
    private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
  }
}
