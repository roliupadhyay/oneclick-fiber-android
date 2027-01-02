package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
  private const val TAG = "NotificationHelper"
  const val CHANNEL_ID_HIGH_ALERTS = "oneclick_urgent_alerts"
  const val CHANNEL_ID_LEGACY_NOTICES = "oneclick_notices_high"
  private const val EXTRA_OPEN_NOTICES = "extra_open_notices"
  private const val EXTRA_OPEN_UPDATE = "extra_open_update"
  private const val UPDATE_DOWNLOAD_NOTIFICATION_ID = 74002
  private const val WAKE_LOCK_TIMEOUT_MS = 5_000L
  private val HEAVY_VIBRATION_PATTERN = longArrayOf(0L, 400L, 180L, 400L, 180L, 400L)

  fun ensureHighPriorityChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    try {
      val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

      val soundUri =
        try {
          RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        } catch (_: Throwable) {
          null
        }
      val audioAttributes =
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
          .build()

      val channelName =
        try {
          context.getString(R.string.notification_channel_name)
        } catch (_: Throwable) {
          "OneClick Alerts"
        }
      val channelDescription =
        try {
          context.getString(R.string.notification_channel_description)
        } catch (_: Throwable) {
          "Service updates, billing alerts, and outage notifications."
        }

      listOf(CHANNEL_ID_HIGH_ALERTS, CHANNEL_ID_LEGACY_NOTICES).forEach { channelId ->
        try {
          val channel =
            NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_HIGH,
              )
              .apply {
                description = channelDescription
                enableVibration(true)
                vibrationPattern = HEAVY_VIBRATION_PATTERN
                if (soundUri != null) {
                  setSound(soundUri, audioAttributes)
                }
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableLights(true)
                setShowBadge(true)
              }

          notificationManager.createNotificationChannel(channel)
        } catch (t: Throwable) {
          Log.w(TAG, "Unable to create notification channel $channelId: ${t.message}")
        }
      }
    } catch (t: Throwable) {
      Log.w(TAG, "Unable to initialize notification channels: ${t.message}")
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
      }
    }.getOrDefault(false)
  }

  fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    return runCatching {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
      pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }.getOrDefault(true)
  }

  fun requestIgnoreBatteryOptimizations(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    return runCatching {
      val settingsIntent =
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      context.startActivity(settingsIntent)
      true
    }.getOrDefault(false)
  }

  @Suppress("DEPRECATION")
  private fun wakeScreenBriefly(context: Context) {
    runCatching {
      val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
      val wakeLock =
        pm.newWakeLock(
          PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
          "oneclick:notification_wakeup",
        )
      wakeLock.setReferenceCounted(false)
      wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS)
    }.onFailure {
      runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        val partialLock =
          pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "oneclick:notification_partial")
        partialLock.setReferenceCounted(false)
        partialLock.acquire(WAKE_LOCK_TIMEOUT_MS)
      }
    }
  }

  fun showHighPriorityAlert(
    context: Context,
    title: String,
    body: String,
    notificationKey: String,
    wakeScreen: Boolean = true,
  ) {
    runCatching {
      val appContext = context.applicationContext ?: context
      ensureHighPriorityChannel(appContext)
      if (!hasNotificationPermission(appContext)) return
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          ActivityCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
      ) {
        return
      }

      if (wakeScreen) {
        wakeScreenBriefly(appContext)
      }

      val openIntent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_OPEN_NOTICES, true)
        }
      val pendingIntent =
        PendingIntent.getActivity(
          appContext,
          notificationKey.hashCode(),
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val soundUri =
        runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
      val safeTitle = title.ifBlank { appContext.getString(R.string.app_name) }
      val builder =
        NotificationCompat.Builder(appContext, CHANNEL_ID_HIGH_ALERTS)
          .setSmallIcon(R.drawable.ic_stat_notification)
          .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
          .setContentTitle(safeTitle)
          .setContentText(body)
          .setStyle(NotificationCompat.BigTextStyle().bigText(body))
          .setPriority(NotificationCompat.PRIORITY_MAX)
          .setCategory(NotificationCompat.CATEGORY_MESSAGE)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setVibrate(HEAVY_VIBRATION_PATTERN)
          .setDefaults(NotificationCompat.DEFAULT_LIGHTS or NotificationCompat.DEFAULT_SOUND)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)

      if (soundUri != null) {
        builder.setSound(soundUri)
      }

      NotificationManagerCompat.from(appContext)
        .notify(notificationKey.hashCode(), builder.build())
    }.onFailure { error ->
      Log.w(TAG, "Alert notification skipped: ${error.message}")
    }
  }

  fun cancelAlert(context: Context, notificationKey: String) {
    runCatching {
      val appContext = context.applicationContext ?: context
      NotificationManagerCompat.from(appContext).cancel(notificationKey.hashCode())
    }.onFailure { error ->
      Log.w(TAG, "Alert notification cancel skipped: ${error.message}")
    }
  }

  fun showUpdateAvailableNotification(
    context: Context,
    versionLabel: String,
    versionCode: Int,
  ) {
    runCatching {
      val appContext = context.applicationContext ?: context
      ensureHighPriorityChannel(appContext)
      if (!hasNotificationPermission(appContext)) return
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          ActivityCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
      ) {
        return
      }

      val openIntent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_OPEN_UPDATE, true)
        }
      val pendingIntent =
        PendingIntent.getActivity(
          appContext,
          ("update_available_$versionCode").hashCode(),
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val title = appContext.getString(R.string.update_notification_title, versionLabel)
      val body = appContext.getString(R.string.update_notification_body)
      val soundUri =
        runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()

      val builder =
        NotificationCompat.Builder(appContext, CHANNEL_ID_HIGH_ALERTS)
          .setSmallIcon(R.drawable.ic_stat_notification)
          .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
          .setContentTitle(title)
          .setContentText(body)
          .setStyle(NotificationCompat.BigTextStyle().bigText(body))
          .setPriority(NotificationCompat.PRIORITY_HIGH)
          .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
          .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
          .setAutoCancel(true)
          .setContentIntent(pendingIntent)

      if (soundUri != null) {
        builder.setSound(soundUri)
      }

      NotificationManagerCompat.from(appContext)
        .notify(("update_available_$versionCode").hashCode(), builder.build())
    }.onFailure { error ->
      Log.w(TAG, "Update notification skipped: ${error.message}")
    }
  }

  fun showUpdateDownloadProgress(
    context: Context,
    progressPercent: Int?,
    completed: Boolean = false,
  ) {
    runCatching {
      val appContext = context.applicationContext ?: context
      ensureHighPriorityChannel(appContext)
      if (!hasNotificationPermission(appContext)) return
      if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          ActivityCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
      ) {
        return
      }

      val openIntent =
        Intent(appContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
          putExtra(EXTRA_OPEN_UPDATE, true)
        }
      val pendingIntent =
        PendingIntent.getActivity(
          appContext,
          UPDATE_DOWNLOAD_NOTIFICATION_ID,
          openIntent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

      val builder =
        NotificationCompat.Builder(appContext, CHANNEL_ID_HIGH_ALERTS)
          .setSmallIcon(R.drawable.ic_stat_notification)
          .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
          .setOnlyAlertOnce(true)
          .setContentIntent(pendingIntent)

      if (completed) {
        builder
          .setContentTitle("OneClick Fiber Update Ready")
          .setContentText("Download complete. Tap to install update.")
          .setProgress(0, 0, false)
          .setOngoing(false)
          .setAutoCancel(true)
      } else {
        val pct = progressPercent ?: 0
        val text =
          if (progressPercent != null) "Downloading update… $pct%" else "Downloading update…"
        builder
          .setContentTitle("Downloading OneClick Fiber Update")
          .setContentText(text)
          .setProgress(100, pct, progressPercent == null)
          .setOngoing(true)
          .setAutoCancel(false)
      }

      NotificationManagerCompat.from(appContext)
        .notify(UPDATE_DOWNLOAD_NOTIFICATION_ID, builder.build())
    }.onFailure { error ->
      Log.w(TAG, "Download progress notification skipped: ${error.message}")
    }
  }

  fun cancelUpdateDownloadNotification(context: Context) {
    runCatching {
      val appContext = context.applicationContext ?: context
      NotificationManagerCompat.from(appContext).cancel(UPDATE_DOWNLOAD_NOTIFICATION_ID)
    }
  }

  fun shouldOpenNotices(intent: Intent?): Boolean {
    return runCatching { intent?.getBooleanExtra(EXTRA_OPEN_NOTICES, false) == true }.getOrDefault(false)
  }

  fun shouldOpenUpdate(intent: Intent?): Boolean {
    return runCatching { intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true }.getOrDefault(false)
  }
}
