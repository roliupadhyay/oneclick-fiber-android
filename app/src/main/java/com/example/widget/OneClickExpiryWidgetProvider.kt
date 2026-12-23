package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

enum class PinWidgetResult {
  REQUESTED,
  UNSUPPORTED_LAUNCHER,
  FAILED,
}

class OneClickExpiryWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    super.onUpdate(context, appWidgetManager, appWidgetIds)
    appWidgetIds.forEach { widgetId ->
      updateSingleWidget(context, appWidgetManager, widgetId)
    }
  }

  override fun onEnabled(context: Context) {
    super.onEnabled(context)
    updateAllWidgets(context)
  }

  companion object {
    private const val TAG = "OneClickExpiryWidget"
    const val ACTION_OPEN_RENEW = "com.oneclick.customer.ACTION_WIDGET_OPEN_RENEW"
    const val EXTRA_WIDGET_OPEN_RENEW = "extra_widget_open_renew"

    fun shouldOpenRenew(intent: Intent?): Boolean {
      return runCatching {
        intent?.action == ACTION_OPEN_RENEW ||
          intent?.getBooleanExtra(EXTRA_WIDGET_OPEN_RENEW, false) == true
      }.getOrDefault(false)
    }

    fun updateAllWidgets(context: Context) {
      runCatching {
        val appContext = context.applicationContext ?: context
        val manager = AppWidgetManager.getInstance(appContext)
        val component = ComponentName(appContext, OneClickExpiryWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) {
          ids.forEach { id -> updateSingleWidget(appContext, manager, id) }
        }
      }.onFailure { err ->
        Log.w(TAG, "Widget refresh skipped: ${err.message}")
      }
    }

    fun requestPinExpiryWidget(context: Context): PinWidgetResult {
      return runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
          return PinWidgetResult.UNSUPPORTED_LAUNCHER
        }
        val appWidgetManager = AppWidgetManager.getInstance(context)
        if (!appWidgetManager.isRequestPinAppWidgetSupported) {
          return PinWidgetResult.UNSUPPORTED_LAUNCHER
        }
        val provider = ComponentName(context, OneClickExpiryWidgetProvider::class.java)
        val pinned = appWidgetManager.requestPinAppWidget(provider, null, null)
        if (pinned) PinWidgetResult.REQUESTED else PinWidgetResult.UNSUPPORTED_LAUNCHER
      }.getOrElse { err ->
        Log.w(TAG, "Pin widget request failed: ${err.message}")
        PinWidgetResult.FAILED
      }
    }

    internal fun formatCountdownText(snapshot: ExpiryWidgetSnapshot): Pair<String, Int> {
      if (!snapshot.isLoggedIn) {
        return "Login to Sync Plan" to R.color.widget_cyan
      }
      val days = snapshot.effectiveDaysRemaining()
      return when {
        days == null && snapshot.planName.isBlank() ->
          "No Active Plan" to R.color.widget_muted
        days == null ->
          "Active Plan" to R.color.widget_emerald
        days < 0 ->
          "Expired ${-days}d ago" to R.color.widget_red
        days == 0 ->
          "Expires Today" to R.color.widget_amber
        days == 1 ->
          "1 Day Left" to R.color.widget_amber
        days <= 3 ->
          "$days Days Left" to R.color.widget_amber
        else ->
          "$days Days Left" to R.color.widget_emerald
      }
    }

    private fun updateSingleWidget(
      context: Context,
      appWidgetManager: AppWidgetManager,
      appWidgetId: Int,
    ) {
      runCatching {
        val snapshot = ExpiryWidgetStorage.load(context)
        val views = RemoteViews(context.packageName, R.layout.widget_expiry_countdown)

        val (countdownLabel, countdownColorRes) = formatCountdownText(snapshot)
        views.setTextViewText(R.id.widget_countdown_text, countdownLabel)
        views.setTextColor(
          R.id.widget_countdown_text,
          ContextCompat.getColor(context, countdownColorRes),
        )

        val planTitle =
          when {
            !snapshot.isLoggedIn -> "Verify OTP in OneClick Fiber"
            snapshot.planName.isNotBlank() -> snapshot.planName
            snapshot.speedMbps > 0 -> "${snapshot.speedMbps} Mbps Fiber"
            else -> "Explore 50–500 Mbps Fiber Plans"
          }
        views.setTextViewText(R.id.widget_plan_name, planTitle)

        val expirySubtitle =
          when {
            !snapshot.isLoggedIn -> "Live plan & expiry countdown syncs automatically"
            snapshot.formattedExpiryDate() != null ->
              "Valid Till: ${snapshot.formattedExpiryDate()}"
            snapshot.customerId.isNotBlank() -> "Account ID: ${snapshot.customerId}"
            else -> "Tap ⚡ Renew for instant PayU top-up"
          }
        views.setTextViewText(R.id.widget_expiry_date, expirySubtitle)

        val openAppIntent =
          Intent(context, MainActivity::class.java).apply {
            flags =
              Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
          }
        val rootPendingIntent =
          PendingIntent.getActivity(
            context,
            88001 + appWidgetId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        views.setOnClickPendingIntent(R.id.widget_root, rootPendingIntent)

        val renewIntent =
          Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_RENEW
            flags =
              Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_WIDGET_OPEN_RENEW, true)
          }
        val renewPendingIntent =
          PendingIntent.getActivity(
            context,
            89001 + appWidgetId,
            renewIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        views.setOnClickPendingIntent(R.id.widget_renew_button, renewPendingIntent)

        appWidgetManager.updateAppWidget(appWidgetId, views)
      }.onFailure { err ->
        Log.w(TAG, "Failed updating widget $appWidgetId: ${err.message}")
      }
    }
  }
}
