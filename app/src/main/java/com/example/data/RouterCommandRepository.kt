package com.example.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Customer-scoped Firestore bridge for remote ONT/router actions via `router_commands`
 * (`update_wifi`, `refresh_router`, `reboot_router`, `set_gaming_mode`).
 * Strictly uses `whereEqualTo("userId", currentUserId)` with zero OLT/ACS IP or credential exposure.
 */
class RouterCommandRepository(
  private val firestore: FirebaseFirestore?,
) {

  fun observeLatestWifiCommand(userId: String): Flow<WifiRouterCommandStatus?> =
    observeLatestCommandByAction(userId, WifiRouterCommandStatus.ACTION_UPDATE_WIFI)

  fun observeLatestRefreshCommand(userId: String): Flow<WifiRouterCommandStatus?> =
    observeLatestCommandByAction(userId, WifiRouterCommandStatus.ACTION_REFRESH_ROUTER)

  fun observeLatestRebootCommand(userId: String): Flow<WifiRouterCommandStatus?> =
    observeLatestCommandByAction(userId, WifiRouterCommandStatus.ACTION_REBOOT_ROUTER)

  fun observeLatestGamingModeCommand(userId: String): Flow<WifiRouterCommandStatus?> =
    observeLatestCommandByAction(userId, WifiRouterCommandStatus.ACTION_SET_GAMING_MODE)

  fun observeLatestCommandByAction(
    userId: String,
    expectedAction: String,
  ): Flow<WifiRouterCommandStatus?> = callbackFlow {
    val cleanUserId = userId.trim()
    val db = firestore
    if (db == null || cleanUserId.isBlank()) {
      trySend(null)
      awaitClose {}
      return@callbackFlow
    }

    val registration =
      db.collection(WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS)
        .whereEqualTo("userId", cleanUserId)
        .limit(30)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(
              error,
              OperationType.LIST,
              WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS,
            )
            return@addSnapshotListener
          }

          val latest =
            snapshot?.documents
              ?.mapNotNull { doc ->
                WifiRouterCommandStatus.fromFirestoreDoc(
                  id = doc.id,
                  data = doc.data,
                  expectedAction = expectedAction,
                )
              }
              ?.filter { it.userId.equals(cleanUserId, ignoreCase = true) }
              ?.maxByOrNull { it.sortTimestampMillis }
          trySend(latest)
        }

    awaitClose { registration.remove() }
  }

  suspend fun submitRefreshRouterCommand(
    userId: String,
    ontSerial: String,
  ): Result<WifiRouterCommandStatus> =
    submitSimpleActionCommand(
      userId = userId,
      ontSerial = ontSerial,
      action = WifiRouterCommandStatus.ACTION_REFRESH_ROUTER,
    )

  suspend fun submitRebootRouterCommand(
    userId: String,
    ontSerial: String,
  ): Result<WifiRouterCommandStatus> =
    submitSimpleActionCommand(
      userId = userId,
      ontSerial = ontSerial,
      action = WifiRouterCommandStatus.ACTION_REBOOT_ROUTER,
    )

  suspend fun submitGamingModeCommand(
    userId: String,
    ontSerial: String,
    enabled: Boolean,
  ): Result<WifiRouterCommandStatus> =
    submitSimpleActionCommand(
      userId = userId,
      ontSerial = ontSerial,
      action = WifiRouterCommandStatus.ACTION_SET_GAMING_MODE,
      enabled = enabled,
    )

  internal suspend fun submitSimpleActionCommand(
    userId: String,
    ontSerial: String,
    action: String,
    enabled: Boolean? = null,
  ): Result<WifiRouterCommandStatus> {
    if (action !in WifiRouterCommandStatus.ALLOWED_ACTIONS) {
      return Result.failure(IllegalArgumentException("Unsupported router command action."))
    }
    val cleanUserId = userId.trim()
    if (cleanUserId.isBlank()) {
      return Result.failure(
        IllegalStateException("Customer User ID is not synced yet. Please try again in a moment."),
      )
    }

    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    val cleanOntSerial = ontSerial.trim()
    val payload =
      hashMapOf<String, Any>(
        "userId" to cleanUserId,
        "ontSerial" to cleanOntSerial,
        "action" to action,
        "status" to WifiRouterCommandStatus.STATUS_PENDING,
        "createdAt" to FieldValue.serverTimestamp(),
      ).apply {
        if (enabled != null) {
          put("enabled", enabled)
        }
      }

    return try {
      val docRef =
        db.collection(WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS)
          .add(payload)
          .await()
      Result.success(
        WifiRouterCommandStatus(
          id = docRef.id,
          userId = cleanUserId,
          ontSerial = cleanOntSerial,
          action = action,
          enabled = enabled,
          status = WifiRouterCommandStatus.STATUS_PENDING,
          createdAt = Date(),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        OperationType.CREATE,
        WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS,
      )
      Result.failure(e)
    }
  }

  suspend fun submitUpdateWifiCommand(
    userId: String,
    ontSerial: String,
    newSsid: String,
    newPassword: String,
  ): Result<WifiRouterCommandStatus> {
    val cleanUserId = userId.trim()
    if (cleanUserId.isBlank()) {
      return Result.failure(
        IllegalStateException("Customer User ID is not synced yet. Please try again in a moment."),
      )
    }

    val validationError = WifiRouterCommandStatus.validateWifiInputs(newSsid, newPassword)
    if (validationError != null) {
      return Result.failure(IllegalArgumentException(validationError))
    }

    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    val cleanSsid = newSsid.trim()
    val cleanOntSerial = ontSerial.trim()
    val payload =
      hashMapOf<String, Any>(
        "userId" to cleanUserId,
        "ontSerial" to cleanOntSerial,
        "action" to WifiRouterCommandStatus.ACTION_UPDATE_WIFI,
        "newSsid" to cleanSsid,
        "newPassword" to newPassword,
        "status" to WifiRouterCommandStatus.STATUS_PENDING,
        "createdAt" to FieldValue.serverTimestamp(),
      )

    return try {
      val docRef =
        db.collection(WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS)
          .add(payload)
          .await()
      Result.success(
        WifiRouterCommandStatus(
          id = docRef.id,
          userId = cleanUserId,
          ontSerial = cleanOntSerial,
          action = WifiRouterCommandStatus.ACTION_UPDATE_WIFI,
          newSsid = cleanSsid,
          status = WifiRouterCommandStatus.STATUS_PENDING,
          createdAt = Date(),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        OperationType.CREATE,
        WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS,
      )
      Result.failure(e)
    }
  }

  fun observeForwardCameraCommands(userId: String): Flow<List<WifiRouterCommandStatus>> = callbackFlow {
    val cleanUserId = userId.trim()
    val db = firestore
    if (db == null || cleanUserId.isBlank()) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val registration =
      db.collection(WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS)
        .whereEqualTo("userId", cleanUserId)
        .limit(40)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(
              error,
              OperationType.LIST,
              WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS,
            )
            return@addSnapshotListener
          }

          val commands =
            snapshot?.documents
              ?.mapNotNull { doc ->
                WifiRouterCommandStatus.fromFirestoreDoc(
                  id = doc.id,
                  data = doc.data,
                  expectedAction = WifiRouterCommandStatus.ACTION_FORWARD_CAMERA,
                )
              }
              ?.filter { it.userId.equals(cleanUserId, ignoreCase = true) }
              ?.sortedByDescending { it.sortTimestampMillis }
              .orEmpty()
          trySend(commands)
        }

    awaitClose { registration.remove() }
  }

  suspend fun submitForwardCameraCommand(
    userId: String,
    ontSerial: String,
    cameraIp: String,
    extPort: String,
    intPort: String = WifiRouterCommandStatus.DEFAULT_CAMERA_INT_PORT,
    cameraName: String = "",
  ): Result<WifiRouterCommandStatus> {
    val cleanUserId = userId.trim()
    if (cleanUserId.isBlank()) {
      return Result.failure(
        IllegalStateException("Customer User ID is not synced yet. Please try again in a moment."),
      )
    }
    val cleanIp = cameraIp.trim()
    if (cleanIp.isBlank()) {
      return Result.failure(IllegalArgumentException("Camera LAN IP is missing."))
    }
    val cleanExtPort = extPort.trim().ifBlank { DEFAULT_EXT_PORT_BASE.toString() }
    val cleanIntPort = intPort.trim().ifBlank { WifiRouterCommandStatus.DEFAULT_CAMERA_INT_PORT }
    val cleanOntSerial = ontSerial.trim()
    val cleanCameraName = cameraName.trim()

    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    val payload =
      buildForwardCameraPayload(
        userId = cleanUserId,
        ontSerial = cleanOntSerial,
        cameraIp = cleanIp,
        extPort = cleanExtPort,
        intPort = cleanIntPort,
        cameraName = cleanCameraName,
      ).toMutableMap().apply {
        put("createdAt", FieldValue.serverTimestamp())
      }

    return try {
      val docRef =
        db.collection(WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS)
          .add(payload)
          .await()
      Result.success(
        WifiRouterCommandStatus(
          id = docRef.id,
          userId = cleanUserId,
          ontSerial = cleanOntSerial,
          action = WifiRouterCommandStatus.ACTION_FORWARD_CAMERA,
          cameraIp = cleanIp,
          extPort = cleanExtPort,
          intPort = cleanIntPort,
          cameraName = cleanCameraName,
          status = WifiRouterCommandStatus.STATUS_PENDING,
          createdAt = Date(),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(
        e,
        OperationType.CREATE,
        WifiRouterCommandStatus.COLLECTION_ROUTER_COMMANDS,
      )
      Result.failure(e)
    }
  }

  companion object {
    const val DEFAULT_EXT_PORT_BASE = 10554

    fun computeExternalPort(existingCameraIps: Set<String>, targetIp: String): String {
      val cleanIp = targetIp.trim()
      val lastOctet = cleanIp.substringAfterLast(".").toIntOrNull()
      if (lastOctet != null && lastOctet in 2..254 && existingCameraIps.none { it == cleanIp }) {
        return (10000 + lastOctet + 500).toString()
      }
      return (DEFAULT_EXT_PORT_BASE + existingCameraIps.size.coerceAtLeast(0)).toString()
    }

    fun buildForwardCameraPayload(
      userId: String,
      ontSerial: String,
      cameraIp: String,
      extPort: String,
      intPort: String = WifiRouterCommandStatus.DEFAULT_CAMERA_INT_PORT,
      cameraName: String = "",
    ): Map<String, Any> {
      return hashMapOf<String, Any>(
        "action" to WifiRouterCommandStatus.ACTION_FORWARD_CAMERA,
        "userId" to userId.trim(),
        "ontSerial" to ontSerial.trim(),
        "cameraIp" to cameraIp.trim(),
        "extPort" to extPort.trim(),
        "intPort" to intPort.trim().ifBlank { WifiRouterCommandStatus.DEFAULT_CAMERA_INT_PORT },
        "status" to WifiRouterCommandStatus.STATUS_PENDING,
      ).apply {
        if (cameraName.isNotBlank()) put("cameraName", cameraName.trim())
      }
    }
  }
}
