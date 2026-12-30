package com.example.data

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Observes live optical power telemetry from Firestore collection `olt_onus_v2`
 * strictly scoped via `whereEqualTo` to the logged-in customer's own `ontSerial` or `mac`.
 *
 * Security & privacy invariants:
 * - Never scans or lists all documents in `olt_onus_v2`.
 * - Never reads, stores, or exposes any OLT/ACS IP address or host string.
 */
class OltOnuRepository(
  private val firestore: FirebaseFirestore?,
) {

  fun observeLiveOnu(
    ontSerial: String,
    onuMac: String,
  ): Flow<OpticalPowerReading?> =
    callbackFlow {
      val db = firestore
      val serialVariants = OpticalPowerReading.normalizeSerialVariants(ontSerial)
      val macVariants = OpticalPowerReading.normalizeMacVariants(onuMac)

      if (db == null || (serialVariants.isEmpty() && macVariants.isEmpty())) {
        trySend(null)
        awaitClose {}
        return@callbackFlow
      }

      val filters = buildList<Pair<String, String>> {
        serialVariants.forEach { variant ->
          add("ontSerial" to variant)
          add("serial" to variant)
          add("sn" to variant)
        }
        macVariants.forEach { variant ->
          add("mac" to variant)
          add("onuMac" to variant)
          add("onu_mac" to variant)
          add("macAddress" to variant)
        }
      }.distinct()

      val matches = mutableMapOf<Int, OpticalPowerReading?>()
      val registrations = mutableListOf<ListenerRegistration>()

      filters.forEachIndexed { index, (field, value) ->
        val reg =
          db.collection(COLLECTION_OLT_ONUS_V2)
            .whereEqualTo(field, value)
            .limit(2)
            .addSnapshotListener { snapshot, error ->
              if (error != null) {
                handleFirestoreError(error, OperationType.LIST, COLLECTION_OLT_ONUS_V2)
                return@addSnapshotListener
              }
              val parsed =
                snapshot?.documents?.firstNotNullOfOrNull { doc ->
                  OpticalPowerReading.fromFirestoreMap(
                    data = doc.data,
                    sourceCollection = COLLECTION_OLT_ONUS_V2,
                  ).takeIf { it.hasTelemetry }
                }
              matches[index] = parsed
              val bestMatch =
                matches.values
                  .filterNotNull()
                  .maxByOrNull { it.powerUpdatedAt?.time ?: 0L }
              trySend(bestMatch)
            }
        registrations.add(reg)
      }

      awaitClose { registrations.forEach { it.remove() } }
    }

  companion object {
    const val COLLECTION_OLT_ONUS_V2 = "olt_onus_v2"
  }
}
