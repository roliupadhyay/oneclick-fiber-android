package com.example.cctv

import android.content.Context
import android.net.wifi.WifiManager
import com.example.data.CctvCamera
import com.example.data.ConnectedWifiDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Locale
import java.util.UUID

object CctvLanDiscoveryHelper {

  private val CAMERA_HOST_KEYWORDS =
    listOf("cam", "ipc", "dvr", "nvr", "tapo", "hik", "dahua", "cpplus", "cp-", "v380", "qubo", "ezviz", "imou")

  private val DVR_HOST_KEYWORDS = listOf("dvr", "nvr", "xvr", "recorder")

  fun discoverFromGenieAcsHosts(
    connectedDevices: List<ConnectedWifiDevice>,
  ): List<DiscoveredCctvDevice> {
    return connectedDevices
      .mapNotNull { host ->
        val ip = host.ip.trim()
        if (!CctvCamera.isPrivateIpv4(ip)) return@mapNotNull null
        val lowerName = host.displayName.lowercase(Locale.US)
        val isLikelyCam = CAMERA_HOST_KEYWORDS.any { lowerName.contains(it) }
        val isLikelyDvr = DVR_HOST_KEYWORDS.any { lowerName.contains(it) }
        val brand = CctvBrand.fromNameOrHint(host.displayName)
        DiscoveredCctvDevice(
          id = "genie_$ip",
          ip = ip,
          name = host.displayName,
          brand = brand,
          sourceLabel = if (isLikelyCam) "Router Host (Camera)" else "OneClick Router Host",
          macAddress = host.displayMac,
          openPort = 554,
          suggestedChannels = if (isLikelyDvr) 4 else 1,
        )
      }
      .sortedByDescending {
        val lower = it.name.lowercase(Locale.US)
        if (CAMERA_HOST_KEYWORDS.any { kw -> lower.contains(kw) }) 1 else 0
      }
  }

  suspend fun discoverOnLan(
    context: Context,
    genieAcsHosts: List<ConnectedWifiDevice> = emptyList(),
  ): List<DiscoveredCctvDevice> = withContext(Dispatchers.IO) {
    val found = linkedMapOf<String, DiscoveredCctvDevice>()

    // 1) Seed from OneClick router GENIEACS_DEVICES connected hosts
    discoverFromGenieAcsHosts(genieAcsHosts).forEach { device ->
      found[device.ip] = device
    }

    // 2) Run ONVIF WS-Discovery multicast probe (239.255.255.250:3702)
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    val lock =
      runCatching {
        wm?.createMulticastLock("oneclick_onvif_probe")?.apply {
          setReferenceCounted(false)
          acquire()
        }
      }.getOrNull()

    try {
      probeOnvifWsDiscovery().forEach { device ->
        val existing = found[device.ip]
        found[device.ip] =
          if (existing != null) {
            device.copy(macAddress = existing.macAddress.ifBlank { device.macAddress })
          } else {
            device
          }
      }
    } finally {
      runCatching { if (lock?.isHeld == true) lock.release() }
    }

    // 3) Fast TCP port probe on local /24 subnet for RTSP (554), Hikvision (8000), Dahua/CP Plus (37777)
    val localPrefix = resolveLocalSubnetPrefix()
    if (localPrefix != null) {
      val probed =
        coroutineScope {
          // Prioritize common static DVR/camera ranges plus full /24 scan with tight socket timeout
          val targets = (1..254).map { "$localPrefix.$it" }
          targets.chunked(32).flatMap { batch ->
            batch
              .map { ip ->
                async {
                  probeHostPorts(ip)
                }
              }
              .awaitAll()
              .filterNotNull()
          }
        }
      for (item in probed) {
        val existing = found[item.ip]
        if (existing == null) {
          found[item.ip] = item
        } else {
          found[item.ip] =
            existing.copy(
              openPort = item.openPort,
              brand = if (existing.brand == CctvBrand.CUSTOM) item.brand else existing.brand,
              sourceLabel = "ONVIF / RTSP Ready (${item.openPort})",
              suggestedChannels = maxOf(existing.suggestedChannels, item.suggestedChannels),
            )
        }
      }
    }

    found.values.sortedWith(
      compareByDescending<DiscoveredCctvDevice> {
        it.sourceLabel.contains("ONVIF", ignoreCase = true) ||
          it.sourceLabel.contains("RTSP", ignoreCase = true) ||
          it.sourceLabel.contains("Camera", ignoreCase = true)
      }.thenBy { it.ip }
    )
  }

  private fun probeOnvifWsDiscovery(): List<DiscoveredCctvDevice> {
    val results = mutableListOf<DiscoveredCctvDevice>()
    val msgId = UUID.randomUUID().toString()
    val probeXml =
      """<?xml version="1.0" encoding="UTF-8"?>
      <e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
        xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
        xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
        xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
        <e:Header>
          <w:MessageID>uuid:$msgId</w:MessageID>
          <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
          <w:Action a:mustUnderstand="true" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
        </e:Header>
        <e:Body>
          <d:Probe><d:Types>dn:NetworkVideoTransmitter</d:Types></d:Probe>
        </e:Body>
      </e:Envelope>""".trimIndent()

    var socket: DatagramSocket? = null
    try {
      socket = DatagramSocket().apply { soTimeout = 600 }
      val bytes = probeXml.toByteArray(Charsets.UTF_8)
      val multicastAddr = InetAddress.getByName("239.255.255.250")
      socket.send(DatagramPacket(bytes, bytes.size, multicastAddr, 3702))

      val deadline = System.currentTimeMillis() + 1_600L
      val buf = ByteArray(8192)
      while (System.currentTimeMillis() < deadline) {
        val pkt = DatagramPacket(buf, buf.size)
        val received = runCatching { socket.receive(pkt); true }.getOrDefault(false)
        if (!received) break
        val ip = pkt.address?.hostAddress?.trim().orEmpty()
        if (!CctvCamera.isPrivateIpv4(ip)) continue
        val xml = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
        val xAddr = Regex("<[^>]*XAddrs[^>]*>([^<]+)</").find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val scopes = Regex("<[^>]*Scopes[^>]*>([^<]+)</").find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val brand = CctvBrand.fromNameOrHint("$scopes $xAddr")
        val isDvr = DVR_HOST_KEYWORDS.any { scopes.lowercase(Locale.US).contains(it) }
        results.add(
          DiscoveredCctvDevice(
            id = "onvif_$ip",
            ip = ip,
            name = if (brand != CctvBrand.CUSTOM) "${brand.displayName} ($ip)" else "ONVIF Camera ($ip)",
            brand = brand,
            sourceLabel = "ONVIF WS-Discovery",
            openPort = 554,
            suggestedChannels = if (isDvr) 4 else 1,
            onvifXAddr = xAddr.substringBefore(" "),
          )
        )
      }
    } catch (_: Exception) {
      // Multicast unavailable on this network; subnet TCP probe handles fallback
    } finally {
      runCatching { socket?.close() }
    }
    return results.distinctBy { it.ip }
  }

  private fun probeHostPorts(ip: String): DiscoveredCctvDevice? {
    val rtspOpen = isTcpPortOpen(ip, 554, 180)
    if (!rtspOpen) return null
    val isHik = isTcpPortOpen(ip, 8000, 120)
    val isDahuaOrCp = isTcpPortOpen(ip, 37777, 120)
    val brand =
      when {
        isHik -> CctvBrand.HIKVISION
        isDahuaOrCp -> CctvBrand.CP_PLUS
        else -> CctvBrand.CUSTOM
      }
    val suggestedChannels = if (isHik || isDahuaOrCp) 4 else 1
    return DiscoveredCctvDevice(
      id = "lan_$ip",
      ip = ip,
      name =
        when {
          isHik -> "Hikvision Camera/DVR ($ip)"
          isDahuaOrCp -> "CP Plus / Dahua DVR ($ip)"
          else -> "IP Camera ($ip)"
        },
      brand = brand,
      sourceLabel = "RTSP Port 554 Open",
      openPort = 554,
      suggestedChannels = suggestedChannels,
    )
  }

  private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
    return runCatching {
      Socket().use { socket ->
        socket.connect(InetSocketAddress(ip, port), timeoutMs)
        true
      }
    }.getOrDefault(false)
  }

  private fun resolveLocalSubnetPrefix(): String? {
    return runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
      for (ni in interfaces) {
        if (!ni.isUp || ni.isLoopback) continue
        val name = ni.name.lowercase(Locale.US)
        if (!name.contains("wlan") && !name.contains("eth") && !name.contains("wifi")) continue
        for (addr in ni.inetAddresses) {
          if (addr is Inet4Address && !addr.isLoopbackAddress) {
            val ip = addr.hostAddress ?: continue
            if (CctvCamera.isPrivateIpv4(ip)) {
              return ip.substringBeforeLast(".")
            }
          }
        }
      }
      null
    }.getOrNull()
  }
}
