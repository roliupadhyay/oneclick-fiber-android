package com.example.data

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Signal health tiers for FTTH optical Rx power readings (dBm).
 * - OPTIMAL (Green): -8.0 to -24.0 dBm
 * - WARNING (Yellow): -24.1 to -27.5 dBm (or overpowered > -8.0 dBm)
 * - CRITICAL (Red): below -27.5 dBm or LOS / offline PON status
 * - UNKNOWN: no telemetry synced yet from the OLT/Firestore document
 */
enum class OpticalSignalHealth {
  OPTIMAL,
  WARNING,
  CRITICAL,
  UNKNOWN,
}

data class OpticalPowerReading(
  val rxPower: Double? = null,
  val txPower: Double? = null,
  val ponStatus: String = "",
  val ontSerial: String = "",
  val onuMac: String = "",
  val olt: String = "",
  val pon: String = "",
  val onuId: String = "",
  val wifiSsid: String = "",
  val powerUpdatedAt: Date? = null,
  val sourceCollection: String = "",
) {
  val hasTelemetry: Boolean
    get() =
      rxPower != null ||
        txPower != null ||
        ponStatus.isNotBlank() ||
        ontSerial.isNotBlank() ||
        onuMac.isNotBlank() ||
        pon.isNotBlank() ||
        onuId.isNotBlank() ||
        wifiSsid.isNotBlank() ||
        powerUpdatedAt != null

  val isLos: Boolean
    get() {
      val normalized = ponStatus.trim().uppercase(Locale.US)
      return normalized.contains("LOS") ||
        normalized.contains("LOSS OF SIGNAL") ||
        normalized == "OFFLINE" ||
        normalized == "DOWN" ||
        normalized.contains("NO SIGNAL")
    }

  val isOverpowered: Boolean
    get() = !isLos && rxPower != null && rxPower > OPTIMAL_MAX_DBM

  val health: OpticalSignalHealth
    get() = classifyHealth(rxPower = rxPower, ponStatus = ponStatus)

  /** Show 1-tap "Raise Fiber Cut Ticket" whenever signal drops below -24 dBm or goes LOS. */
  val needsTechnician: Boolean
    get() =
      isLos ||
        health == OpticalSignalHealth.CRITICAL ||
        health == OpticalSignalHealth.WARNING

  /**
   * Normalized needle position on the visual dBm meter from 0f (left, LOS / -32 dBm)
   * to 1f (right, -8 dBm). Returns null when neither Rx power nor LOS is reported.
   */
  val meterFraction: Float?
    get() = computeMeterFraction(rxPower = rxPower, isLos = isLos)

  val formattedRxPower: String
    get() =
      when {
        isLos && rxPower == null -> "LOS"
        rxPower != null -> formatDbm(rxPower)
        else -> "-- dBm"
      }

  val formattedTxPower: String
    get() =
      if (txPower != null) formatDbm(txPower, includePlusSign = true) else "-- dBm"

  val displayPonStatus: String
    get() =
      when {
        ponStatus.isNotBlank() -> ponStatus.trim()
        rxPower != null && rxPower < WARNING_MIN_DBM -> "LOW / LOS"
        rxPower != null -> "ONLINE"
        else -> "Awaiting Sync"
      }

  val statusBadgeLabel: String
    get() =
      when {
        isLos -> "LOS • NO SIGNAL"
        health == OpticalSignalHealth.OPTIMAL -> "GOOD SIGNAL"
        health == OpticalSignalHealth.CRITICAL -> "CRITICAL • LOW"
        isOverpowered -> "HIGH INPUT"
        health == OpticalSignalHealth.WARNING -> "WEAK SIGNAL"
        else -> "AWAITING SYNC"
      }

  val ticketCategory: String
    get() =
      if (isLos || health == OpticalSignalHealth.CRITICAL) {
        "Fiber Cut / Red LOS"
      } else {
        "Weak Fiber Signal (dBm Drop)"
      }

  val ticketPriority: String
    get() = if (isLos || health == OpticalSignalHealth.CRITICAL) "Urgent" else "High"

  fun mergeOltOnu(oltReading: OpticalPowerReading?): OpticalPowerReading {
    if (oltReading == null || !oltReading.hasTelemetry) return this
    return copy(
      rxPower = oltReading.rxPower ?: rxPower,
      txPower = oltReading.txPower ?: txPower,
      ponStatus = oltReading.ponStatus.ifBlank { ponStatus },
      ontSerial = ontSerial.ifBlank { oltReading.ontSerial },
      onuMac = onuMac.ifBlank { oltReading.onuMac },
      olt = oltReading.olt.ifBlank { olt },
      pon = oltReading.pon.ifBlank { pon },
      onuId = oltReading.onuId.ifBlank { onuId },
      wifiSsid = wifiSsid.ifBlank { oltReading.wifiSsid },
      powerUpdatedAt = oltReading.powerUpdatedAt ?: powerUpdatedAt,
      sourceCollection = oltReading.sourceCollection.ifBlank { sourceCollection },
    )
  }

  fun buildTechnicianTicketDescription(): String {
    val parts = buildList {
      add("Live Fiber Power alert from Home Screen.")
      add("Rx Power: $formattedRxPower")
      if (txPower != null) add("Tx Power: $formattedTxPower")
      add("PON Status: $displayPonStatus")
      if (pon.isNotBlank()) add("PON Port: ${pon.trim()}")
      if (onuId.isNotBlank()) add("ONU ID: ${onuId.trim()}")
      if (ontSerial.isNotBlank()) add("ONT Serial: ${ontSerial.trim()}")
      if (onuMac.isNotBlank()) add("ONU MAC: ${onuMac.trim()}")
      if (wifiSsid.isNotBlank()) add("Wi-Fi SSID: ${wifiSsid.trim()}")
      powerUpdatedAt?.let { add("Last Telemetry: ${formatUpdatedTimestamp(it)}") }
    }
    return parts.joinToString(" | ")
  }

  companion object {
    const val METER_MIN_DBM = -32.0
    const val CRITICAL_THRESHOLD_DBM = -27.5
    const val WARNING_MIN_DBM = -27.5
    const val OPTIMAL_MIN_DBM = -24.0
    const val OPTIMAL_MAX_DBM = -8.0

    fun classifyHealth(rxPower: Double?, ponStatus: String): OpticalSignalHealth {
      val normalizedStatus = ponStatus.trim().uppercase(Locale.US)
      val los =
        normalizedStatus.contains("LOS") ||
          normalizedStatus.contains("LOSS OF SIGNAL") ||
          normalizedStatus == "OFFLINE" ||
          normalizedStatus == "DOWN" ||
          normalizedStatus.contains("NO SIGNAL")
      if (los) return OpticalSignalHealth.CRITICAL
      val rx = rxPower ?: return OpticalSignalHealth.UNKNOWN
      return when {
        rx < WARNING_MIN_DBM -> OpticalSignalHealth.CRITICAL
        rx < OPTIMAL_MIN_DBM -> OpticalSignalHealth.WARNING
        rx <= OPTIMAL_MAX_DBM -> OpticalSignalHealth.OPTIMAL
        else -> OpticalSignalHealth.WARNING
      }
    }

    fun computeMeterFraction(rxPower: Double?, isLos: Boolean): Float? {
      if (isLos && (rxPower == null || rxPower < WARNING_MIN_DBM)) return 0.04f
      val rx = rxPower ?: return null
      val range = OPTIMAL_MAX_DBM - METER_MIN_DBM
      return ((rx - METER_MIN_DBM) / range).coerceIn(0.0, 1.0).toFloat()
    }

    fun formatDbm(value: Double, includePlusSign: Boolean = false): String {
      val sign = if (includePlusSign && value > 0.0) "+" else ""
      return String.format(Locale.US, "%s%.1f dBm", sign, value)
    }

    fun formatUpdatedTimestamp(date: Date, nowMillis: Long = System.currentTimeMillis()): String {
      val diffMillis = nowMillis - date.time
      if (diffMillis in 0L..59_999L) return "Just now"
      val minutes = diffMillis / 60_000L
      if (minutes in 1L..59L) return "${minutes}m ago"
      val hours = diffMillis / 3_600_000L
      if (hours in 1L..23L) return "${hours}h ago"
      return SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(date)
    }

    fun parseDbm(raw: Any?): Double? {
      return when (raw) {
        is Number -> raw.toDouble().takeIf { it.isFinite() && abs(it) <= 100.0 }
        is String -> {
          val cleaned =
            raw.trim()
              .replace("dBm", "", ignoreCase = true)
              .replace("db", "", ignoreCase = true)
              .replace(",", "")
              .trim()
          if (cleaned.isBlank() || cleaned.equals("LOS", ignoreCase = true) || cleaned == "--") {
            null
          } else {
            cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && abs(it) <= 100.0 }
          }
        }
        else -> null
      }
    }

    fun parseDate(raw: Any?): Date? {
      return when (raw) {
        is Timestamp -> raw.toDate()
        is Date -> raw
        is Number -> {
          val value = raw.toLong()
          if (value <= 0L) null
          else if (value < 10_000_000_000L) Date(value * 1000L)
          else Date(value)
        }
        is String -> {
          val clean = raw.trim()
          if (clean.isBlank()) return null
          clean.toLongOrNull()?.let { return parseDate(it) }
          listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd HH:mm:ss",
            "dd MMM yyyy, hh:mm a",
          ).firstNotNullOfOrNull { pattern ->
            runCatching {
              SimpleDateFormat(pattern, Locale.US).apply {
                if (pattern.endsWith("'Z'")) {
                  timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
              }.parse(clean)
            }.getOrNull()
          }
        }
        else -> null
      }
    }

    fun stripIpAddresses(raw: String): String {
      if (raw.isBlank()) return ""
      return raw.replace(Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?\\b"), "")
        .replace(Regex("\\(\\s*\\)|\\[\\s*\\]"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim(' ', '-', '|', '/', '•')
    }

    fun normalizeMacVariants(rawMac: String): List<String> {
      val clean = rawMac.trim()
      if (clean.isBlank()) return emptyList()
      val hexOnly = clean.filter { it.isLetterOrDigit() }
      val withColons =
        if (hexOnly.length == 12) {
          hexOnly.chunked(2).joinToString(":")
        } else {
          clean
        }
      return listOf(
        clean,
        clean.uppercase(Locale.US),
        clean.lowercase(Locale.US),
        withColons.uppercase(Locale.US),
        withColons.lowercase(Locale.US),
        hexOnly.uppercase(Locale.US),
        hexOnly.lowercase(Locale.US),
      ).filter { it.length >= 6 }.distinct()
    }

    fun normalizeSerialVariants(rawSerial: String): List<String> {
      val clean = rawSerial.trim()
      if (clean.length < 4) return emptyList()
      return listOf(
        clean,
        clean.uppercase(Locale.US),
        clean.lowercase(Locale.US),
      ).distinct()
    }

    private fun readAnyString(data: Map<String, Any?>, vararg keys: String): String {
      for (key in keys) {
        val value = data[key]
        val text =
          when (value) {
            is String -> value.trim()
            is Number -> value.toString()
            else -> ""
          }
        if (text.isNotBlank()) return stripIpAddresses(text)
      }
      return ""
    }

    fun fromFirestoreMap(
      data: Map<String, Any?>?,
      sourceCollection: String = "",
    ): OpticalPowerReading {
      if (data == null) return OpticalPowerReading()
      val rx = parseDbm(data["rxPower"] ?: data["rx_power"] ?: data["rx"])
      val tx = parseDbm(data["txPower"] ?: data["tx_power"] ?: data["tx"])
      val ponStatus =
        readAnyString(data, "ponStatus", "pon_status", "status", "onuStatus", "onu_status")
      val ontSerial =
        readAnyString(data, "ontSerial", "ont_serial", "serial", "sn", "serialNumber", "serial_number")
      val onuMac =
        readAnyString(data, "onuMac", "onu_mac", "mac", "macAddress", "mac_address")
      val olt =
        readAnyString(data, "olt", "oltName", "olt_name")
      val pon =
        readAnyString(data, "pon", "ponPort", "pon_port")
      val onuId =
        readAnyString(data, "onuId", "onu_id", "ontId", "ont_id")
      val wifiSsid =
        readAnyString(data, "wifiSsid", "wifi_ssid", "ssid")
      val updatedAt =
        parseDate(
          data["powerUpdatedAt"]
            ?: data["power_updated_at"]
            ?: data["updatedAt"]
            ?: data["updated_at"]
            ?: data["lastSeen"]
            ?: data["last_seen"]
        )
      return OpticalPowerReading(
        rxPower = rx,
        txPower = tx,
        ponStatus = ponStatus,
        ontSerial = ontSerial,
        onuMac = onuMac,
        olt = olt,
        pon = pon,
        onuId = onuId,
        wifiSsid = wifiSsid,
        powerUpdatedAt = updatedAt,
        sourceCollection = sourceCollection,
      )
    }
  }
}

enum class RouterCommandStatus {
  PENDING,
  PROCESSING,
  COMPLETED,
  FAILED,
  UNKNOWN;

  companion object {
    fun fromRaw(raw: String): RouterCommandStatus {
      return when (raw.trim().lowercase(Locale.US)) {
        "pending", "queued", "requested" -> PENDING
        "processing", "in_progress", "running", "sent", "applying" -> PROCESSING
        "completed", "done", "success", "applied", "ok" -> COMPLETED
        "failed", "error", "rejected", "cancelled" -> FAILED
        else -> UNKNOWN
      }
    }
  }
}

/**
 * Safe customer-facing projection of a Firestore `router_commands` document.
 * Intentionally omits `newPassword` and never stores or exposes OLT/ACS IPs.
 */
data class WifiRouterCommandStatus(
  val id: String = "",
  val userId: String = "",
  val ontSerial: String = "",
  val action: String = ACTION_UPDATE_WIFI,
  val newSsid: String = "",
  val enabled: Boolean? = null,
  val cameraIp: String = "",
  val extPort: String = "",
  val intPort: String = "",
  val cameraName: String = "",
  val status: String = STATUS_PENDING,
  val statusMessage: String = "",
  val createdAt: Date? = null,
  val updatedAt: Date? = null,
) {
  val normalizedStatus: RouterCommandStatus
    get() = RouterCommandStatus.fromRaw(status)

  val statusBadgeLabel: String
    get() =
      when (normalizedStatus) {
        RouterCommandStatus.PENDING -> "PENDING"
        RouterCommandStatus.PROCESSING -> "APPLYING"
        RouterCommandStatus.COMPLETED -> "COMPLETED"
        RouterCommandStatus.FAILED -> "FAILED"
        RouterCommandStatus.UNKNOWN -> status.trim().uppercase(Locale.US).ifBlank { "QUEUED" }
      }

  val sortTimestampMillis: Long
    get() = (updatedAt ?: createdAt)?.time ?: 0L

  companion object {
    const val COLLECTION_ROUTER_COMMANDS = "router_commands"
    const val ACTION_UPDATE_WIFI = "update_wifi"
    const val ACTION_REFRESH_ROUTER = "refresh_router"
    const val ACTION_REBOOT_ROUTER = "reboot_router"
    const val ACTION_SET_GAMING_MODE = "set_gaming_mode"
    const val ACTION_FORWARD_CAMERA = "forward_camera"
    val ALLOWED_ACTIONS: Set<String> =
      setOf(
        ACTION_UPDATE_WIFI,
        ACTION_REFRESH_ROUTER,
        ACTION_REBOOT_ROUTER,
        ACTION_SET_GAMING_MODE,
        ACTION_FORWARD_CAMERA,
      )
    const val DEFAULT_CAMERA_INT_PORT = "554"
    const val STATUS_PENDING = "pending"
    const val MIN_SSID_LENGTH = 1
    const val MAX_SSID_LENGTH = 32
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_PASSWORD_LENGTH = 63

    fun validateWifiInputs(ssid: String, password: String): String? {
      val cleanSsid = ssid.trim()
      if (cleanSsid.length !in MIN_SSID_LENGTH..MAX_SSID_LENGTH) {
        return "Wi-Fi name (SSID) must be 1 to 32 characters."
      }
      if (cleanSsid.any { it.code < 32 || it.code == 127 }) {
        return "Wi-Fi name cannot contain control characters."
      }
      if (password.length !in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH) {
        return "Wi-Fi password must be 8 to 63 characters."
      }
      if (password.any { it.code < 32 || it.code > 126 }) {
        return "Wi-Fi password must use standard printable characters."
      }
      return null
    }

    fun fromFirestoreDoc(
      id: String,
      data: Map<String, Any?>?,
      expectedAction: String = ACTION_UPDATE_WIFI,
    ): WifiRouterCommandStatus? {
      if (data == null) return null
      val action = (data["action"] as? String)?.trim().orEmpty()
      if (!action.equals(expectedAction, ignoreCase = true)) return null
      val userId = (data["userId"] as? String)?.trim().orEmpty()
      val ontSerial = (data["ontSerial"] as? String)?.trim().orEmpty()
      val newSsid = (data["newSsid"] as? String)?.trim().orEmpty()
      val enabled = data["enabled"] as? Boolean
      val cameraIp = (data["cameraIp"] as? String)?.trim().orEmpty()
      val extPort = (data["extPort"]?.toString())?.trim().orEmpty()
      val intPort = (data["intPort"]?.toString())?.trim().orEmpty()
      val cameraName = (data["cameraName"] as? String)?.trim().orEmpty()
      val status = (data["status"] as? String)?.trim().orEmpty().ifBlank { STATUS_PENDING }
      val rawMessage =
        ((data["statusMessage"] as? String)
          ?: (data["errorMessage"] as? String)
          ?: (data["message"] as? String))
          ?.trim()
          .orEmpty()
      val safeMessage = redactIpAddresses(rawMessage)
      val createdAt = OpticalPowerReading.parseDate(data["createdAt"])
      val updatedAt = OpticalPowerReading.parseDate(data["updatedAt"])
      return WifiRouterCommandStatus(
        id = id,
        userId = userId,
        ontSerial = ontSerial,
        action = action,
        newSsid = newSsid,
        enabled = enabled,
        cameraIp = cameraIp,
        extPort = extPort,
        intPort = intPort,
        cameraName = cameraName,
        status = status,
        statusMessage = safeMessage,
        createdAt = createdAt,
        updatedAt = updatedAt,
      )
    }

    /** Ensure zero internal IPv4/OLT/ACS addresses ever surface in customer UI messages. */
    private fun redactIpAddresses(text: String): String {
      if (text.isBlank()) return ""
      return text.replace(Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}(?::\\d+)?\\b"), "[server]")
    }
  }
}
