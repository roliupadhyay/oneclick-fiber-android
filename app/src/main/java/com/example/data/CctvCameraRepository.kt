package com.example.data

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.Locale

enum class CctvStreamType(val badge: String) {
  RTSP("RTSP LIVE"),
  HLS("HLS LIVE"),
  HTTP_WEB("WEB / MJPEG"),
}

data class CctvCamera(
  val id: String = "",
  val userId: String = "",
  val cameraName: String = "",
  val location: String = "",
  val streamUrl: String = "",
  val brand: String = "",
  val serialNumber: String = "",
  val verifyCode: String = "",
  val channelNumber: Int = 1,
  val totalChannels: Int = 1,
  val cameraIp: String = "",
  val extPort: String = "",
  val pairingMethod: String = "",
  val remoteAccessEnabled: Boolean = false,
  val createdAt: Date? = null,
) {
  val streamType: CctvStreamType
    get() {
      val lower = streamUrl.trim().lowercase(Locale.US)
      return when {
        lower.startsWith("rtsp://") || lower.startsWith("rtsps://") -> CctvStreamType.RTSP
        lower.contains(".m3u8") -> CctvStreamType.HLS
        else -> CctvStreamType.HTTP_WEB
      }
    }

  val resolvedCameraIp: String
    get() = cameraIp.trim().ifBlank { extractPrivateIpv4FromStreamUrl(streamUrl).orEmpty() }

  val displayHostHint: String
    get() =
      runCatching {
        val uri = android.net.Uri.parse(streamUrl.trim())
        uri.host?.takeIf { it.isNotBlank() } ?: streamType.badge
      }.getOrDefault(streamType.badge)

  val channelBadge: String
    get() = if (totalChannels > 1) "CH $channelNumber/$totalChannels" else streamType.badge

  companion object {
    const val SUBCOLLECTION_CCTV_CAMERAS = "cctv_cameras"

    fun extractPrivateIpv4FromStreamUrl(streamUrl: String): String? {
      val host =
        runCatching {
          val clean = streamUrl.trim()
          val afterScheme = clean.substringAfter("://", "")
          val authority = afterScheme.substringBefore("/").substringBefore("?").substringBefore("#")
          val hostPort = authority.substringAfterLast("@")
          hostPort.substringBefore(":").trim()
        }.getOrNull().orEmpty()
      return if (isPrivateIpv4(host)) host else null
    }

    fun isPrivateIpv4(host: String): Boolean {
      val parts = host.split(".")
      if (parts.size != 4) return false
      val nums = parts.map { it.toIntOrNull() ?: return false }
      if (nums.any { it !in 0..255 }) return false
      return when {
        nums[0] == 192 && nums[1] == 168 -> true
        nums[0] == 10 -> true
        nums[0] == 172 && nums[1] in 16..31 -> true
        else -> false
      }
    }

    fun extractPortFromStreamUrl(streamUrl: String): String {
      val port =
        runCatching {
          val clean = streamUrl.trim()
          val afterScheme = clean.substringAfter("://", "")
          val authority = afterScheme.substringBefore("/").substringBefore("?")
          val hostPort = authority.substringAfterLast("@")
          if (hostPort.contains(":")) hostPort.substringAfterLast(":").trim() else ""
        }.getOrDefault("")
      val parsed = port.toIntOrNull()
      return if (parsed != null && parsed in 1..65535) parsed.toString() else WifiRouterCommandStatus.DEFAULT_CAMERA_INT_PORT
    }

    fun validateInputs(
      cameraName: String,
      location: String,
      streamUrl: String,
    ): String? {
      if (cameraName.trim().length < 2) {
        return "Enter a camera name (at least 2 characters)."
      }
      if (location.trim().length < 2) {
        return "Enter a camera location (e.g. Home Gate or Shop)."
      }
      val cleanUrl = streamUrl.trim()
      val lower = cleanUrl.lowercase(Locale.US)
      val validScheme =
        lower.startsWith("https://") ||
          lower.startsWith("http://") ||
          lower.startsWith("rtsp://") ||
          lower.startsWith("rtsps://")
      if (!validScheme || cleanUrl.length < 10) {
        return "Enter a valid camera stream URL starting with https://, http://, or rtsp://"
      }
      return null
    }

    fun fromFirestoreDoc(
      id: String,
      data: Map<String, Any?>?,
    ): CctvCamera? {
      if (data == null) return null
      val name = (data["cameraName"] as? String)?.trim().orEmpty()
      val location = (data["location"] as? String)?.trim().orEmpty()
      val streamUrl = (data["streamUrl"] as? String)?.trim().orEmpty()
      if (name.isBlank() || streamUrl.isBlank()) return null
      val userId = (data["userId"] as? String)?.trim().orEmpty()
      val brand = (data["brand"] as? String)?.trim().orEmpty()
      val serialNumber = (data["serialNumber"] as? String)?.trim().orEmpty()
      val verifyCode = (data["verifyCode"] as? String)?.trim().orEmpty()
      val channelNumber = (data["channelNumber"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
      val totalChannels = (data["totalChannels"] as? Number)?.toInt()?.coerceAtLeast(1) ?: 1
      val cameraIp = (data["cameraIp"] as? String)?.trim().orEmpty()
      val extPort = (data["extPort"]?.toString())?.trim().orEmpty()
      val pairingMethod = (data["pairingMethod"] as? String)?.trim().orEmpty()
      val remoteAccessEnabled = data["remoteAccessEnabled"] as? Boolean ?: extPort.isNotBlank()
      val createdAt = OpticalPowerReading.parseDate(data["createdAt"])
      return CctvCamera(
        id = id,
        userId = userId,
        cameraName = name,
        location = location.ifBlank { "Home / Shop" },
        streamUrl = streamUrl,
        brand = brand,
        serialNumber = serialNumber,
        verifyCode = verifyCode,
        channelNumber = channelNumber,
        totalChannels = totalChannels,
        cameraIp = cameraIp,
        extPort = extPort,
        pairingMethod = pairingMethod,
        remoteAccessEnabled = remoteAccessEnabled,
        createdAt = createdAt,
      )
    }
  }
}

/**
 * Customer-isolated CRUD repository for `customers/{userId}/cctv_cameras`.
 * Every query and write is strictly scoped to the logged-in customer's own path.
 */
class CctvCameraRepository(
  private val firestore: FirebaseFirestore?,
) {

  fun observeCustomerCameras(userId: String): Flow<List<CctvCamera>> = callbackFlow {
    val cleanUserId = userId.trim()
    val db = firestore
    if (db == null || cleanUserId.isBlank()) {
      trySend(emptyList())
      awaitClose {}
      return@callbackFlow
    }

    val path = "${BookingRepository.COLLECTION_CUSTOMERS}/$cleanUserId/${CctvCamera.SUBCOLLECTION_CCTV_CAMERAS}"
    val registration =
      db.collection(BookingRepository.COLLECTION_CUSTOMERS)
        .document(cleanUserId)
        .collection(CctvCamera.SUBCOLLECTION_CCTV_CAMERAS)
        .limit(40)
        .addSnapshotListener { snapshot, error ->
          if (error != null) {
            handleFirestoreError(error, OperationType.LIST, path)
            return@addSnapshotListener
          }

          val cameras =
            snapshot?.documents
              ?.mapNotNull { doc -> CctvCamera.fromFirestoreDoc(doc.id, doc.data) }
              ?.filter { cam -> cam.userId.isBlank() || cam.userId.equals(cleanUserId, ignoreCase = true) }
              ?.sortedWith(
                compareByDescending<CctvCamera> { it.createdAt?.time ?: 0L }
                  .thenBy { it.channelNumber }
              )
              .orEmpty()
          trySend(cameras)
        }

    awaitClose { registration.remove() }
  }

  suspend fun addCamera(
    userId: String,
    cameraName: String,
    location: String,
    streamUrl: String,
    brand: String = "",
    serialNumber: String = "",
    verifyCode: String = "",
    channelNumber: Int = 1,
    totalChannels: Int = 1,
    cameraIp: String = "",
    extPort: String = "",
    pairingMethod: String = "",
  ): Result<CctvCamera> {
    val cleanUserId = userId.trim()
    if (cleanUserId.isBlank()) {
      return Result.failure(
        IllegalStateException("Customer account is still syncing. Please try again shortly."),
      )
    }
    val validationError = CctvCamera.validateInputs(cameraName, location, streamUrl)
    if (validationError != null) {
      return Result.failure(IllegalArgumentException(validationError))
    }
    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))

    val cleanName = cameraName.trim()
    val cleanLocation = location.trim()
    val cleanUrl = streamUrl.trim()
    val cleanIp = cameraIp.trim().ifBlank { CctvCamera.extractPrivateIpv4FromStreamUrl(cleanUrl).orEmpty() }
    val cleanExtPort = extPort.trim()
    val path = "${BookingRepository.COLLECTION_CUSTOMERS}/$cleanUserId/${CctvCamera.SUBCOLLECTION_CCTV_CAMERAS}"
    val payload =
      hashMapOf<String, Any>(
        "userId" to cleanUserId,
        "cameraName" to cleanName,
        "location" to cleanLocation,
        "streamUrl" to cleanUrl,
        "channelNumber" to channelNumber.coerceAtLeast(1),
        "totalChannels" to totalChannels.coerceAtLeast(1),
        "remoteAccessEnabled" to (cleanExtPort.isNotBlank() || cleanIp.isNotBlank()),
        "createdAt" to FieldValue.serverTimestamp(),
      ).apply {
        if (brand.isNotBlank()) put("brand", brand.trim())
        if (serialNumber.isNotBlank()) put("serialNumber", serialNumber.trim())
        if (verifyCode.isNotBlank()) put("verifyCode", verifyCode.trim())
        if (cleanIp.isNotBlank()) put("cameraIp", cleanIp)
        if (cleanExtPort.isNotBlank()) put("extPort", cleanExtPort)
        if (pairingMethod.isNotBlank()) put("pairingMethod", pairingMethod.trim())
      }

    return try {
      val ref =
        db.collection(BookingRepository.COLLECTION_CUSTOMERS)
          .document(cleanUserId)
          .collection(CctvCamera.SUBCOLLECTION_CCTV_CAMERAS)
          .add(payload)
          .await()
      Result.success(
        CctvCamera(
          id = ref.id,
          userId = cleanUserId,
          cameraName = cleanName,
          location = cleanLocation,
          streamUrl = cleanUrl,
          brand = brand.trim(),
          serialNumber = serialNumber.trim(),
          verifyCode = verifyCode.trim(),
          channelNumber = channelNumber.coerceAtLeast(1),
          totalChannels = totalChannels.coerceAtLeast(1),
          cameraIp = cleanIp,
          extPort = cleanExtPort,
          pairingMethod = pairingMethod.trim(),
          remoteAccessEnabled = cleanExtPort.isNotBlank() || cleanIp.isNotBlank(),
          createdAt = Date(),
        ),
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteCamera(
    userId: String,
    cameraId: String,
  ): Result<Unit> {
    val cleanUserId = userId.trim()
    val cleanCameraId = cameraId.trim()
    if (cleanUserId.isBlank() || cleanCameraId.isBlank()) {
      return Result.failure(IllegalArgumentException("Missing camera reference."))
    }
    val db =
      firestore
        ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
    val path =
      "${BookingRepository.COLLECTION_CUSTOMERS}/$cleanUserId/${CctvCamera.SUBCOLLECTION_CCTV_CAMERAS}/$cleanCameraId"

    return try {
      db.collection(BookingRepository.COLLECTION_CUSTOMERS)
        .document(cleanUserId)
        .collection(CctvCamera.SUBCOLLECTION_CCTV_CAMERAS)
        .document(cleanCameraId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
}
