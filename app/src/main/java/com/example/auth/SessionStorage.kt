package com.example.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Persists only genuinely OTP-verified customer sessions strictly privately on-device.
 * Encrypts the stored session payload (including the unique device-bound UUID sessionId)
 * with an Android Keystore AES-256-GCM key, with a graceful MODE_PRIVATE fallback for
 * JVM unit tests or devices without a working hardware Keystore.
 * Excluded from Android cloud backups and device transfers via backup_rules.xml /
 * data_extraction_rules.xml.
 */
object SessionStorage {
  internal const val PREFS_NAME = "oneclick_customer_session_prefs"
  private const val KEY_SESSION_JSON = "verified_session_json"
  private const val KEY_SESSION_ID = "device_session_id"
  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "oneclick_customer_session_key_v1"
  private const val ENCRYPTED_PREFIX = "enc_v1:"
  private const val GCM_IV_LENGTH = 12
  private const val GCM_TAG_BITS = 128

  @Volatile private var cachedRawJson: String? = null
  @Volatile private var cachedRawSessionId: String? = null
  @Volatile private var cachedSession: VerifiedCustomerSession? = null

  fun generateNewSessionId(): String = UUID.randomUUID().toString()

  fun load(context: Context): VerifiedCustomerSession? {
    return runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val storedRaw = prefs.getString(KEY_SESSION_JSON, null) ?: return null
      val storedRawSid = prefs.getString(KEY_SESSION_ID, null)
      val memoized = cachedSession
      if (memoized != null && storedRaw == cachedRawJson && storedRawSid == cachedRawSessionId) {
        return memoized
      }

      val jsonText = decodeSecret(storedRaw) ?: return null
      val json = JSONObject(jsonText)
      val channelKey = json.optString("channel")
      val channel = OtpChannel.entries.firstOrNull { it.apiKey == channelKey } ?: return null
      val identifier = json.optString("identifier").trim()
      if (identifier.isBlank()) return null

      val sessionIdFromJson = json.optString("sessionId").trim()
      val storedSessionId =
        storedRawSid?.let { decodeSecret(it) }?.trim().orEmpty()
      val resolvedSessionId = sessionIdFromJson.ifBlank { storedSessionId }

      val storedUserId = json.optString("userId").trim()
      val resolvedCustomerId =
        json.optString("customerId").trim().ifBlank { storedUserId }.ifBlank { null }

      VerifiedCustomerSession(
        channel = channel,
        identifier = identifier,
        customerId = resolvedCustomerId,
        token = json.optString("token").trim().ifBlank { null },
        sessionId = resolvedSessionId,
      ).also { resolved ->
        cachedRawJson = storedRaw
        cachedRawSessionId = storedRawSid
        cachedSession = resolved
      }
    }.getOrNull()
  }

  fun getSessionId(context: Context): String? {
    return load(context)?.sessionId?.takeIf { it.isNotBlank() }
  }

  fun save(context: Context, session: VerifiedCustomerSession) {
    runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val cleanSessionId = session.sessionId.trim()
      val cleanCustomerId = session.customerId?.trim().orEmpty()
      val cleanMobile =
        if (session.channel != OtpChannel.EMAIL) {
          session.identifier.filter(Char::isDigit).takeLast(10)
        } else {
          ""
        }
      val payload =
        JSONObject().apply {
          put("channel", session.channel.apiKey)
          put("identifier", session.identifier.trim())
          if (cleanCustomerId.isNotBlank()) {
            put("customerId", cleanCustomerId)
            put("userId", cleanCustomerId)
          }
          if (cleanMobile.length == 10) put("mobile", cleanMobile)
          if (!session.token.isNullOrBlank()) put("token", session.token.trim())
          if (cleanSessionId.isNotBlank()) put("sessionId", cleanSessionId)
        }
      val encodedPayload = encodeSecret(payload.toString())
      val editor = prefs.edit().putString(KEY_SESSION_JSON, encodedPayload)
      if (cleanSessionId.isNotBlank()) {
        editor.putString(KEY_SESSION_ID, encodeSecret(cleanSessionId))
      } else {
        editor.remove(KEY_SESSION_ID)
      }
      editor.commit()
      cachedRawJson = encodedPayload
      cachedRawSessionId = prefs.getString(KEY_SESSION_ID, null)
      cachedSession = session
    }
  }

  fun clear(context: Context) {
    cachedRawJson = null
    cachedRawSessionId = null
    cachedSession = null
    runCatching {
      val appContext = context.applicationContext ?: context
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit()
        .remove(KEY_SESSION_JSON)
        .remove(KEY_SESSION_ID)
        .commit()
    }
  }

  private fun encodeSecret(plaintext: String): String {
    return runCatching {
      val key = getOrCreateSecretKey() ?: return plaintext
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key)
      val iv = cipher.iv
      val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
      val combined = ByteArray(iv.size + ciphertext.size)
      System.arraycopy(iv, 0, combined, 0, iv.size)
      System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
      ENCRYPTED_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrDefault(plaintext)
  }

  private fun decodeSecret(stored: String): String? {
    if (!stored.startsWith(ENCRYPTED_PREFIX)) {
      return stored
    }
    return runCatching {
      val key = getExistingSecretKey() ?: return null
      val encoded = stored.removePrefix(ENCRYPTED_PREFIX)
      val combined = Base64.decode(encoded, Base64.NO_WRAP)
      if (combined.size <= GCM_IV_LENGTH) return null
      val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
      val ciphertext = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
      cipher.init(Cipher.DECRYPT_MODE, key, spec)
      String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()
  }

  private fun getExistingSecretKey(): SecretKey? {
    return runCatching {
      val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER)
      keyStore.load(null)
      keyStore.getKey(KEY_ALIAS, null) as? SecretKey
    }.getOrNull()
  }

  private fun getOrCreateSecretKey(): SecretKey? {
    getExistingSecretKey()?.let { return it }
    return runCatching {
      val keyGenerator =
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
      val spec =
        KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .build()
      keyGenerator.init(spec)
      keyGenerator.generateKey()
    }.getOrNull()
  }
}
