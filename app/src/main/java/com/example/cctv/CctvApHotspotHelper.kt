package com.example.cctv

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

data class CameraHotspotItem(
  val ssid: String,
  val rssiDbm: Int,
  val guessedBrand: CctvBrand,
)

data class ApSetupResult(
  val connected: Boolean,
  val pushed: Boolean,
  val message: String,
)

object CctvApHotspotHelper {
  val CAMERA_AP_PREFIXES = listOf("tapo_", "cp_", "ipc_", "mv", "qubo_", "cam_")

  fun isCameraHotspotSsid(rawSsid: String): Boolean {
    val lower = rawSsid.trim().lowercase(Locale.US)
    if (lower.isBlank()) return false
    return CAMERA_AP_PREFIXES.any { prefix -> lower.startsWith(prefix) }
  }

  fun guessBrandFromHotspotSsid(rawSsid: String): CctvBrand {
    val lower = rawSsid.trim().lowercase(Locale.US)
    return when {
      lower.startsWith("tapo_") -> CctvBrand.TAPO
      lower.startsWith("cp_") -> CctvBrand.CP_PLUS
      lower.startsWith("mv") -> CctvBrand.V380
      lower.startsWith("qubo_") -> CctvBrand.QUBO
      lower.startsWith("ipc_") -> CctvBrand.DAHUA
      else -> CctvBrand.CUSTOM
    }
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  fun scanNearbyCameraHotspots(context: Context): List<CameraHotspotItem> {
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
      ?: return emptyList()
    runCatching { wm.startScan() }
    val results = runCatching { wm.scanResults.orEmpty() }.getOrDefault(emptyList())
    return results
      .mapNotNull { sr ->
        val ssid = sr.SSID?.trim().orEmpty()
        if (!isCameraHotspotSsid(ssid)) return@mapNotNull null
        CameraHotspotItem(
          ssid = ssid,
          rssiDbm = sr.level,
          guessedBrand = guessBrandFromHotspotSsid(ssid),
        )
      }
      .distinctBy { it.ssid }
      .sortedByDescending { it.rssiDbm }
  }

  suspend fun connectAndPushWifiCredentials(
    context: Context,
    cameraApSsid: String,
    homeSsid: String,
    homePassword: String,
  ): ApSetupResult = withContext(Dispatchers.IO) {
    val cleanAp = cameraApSsid.trim()
    val cleanHomeSsid = homeSsid.trim()
    if (cleanAp.isBlank()) {
      return@withContext ApSetupResult(false, false, "Select or enter the camera hotspot name first.")
    }
    if (cleanHomeSsid.isBlank()) {
      return@withContext ApSetupResult(false, false, "Enter your OneClick Wi-Fi name (SSID).")
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      return@withContext ApSetupResult(
        connected = false,
        pushed = false,
        message = "Connect manually to \"$cleanAp\" in Android Wi-Fi Settings, then retry credential push.",
      )
    }

    val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return@withContext ApSetupResult(false, false, "Network service unavailable.")

    var callbackRef: ConnectivityManager.NetworkCallback? = null
    val network =
      suspendCancellableCoroutine<Network?> { cont ->
        val specifier = WifiNetworkSpecifier.Builder().setSsid(cleanAp).build()
        val request =
          NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(specifier)
            .build()

        val cb =
          object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(net: Network) {
              if (cont.isActive) cont.resume(net)
            }

            override fun onUnavailable() {
              if (cont.isActive) cont.resume(null)
            }
          }
        callbackRef = cb
        cont.invokeOnCancellation {
          runCatching { cm.unregisterNetworkCallback(cb) }
        }
        runCatching {
          cm.requestNetwork(request, cb, 18_000)
        }.onFailure {
          if (cont.isActive) cont.resume(null)
        }
      }

    if (network == null) {
      callbackRef?.let { runCatching { cm.unregisterNetworkCallback(it) } }
      return@withContext ApSetupResult(
        connected = false,
        pushed = false,
        message = "Could not join \"$cleanAp\". Make sure the camera is in reset/AP mode and nearby.",
      )
    }

    try {
      val pushed = pushCredentialsOverApNetwork(network, cleanHomeSsid, homePassword)
      if (pushed) {
        ApSetupResult(
          connected = true,
          pushed = true,
          message = "Sent \"$cleanHomeSsid\" to $cleanAp! Wait 20 seconds for the camera to reboot onto OneClick Wi-Fi.",
        )
      } else {
        ApSetupResult(
          connected = true,
          pushed = false,
          message = "Connected to $cleanAp, but the camera uses a proprietary app endpoint. You can now switch back to home Wi-Fi or try Lens QR / Auto-Scan.",
        )
      }
    } finally {
      callbackRef?.let { runCatching { cm.unregisterNetworkCallback(it) } }
    }
  }

  private fun pushCredentialsOverApNetwork(
    network: Network,
    homeSsid: String,
    homePassword: String,
  ): Boolean {
    val jsonBody =
      JSONObject()
        .put("ssid", homeSsid)
        .put("password", homePassword)
        .put("security", "WPA2")
        .toString()
    val encodedSsid = URLEncoder.encode(homeSsid, "UTF-8")
    val encodedPass = URLEncoder.encode(homePassword, "UTF-8")

    val candidateHosts = listOf("192.168.1.1", "192.168.10.1", "192.168.4.1", "192.168.144.1", "192.168.0.1")
    val candidatePaths =
      listOf(
        "/api/wifi/config",
        "/cgi-bin/wifi_setup.cgi?ssid=$encodedSsid&pwd=$encodedPass",
        "/wifi_setup",
      )

    for (host in candidateHosts) {
      for (path in candidatePaths) {
        val success =
          runCatching {
            val url = URL("http://$host$path")
            val conn = network.openConnection(url) as HttpURLConnection
            conn.connectTimeout = 1_500
            conn.readTimeout = 2_000
            conn.instanceFollowRedirects = false
            if (path.contains("?")) {
              conn.requestMethod = "GET"
            } else {
              conn.requestMethod = "POST"
              conn.doOutput = true
              conn.setRequestProperty("Content-Type", "application/json")
              OutputStreamWriter(conn.outputStream).use { writer ->
                writer.write(jsonBody)
                writer.flush()
              }
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..299
          }.getOrDefault(false)
        if (success) return true
      }
    }
    return false
  }
}
