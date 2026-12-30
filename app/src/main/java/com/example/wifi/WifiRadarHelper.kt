package com.example.wifi

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class WifiSignalTier {
  EXCELLENT,
  MODERATE,
  WEAK,
  DISCONNECTED,
}

enum class WifiScanRoom(val displayName: String) {
  LIVING_ROOM("Living Room"),
  MASTER_BEDROOM("Master Bedroom"),
  BEDROOM_2("Bedroom 2"),
  KITCHEN("Kitchen"),
  BALCONY("Balcony"),
}

enum class RoomSignalStatus(val label: String) {
  STRONG("Strong"),
  FAIR("Fair"),
  WEAK_DEAD_ZONE("Dead-Zone"),
}

data class RoomWifiScanResult(
  val room: WifiScanRoom,
  val rssiDbm: Int,
  val signalPercent: Int,
  val linkSpeedMbps: Int,
  val bandLabel: String,
  val frequencyMhz: Int,
  val scannedAtMillis: Long = System.currentTimeMillis(),
) {
  val isWeakOrDeadZone: Boolean
    get() = isDeadZoneSignal(rssiDbm = rssiDbm, signalPercent = signalPercent)

  val status: RoomSignalStatus
    get() =
      when {
        isWeakOrDeadZone -> RoomSignalStatus.WEAK_DEAD_ZONE
        rssiDbm >= -58 && signalPercent >= 75 -> RoomSignalStatus.STRONG
        else -> RoomSignalStatus.FAIR
      }

  val shortBand: String
    get() =
      when {
        frequencyMhz >= 5925 -> "6 GHz"
        frequencyMhz in 4900..5924 -> "5 GHz"
        frequencyMhz in 2400..2500 -> "2.4 GHz"
        bandLabel.contains("5 GHz") -> "5 GHz"
        bandLabel.contains("2.4 GHz") -> "2.4 GHz"
        else -> bandLabel
      }

  val reportDetailText: String
    get() = "${room.displayName} ($rssiDbm dBm, $signalPercent%, $shortBand)"

  companion object {
    const val WEAK_RSSI_THRESHOLD_DBM = -72
    const val WEAK_PERCENT_THRESHOLD = 50

    fun isDeadZoneSignal(rssiDbm: Int, signalPercent: Int): Boolean {
      return rssiDbm < WEAK_RSSI_THRESHOLD_DBM || signalPercent < WEAK_PERCENT_THRESHOLD
    }
  }
}

data class WifiSignalReading(
  val isWifiEnabled: Boolean = false,
  val isConnected: Boolean = false,
  val ssid: String? = null,
  val hasLocationPermission: Boolean = false,
  val needsLocationPermissionForSsid: Boolean = false,
  val isLocationServiceDisabled: Boolean = false,
  val frequencyMhz: Int = 0,
  val bandLabel: String = "Unavailable",
  val linkSpeedMbps: Int = 0,
  val rssiDbm: Int = -100,
  val signalPercent: Int = 0,
  val qualityTier: WifiSignalTier = WifiSignalTier.DISCONNECTED,
  val adviceText: String = "Turn on Wi-Fi and connect to your OneClick Fiber router for live readings.",
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  val shortBandLabel: String
    get() =
      when {
        !isConnected -> "Offline"
        frequencyMhz >= 5925 -> "6 GHz"
        frequencyMhz in 4900..5924 -> "5 GHz"
        frequencyMhz in 2400..2500 -> "2.4 GHz"
        else -> "Detecting"
      }
}

object WifiRadarHelper {
  private const val TAG = "WifiRadarHelper"

  fun hasLocationPermission(context: Context): Boolean {
    return runCatching {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)
  }

  fun isLocationServiceEnabled(context: Context): Boolean {
    return runCatching {
      val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        lm.isLocationEnabled
      } else {
        @Suppress("DEPRECATION")
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
          lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
      }
    }.getOrDefault(true)
  }

  fun calculateSignalPercent(rssiDbm: Int): Int {
    if (rssiDbm <= -100) return 0
    if (rssiDbm >= -30) return 100
    // Standard Wi-Fi RSSI percentage curve (-50 dBm = 100%, -55 dBm = 90%, -70 dBm = 60%)
    return (2 * (rssiDbm + 100)).coerceIn(0, 100)
  }

  fun classifySignalTier(rssiDbm: Int, isConnected: Boolean): WifiSignalTier {
    if (!isConnected || rssiDbm <= -120) return WifiSignalTier.DISCONNECTED
    return when {
      rssiDbm >= -55 -> WifiSignalTier.EXCELLENT
      rssiDbm >= -70 -> WifiSignalTier.MODERATE
      else -> WifiSignalTier.WEAK
    }
  }

  fun buildAdviceForTier(tier: WifiSignalTier, isWifiEnabled: Boolean): String {
    return when (tier) {
      WifiSignalTier.EXCELLENT ->
        "🟢 Excellent Signal (-30 to -55 dBm) — Best for 4K & Gaming"
      WifiSignalTier.MODERATE ->
        "🟡 Moderate (-56 to -70 dBm)"
      WifiSignalTier.WEAK ->
        "🔴 Weak (-71 dBm & below) — Move closer to router or switch to 2.4 GHz"
      WifiSignalTier.DISCONNECTED ->
        if (isWifiEnabled) {
          "Connect to your OneClick Fiber Wi-Fi network to measure live room signal strength."
        } else {
          "Wi-Fi is currently turned off. Enable Wi-Fi to scan your OneClick Fiber router signal."
        }
    }
  }

  fun classifyFrequencyBand(frequencyMhz: Int): String {
    return when {
      frequencyMhz >= 5925 -> "6 GHz Wi-Fi 6E"
      frequencyMhz in 4900..5924 -> "5 GHz Ultra-Fast"
      frequencyMhz in 2400..2500 -> "2.4 GHz Long-Range"
      else -> "Detecting Band"
    }
  }

  internal fun cleanSsid(rawSsid: String?): String? {
    val trimmed = rawSsid?.trim()?.removePrefix("\"")?.removeSuffix("\"")?.trim().orEmpty()
    if (trimmed.isBlank()) return null
    if (trimmed.equals("<unknown ssid>", ignoreCase = true)) return null
    if (trimmed.equals("0x", ignoreCase = true)) return null
    return trimmed
  }

  @Suppress("DEPRECATION")
  fun readCurrentWifiState(
    context: Context,
    callbackWifiInfo: WifiInfo? = null,
  ): WifiSignalReading {
    val appContext = context.applicationContext ?: context
    val connectivityManager =
      appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val wifiManager =
      appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    val isWifiEnabled = runCatching { wifiManager?.isWifiEnabled ?: false }.getOrDefault(false)
    val hasLocPerm = hasLocationPermission(appContext)
    val locEnabled = isLocationServiceEnabled(appContext)

    var hasWifiTransport = false
    var capabilitiesWifiInfo: WifiInfo? = callbackWifiInfo

    runCatching {
      val activeNetwork = connectivityManager?.activeNetwork
      val caps = activeNetwork?.let { connectivityManager.getNetworkCapabilities(it) }
      if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
        hasWifiTransport = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          val info = caps.transportInfo as? WifiInfo
          if (info != null) {
            capabilitiesWifiInfo = info
          }
        }
      } else if (connectivityManager != null) {
        @Suppress("DEPRECATION")
        val allNetworks = connectivityManager.allNetworks
        for (network in allNetworks) {
          val netCaps = connectivityManager.getNetworkCapabilities(network) ?: continue
          if (netCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            hasWifiTransport = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && capabilitiesWifiInfo == null) {
              capabilitiesWifiInfo = netCaps.transportInfo as? WifiInfo
            }
            break
          }
        }
      }
    }.onFailure { err -> Log.w(TAG, "ConnectivityManager read failed: ${err.message}") }

    val legacyInfo: WifiInfo? =
      if (capabilitiesWifiInfo != null) {
        capabilitiesWifiInfo
      } else {
        runCatching { wifiManager?.connectionInfo }.getOrNull()
      }

    val rssi = legacyInfo?.rssi ?: -127
    val linkSpeed = legacyInfo?.linkSpeed?.coerceAtLeast(0) ?: 0
    val freq = legacyInfo?.frequency?.coerceAtLeast(0) ?: 0
    val rawSsid = legacyInfo?.ssid
    val parsedSsid = cleanSsid(rawSsid)

    val isEffectivelyConnected =
      hasWifiTransport ||
        (isWifiEnabled && rssi > -120 && (linkSpeed > 0 || freq > 0 || parsedSsid != null))

    if (!isEffectivelyConnected) {
      return WifiSignalReading(
        isWifiEnabled = isWifiEnabled,
        isConnected = false,
        ssid = null,
        hasLocationPermission = hasLocPerm,
        needsLocationPermissionForSsid = !hasLocPerm,
        isLocationServiceDisabled = hasLocPerm && !locEnabled,
        frequencyMhz = 0,
        bandLabel = if (isWifiEnabled) "Not Connected" else "Wi-Fi Off",
        linkSpeedMbps = 0,
        rssiDbm = -100,
        signalPercent = 0,
        qualityTier = WifiSignalTier.DISCONNECTED,
        adviceText = buildAdviceForTier(WifiSignalTier.DISCONNECTED, isWifiEnabled),
      )
    }

    val clampedRssi = rssi.takeIf { it > -120 } ?: -85
    val percent = calculateSignalPercent(clampedRssi)
    val tier = classifySignalTier(clampedRssi, isConnected = true)
    val missingSsidDueToPermission = parsedSsid == null && !hasLocPerm
    val missingSsidDueToLocationOff = parsedSsid == null && hasLocPerm && !locEnabled

    return WifiSignalReading(
      isWifiEnabled = isWifiEnabled || hasWifiTransport,
      isConnected = true,
      ssid = parsedSsid,
      hasLocationPermission = hasLocPerm,
      needsLocationPermissionForSsid = missingSsidDueToPermission,
      isLocationServiceDisabled = missingSsidDueToLocationOff,
      frequencyMhz = freq,
      bandLabel = classifyFrequencyBand(freq),
      linkSpeedMbps = linkSpeed,
      rssiDbm = clampedRssi,
      signalPercent = percent,
      qualityTier = tier,
      adviceText = buildAdviceForTier(tier, isWifiEnabled = true),
    )
  }

  fun observeLiveWifiSignal(context: Context): Flow<WifiSignalReading> = callbackFlow {
    val appContext = context.applicationContext ?: context
    val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    var latestCallbackWifiInfo: WifiInfo? = null

    val callback =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        object : ConnectivityManager.NetworkCallback(FLAG_INCLUDE_LOCATION_INFO) {
          override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
              latestCallbackWifiInfo = networkCapabilities.transportInfo as? WifiInfo
              trySend(readCurrentWifiState(appContext, latestCallbackWifiInfo))
            }
          }

          override fun onLost(network: Network) {
            latestCallbackWifiInfo = null
            trySend(readCurrentWifiState(appContext, null))
          }
        }
      } else {
        object : ConnectivityManager.NetworkCallback() {
          override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                latestCallbackWifiInfo = networkCapabilities.transportInfo as? WifiInfo
              }
              trySend(readCurrentWifiState(appContext, latestCallbackWifiInfo))
            }
          }

          override fun onLost(network: Network) {
            latestCallbackWifiInfo = null
            trySend(readCurrentWifiState(appContext, null))
          }
        }
      }

    var registered = false
    runCatching {
      val request =
        NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
      cm?.registerNetworkCallback(request, callback)
      registered = true
    }.onFailure { err ->
      Log.w(TAG, "Unable to register Wi-Fi NetworkCallback: ${err.message}")
    }

    trySend(readCurrentWifiState(appContext, latestCallbackWifiInfo))

    val tickerJob =
      launch {
        while (isActive) {
          delay(1_000L)
          trySend(readCurrentWifiState(appContext, latestCallbackWifiInfo))
        }
      }

    awaitClose {
      tickerJob.cancel()
      if (registered) {
        runCatching { cm?.unregisterNetworkCallback(callback) }
      }
    }
  }
}
