package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Date

/**
 * Real-time area fiber outage or maintenance broadcast from Firestore `area_outages`.
 * Supports both camelCase and snake_case field names from AdminSync / Operator Portal.
 * Never stores or exposes OLT/VPS IP addresses.
 */
@Keep
data class AreaOutageBroadcast(
  @DocumentId val id: String = "",
  val areaName: String = "",
  val isActive: Boolean = false,
  val issueType: String = DEFAULT_ISSUE_TYPE,
  val etaTime: String = DEFAULT_ETA_TIME,
  val message: String = "",
  val updatedAt: Timestamp? = null,
  val sortMillis: Long = 0L,
) {
  val normalizedAreaName: String
    get() = OpticalPowerReading.stripIpAddresses(areaName).trim().ifBlank { DEFAULT_AREA_NAME }

  val normalizedIssueType: String
    get() = OpticalPowerReading.stripIpAddresses(issueType).trim().ifBlank { DEFAULT_ISSUE_TYPE }

  val normalizedEtaTime: String
    get() = OpticalPowerReading.stripIpAddresses(etaTime).trim().ifBlank { DEFAULT_ETA_TIME }

  val isCriticalFiberCut: Boolean
    get() =
      normalizedIssueType.contains("fiber cut", ignoreCase = true) ||
        normalizedIssueType.contains("cut", ignoreCase = true)

  /**
   * Required customer-facing top alert banner message.
   */
  val displayBannerMessage: String
    get() {
      val area = normalizedAreaName
      val issue = normalizedIssueType
      val eta = normalizedEtaTime
      return "⚠️ Service Alert ($area): $issue — Our engineers are working on it. Expected restoration by $eta. Please avoid raising duplicate tickets."
    }

  /**
   * Optional bilingual Hindi/English note published by AdminSync alongside the banner.
   */
  val displayCustomMessage: String
    get() {
      val cleaned = OpticalPowerReading.stripIpAddresses(message).trim()
      if (cleaned.isBlank()) return ""
      if (cleaned.equals(displayBannerMessage, ignoreCase = true)) return ""
      return cleaned
    }

  val updatedAtMillis: Long
    get() = if (sortMillis > 0L) sortMillis else updatedAt?.toDate()?.time ?: 0L

  companion object {
    const val DEFAULT_AREA_NAME = "All Areas"
    const val DEFAULT_ISSUE_TYPE = "Main Fiber Cut"
    const val DEFAULT_ETA_TIME = "Shortly"

    val PREDEFINED_AREAS: List<String> =
      listOf(
        "All Areas",
        "Vitthalwadi",
        "Ulhasnagar Camp 1",
        "Ulhasnagar Camp 2",
        "Ulhasnagar Camp 3",
        "Ulhasnagar Camp 4",
        "Ulhasnagar Camp 5",
        "Section 17",
        "Kalyan East",
      )

    val ISSUE_TYPES: List<String> =
      listOf(
        "Main Fiber Cut",
        "MSEB Power Outage",
        "OLT Maintenance",
      )

    fun fromFirestoreMap(
      id: String,
      data: Map<String, Any?>?,
    ): AreaOutageBroadcast? {
      if (data == null) return null

      val rawActive = data["isActive"] ?: data["is_active"] ?: data["active"]
      val isActive =
        when (rawActive) {
          is Boolean -> rawActive
          is String -> rawActive.equals("true", ignoreCase = true) || rawActive == "1"
          is Number -> rawActive.toInt() != 0
          else -> false
        }
      if (!isActive) return null

      val areaName =
        firstNonBlank(
          data["areaName"]?.toString(),
          data["area_name"]?.toString(),
          data["area"]?.toString(),
        ).let(OpticalPowerReading::stripIpAddresses)

      val issueType =
        firstNonBlank(
          data["issueType"]?.toString(),
          data["issue_type"]?.toString(),
          data["issue"]?.toString(),
        ).let(OpticalPowerReading::stripIpAddresses)

      val etaTime =
        firstNonBlank(
          data["etaTime"]?.toString(),
          data["eta_time"]?.toString(),
          data["eta"]?.toString(),
        ).let(OpticalPowerReading::stripIpAddresses)

      val message =
        firstNonBlank(
          data["message"]?.toString(),
          data["notice"]?.toString(),
          data["note"]?.toString(),
        ).let(OpticalPowerReading::stripIpAddresses)

      val rawUpdatedAt = data["updatedAt"] ?: data["updated_at"] ?: data["createdAt"] ?: data["created_at"]
      val timestamp: Timestamp? =
        when (rawUpdatedAt) {
          is Timestamp -> rawUpdatedAt
          is Date -> Timestamp(rawUpdatedAt)
          is Number -> {
            val raw = rawUpdatedAt.toLong()
            val millis = if (raw in 1L..9_999_999_999L) raw * 1000L else raw
            if (millis > 0L) Timestamp(Date(millis)) else null
          }
          else -> null
        }

      val sortMillis =
        when (rawUpdatedAt) {
          is Timestamp -> rawUpdatedAt.toDate().time
          is Date -> rawUpdatedAt.time
          is Number -> {
            val raw = rawUpdatedAt.toLong()
            if (raw in 1L..9_999_999_999L) raw * 1000L else raw.coerceAtLeast(0L)
          }
          else -> 0L
        }

      return AreaOutageBroadcast(
        id = id.trim(),
        areaName = areaName.ifBlank { DEFAULT_AREA_NAME },
        isActive = true,
        issueType = issueType.ifBlank { DEFAULT_ISSUE_TYPE },
        etaTime = etaTime.ifBlank { DEFAULT_ETA_TIME },
        message = message,
        updatedAt = timestamp,
        sortMillis = sortMillis,
      )
    }

    private fun firstNonBlank(vararg values: String?): String {
      return values.firstOrNull { !it.isNullOrBlank() && !it.equals("null", ignoreCase = true) }?.trim().orEmpty()
    }
  }
}

class AreaOutageRepository(private val firestore: FirebaseFirestore?) {
  companion object {
    const val COLLECTION_AREA_OUTAGES = "area_outages"
  }

  /**
   * Streams all active outage broadcasts from `area_outages` where `isActive == true`.
   * Emits an empty list immediately when all alerts are marked resolved so banners disappear instantly.
   */
  fun observeActiveOutages(): Flow<List<AreaOutageBroadcast>> = callbackFlow {
    val db = firestore
    if (db == null) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val registration =
      try {
        db.collection(COLLECTION_AREA_OUTAGES)
          .whereEqualTo("isActive", true)
          .addSnapshotListener { snapshot, error ->
            try {
              if (error != null) {
                handleFirestoreError(error, OperationType.LIST, COLLECTION_AREA_OUTAGES)
                trySend(emptyList())
                return@addSnapshotListener
              }
              val records =
                snapshot
                  ?.documents
                  ?.mapNotNull { doc ->
                    runCatching { AreaOutageBroadcast.fromFirestoreMap(doc.id, doc.data) }.getOrNull()
                  }
                  .orEmpty()
                  .sortedWith(
                    compareByDescending<AreaOutageBroadcast> { it.isCriticalFiberCut }
                      .thenByDescending { it.updatedAtMillis }
                  )
              trySend(records)
            } catch (t: Throwable) {
              handleFirestoreError(t, OperationType.LIST, COLLECTION_AREA_OUTAGES)
              trySend(emptyList())
            }
          }
      } catch (t: Throwable) {
        handleFirestoreError(t, OperationType.LIST, COLLECTION_AREA_OUTAGES)
        trySend(emptyList())
        null
      }

    awaitClose { runCatching { registration?.remove() } }
  }
}
