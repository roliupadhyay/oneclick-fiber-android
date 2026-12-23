package com.example.widget

import android.content.Context
import com.example.auth.VerifiedCustomerSession
import com.example.data.CustomerAccountSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ExpiryWidgetSnapshot(
  val isLoggedIn: Boolean = false,
  val customerId: String = "",
  val planName: String = "",
  val speedMbps: Int = 0,
  val expiryDateMillis: Long? = null,
  val storedDaysRemaining: Int? = null,
) {
  fun effectiveDaysRemaining(nowMillis: Long = System.currentTimeMillis()): Int? {
    val expiry = expiryDateMillis ?: return storedDaysRemaining
    val diffMillis = expiry - nowMillis
    val days = TimeUnit.MILLISECONDS.toDays(diffMillis).toInt()
    return if (diffMillis > 0 && days == 0) 1 else days
  }

  fun formattedExpiryDate(): String? {
    val expiry = expiryDateMillis ?: return null
    val formatter = SimpleDateFormat("dd MMM yyyy", Locale.US)
    return formatter.format(Date(expiry))
  }
}

object ExpiryWidgetStorage {
  private const val PREFS_NAME = "oneclick_expiry_widget_prefs"
  private const val KEY_IS_LOGGED_IN = "is_logged_in"
  private const val KEY_CUSTOMER_ID = "customer_id"
  private const val KEY_PLAN_NAME = "plan_name"
  private const val KEY_SPEED_MBPS = "speed_mbps"
  private const val KEY_EXPIRY_MILLIS = "expiry_millis"
  private const val KEY_STORED_DAYS_LEFT = "stored_days_left"
  private const val UNSET_LONG = -1L
  private const val UNSET_INT = Int.MIN_VALUE

  fun load(context: Context): ExpiryWidgetSnapshot {
    return runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val loggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
      val expiryRaw = prefs.getLong(KEY_EXPIRY_MILLIS, UNSET_LONG)
      val daysRaw = prefs.getInt(KEY_STORED_DAYS_LEFT, UNSET_INT)
      ExpiryWidgetSnapshot(
        isLoggedIn = loggedIn,
        customerId = prefs.getString(KEY_CUSTOMER_ID, "").orEmpty(),
        planName = prefs.getString(KEY_PLAN_NAME, "").orEmpty(),
        speedMbps = prefs.getInt(KEY_SPEED_MBPS, 0),
        expiryDateMillis = expiryRaw.takeIf { it > 0L },
        storedDaysRemaining = daysRaw.takeIf { it != UNSET_INT },
      )
    }.getOrDefault(ExpiryWidgetSnapshot())
  }

  fun syncFromSessionAndSummary(
    context: Context,
    session: VerifiedCustomerSession?,
    summary: CustomerAccountSummary,
  ) {
    val appContext = context.applicationContext ?: context
    if (session == null) {
      clearOnLogout(appContext)
      return
    }
    val resolvedPlanName =
      summary.activePlanName.ifBlank {
        if (summary.speedMbps > 0) "${summary.speedMbps} Mbps Fiber" else ""
      }
    val resolvedCustomerId = summary.userId.ifBlank { session.customerId.orEmpty() }

    runCatching {
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit()
        .putBoolean(KEY_IS_LOGGED_IN, true)
        .putString(KEY_CUSTOMER_ID, resolvedCustomerId)
        .putString(KEY_PLAN_NAME, resolvedPlanName)
        .putInt(KEY_SPEED_MBPS, summary.speedMbps)
        .putLong(KEY_EXPIRY_MILLIS, summary.expiryDate?.time ?: UNSET_LONG)
        .putInt(KEY_STORED_DAYS_LEFT, summary.daysRemaining ?: UNSET_INT)
        .apply()
    }
    OneClickExpiryWidgetProvider.updateAllWidgets(appContext)
  }

  fun clearOnLogout(context: Context) {
    val appContext = context.applicationContext ?: context
    runCatching {
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit()
        .putBoolean(KEY_IS_LOGGED_IN, false)
        .remove(KEY_CUSTOMER_ID)
        .remove(KEY_PLAN_NAME)
        .remove(KEY_SPEED_MBPS)
        .remove(KEY_EXPIRY_MILLIS)
        .remove(KEY_STORED_DAYS_LEFT)
        .apply()
    }
    OneClickExpiryWidgetProvider.updateAllWidgets(appContext)
  }
}
