package com.example.wifi

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.URI

/**
 * Supported Indian FTTH Wi-Fi router presets with exact 3-step password guides
 * and default admin login hints.
 */
enum class RouterBrand(
  val displayName: String,
  val shortLabel: String,
  val defaultIp: String,
  val defaultLoginHint: String,
  val steps: List<String>,
) {
  SYROTECH_NETLINK(
    displayName = "Syrotech / Netlink [192.168.1.1]",
    shortLabel = "Syrotech / Netlink",
    defaultIp = "192.168.1.1",
    defaultLoginHint = "Username: admin  •  Password: stdONUi01 / admin (check router sticker)",
    steps =
      listOf(
        "1. Open Network → WLAN (2.4G / 5G) in the top menu.",
        "2. Select Security → change WPA Pre-Shared Key to your new password (8+ chars).",
        "3. Tap Apply Changes / Save — reconnect your phone using the new Wi-Fi password.",
      ),
  ),
  TP_LINK(
    displayName = "TP-Link [192.168.0.1]",
    shortLabel = "TP-Link",
    defaultIp = "192.168.0.1",
    defaultLoginHint = "Username: admin  •  Password: admin (or password you set on first login)",
    steps =
      listOf(
        "1. Go to Wireless → Wireless Security (repeat for both 2.4 GHz & 5 GHz).",
        "2. Edit the Wireless Password / WPA Pre-Shared Key field (8+ chars).",
        "3. Tap Save / Apply — your router will refresh Wi-Fi automatically.",
      ),
  ),
  TENDA(
    displayName = "Tenda [192.168.0.1]",
    shortLabel = "Tenda",
    defaultIp = "192.168.0.1",
    defaultLoginHint = "Usually no username  •  Password: admin (or blank / sticker password)",
    steps =
      listOf(
        "1. Tap Menu → WiFi Settings → WiFi Name & Password.",
        "2. Enter your new WiFi Password (WPA/WPA2 Pre-Shared Key, 8+ chars).",
        "3. Tap OK / Save / Apply and reconnect devices with the new password.",
      ),
  ),
  DLINK_MERCUSYS(
    displayName = "D-Link / Mercusys",
    shortLabel = "D-Link / Mercusys",
    defaultIp = "192.168.0.1",
    defaultLoginHint = "Username: admin  •  Password: blank / admin (check bottom label)",
    steps =
      listOf(
        "1. Navigate to Settings / Advanced → Wireless (2.4 GHz / 5 GHz).",
        "2. Update the Password / WPA Pre-Shared Key field (minimum 8 characters).",
        "3. Tap Save / Apply to restart Wi-Fi and reconnect your phone.",
      ),
  ),
}

data class DetectedGatewayInfo(
  val detectedIp: String?,
  val isOnWifi: Boolean,
)

object RouterGatewayHelper {
  const val FALLBACK_IP_PRIMARY = "192.168.1.1"
  const val FALLBACK_IP_SECONDARY = "192.168.0.1"

  /**
   * Detects the active Wi-Fi router's default IPv4 gateway via ConnectivityManager LinkProperties.
   * Returns null if not connected to Wi-Fi or if no valid RFC1918 IPv4 gateway is found.
   */
  fun detectGateway(context: Context): DetectedGatewayInfo {
    val cm = context.getSystemService(ConnectivityManager::class.java)
      ?: return DetectedGatewayInfo(detectedIp = null, isOnWifi = false)

    val activeNetwork = cm.activeNetwork
      ?: return DetectedGatewayInfo(detectedIp = null, isOnWifi = false)

    val caps = cm.getNetworkCapabilities(activeNetwork)
    val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    if (!onWifi) {
      return DetectedGatewayInfo(detectedIp = null, isOnWifi = false)
    }

    val linkProperties = cm.getLinkProperties(activeNetwork)
      ?: return DetectedGatewayInfo(detectedIp = null, isOnWifi = true)

    val candidateIp =
      linkProperties.routes
        .firstOrNull { route -> route.isDefaultRoute && route.gateway is Inet4Address }
        ?.gateway
        ?.hostAddress
        ?.takeIf { isValidPrivateIpv4Gateway(it) }

    return DetectedGatewayInfo(detectedIp = candidateIp, isOnWifi = true)
  }

  /**
   * Strictly accepts only RFC1918 private LAN IPv4 addresses (10.x.x.x, 172.16-31.x.x, 192.168.x.x).
   * Rejects public IPs, loopback (127.x), link-local metadata (169.254.x), and non-IP strings.
   */
  fun isValidPrivateIpv4Gateway(rawIp: String?): Boolean {
    if (rawIp.isNullOrBlank()) return false
    val trimmed = rawIp.trim()
    val parts = trimmed.split('.')
    if (parts.size != 4) return false

    val octets = IntArray(4)
    for (i in 0 until 4) {
      val part = parts[i]
      if (part.isEmpty() || part.length > 3 || !part.all(Char::isDigit)) return false
      if (part.length > 1 && part.startsWith('0')) return false
      val value = part.toIntOrNull() ?: return false
      if (value !in 0..255) return false
      octets[i] = value
    }

    return when (octets[0]) {
      10 -> octets[3] in 1..254
      172 -> octets[1] in 16..31 && octets[3] in 1..254
      192 -> octets[1] == 168 && octets[3] in 1..254
      else -> false
    }
  }

  fun resolveSafeGatewayIp(preferredIp: String?, fallbackBrand: RouterBrand): String {
    return when {
      isValidPrivateIpv4Gateway(preferredIp) -> preferredIp!!.trim()
      isValidPrivateIpv4Gateway(fallbackBrand.defaultIp) -> fallbackBrand.defaultIp
      else -> FALLBACK_IP_PRIMARY
    }
  }

  fun buildAdminUrl(gatewayIp: String): String {
    val safeIp =
      if (isValidPrivateIpv4Gateway(gatewayIp)) gatewayIp.trim() else FALLBACK_IP_PRIMARY
    return "http://$safeIp/"
  }

  /**
   * Ensures navigation inside the router WebView stays strictly on the allowed RFC1918 host
   * using http or https only (never file://, content://, javascript://, or external public hosts).
   */
  fun isAllowedRouterNavigationUrl(url: String?, expectedGatewayIp: String): Boolean {
    if (url.isNullOrBlank()) return false
    val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    val scheme = parsed.scheme?.lowercase() ?: return false
    if (scheme != "http" && scheme != "https") return false
    val host = parsed.host?.trim() ?: return false
    if (!isValidPrivateIpv4Gateway(host)) return false
    return host.equals(expectedGatewayIp.trim(), ignoreCase = true)
  }

  /**
   * Strictly validates navigation inside the Ookla Speedtest WebView to HTTPS-only Speedtest/Ookla hosts.
   */
  fun isAllowedSpeedtestUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val parsed = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    if (parsed.scheme?.lowercase() != "https") return false
    val host = parsed.host?.lowercase() ?: return false
    return host == "speedtest.net" ||
      host.endsWith(".speedtest.net") ||
      host == "ookla.com" ||
      host.endsWith(".ookla.com") ||
      host == "cdnst.net" ||
      host.endsWith(".cdnst.net")
  }
}
