package com.example.auth

import android.content.Context
import org.json.JSONObject

/**
 * Persists only genuinely OTP-verified customer sessions locally so returning customers
 * stay logged in across app restarts until they explicitly tap Logout.
 */
object SessionStorage {
  private const val PREFS_NAME = "oneclick_customer_session_prefs"
  private const val KEY_SESSION_JSON = "verified_session_json"

  fun load(context: Context): VerifiedCustomerSession? {
    return runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val raw = prefs.getString(KEY_SESSION_JSON, null) ?: return null
      val json = JSONObject(raw)
      val channelKey = json.optString("channel")
      val channel = OtpChannel.entries.firstOrNull { it.apiKey == channelKey } ?: return null
      val identifier = json.optString("identifier").trim()
      if (identifier.isBlank()) return null
      VerifiedCustomerSession(
        channel = channel,
        identifier = identifier,
        customerId = json.optString("customerId").trim().ifBlank { null },
        token = json.optString("token").trim().ifBlank { null },
      )
    }.getOrNull()
  }

  fun save(context: Context, session: VerifiedCustomerSession) {
    runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val payload =
        JSONObject().apply {
          put("channel", session.channel.apiKey)
          put("identifier", session.identifier.trim())
          if (!session.customerId.isNullOrBlank()) put("customerId", session.customerId.trim())
          if (!session.token.isNullOrBlank()) put("token", session.token.trim())
        }
      prefs.edit().putString(KEY_SESSION_JSON, payload.toString()).apply()
    }
  }

  fun clear(context: Context) {
    runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit().remove(KEY_SESSION_JSON).apply()
    }
  }
}
