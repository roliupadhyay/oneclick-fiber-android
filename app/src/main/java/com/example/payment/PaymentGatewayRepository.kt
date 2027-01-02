package com.example.payment

import com.example.data.OneClickLinks
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class PaymentGatewayRepository(private val firestore: FirebaseFirestore?) {

  /**
   * Real-time listener on `app_config/payment_gateways` (and fallback `settings/payment_gateways`)
   * in `(default)` Firestore DB of project `oneclick-internet`.
   * Syncs in 0 seconds with `OneClickAdmin_Sync` and Website Operator Portal across all
   * legacy and canonical key variants, respecting `gatewayVisibility` / `hiddenGateways`.
   */
  fun observePaymentGateways(): Flow<PaymentGatewaysConfig> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(PaymentGatewaysConfig())
      awaitClose {}
      return@callbackFlow
    }

    val stateLock = Any()
    var primaryData: Map<String, Any>? = null
    var fallbackData: Map<String, Any>? = null
    var primaryResponded = false
    var fallbackResponded = false
    var lastEmitted: PaymentGatewaysConfig? = null

    fun emitResolved() {
      val resolved =
        synchronized(stateLock) {
          val hasAnyDoc = primaryData != null || fallbackData != null
          if (!hasAnyDoc && !(primaryResponded && fallbackResponded)) {
            return@synchronized null
          }
          resolveConfig(primaryData = primaryData, fallbackData = fallbackData)
        } ?: return

      if (resolved != lastEmitted) {
        lastEmitted = resolved
        trySend(resolved)
      }
    }

    val primaryPath = "$CONFIG_COLLECTION/$PAYMENT_GATEWAYS_DOC"
    val fallbackPath = "$FALLBACK_CONFIG_COLLECTION/$PAYMENT_GATEWAYS_DOC"

    val primaryRegistration =
      try {
        db
          .collection(CONFIG_COLLECTION)
          .document(PAYMENT_GATEWAYS_DOC)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                handleFirestoreError(error, OperationType.GET, primaryPath)
                synchronized(stateLock) {
                  primaryResponded = true
                  primaryData = null
                }
                emitResolved()
                return@addSnapshotListener
              }

              synchronized(stateLock) {
                primaryResponded = true
                primaryData = if (snapshot != null && snapshot.exists()) snapshot.data else null
              }
              emitResolved()
            } catch (t: Throwable) {
              handleFirestoreError(t, OperationType.GET, primaryPath)
              synchronized(stateLock) {
                primaryResponded = true
                primaryData = null
              }
              emitResolved()
            }
          }
      } catch (t: Throwable) {
        handleFirestoreError(t, OperationType.GET, primaryPath)
        synchronized(stateLock) {
          primaryResponded = true
          primaryData = null
        }
        emitResolved()
        null
      }

    val fallbackRegistration =
      try {
        db
          .collection(FALLBACK_CONFIG_COLLECTION)
          .document(PAYMENT_GATEWAYS_DOC)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                // Do not wipe valid primary config if secondary fallback doc is absent or restricted.
                synchronized(stateLock) {
                  fallbackResponded = true
                  fallbackData = null
                }
                emitResolved()
                return@addSnapshotListener
              }

              synchronized(stateLock) {
                fallbackResponded = true
                fallbackData = if (snapshot != null && snapshot.exists()) snapshot.data else null
              }
              emitResolved()
            } catch (t: Throwable) {
              handleFirestoreError(t, OperationType.GET, fallbackPath)
              synchronized(stateLock) {
                fallbackResponded = true
                fallbackData = null
              }
              emitResolved()
            }
          }
      } catch (t: Throwable) {
        handleFirestoreError(t, OperationType.GET, fallbackPath)
        synchronized(stateLock) {
          fallbackResponded = true
          fallbackData = null
        }
        emitResolved()
        null
      }

    awaitClose {
      runCatching { primaryRegistration?.remove() }
      runCatching { fallbackRegistration?.remove() }
    }
  }

  companion object {
    const val CONFIG_COLLECTION = OneClickLinks.UPDATE_CONFIG_COLLECTION
    const val FALLBACK_CONFIG_COLLECTION = "settings"
    const val PAYMENT_GATEWAYS_DOC = "payment_gateways"

    private val PAYU_KEYS =
      listOf("payu", "payuEnabled", "isPayUEnabled", "isPayuEnabled", "payu_enabled", "payuActive", "payu_active", "payuLive", "payu_live")
    private val RAZORPAY_KEYS =
      listOf("razorpay", "razorpayEnabled", "isRazorpayEnabled", "razorpay_enabled", "razorpayActive", "razorpay_active", "razorpayLive", "razorpay_live")
    private val EASEBUZZ_KEYS =
      listOf("easebuzz", "easebuzzEnabled", "isEasebuzzEnabled", "easebuzz_enabled", "easebuzzActive", "easebuzz_active", "easebuzzLive", "easebuzz_live")
    private val PAYTM_KEYS =
      listOf("paytm", "paytmEnabled", "isPaytmEnabled", "paytm_enabled", "paytmActive", "paytm_active", "paytmLive", "paytm_live")
    private val ZAAKPAY_KEYS =
      listOf("zaakpay", "zaakpayEnabled", "isZaakpayEnabled", "zaakpay_enabled", "zaakpayActive", "zaakpay_active", "zaakpayLive", "zaakpay_live")
    private val UPI_QR_KEYS =
      listOf("upiQr", "upiQrEnabled", "upi_qr_enabled", "isUpiQrEnabled", "upi_qr", "upiQrActive", "upi_qr_active", "qrEnabled", "qr_enabled")

    private val ALL_GATEWAY_KEYS_LOWER: Set<String> =
      (PAYU_KEYS + RAZORPAY_KEYS + EASEBUZZ_KEYS + PAYTM_KEYS + ZAAKPAY_KEYS + UPI_QR_KEYS)
        .map { it.lowercase() }
        .toSet()

    private fun keysForGateway(nestedKey: String, legacyEnabledKey: String): List<String> {
      val base =
        when (nestedKey.trim().lowercase()) {
          "payu" -> PAYU_KEYS
          "razorpay" -> RAZORPAY_KEYS
          "easebuzz" -> EASEBUZZ_KEYS
          "paytm" -> PAYTM_KEYS
          "zaakpay" -> ZAAKPAY_KEYS
          "upiqr", "upi_qr" -> UPI_QR_KEYS
          else -> listOf(nestedKey, legacyEnabledKey)
        }
      return (base + nestedKey + legacyEnabledKey).distinct()
    }

    internal fun hasAnyGatewayToggleField(data: Map<String, Any>?): Boolean {
      if (data.isNullOrEmpty()) return false
      return data.keys.any { key ->
        val lower = key.trim().lowercase()
        lower in ALL_GATEWAY_KEYS_LOWER ||
          lower == "gatewayvisibility" ||
          lower == "gateway_visibility" ||
          lower == "hiddengateways" ||
          lower == "hidden_gateways"
      }
    }

    internal fun resolveConfig(
      primaryData: Map<String, Any>?,
      fallbackData: Map<String, Any>?,
    ): PaymentGatewaysConfig {
      val primaryHasFlags = hasAnyGatewayToggleField(primaryData)
      val fallbackHasFlags = hasAnyGatewayToggleField(fallbackData)

      val flagSource: Map<String, Any>? =
        when {
          primaryHasFlags -> primaryData
          fallbackHasFlags -> fallbackData
          primaryData != null && primaryData.isNotEmpty() -> primaryData
          fallbackData != null && fallbackData.isNotEmpty() -> fallbackData
          else -> null
        }

      if (flagSource == null) {
        return PaymentGatewaysConfig()
      }

      val secondarySource: Map<String, Any>? =
        if (flagSource === primaryData) fallbackData else primaryData

      fun readHttpsUrl(vararg keys: String): String? {
        for (source in listOf(primaryData, fallbackData)) {
          if (source == null) continue
          for (key in keys) {
            val value = (findEntryIgnoreCase(source, key) as? String)?.trim().orEmpty()
            if (value.startsWith("https://")) return value
          }
        }
        return null
      }

      fun readRazorpayKeyId(): String? {
        for (source in listOf(primaryData, fallbackData)) {
          if (source == null) continue
          for (key in listOf("razorpayKeyId", "razorpay_key_id", "rzpKeyId")) {
            val value = (findEntryIgnoreCase(source, key) as? String)?.trim()
            if (!value.isNullOrEmpty() && value.startsWith("rzp_")) return value
          }
        }
        return null
      }

      fun readUpiId(): String? {
        for (source in listOf(primaryData, fallbackData)) {
          if (source == null) continue
          for (key in listOf("upiId", "upi_id", "merchantUpiId")) {
            val value = (findEntryIgnoreCase(source, key) as? String)?.trim()
            if (!value.isNullOrEmpty() && value.contains("@")) return value
          }
        }
        return null
      }

      fun readPayuMerchantKey(): String? {
        for (source in listOf(primaryData, fallbackData)) {
          if (source == null) continue
          for (key in listOf("payuMerchantKey", "payu_merchant_key", "payuKey", "payu_key", "merchantKey", "merchant_key")) {
            val value = (findEntryIgnoreCase(source, key) as? String)?.trim()
            if (!value.isNullOrEmpty() && value.length >= 4) return value
          }
        }
        return null
      }

      // If flagSource came from fallback, still let primaryData visibility flags override if present.
      val mergedFlagSource =
        if (secondarySource != null && flagSource === fallbackData && primaryData != null) {
          flagSource + primaryData
        } else {
          flagSource
        }

      return PaymentGatewaysConfig(
        payu = parseGatewayModeConfig(mergedFlagSource, nestedKey = "payu", legacyEnabledKey = "payuEnabled"),
        paytm = parseGatewayModeConfig(mergedFlagSource, nestedKey = "paytm", legacyEnabledKey = "paytmEnabled"),
        zaakpay = parseGatewayModeConfig(mergedFlagSource, nestedKey = "zaakpay", legacyEnabledKey = "zaakpayEnabled"),
        easebuzz = parseGatewayModeConfig(mergedFlagSource, nestedKey = "easebuzz", legacyEnabledKey = "easebuzzEnabled"),
        razorpay = parseGatewayModeConfig(mergedFlagSource, nestedKey = "razorpay", legacyEnabledKey = "razorpayEnabled"),
        upiQr = parseGatewayModeConfig(mergedFlagSource, nestedKey = "upiQr", legacyEnabledKey = "upiQrEnabled"),
        payuEndpoint = readHttpsUrl("payuCheckoutUrl", "payuEndpoint"),
        zaakpayEndpoint = readHttpsUrl("zaakpayCheckoutUrl", "zaakpayEndpoint"),
        paytmEndpoint = readHttpsUrl("paytmCheckoutUrl", "paytmEndpoint"),
        easebuzzEndpoint = readHttpsUrl("easebuzzCheckoutUrl", "easebuzzEndpoint"),
        razorpayEndpoint = readHttpsUrl("razorpayOrderUrl", "razorpayCheckoutUrl", "razorpayEndpoint"),
        razorpayVerifyEndpoint = readHttpsUrl("razorpayVerifyUrl", "razorpayVerifyEndpoint"),
        razorpayKeyId = readRazorpayKeyId(),
        payuMerchantKey = readPayuMerchantKey(),
        upiId = readUpiId(),
      )
    }

    internal fun parseFlexibleBoolean(value: Any?): Boolean? =
      when (value) {
        is Boolean -> value
        is Number ->
          when (value.toDouble()) {
            1.0 -> true
            0.0 -> false
            else -> value.toLong() != 0L
          }
        is String ->
          when (value.trim().lowercase()) {
            "true", "1", "yes", "on", "live", "enabled", "active", "show", "visible" -> true
            "false", "0", "no", "off", "paused", "disabled", "inactive", "hide", "hidden" -> false
            else -> null
          }
        else -> null
      }

    private fun findEntryIgnoreCase(map: Map<*, *>, key: String): Any? {
      if (map.containsKey(key)) return map[key]
      val target = key.lowercase()
      for ((k, v) in map) {
        if (k is String && k.trim().lowercase() == target) {
          return v
        }
      }
      return null
    }

    internal fun isGatewayExplicitlyHidden(
      data: Map<String, Any>,
      gatewayId: String,
      candidateKeys: List<String>,
      nestedMap: Map<*, *>? = null,
    ): Boolean {
      val targets = (setOf(gatewayId) + candidateKeys).map { it.trim().lowercase() }.toSet()

      if (nestedMap != null) {
        val nestedHidden = parseFlexibleBoolean(findEntryIgnoreCase(nestedMap, "hidden"))
        if (nestedHidden == true) return true
        val nestedVisible = parseFlexibleBoolean(findEntryIgnoreCase(nestedMap, "visible"))
        if (nestedVisible == false) return true
      }

      val visibilityRaw =
        findEntryIgnoreCase(data, "gatewayVisibility")
          ?: findEntryIgnoreCase(data, "gateway_visibility")
      if (visibilityRaw is Map<*, *>) {
        for ((k, v) in visibilityRaw) {
          val keyLower = (k as? String)?.trim()?.lowercase() ?: continue
          if (keyLower in targets) {
            if (v is Map<*, *>) {
              if (parseFlexibleBoolean(findEntryIgnoreCase(v, "hidden")) == true) return true
              val vis =
                parseFlexibleBoolean(
                  findEntryIgnoreCase(v, "visible")
                    ?: findEntryIgnoreCase(v, "show")
                    ?: findEntryIgnoreCase(v, "enabled")
                )
              if (vis == false) return true
            } else if (parseFlexibleBoolean(v) == false) {
              return true
            }
          }
        }
      }

      val hiddenRaw =
        findEntryIgnoreCase(data, "hiddenGateways")
          ?: findEntryIgnoreCase(data, "hidden_gateways")
      when (hiddenRaw) {
        is Iterable<*> -> {
          if (hiddenRaw.any { it?.toString()?.trim()?.lowercase() in targets }) return true
        }
        is Array<*> -> {
          if (hiddenRaw.any { it?.toString()?.trim()?.lowercase() in targets }) return true
        }
        is Map<*, *> -> {
          for ((k, v) in hiddenRaw) {
            val keyLower = (k as? String)?.trim()?.lowercase() ?: continue
            if (keyLower in targets && parseFlexibleBoolean(v) == true) return true
          }
        }
        is String -> {
          val tokens = hiddenRaw.split(',', ';', '|').map { it.trim().lowercase() }
          if (tokens.any { it in targets }) return true
        }
      }

      return false
    }

    internal fun parseGatewayModeConfig(
      data: Map<String, Any>,
      nestedKey: String,
      legacyEnabledKey: String,
    ): GatewayModeConfig {
      val candidateKeys = keysForGateway(nestedKey = nestedKey, legacyEnabledKey = legacyEnabledKey)
      val nestedGatewaysMap = findEntryIgnoreCase(data, "gateways") as? Map<*, *>
      val nested =
        (findEntryIgnoreCase(data, nestedKey) as? Map<*, *>)
          ?: (nestedGatewaysMap?.let { findEntryIgnoreCase(it, nestedKey) } as? Map<*, *>)

      var anyKeyTruthy = false
      for (key in candidateKeys) {
        val rawValue =
          findEntryIgnoreCase(data, key)
            ?: nestedGatewaysMap?.let { findEntryIgnoreCase(it, key) }
            ?: continue
        if (rawValue is Map<*, *>) {
          val nestedTruthy =
            listOf("enabled", "isEnabled", "active", "isActive", "live", "isLive", "visible", "status")
              .any { nestedFlagKey ->
                parseFlexibleBoolean(findEntryIgnoreCase(rawValue, nestedFlagKey)) == true
              }
          if (nestedTruthy) {
            anyKeyTruthy = true
            break
          }
        } else if (parseFlexibleBoolean(rawValue) == true) {
          anyKeyTruthy = true
          break
        }
      }

      if (!anyKeyTruthy) {
        val activeListRaw =
          findEntryIgnoreCase(data, "activeGateways")
            ?: findEntryIgnoreCase(data, "enabledGateways")
        val targetId = nestedKey.trim().lowercase()
        when (activeListRaw) {
          is Iterable<*> -> {
            if (activeListRaw.any { it?.toString()?.trim()?.lowercase() == targetId }) {
              anyKeyTruthy = true
            }
          }
          is Array<*> -> {
            if (activeListRaw.any { it?.toString()?.trim()?.lowercase() == targetId }) {
              anyKeyTruthy = true
            }
          }
        }
      }

      val explicitlyHidden =
        isGatewayExplicitlyHidden(
          data = data,
          gatewayId = nestedKey,
          candidateKeys = candidateKeys,
          nestedMap = nested,
        )
      val enabled = anyKeyTruthy && !explicitlyHidden

      if (nested != null) {
        val modeKeys = listOf("upi", "debitCard", "creditCard", "netBanking", "payLater")
        val hasAnyModeKey = modeKeys.any { findEntryIgnoreCase(nested, it) != null }
        if (hasAnyModeKey) {
          return GatewayModeConfig(
            enabled = enabled,
            upi = parseFlexibleBoolean(findEntryIgnoreCase(nested, "upi")) ?: false,
            debitCard = parseFlexibleBoolean(findEntryIgnoreCase(nested, "debitCard")) ?: false,
            creditCard = parseFlexibleBoolean(findEntryIgnoreCase(nested, "creditCard")) ?: false,
            netBanking = parseFlexibleBoolean(findEntryIgnoreCase(nested, "netBanking")) ?: false,
            payLater = parseFlexibleBoolean(findEntryIgnoreCase(nested, "payLater")) ?: false,
          )
        }
      }

      return GatewayModeConfig(enabled = enabled)
    }
  }
}

