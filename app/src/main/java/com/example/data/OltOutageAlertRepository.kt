package com.example.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * Single PON outage entry parsed from `olt_status_v2/OUTAGE_ALERTS` (`outagesJson`).
 * Never stores or exposes OLT/VPS IP addresses.
 */
data class PonOutageEntry(
  val olt: String = "",
  val pon: String = "",
  val message: String = "",
  val affectedCount: Int = 0,
) {
  val displayPonLabel: String
    get() = pon.trim().takeIf { it.isNotBlank() }?.let { raw ->
      if (raw.uppercase(Locale.US).startsWith("PON") || raw.uppercase(Locale.US).startsWith("GPON")) {
        raw
      } else {
        "PON $raw"
      }
    }.orEmpty()
}

data class OltOutageAlertState(
  val hasOutage: Boolean = false,
  val outages: List<PonOutageEntry> = emptyList(),
) {
  /**
   * Returns the matching [PonOutageEntry] if [hasOutage] is true and the customer's linked ONU
   * (`olt` + `pon`) is currently affected. Never leaks IP addresses or triggers false positives
   * across different OLTs.
   */
  fun findAffectedOutage(
    customerOlt: String,
    customerPon: String,
  ): PonOutageEntry? {
    if (!hasOutage || outages.isEmpty()) return null
    val normCustomerPon = normalizePon(customerPon)
    if (normCustomerPon.isBlank()) return null
    val normCustomerOlt = normalizeOlt(customerOlt)

    return outages.firstOrNull { entry ->
      val normEntryPon = normalizePon(entry.pon)
      if (normEntryPon.isBlank() || normEntryPon != normCustomerPon) return@firstOrNull false

      val normEntryOlt = normalizeOlt(entry.olt)
      when {
        normEntryOlt.isBlank() -> true
        normCustomerOlt.isBlank() -> true
        else -> normEntryOlt == normCustomerOlt
      }
    }
  }

  companion object {
    const val COLLECTION_OLT_STATUS_V2 = "olt_status_v2"
    const val DOC_OUTAGE_ALERTS = "OUTAGE_ALERTS"

    fun normalizeOlt(raw: String): String {
      return OpticalPowerReading.stripIpAddresses(raw)
        .trim()
        .uppercase(Locale.US)
        .replace(Regex("[\\s_\\-]+"), "")
    }

    fun normalizePon(raw: String): String {
      return OpticalPowerReading.stripIpAddresses(raw)
        .trim()
        .uppercase(Locale.US)
        .replace(Regex("^(?:GPON|EPON|PON)[\\s:\\-_]*"), "")
        .replace(Regex("\\s+"), "")
    }

    fun fromFirestoreMap(data: Map<String, Any?>?): OltOutageAlertState {
      if (data == null) return OltOutageAlertState()
      val hasOutage =
        when (val raw = data["hasOutage"] ?: data["has_outage"]) {
          is Boolean -> raw
          is String -> raw.equals("true", ignoreCase = true) || raw == "1"
          is Number -> raw.toInt() != 0
          else -> false
        }
      if (!hasOutage) return OltOutageAlertState(hasOutage = false, outages = emptyList())

      val rawOutages = data["outagesJson"] ?: data["outages_json"] ?: data["outages"]
      val parsed =
        when (rawOutages) {
          is String -> parseOutagesJson(rawOutages)
          is List<*> -> rawOutages.mapNotNull { item ->
            (item as? Map<*, *>)?.let { parseEntryMap(it) }
          }
          else -> emptyList()
        }
      return OltOutageAlertState(hasOutage = true, outages = parsed)
    }

    fun parseOutagesJson(rawJson: String): List<PonOutageEntry> {
      val trimmed = rawJson.trim()
      if (trimmed.isBlank()) return emptyList()
      return runCatching {
        val array =
          when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
              val obj = JSONObject(trimmed)
              obj.optJSONArray("outages")
                ?: obj.optJSONArray("alerts")
                ?: obj.optJSONArray("items")
                ?: obj.optJSONArray("data")
                ?: JSONArray().apply {
                  if (obj.has("pon") || obj.has("ponPort") || obj.has("pon_port")) {
                    put(obj)
                  }
                }
            }
            else -> return emptyList()
          }

        buildList {
          for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            parseEntryJson(item)?.let(::add)
          }
        }
      }.getOrDefault(emptyList())
    }

    private fun parseEntryJson(obj: JSONObject): PonOutageEntry? {
      val pon =
        firstNonBlank(
          obj.optString("pon"),
          obj.optString("ponPort"),
          obj.optString("pon_port"),
        )
      if (pon.isBlank()) return null
      val olt =
        firstNonBlank(
          obj.optString("olt"),
          obj.optString("oltName"),
          obj.optString("olt_name"),
        )
      val message =
        firstNonBlank(
          obj.optString("message"),
          obj.optString("note"),
          obj.optString("reason"),
        )
      val count =
        when {
          obj.has("affectedCount") -> obj.optInt("affectedCount", 0)
          obj.has("affected_count") -> obj.optInt("affected_count", 0)
          obj.has("count") -> obj.optInt("count", 0)
          else -> 0
        }
      return PonOutageEntry(
        olt = OpticalPowerReading.stripIpAddresses(olt),
        pon = OpticalPowerReading.stripIpAddresses(pon),
        message = OpticalPowerReading.stripIpAddresses(message),
        affectedCount = count.coerceAtLeast(0),
      )
    }

    private fun parseEntryMap(map: Map<*, *>): PonOutageEntry? {
      val pon =
        firstNonBlank(
          map["pon"]?.toString(),
          map["ponPort"]?.toString(),
          map["pon_port"]?.toString(),
        )
      if (pon.isBlank()) return null
      val olt =
        firstNonBlank(
          map["olt"]?.toString(),
          map["oltName"]?.toString(),
          map["olt_name"]?.toString(),
        )
      val message =
        firstNonBlank(
          map["message"]?.toString(),
          map["note"]?.toString(),
          map["reason"]?.toString(),
        )
      val count =
        ((map["affectedCount"] ?: map["affected_count"] ?: map["count"]) as? Number)?.toInt() ?: 0
      return PonOutageEntry(
        olt = OpticalPowerReading.stripIpAddresses(olt),
        pon = OpticalPowerReading.stripIpAddresses(pon),
        message = OpticalPowerReading.stripIpAddresses(message),
        affectedCount = count.coerceAtLeast(0),
      )
    }

    private fun firstNonBlank(vararg values: String?): String {
      return values.firstOrNull { !it.isNullOrBlank() && it != "null" }?.trim().orEmpty()
    }
  }
}

/**
 * Listens in real time to `olt_status_v2/OUTAGE_ALERTS` for aggregate PON outage state.
 * Matches client-side strictly against the logged-in customer's own linked ONU (`olt` + `pon`).
 */
class OltOutageAlertRepository(
  private val firestore: FirebaseFirestore?,
) {
  fun observeOutageAlerts(): Flow<OltOutageAlertState> =
    callbackFlow {
      val db = firestore
      if (db == null) {
        trySend(OltOutageAlertState())
        awaitClose {}
        return@callbackFlow
      }

      val docRef =
        db.collection(OltOutageAlertState.COLLECTION_OLT_STATUS_V2)
          .document(OltOutageAlertState.DOC_OUTAGE_ALERTS)

      val registration =
        docRef.addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(
              error,
              OperationType.GET,
              "${OltOutageAlertState.COLLECTION_OLT_STATUS_V2}/${OltOutageAlertState.DOC_OUTAGE_ALERTS}",
            )
            return@addSnapshotListener
          }
          trySend(OltOutageAlertState.fromFirestoreMap(snapshot?.data))
        }

      awaitClose { registration.remove() }
    }
}
