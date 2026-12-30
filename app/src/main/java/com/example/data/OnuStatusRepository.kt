package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class OnuSignalHealth {
  EXCELLENT,
  WEAK,
  CRITICAL,
  UNKNOWN,
}

data class OnuRouterStatus(
  val onuMac: String = "",
  val status: String = "",
  val rxPower: Double? = null,
  val olt: String = "",
  val onuId: String = "",
  val fetchedAtMillis: Long = System.currentTimeMillis(),
) {
  val isOnline: Boolean
    get() = classifyOnline(status)

  val health: OnuSignalHealth
    get() = classifyHealth(rxPower = rxPower, status = status)

  val statusBadgeLabel: String
    get() = if (isOnline) "ONLINE" else "OFFLINE"

  val formattedRxPower: String
    get() = rxPower?.let { String.format(Locale.US, "%.2f dBm", it) } ?: "-- dBm"

  val signalIndicatorLabel: String
    get() =
      when (health) {
        OnuSignalHealth.EXCELLENT -> "Excellent Signal"
        OnuSignalHealth.WEAK -> "Weak Signal"
        OnuSignalHealth.CRITICAL -> "Critical / Fiber Break - Book Technician"
        OnuSignalHealth.UNKNOWN -> "Checking Signal..."
      }

  val needsTechnician: Boolean
    get() = health == OnuSignalHealth.CRITICAL

  fun buildTechnicianTicketDescription(): String {
    val parts = buildList {
      add("Live Fiber & Router Status alert from Customer Dashboard.")
      add("Status: $statusBadgeLabel")
      add("Rx Power: $formattedRxPower")
      if (olt.isNotBlank()) add("OLT: $olt")
      if (onuId.isNotBlank()) add("ONU ID: $onuId")
      if (onuMac.isNotBlank()) add("ONU MAC: $onuMac")
    }
    return parts.joinToString(" | ")
  }

  companion object {
    fun classifyOnline(status: String): Boolean {
      val clean = status.trim().uppercase(Locale.US)
      if (clean.isBlank()) return false
      if (
        clean.contains("OFFLINE") ||
          clean.contains("DOWN") ||
          clean.contains("LOS") ||
          clean == "FALSE" ||
          clean == "0" ||
          clean.contains("DISCONNECT")
      ) {
        return false
      }
      return clean.contains("ONLINE") ||
        clean == "UP" ||
        clean == "ACTIVE" ||
        clean == "TRUE" ||
        clean == "1" ||
        clean.contains("CONNECTED")
    }

    /**
     * Exact signal health thresholds:
     * - Offline -> CRITICAL ("Critical / Fiber Break - Book Technician")
     * - -8.0 to -24.99 dBm -> EXCELLENT ("Excellent Signal")
     * - -25.0 to -27.99 dBm -> WEAK ("Weak Signal")
     * - Below -28.0 dBm -> CRITICAL ("Critical / Fiber Break - Book Technician")
     */
    fun classifyHealth(rxPower: Double?, status: String): OnuSignalHealth {
      if (!classifyOnline(status)) return OnuSignalHealth.CRITICAL
      val rx = rxPower ?: return OnuSignalHealth.UNKNOWN
      return when {
        rx <= -28.0 -> OnuSignalHealth.CRITICAL
        rx <= -25.0 -> OnuSignalHealth.WEAK
        rx <= -8.0 -> OnuSignalHealth.EXCELLENT
        else -> OnuSignalHealth.WEAK
      }
    }

    fun parseJson(
      jsonBody: String,
      fallbackOnuMac: String = "",
      fetchedAtMillis: Long = System.currentTimeMillis(),
    ): OnuRouterStatus {
      val root = JSONObject(jsonBody)
      val payload =
        root.optJSONObject("data")
          ?: root.optJSONObject("onu")
          ?: root

      val rawStatus =
        when {
          payload.has("status") && !payload.isNull("status") ->
            payload.opt("status")?.toString()?.trim().orEmpty()
          payload.has("online") && !payload.isNull("online") ->
            if (payload.optBoolean("online")) "ONLINE" else "OFFLINE"
          root.has("status") && !root.isNull("status") ->
            root.opt("status")?.toString()?.trim().orEmpty()
          else -> "OFFLINE"
        }

      val normalizedStatus = if (classifyOnline(rawStatus)) "ONLINE" else "OFFLINE"

      val rawRx =
        when {
          payload.has("rxPower") && !payload.isNull("rxPower") -> payload.opt("rxPower")
          payload.has("rx_power") && !payload.isNull("rx_power") -> payload.opt("rx_power")
          root.has("rxPower") && !root.isNull("rxPower") -> root.opt("rxPower")
          else -> null
        }
      val parsedRx = OpticalPowerReading.parseDbm(rawRx)

      val olt =
        listOf("olt", "oltName", "olt_name")
          .firstNotNullOfOrNull { key ->
            payload.optString(key).trim().takeIf { it.isNotBlank() && it != "null" }
          }
          .orEmpty()

      val onuId =
        listOf("onuId", "onu_id")
          .firstNotNullOfOrNull { key ->
            if (payload.has(key) && !payload.isNull(key)) {
              payload.opt(key)?.toString()?.trim()?.takeIf { it.isNotBlank() && it != "null" }
            } else {
              null
            }
          }
          .orEmpty()

      val mac =
        listOf("onuMac", "onu_mac", "mac")
          .firstNotNullOfOrNull { key ->
            payload.optString(key).trim().takeIf { it.isNotBlank() && it != "null" }
          }
          ?: fallbackOnuMac.trim()

      return OnuRouterStatus(
        onuMac = mac,
        status = normalizedStatus,
        rxPower = parsedRx,
        olt = olt,
        onuId = onuId,
        fetchedAtMillis = fetchedAtMillis,
      )
    }
  }
}

class OnuStatusRepository(
  private val baseUrl: String = DEFAULT_VPS_BASE_URL,
  private val client: OkHttpClient = defaultClient,
) {

  suspend fun fetchOnuStatus(onuMac: String): Result<OnuRouterStatus> =
    withContext(Dispatchers.IO) {
      val cleanMac = onuMac.trim()
      if (cleanMac.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("ONU MAC address is missing."))
      }

      val cleanBase = baseUrl.trim().trimEnd('/')
      if (cleanBase.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Live router telemetry endpoint is disabled."))
      }

      val url =
        cleanBase
          .toHttpUrlOrNull()
          ?.newBuilder()
          ?.addPathSegment("api")
          ?.addPathSegment("onu")
          ?.addPathSegment(cleanMac)
          ?.build()
          ?: return@withContext Result.failure(IllegalArgumentException("Invalid ONU API URL."))

      val request =
        Request.Builder()
          .url(url)
          .get()
          .header("Accept", "application/json")
          .build()

      try {
        client.newCall(request).execute().use { response ->
          val bodyText = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val detail =
              runCatching {
                JSONObject(bodyText).optString("error").ifBlank {
                  JSONObject(bodyText).optString("message")
                }
              }.getOrDefault("")
            val message =
              if (detail.isNotBlank()) "Router status error (${response.code}): $detail"
              else "Unable to fetch router status (HTTP ${response.code})."
            return@withContext Result.failure(IllegalStateException(message))
          }
          val parsed = OnuRouterStatus.parseJson(bodyText, fallbackOnuMac = cleanMac)
          Result.success(parsed)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(
          IllegalStateException(
            e.localizedMessage ?: "Could not reach live router monitor server.",
          ),
        )
      }
    }

  companion object {
    const val DEFAULT_VPS_BASE_URL = ""

    private val defaultClient: OkHttpClient by lazy {
      OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()
    }
  }
}
