package com.example.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date
import java.util.Locale

data class ConnectedWifiDevice(
  val name: String = "Connected Device",
  val ip: String = "",
  val mac: String = "",
  val interfaceType: String = "",
  val active: Boolean = true,
) {
  val displayName: String
    get() = name.trim().ifBlank { "Connected Device" }

  val displayIp: String
    get() = ip.trim().ifBlank { "--" }

  val displayMac: String
    get() = mac.trim().uppercase(Locale.US).ifBlank { "--" }
}

data class GenieAcsDeviceRecord(
  val deviceId: String = "",
  val ontSerial: String = "",
  val onuMac: String = "",
  val wifiSsid: String = "",
  val connectedDevices: List<ConnectedWifiDevice> = emptyList(),
  val reportedDeviceCount: Int = 0,
  val updatedAt: Date? = null,
) {
  val totalDeviceCount: Int
    get() = maxOf(connectedDevices.size, reportedDeviceCount)

  fun matchesCustomer(ontSerial: String, onuMac: String): Boolean {
    val serialTargets = normalizeIdentityTokens(ontSerial)
    val macTargets = normalizeMacTokens(onuMac)
    if (serialTargets.isEmpty() && macTargets.isEmpty()) return false

    val recordSerialTokens = normalizeIdentityTokens(this.ontSerial, this.deviceId)
    if (serialTargets.isNotEmpty() && recordSerialTokens.isNotEmpty()) {
      for (target in serialTargets) {
        if (target.length < 4) continue
        if (recordSerialTokens.any { rec ->
            rec == target ||
              (target.length >= 6 && rec.length > target.length && rec.endsWith(target))
          }
        ) {
          return true
        }
      }
    }

    val recordMacTokens = normalizeMacTokens(this.onuMac, this.deviceId)
    if (macTargets.isNotEmpty() && recordMacTokens.isNotEmpty()) {
      if (macTargets.any { it in recordMacTokens }) return true
    }

    return false
  }

  companion object {
    private fun normalizeIdentityTokens(vararg rawValues: String): Set<String> {
      val tokens = linkedSetOf<String>()
      for (raw in rawValues) {
        val trimmed = raw.trim().uppercase(Locale.US)
        if (trimmed.isBlank()) continue
        tokens.add(trimmed)
        val stripped = trimmed.replace(Regex("[^A-Z0-9]"), "")
        if (stripped.isNotBlank()) tokens.add(stripped)
        if (trimmed.contains("-")) {
          val tail = trimmed.substringAfterLast("-").trim()
          if (tail.length >= 6) tokens.add(tail)
        }
      }
      return tokens
    }

    private fun normalizeMacTokens(vararg rawValues: String): Set<String> {
      val tokens = linkedSetOf<String>()
      for (raw in rawValues) {
        OpticalPowerReading.normalizeMacVariants(raw).forEach { variant ->
          tokens.add(variant.uppercase(Locale.US))
          val stripped = variant.filter { it.isLetterOrDigit() }.uppercase(Locale.US)
          if (stripped.length >= 6) tokens.add(stripped)
        }
      }
      return tokens
    }
  }
}

data class GenieAcsDevicesState(
  val devices: List<GenieAcsDeviceRecord> = emptyList(),
  val docUpdatedAt: Date? = null,
) {
  fun findMatchedDevice(
    ontSerial: String,
    onuMac: String,
  ): GenieAcsDeviceRecord? {
    if (devices.isEmpty()) return null
    return devices.firstOrNull { it.matchesCustomer(ontSerial = ontSerial, onuMac = onuMac) }
  }

  companion object {
    const val COLLECTION_OLT_STATUS_V2 = "olt_status_v2"
    const val DOC_GENIEACS_DEVICES = "GENIEACS_DEVICES"

    fun fromFirestoreMap(data: Map<String, Any?>?): GenieAcsDevicesState {
      if (data == null) return GenieAcsDevicesState()
      val docUpdatedAt =
        OpticalPowerReading.parseDate(
          data["updatedAt"] ?: data["updated_at"] ?: data["syncedAt"] ?: data["synced_at"]
        )
      val rawDevices =
        data["devicesJson"]
          ?: data["devices_json"]
          ?: data["devices"]

      val parsedDevices =
        when (rawDevices) {
          is String -> parseDevicesJson(rawDevices, fallbackUpdatedAt = docUpdatedAt)
          is List<*> ->
            rawDevices.mapNotNull { item ->
              (item as? Map<*, *>)?.let { parseDeviceMap(it, fallbackUpdatedAt = docUpdatedAt) }
            }
          is Map<*, *> ->
            rawDevices.entries.mapNotNull { (key, value) ->
              (value as? Map<*, *>)?.let {
                parseDeviceMap(
                  map = it,
                  fallbackId = key?.toString().orEmpty(),
                  fallbackUpdatedAt = docUpdatedAt,
                )
              }
            }
          else -> emptyList()
        }

      return GenieAcsDevicesState(
        devices = parsedDevices,
        docUpdatedAt = docUpdatedAt,
      )
    }

    fun parseDevicesJson(
      rawJson: String,
      fallbackUpdatedAt: Date? = null,
    ): List<GenieAcsDeviceRecord> {
      val trimmed = rawJson.trim()
      if (trimmed.isBlank()) return emptyList()
      return runCatching {
        when {
          trimmed.startsWith("[") -> {
            val array = JSONArray(trimmed)
            buildList {
              for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                parseDeviceJson(obj, fallbackUpdatedAt = fallbackUpdatedAt)?.let(::add)
              }
            }
          }
          trimmed.startsWith("{") -> {
            val root = JSONObject(trimmed)
            val embeddedArray =
              root.optJSONArray("devices")
                ?: root.optJSONArray("items")
                ?: root.optJSONArray("data")
            if (embeddedArray != null) {
              buildList {
                for (i in 0 until embeddedArray.length()) {
                  val obj = embeddedArray.optJSONObject(i) ?: continue
                  parseDeviceJson(obj, fallbackUpdatedAt = fallbackUpdatedAt)?.let(::add)
                }
              }
            } else if (
              root.has("ontSerial") ||
                root.has("serial") ||
                root.has("sn") ||
                root.has("connectedDevices")
            ) {
              listOfNotNull(parseDeviceJson(root, fallbackUpdatedAt = fallbackUpdatedAt))
            } else {
              // Keyed object map: { "SERIAL123": { ... }, ... }
              val keys = root.keys()
              buildList {
                while (keys.hasNext()) {
                  val key = keys.next()
                  val obj = root.optJSONObject(key) ?: continue
                  parseDeviceJson(
                    obj = obj,
                    fallbackId = key,
                    fallbackUpdatedAt = fallbackUpdatedAt,
                  )?.let(::add)
                }
              }
            }
          }
          else -> emptyList()
        }
      }.getOrDefault(emptyList())
    }

    private fun parseDeviceJson(
      obj: JSONObject,
      fallbackId: String = "",
      fallbackUpdatedAt: Date? = null,
    ): GenieAcsDeviceRecord? {
      val deviceId =
        firstNonBlank(
          obj.optString("deviceId"),
          obj.optString("_id"),
          obj.optString("id"),
          fallbackId,
        )
      val ontSerial =
        firstNonBlank(
          obj.optString("ontSerial"),
          obj.optString("ont_serial"),
          obj.optString("serial"),
          obj.optString("serialNumber"),
          obj.optString("serial_number"),
          obj.optString("sn"),
        )
      val onuMac =
        firstNonBlank(
          obj.optString("mac"),
          obj.optString("onuMac"),
          obj.optString("onu_mac"),
          obj.optString("macAddress"),
          obj.optString("mac_address"),
        )
      if (deviceId.isBlank() && ontSerial.isBlank() && onuMac.isBlank()) return null

      val wifiSsid =
        firstNonBlank(
          obj.optString("wifiSsid"),
          obj.optString("wifi_ssid"),
          obj.optString("ssid"),
        )

      val devicesArray =
        obj.optJSONArray("connectedDevices")
          ?: obj.optJSONArray("connected_devices")
          ?: obj.optJSONArray("hosts")
          ?: obj.optJSONArray("clients")
          ?: JSONArray()

      val connected =
        buildList {
          for (i in 0 until devicesArray.length()) {
            val host = devicesArray.optJSONObject(i) ?: continue
            parseConnectedHostJson(host)?.let(::add)
          }
        }

      val reportedCount =
        listOf("deviceCount", "connectedCount", "connected_count", "totalDevices")
          .firstNotNullOfOrNull { key ->
            if (obj.has(key) && !obj.isNull(key)) obj.optInt(key, -1).takeIf { it >= 0 } else null
          } ?: connected.size

      val updatedAt =
        OpticalPowerReading.parseDate(
          obj.opt("updatedAt")
            ?: obj.opt("updated_at")
            ?: obj.opt("lastInform")
            ?: obj.opt("last_inform")
            ?: obj.opt("syncedAt"),
        ) ?: fallbackUpdatedAt

      return GenieAcsDeviceRecord(
        deviceId = OpticalPowerReading.stripIpAddresses(deviceId),
        ontSerial = OpticalPowerReading.stripIpAddresses(ontSerial),
        onuMac = OpticalPowerReading.stripIpAddresses(onuMac),
        wifiSsid = OpticalPowerReading.stripIpAddresses(wifiSsid),
        connectedDevices = connected,
        reportedDeviceCount = reportedCount,
        updatedAt = updatedAt,
      )
    }

    private fun parseConnectedHostJson(obj: JSONObject): ConnectedWifiDevice? {
      val name =
        firstNonBlank(
          obj.optString("name"),
          obj.optString("hostName"),
          obj.optString("hostname"),
          obj.optString("host_name"),
          obj.optString("deviceName"),
          obj.optString("alias"),
        ).ifBlank { "Connected Device" }
      val ip =
        firstNonBlank(
          obj.optString("ip"),
          obj.optString("ipAddress"),
          obj.optString("ip_address"),
          obj.optString("lanIp"),
        )
      val mac =
        firstNonBlank(
          obj.optString("mac"),
          obj.optString("macAddress"),
          obj.optString("mac_address"),
          obj.optString("physAddress"),
        )
      if (name == "Connected Device" && ip.isBlank() && mac.isBlank()) return null
      val interfaceType =
        firstNonBlank(
          obj.optString("interfaceType"),
          obj.optString("interface_type"),
          obj.optString("band"),
          obj.optString("type"),
        )
      val active =
        if (obj.has("active") && !obj.isNull("active")) obj.optBoolean("active", true) else true
      return ConnectedWifiDevice(
        name = name,
        ip = ip,
        mac = mac,
        interfaceType = interfaceType,
        active = active,
      )
    }

    private fun parseDeviceMap(
      map: Map<*, *>,
      fallbackId: String = "",
      fallbackUpdatedAt: Date? = null,
    ): GenieAcsDeviceRecord? {
      val deviceId =
        firstNonBlank(
          map["deviceId"]?.toString(),
          map["_id"]?.toString(),
          map["id"]?.toString(),
          fallbackId,
        )
      val ontSerial =
        firstNonBlank(
          map["ontSerial"]?.toString(),
          map["ont_serial"]?.toString(),
          map["serial"]?.toString(),
          map["serialNumber"]?.toString(),
          map["serial_number"]?.toString(),
          map["sn"]?.toString(),
        )
      val onuMac =
        firstNonBlank(
          map["mac"]?.toString(),
          map["onuMac"]?.toString(),
          map["onu_mac"]?.toString(),
          map["macAddress"]?.toString(),
          map["mac_address"]?.toString(),
        )
      if (deviceId.isBlank() && ontSerial.isBlank() && onuMac.isBlank()) return null

      val wifiSsid =
        firstNonBlank(
          map["wifiSsid"]?.toString(),
          map["wifi_ssid"]?.toString(),
          map["ssid"]?.toString(),
        )
      val rawHosts =
        (map["connectedDevices"] ?: map["connected_devices"] ?: map["hosts"] ?: map["clients"]) as? List<*>
          ?: emptyList<Any?>()
      val connected =
        rawHosts.mapNotNull { item ->
          (item as? Map<*, *>)?.let { parseConnectedHostMap(it) }
        }
      val reportedCount =
        ((map["deviceCount"] ?: map["connectedCount"] ?: map["connected_count"]) as? Number)?.toInt()
          ?: connected.size
      val updatedAt =
        OpticalPowerReading.parseDate(
          map["updatedAt"] ?: map["updated_at"] ?: map["lastInform"] ?: map["syncedAt"]
        ) ?: fallbackUpdatedAt

      return GenieAcsDeviceRecord(
        deviceId = OpticalPowerReading.stripIpAddresses(deviceId),
        ontSerial = OpticalPowerReading.stripIpAddresses(ontSerial),
        onuMac = OpticalPowerReading.stripIpAddresses(onuMac),
        wifiSsid = OpticalPowerReading.stripIpAddresses(wifiSsid),
        connectedDevices = connected,
        reportedDeviceCount = reportedCount,
        updatedAt = updatedAt,
      )
    }

    private fun parseConnectedHostMap(map: Map<*, *>): ConnectedWifiDevice? {
      val name =
        firstNonBlank(
          map["name"]?.toString(),
          map["hostName"]?.toString(),
          map["hostname"]?.toString(),
          map["host_name"]?.toString(),
          map["deviceName"]?.toString(),
          map["alias"]?.toString(),
        ).ifBlank { "Connected Device" }
      val ip =
        firstNonBlank(
          map["ip"]?.toString(),
          map["ipAddress"]?.toString(),
          map["ip_address"]?.toString(),
          map["lanIp"]?.toString(),
        )
      val mac =
        firstNonBlank(
          map["mac"]?.toString(),
          map["macAddress"]?.toString(),
          map["mac_address"]?.toString(),
          map["physAddress"]?.toString(),
        )
      if (name == "Connected Device" && ip.isBlank() && mac.isBlank()) return null
      val interfaceType =
        firstNonBlank(
          map["interfaceType"]?.toString(),
          map["interface_type"]?.toString(),
          map["band"]?.toString(),
          map["type"]?.toString(),
        )
      val active = (map["active"] as? Boolean) ?: true
      return ConnectedWifiDevice(
        name = name,
        ip = ip,
        mac = mac,
        interfaceType = interfaceType,
        active = active,
      )
    }

    private fun firstNonBlank(vararg values: String?): String {
      return values.firstOrNull { !it.isNullOrBlank() && it != "null" }?.trim().orEmpty()
    }
  }
}

/**
 * Listens in real time to `olt_status_v2/GENIEACS_DEVICES` (`devicesJson`)
 * and resolves connected Wi-Fi devices strictly matching the logged-in customer's
 * linked `ontSerial` / `mac`. Never exposes any OLT or VPS IP address.
 */
class GenieAcsDevicesRepository(
  private val firestore: FirebaseFirestore?,
) {
  fun observeDevices(): Flow<GenieAcsDevicesState> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(GenieAcsDevicesState())
        awaitClose {}
        return@callbackFlow
      }

      val docRef =
        db.collection(GenieAcsDevicesState.COLLECTION_OLT_STATUS_V2)
          .document(GenieAcsDevicesState.DOC_GENIEACS_DEVICES)

      val registration =
        docRef.addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(
              error,
              OperationType.GET,
              "${GenieAcsDevicesState.COLLECTION_OLT_STATUS_V2}/${GenieAcsDevicesState.DOC_GENIEACS_DEVICES}",
            )
            return@addSnapshotListener
          }
          trySend(GenieAcsDevicesState.fromFirestoreMap(snapshot?.data))
        }

      awaitClose { registration.remove() }
    }
}
