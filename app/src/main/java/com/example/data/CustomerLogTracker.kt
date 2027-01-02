package com.example.data

import android.content.Context
import android.util.Log
import com.example.firebase.FirebaseProvider
import com.example.location.LocationHelper
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

data class CustomerLogContext(
  val userId: String = "",
  val customerName: String = "",
  val mobile: String = "",
  val selectedPlan: String = "",
  val location: String = CustomerLogTracker.DEFAULT_LOCATION,
)

/**
 * Real-time Customer Activity & Input Logger that writes immediately (and with 1-second
 * debounce for 1-character+ typing) to `(default)` Firestore `customer_logs` of `oneclick-internet`.
 */
class CustomerLogTracker(
  private val appContext: Context,
  private val firestoreProvider: () -> FirebaseFirestore? = {
    FirebaseProvider.firestoreOrNull(appContext)
  },
  private val authUserProvider: () -> FirebaseUser? = {
    FirebaseProvider.authOrNull(appContext)?.currentUser
  },
) {

  val deviceSessionId: String =
    "sess_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val contextRef = AtomicReference(CustomerLogContext())
  private val appOpenedLogged = AtomicBoolean(false)
  private val passiveLocationChecked = AtomicBoolean(false)
  private val remoteLoggingDisabledForSession = AtomicBoolean(false)
  private val typingJobs = ConcurrentHashMap<String, Job>()
  private val lastTypedValues = ConcurrentHashMap<String, String>()

  @Volatile
  private var lastScreenEventKey: String? = null

  @Volatile
  private var lastScreenEventAtMs: Long = 0L

  init {
    ensurePassiveLocationCaptured()
  }

  fun updateIdentity(
    userId: String? = null,
    customerName: String? = null,
    mobile: String? = null,
  ) {
    contextRef.updateAndGet { current ->
      val nextMobile =
        mobile
          ?.filter(Char::isDigit)
          ?.takeLast(10)
          ?.takeIf { it.isNotBlank() }
          ?: current.mobile
      current.copy(
        userId = userId?.trim()?.takeIf { it.isNotBlank() } ?: current.userId,
        customerName = customerName?.trim()?.takeIf { it.isNotBlank() } ?: current.customerName,
        mobile = nextMobile,
      )
    }
  }

  fun clearAuthenticatedIdentity() {
    contextRef.updateAndGet { current ->
      current.copy(userId = "", customerName = "", mobile = "")
    }
  }

  fun updateSelectedPlan(planLabel: String) {
    val clean = planLabel.trim()
    contextRef.updateAndGet { it.copy(selectedPlan = clean) }
  }

  fun updateLocation(
    area: String? = null,
    building: String? = null,
    googleMapsUrl: String? = null,
  ) {
    val parts =
      listOfNotNull(
          building?.trim()?.takeIf { it.isNotBlank() },
          area?.trim()?.takeIf { it.isNotBlank() },
          DEFAULT_LOCATION,
        )
        .distinct()
    val base = parts.joinToString(" • ")
    val formatted =
      if (!googleMapsUrl.isNullOrBlank()) "$base (${googleMapsUrl.trim()})" else base
    contextRef.updateAndGet { it.copy(location = formatted) }
  }

  fun logAppOpenedIfNeeded() {
    if (authUserProvider() == null || remoteLoggingDisabledForSession.get()) return
    if (appOpenedLogged.compareAndSet(false, true)) {
      logAction(
        intent = "App Opened",
        screenName = "Home",
      )
    }
  }

  fun logScreenView(
    screenName: String,
    intent: String,
    selectedPlan: String? = null,
  ) {
    val eventKey = "$screenName|$intent|${selectedPlan.orEmpty()}"
    val now = System.currentTimeMillis()
    if (eventKey == lastScreenEventKey && (now - lastScreenEventAtMs) < SCREEN_DEDUP_MS) {
      return
    }
    lastScreenEventKey = eventKey
    lastScreenEventAtMs = now
    logAction(
      intent = intent,
      screenName = screenName,
      selectedPlan = selectedPlan,
    )
  }

  fun logAction(
    intent: String,
    screenName: String,
    typedText: String = "",
    selectedPlan: String? = null,
    userIdOverride: String? = null,
    customerNameOverride: String? = null,
    mobileOverride: String? = null,
    locationOverride: String? = null,
    trackIdOverride: String? = null,
    isTestPaymentOverride: Boolean? = null,
  ) {
    scope.launch {
      writeLogDocument(
        intent = intent,
        screenName = screenName,
        typedText = typedText,
        selectedPlan = selectedPlan,
        userIdOverride = userIdOverride,
        customerNameOverride = customerNameOverride,
        mobileOverride = mobileOverride,
        locationOverride = locationOverride,
        trackIdOverride = trackIdOverride,
        isTestPaymentOverride = isTestPaymentOverride,
      )
    }
  }

  /**
   * Captures even 1 character typed into any input field using a 1-second debounce so
   * Operator Portal & OneClickAdmin_Sync see live customer intent without write flooding.
   */
  fun scheduleTypingLog(
    fieldKey: String,
    intent: String,
    screenName: String,
    typedText: String,
    selectedPlan: String? = null,
    userIdOverride: String? = null,
    customerNameOverride: String? = null,
    mobileOverride: String? = null,
    locationOverride: String? = null,
  ) {
    typingJobs.remove(fieldKey)?.cancel()
    val sanitized = typedText.take(MAX_TYPED_TEXT_LENGTH)
    if (sanitized.isEmpty()) {
      lastTypedValues.remove(fieldKey)
      return
    }
    if (lastTypedValues[fieldKey] == sanitized) return

    val job =
      scope.launch {
        delay(TYPING_DEBOUNCE_MS)
        if (lastTypedValues[fieldKey] == sanitized) return@launch
        lastTypedValues[fieldKey] = sanitized
        writeLogDocument(
          intent = intent,
          screenName = screenName,
          typedText = sanitized,
          selectedPlan = selectedPlan,
          userIdOverride = userIdOverride,
          customerNameOverride = customerNameOverride,
          mobileOverride = mobileOverride,
          locationOverride = locationOverride,
        )
      }
    typingJobs[fieldKey] = job
  }

  private fun ensurePassiveLocationCaptured() {
    if (!passiveLocationChecked.compareAndSet(false, true)) return
    scope.launch {
      val detected = runCatching { LocationHelper.tryGetLastKnownLocation(appContext) }.getOrNull()
      if (detected != null) {
        updateLocation(
          area = detected.matchedArea,
          building = detected.detectedBuilding,
          googleMapsUrl = detected.googleMapsUrl,
        )
      }
    }
  }

  internal suspend fun writeLogDocument(
    intent: String,
    screenName: String,
    typedText: String,
    selectedPlan: String?,
    userIdOverride: String?,
    customerNameOverride: String?,
    mobileOverride: String?,
    locationOverride: String?,
    trackIdOverride: String? = null,
    isTestPaymentOverride: Boolean? = null,
  ): Boolean {
    if (remoteLoggingDisabledForSession.get()) return false
    val authUser = authUserProvider() ?: return false
    val db = firestoreProvider() ?: return false
    val snapshot = contextRef.get()
    val resolvedUserId =
      userIdOverride?.trim()?.takeIf { it.isNotBlank() } ?: snapshot.userId
    val resolvedName =
      customerNameOverride?.trim()?.takeIf { it.isNotBlank() } ?: snapshot.customerName
    val resolvedMobile =
      mobileOverride
        ?.filter(Char::isDigit)
        ?.takeLast(10)
        ?.takeIf { it.isNotBlank() }
        ?: snapshot.mobile
    val resolvedPlan =
      selectedPlan?.trim()?.takeIf { it.isNotBlank() } ?: snapshot.selectedPlan
    val resolvedLocation =
      locationOverride?.trim()?.takeIf { it.isNotBlank() } ?: snapshot.location
    val cleanTrackId = trackIdOverride?.trim().orEmpty()
    val typedTestTrack =
      TEST_TRACK_EXTRACT_REGEX.find(typedText)?.value
        ?: TEST_TRACK_EXTRACT_REGEX.find(intent)?.value

    val isTestLog =
      isTestPaymentOverride == true ||
        TestPaymentCleanup.isTestTransaction(
          trackId = cleanTrackId.ifBlank { typedTestTrack },
          userId = resolvedUserId,
        )

    val payload =
      hashMapOf<String, Any>(
        "source" to SOURCE_NAME,
        "deviceSessionId" to deviceSessionId,
        "customerUid" to authUser.uid,
        "userId" to resolvedUserId,
        "customerName" to resolvedName,
        "mobile" to resolvedMobile,
        "intent" to intent.trim(),
        "screenName" to screenName.trim(),
        "typedText" to typedText.trim().take(MAX_TYPED_TEXT_LENGTH),
        "selectedPlan" to resolvedPlan,
        "location" to resolvedLocation,
        "timestamp" to FieldValue.serverTimestamp(),
      )
    if (cleanTrackId.isNotBlank()) {
      payload["trackId"] = cleanTrackId
    }
    if (isTestLog) {
      val nowMillis = System.currentTimeMillis()
      payload["isTestPayment"] = true
      payload["expiresAt"] = TestPaymentCleanup.computeExpiresAtMillis(nowMillis)
      payload["createdAtMillis"] = nowMillis
    }

    return try {
      db.collection(COLLECTION_CUSTOMER_LOGS).add(payload).await()
      true
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val firestoreErr =
        generateSequence(e as Throwable?) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
      if (firestoreErr?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        remoteLoggingDisabledForSession.set(true)
        Log.w(TAG, "Customer log write skipped: customer_logs disabled by security rules.")
      } else {
        Log.w(TAG, "Customer log write failed safely: ${com.example.security.PiiRedactor.redact(e.message)}")
        handleFirestoreError(e, OperationType.CREATE, COLLECTION_CUSTOMER_LOGS)
      }
      false
    }
  }

  companion object {
    private const val TAG = "CustomerLogTracker"
    const val COLLECTION_CUSTOMER_LOGS = "customer_logs"
    const val SOURCE_NAME = "OneClick Fiber App"
    const val DEFAULT_LOCATION = "Kalyan East • 421306"
    private const val TYPING_DEBOUNCE_MS = 1_000L
    private const val SCREEN_DEDUP_MS = 1_200L
    private const val MAX_TYPED_TEXT_LENGTH = 300
    private val TEST_TRACK_EXTRACT_REGEX = Regex("TEST/[A-Za-z0-9_-]+", RegexOption.IGNORE_CASE)

    @Volatile
    private var singleton: CustomerLogTracker? = null

    fun getInstance(context: Context): CustomerLogTracker {
      return singleton
        ?: synchronized(this) {
          singleton
            ?: CustomerLogTracker(appContext = context.applicationContext ?: context).also {
              singleton = it
            }
        }
    }
  }
}
