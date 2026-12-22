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
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
  const val CHANNEL_ID_HIGH_ALERTS = "oneclick_notices_high"
  private const val EXTRA_OPEN_NOTICES = "extra_open_notices"
  private const val EXTRA_OPEN_UPDATE = "extra_open_update"
  private const val UPDATE_DOWNLOAD_NOTIFICATION_ID = 74002

  fun ensureHighPriorityChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    runCatching {
      val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

      val soundUri =
        runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
      val audioAttributes =
        AudioAttributes.Builder()
          .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
          .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
          .build()

      val channel =
        NotificationChannel(
            CHANNEL_ID_HIGH_ALERTS,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
          )
          .apply {
            description = context.getString(R.string.notification_channel_description)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 250L, 120L, 250L)
            if (soundUri != null) {
              setSound(soundUri, audioAttributes)
            }
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            enableLights(true)
            setShowBadge(true)
          }

      notificationManager.createNotificationChannel(channel)
    }
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  fun showHighPriorityAlert(
    context: Context,
    title: String,
    body: String,
    notificationKey: String,
  ) {
    val appContext = context.applicationContext
    ensureHighPriorityChannel(appContext)
    if (!hasNotificationPermission(appContext)) return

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

    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val safeTitle = title.ifBlank { appContext.getString(R.string.app_name) }
    val notification =
      NotificationCompat.Builder(appContext, CHANNEL_ID_HIGH_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_notification)
        .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
        .setContentTitle(safeTitle)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setSound(soundUri)
        .setVibrate(longArrayOf(0L, 250L, 120L, 250L))
        .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    runCatching {
      NotificationManagerCompat.from(appContext)
        .notify(notificationKey.hashCode(), notification)
    }
  }

  fun showUpdateAvailableNotification(
    context: Context,
    versionLabel: String,
    versionCode: Int,
  ) {
    val appContext = context.applicationContext
    ensureHighPriorityChannel(appContext)
    if (!hasNotificationPermission(appContext)) return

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
    val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    val notification =
      NotificationCompat.Builder(appContext, CHANNEL_ID_HIGH_ALERTS)
        .setSmallIcon(R.drawable.ic_stat_notification)
        .setColor(ContextCompat.getColor(appContext, R.color.notification_accent))
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setSound(soundUri)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    runCatching {
      NotificationManagerCompat.from(appContext)
        .notify(("update_available_$versionCode").hashCode(), notification)
    }
  }

  fun showUpdateDownloadProgress(
    context: Context,
    progressPercent: Int?,
    completed: Boolean = false,
  ) {
    val appContext = context.applicationContext
    ensureHighPriorityChannel(appContext)
    if (!hasNotificationPermission(appContext)) return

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

    runCatching {
      NotificationManagerCompat.from(appContext)
        .notify(UPDATE_DOWNLOAD_NOTIFICATION_ID, builder.build())
    }
  }

  fun cancelUpdateDownloadNotification(context: Context) {
    runCatching {
      NotificationManagerCompat.from(context.applicationContext)
        .cancel(UPDATE_DOWNLOAD_NOTIFICATION_ID)
    }
  }

  fun shouldOpenNotices(intent: Intent?): Boolean {
    return intent?.getBooleanExtra(EXTRA_OPEN_NOTICES, false) == true
  }

  fun shouldOpenUpdate(intent: Intent?): Boolean {
    return intent?.getBooleanExtra(EXTRA_OPEN_UPDATE, false) == true
  }
}
