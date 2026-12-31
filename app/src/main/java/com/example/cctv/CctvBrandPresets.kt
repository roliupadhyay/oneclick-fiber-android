package com.example.cctv

import org.json.JSONObject
import java.util.Locale

enum class CctvBrand(
  val displayName: String,
  val defaultUser: String,
  val defaultPort: Int,
  val supportsMultiChannelDvr: Boolean,
  val samplePathHint: String,
) {
  CP_PLUS(
    displayName = "CP Plus",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = true,
    samplePathHint = "/cam/realmonitor?channel=1&subtype=0",
  ),
  TAPO(
    displayName = "TP-Link Tapo",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = false,
    samplePathHint = "/stream1",
  ),
  HIKVISION(
    displayName = "Hikvision",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = true,
    samplePathHint = "/Streaming/Channels/101",
  ),
  DAHUA(
    displayName = "Dahua",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = true,
    samplePathHint = "/cam/realmonitor?channel=1&subtype=0",
  ),
  V380(
    displayName = "V380",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = false,
    samplePathHint = "/live/ch00_1",
  ),
  QUBO(
    displayName = "Qubo",
    defaultUser = "admin",
    defaultPort = 554,
    supportsMultiChannelDvr = false,
    samplePathHint = "/stream1",
  ),
  CUSTOM(
    displayName = "Custom RTSP/HLS",
    defaultUser = "",
    defaultPort = 554,
    supportsMultiChannelDvr = false,
    samplePathHint = "rtsp:// or https://...m3u8",
  );

  fun buildRtspUrl(
    ip: String,
    username: String = defaultUser,
    password: String = "",
    port: Int = defaultPort,
    channel: Int = 1,
    subStream: Boolean = false,
  ): String {
    val cleanIp = ip.trim()
    val cleanPort = if (port in 1..65535) port else defaultPort
    val cleanCh = channel.coerceIn(1, 32)
    val authPrefix =
      when {
        username.isNotBlank() && password.isNotBlank() ->
          "${username.trim()}:${password.trim()}@"
        username.isNotBlank() -> "${username.trim()}@"
        else -> ""
      }
    val path =
      when (this) {
        CP_PLUS, DAHUA -> "/cam/realmonitor?channel=$cleanCh&subtype=${if (subStream) 1 else 0}"
        HIKVISION -> "/Streaming/Channels/${cleanCh}0${if (subStream) 2 else 1}"
        TAPO, QUBO -> if (subStream) "/stream2" else "/stream1"
        V380 -> "/live/ch00_${if (subStream) 0 else 1}"
        CUSTOM -> "/stream1"
      }
    return "rtsp://$authPrefix$cleanIp:$cleanPort$path"
  }

  companion object {
    fun fromNameOrHint(raw: String): CctvBrand {
      val lower = raw.lowercase(Locale.US)
      return when {
        lower.contains("cp plus") || lower.contains("cpplus") || lower.contains("cp_") || lower.contains("cp-") -> CP_PLUS
        lower.contains("tapo") || lower.contains("tp-link") || lower.contains("tplink") -> TAPO
        lower.contains("hik") || lower.contains("ezviz") || lower.contains("hilook") -> HIKVISION
        lower.contains("dahua") || lower.contains("imou") -> DAHUA
        lower.contains("v380") || lower.contains("mv") -> V380
        lower.contains("qubo") || lower.contains("hero") -> QUBO
        else -> CUSTOM
      }
    }
  }
}

enum class LensQrFormat(
  val label: String,
  val subtitle: String,
) {
  WIFI_STANDARD(
    label = "WPA QR",
    subtitle = "Tapo / Generic / Standard Cameras",
  ),
  JSON_COMPACT(
    label = "JSON QR",
    subtitle = "Tuya / Qubo / SmartLife Cameras",
  ),
  KV_SSID_PWD(
    label = "SSID;PWD",
    subtitle = "V380 / CP Plus / IPCam",
  );

  fun formatPayload(ssid: String, password: String): String {
    val cleanSsid = ssid.trim()
    val cleanPass = password
    return when (this) {
      WIFI_STANDARD -> "WIFI:T:WPA;S:${escapeWifiQr(cleanSsid)};P:${escapeWifiQr(cleanPass)};;"
      JSON_COMPACT ->
        JSONObject()
          .put("s", cleanSsid)
          .put("p", cleanPass)
          .toString()
      KV_SSID_PWD -> "SSID:$cleanSsid;PWD:$cleanPass"
    }
  }

  companion object {
    private fun escapeWifiQr(value: String): String {
      return value
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace(":", "\\:")
        .replace("\"", "\\\"")
    }
  }
}

enum class CameraPairingMethod(
  val shortTitle: String,
  val title: String,
  val subtitle: String,
  val storageKey: String,
) {
  LENS_QR(
    shortTitle = "1. Lens QR",
    title = "Lens-Scan QR Pairing",
    subtitle = "Phone screen -> camera lens (15–20 cm) at 100% brightness",
    storageKey = "lens_qr",
  ),
  STICKER_QR(
    shortTitle = "2. Sticker QR",
    title = "Scan Camera / DVR Sticker",
    subtitle = "Phone camera scans serial, verify code & brand from box/device",
    storageKey = "sticker_qr",
  ),
  AP_HOTSPOT(
    shortTitle = "3. AP Hotspot",
    title = "AP Hotspot Direct Setup",
    subtitle = "Connect to camera reset Wi-Fi & push OneClick Wi-Fi credentials",
    storageKey = "ap_hotspot",
  ),
  SMART_CONFIG(
    shortTitle = "4. SmartConfig",
    title = "SmartConfig & Sound Pairing",
    subtitle = "Broadcast UDP SmartConfig + acoustic chime (V380 / Qubo / Tuya)",
    storageKey = "smart_config",
  ),
  LAN_DISCOVERY(
    shortTitle = "5. Auto-Scan",
    title = "Auto-Discover on Wi-Fi / LAN",
    subtitle = "ONVIF WS-Discovery + OneClick router hosts (1/4/8/16-Ch DVR)",
    storageKey = "lan_discovery",
  ),
  BRAND_URL(
    shortTitle = "6. Brand/URL",
    title = "Brand Preset / Direct URL",
    subtitle = "CP Plus, Tapo, Hikvision, Dahua, V380, Qubo or RTSP/HLS URL",
    storageKey = "brand_preset",
  ),
}

data class ParsedCameraSticker(
  val rawPayload: String,
  val brand: CctvBrand,
  val serialNumber: String,
  val verifyCode: String = "",
  val macAddress: String = "",
  val suggestedName: String = "",
)

object CameraStickerQrParser {
  private val MAC_REGEX = Regex("([0-9A-Fa-f]{2}[:\\-]){5}[0-9A-Fa-f]{2}")

  fun parse(raw: String): ParsedCameraSticker {
    val clean = raw.trim()
    if (clean.isBlank()) {
      return ParsedCameraSticker(
        rawPayload = "",
        brand = CctvBrand.CUSTOM,
        serialNumber = "",
      )
    }

    var brand = CctvBrand.fromNameOrHint(clean)
    var serial = ""
    var verifyCode = ""
    var mac = MAC_REGEX.find(clean)?.value?.uppercase(Locale.US).orEmpty()

    // Case 1: JSON sticker payload (e.g., {"sn":"...","vc":"...","brand":"Dahua"})
    if (clean.startsWith("{") && clean.endsWith("}")) {
      runCatching {
        val obj = JSONObject(clean)
        serial =
          listOf("sn", "serial", "serialNumber", "deviceId", "id", "uid", "DT")
            .firstNotNullOfOrNull { key -> obj.optString(key).trim().takeIf(String::isNotBlank) }
            .orEmpty()
        verifyCode =
          listOf("vc", "verifyCode", "verificationCode", "sc", "code", "pwd", "password", "key")
            .firstNotNullOfOrNull { key -> obj.optString(key).trim().takeIf(String::isNotBlank) }
            .orEmpty()
        val rawBrand =
          listOf("brand", "vendor", "model", "type")
            .firstNotNullOfOrNull { key -> obj.optString(key).trim().takeIf(String::isNotBlank) }
            .orEmpty()
        if (rawBrand.isNotBlank()) brand = CctvBrand.fromNameOrHint(rawBrand)
        val rawMac = obj.optString("mac").trim()
        if (rawMac.isNotBlank()) mac = rawMac.uppercase(Locale.US)
      }
    }

    // Case 2: Multi-line or semicolon/pipe/comma key-value sticker (Hikvision, CP Plus, Dahua)
    if (serial.isBlank()) {
      val kvTokens = clean.split(Regex("[\\r\\n;|,&]+"))
      for (token in kvTokens) {
        val sepIdx = token.indexOfFirst { it == ':' || it == '=' }
        if (sepIdx <= 0) continue
        val key = token.substring(0, sepIdx).trim().lowercase(Locale.US)
        val value = token.substring(sepIdx + 1).trim()
        if (value.isBlank()) continue
        when {
          key in setOf("sn", "serial", "s/n", "serialno", "serial_no", "uid", "id", "did") ->
            serial = value
          key in setOf("vc", "verify", "verifycode", "verification", "sc", "securitycode", "pwd", "pass", "code") ->
            verifyCode = value
          key in setOf("mac", "hw") ->
            mac = value.uppercase(Locale.US)
          key in setOf("brand", "model", "vendor") ->
            brand = CctvBrand.fromNameOrHint(value)
        }
      }
    }

    // Case 3: Common camera brand prefixes / raw token fallback
    if (serial.isBlank()) {
      val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
      serial = parts.firstOrNull { it.length >= 6 && it.any(Char::isDigit) } ?: clean.take(40)
      if (verifyCode.isBlank() && parts.size >= 2) {
        val candidate = parts.firstOrNull { it != serial && it.length in 4..12 && it.all(Char::isLetterOrDigit) }
        if (candidate != null) verifyCode = candidate
      }
    }

    // Infer brand from well-known serial prefixes when still CUSTOM
    if (brand == CctvBrand.CUSTOM) {
      val upper = serial.uppercase(Locale.US)
      brand =
        when {
          upper.startsWith("DS-") || upper.startsWith("HIK") || upper.startsWith("CS-") -> CctvBrand.HIKVISION
          upper.startsWith("CP-") || upper.startsWith("CPP") || upper.startsWith("CPO") -> CctvBrand.CP_PLUS
          upper.startsWith("DH-") || upper.startsWith("IPC") && upper.length >= 12 -> CctvBrand.DAHUA
          upper.startsWith("TAPO") || upper.startsWith("C2") || upper.startsWith("C3") -> CctvBrand.TAPO
          upper.startsWith("MV") || upper.startsWith("V380") -> CctvBrand.V380
          upper.startsWith("QB") || upper.startsWith("QUBO") -> CctvBrand.QUBO
          else -> CctvBrand.CUSTOM
        }
    }

    val namePrefix = if (brand == CctvBrand.CUSTOM) "CCTV Camera" else brand.displayName
    val suffix = serial.takeLast(4).uppercase(Locale.US)
    return ParsedCameraSticker(
      rawPayload = clean,
      brand = brand,
      serialNumber = serial,
      verifyCode = verifyCode,
      macAddress = mac,
      suggestedName = if (suffix.isNotBlank()) "$namePrefix ($suffix)" else namePrefix,
    )
  }
}

data class DiscoveredCctvDevice(
  val id: String,
  val ip: String,
  val name: String,
  val brand: CctvBrand,
  val sourceLabel: String,
  val macAddress: String = "",
  val openPort: Int = 554,
  val suggestedChannels: Int = 1,
  val onvifXAddr: String = "",
)
