package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

enum class FiberSymptomPreset(val label: String, val promptHint: String) {
  NET_SLOW("Net Slow / Buffering", "My internet feels slow or videos are buffering."),
  RED_LIGHT("Red Light Blinking", "My fiber router shows a red blinking LOS light or has no internet."),
  HIGH_PING("High Gaming Ping", "I am experiencing high ping or lag spikes during gaming and video calls."),
  WIFI_RANGE("Wi-Fi Range Issue", "Wi-Fi signal feels weak or disconnects in rooms away from the router."),
}

enum class AiRecommendedAction {
  REBOOT_ROUTER,
  REFRESH_ROUTER,
  ENABLE_GAMING_MODE,
  RAISE_TECH_TICKET,
  RENEW_PLAN,
  NONE;

  companion object {
    fun fromRaw(raw: String?): AiRecommendedAction {
      val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
      return entries.firstOrNull { it.name == clean } ?: NONE
    }
  }
}

enum class AiDiagnosisSeverity {
  OPTIMAL,
  ATTENTION,
  CRITICAL;

  companion object {
    fun fromRaw(raw: String?): AiDiagnosisSeverity {
      val clean = raw?.trim()?.uppercase(Locale.US).orEmpty()
      return entries.firstOrNull { it.name == clean } ?: ATTENTION
    }
  }
}

data class AiEngineerDiagnosis(
  val severity: AiDiagnosisSeverity,
  val rootCauseTitle: String,
  val explanationEn: String,
  val explanationHi: String,
  val recommendedAction: AiRecommendedAction,
  val actionButtonLabel: String,
  val quickTips: List<String> = emptyList(),
)

sealed interface AiEngineerUiState {
  data object Idle : AiEngineerUiState
  data class Loading(val question: String) : AiEngineerUiState
  data class Streaming(val question: String, val rawChars: Int) : AiEngineerUiState
  data class Success(val question: String, val diagnosis: AiEngineerDiagnosis) : AiEngineerUiState
  data class Error(val question: String, val message: String) : AiEngineerUiState
}

data class FiberEngineerTelemetrySnapshot(
  val customerName: String = "",
  val userId: String = "",
  val rxPowerText: String = "-- dBm",
  val rxPowerDbm: Double? = null,
  val txPowerText: String = "-- dBm",
  val ponStatus: String = "Awaiting Sync",
  val signalHealthLabel: String = "Unknown",
  val isLosOrWeakSignal: Boolean = false,
  val ponPort: String = "",
  val onuId: String = "",
  val ontSerial: String = "",
  val wifiSsid: String = "",
  val connectedDeviceCount: Int = 0,
  val connectedDeviceNames: List<String> = emptyList(),
  val planName: String = "",
  val speedMbps: Int = 0,
  val planStatusLabel: String = "UNKNOWN",
  val expiryDateLabel: String = "",
  val daysRemaining: Int? = null,
  val hasAreaOutage: Boolean = false,
  val areaOutageLine: String = "",
  val gamingModeEnabled: Boolean = false,
  val livePingMs: Int? = null,
) {
  companion object {
    fun fromDashboard(
      summary: CustomerAccountSummary,
      liveOpticalPower: OpticalPowerReading,
      connectedDevices: List<ConnectedWifiDevice>,
      connectedDeviceCount: Int,
      activeAreaOutage: PonOutageEntry?,
      gamingModeEnabled: Boolean,
      livePingMs: Int?,
    ): FiberEngineerTelemetrySnapshot {
      val dateFormatter = SimpleDateFormat("dd MMM yyyy", Locale.US)
      val safePon = OpticalPowerReading.stripIpAddresses(liveOpticalPower.pon)
      val safeOnuId = OpticalPowerReading.stripIpAddresses(liveOpticalPower.onuId)
      val safeSerial = OpticalPowerReading.stripIpAddresses(liveOpticalPower.ontSerial)
      val safeSsid = OpticalPowerReading.stripIpAddresses(liveOpticalPower.wifiSsid)
      val safeOutageLine =
        activeAreaOutage?.let { outage ->
          listOf(outage.olt, outage.displayPonLabel)
            .map { OpticalPowerReading.stripIpAddresses(it) }
            .filter { it.isNotBlank() }
            .joinToString(" • ")
        }.orEmpty()

      return FiberEngineerTelemetrySnapshot(
        customerName = OpticalPowerReading.stripIpAddresses(summary.customerName),
        userId = OpticalPowerReading.stripIpAddresses(summary.userId),
        rxPowerText = liveOpticalPower.formattedRxPower,
        rxPowerDbm = liveOpticalPower.rxPower,
        txPowerText = liveOpticalPower.formattedTxPower,
        ponStatus = OpticalPowerReading.stripIpAddresses(liveOpticalPower.displayPonStatus),
        signalHealthLabel = liveOpticalPower.statusBadgeLabel,
        isLosOrWeakSignal = liveOpticalPower.needsTechnician,
        ponPort = safePon,
        onuId = safeOnuId,
        ontSerial = safeSerial,
        wifiSsid = safeSsid,
        connectedDeviceCount = maxOf(connectedDevices.size, connectedDeviceCount),
        connectedDeviceNames =
          connectedDevices.take(10).map {
            val band = it.interfaceType.trim()
            if (band.isNotBlank()) "${it.displayName} ($band)" else it.displayName
          },
        planName = summary.activePlanName,
        speedMbps = summary.speedMbps,
        planStatusLabel = summary.status.name,
        expiryDateLabel = summary.expiryDate?.let { dateFormatter.format(it) }.orEmpty(),
        daysRemaining = summary.daysRemaining,
        hasAreaOutage = activeAreaOutage != null,
        areaOutageLine = safeOutageLine,
        gamingModeEnabled = gamingModeEnabled,
        livePingMs = livePingMs,
      )
    }
  }
}

/**
 * Gemini-powered AI Fiber Engineer using Firebase AI Logic (`Firebase.ai`) with
 * `gemini-4-hydrogen` (`ThinkingLevel.LOW`) primary and split-timeout failover to
 * `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`). Zero OLT/VPS IP exposure.
 */
class AiFiberEngineerRepository {

  private val diagnosisSchema =
    Schema.obj(
      properties =
        mapOf(
          "severity" to
            Schema.enumeration(
              values = listOf("OPTIMAL", "ATTENTION", "CRITICAL"),
              description = "Overall connection severity based on optical signal, outage, and expiry.",
            ),
          "rootCauseTitle" to
            Schema.string(
              description = "Short 4-8 word diagnosis title citing exact symptom and live metric.",
            ),
          "explanationEn" to
            Schema.string(
              description = "Simple English diagnosis citing customer's exact Rx power, device count, or plan status.",
            ),
          "explanationHi" to
            Schema.string(
              description = "Simple, reassuring Hinglish/Hindi explanation for the customer.",
            ),
          "recommendedAction" to
            Schema.enumeration(
              values =
                listOf(
                  "REBOOT_ROUTER",
                  "REFRESH_ROUTER",
                  "ENABLE_GAMING_MODE",
                  "RAISE_TECH_TICKET",
                  "RENEW_PLAN",
                  "NONE",
                ),
              description = "Best 1-tap automated fix based strictly on telemetry.",
            ),
          "actionButtonLabel" to
            Schema.string(
              description = "Short 2-5 word action button label matching recommendedAction.",
            ),
          "quickTips" to
            Schema.array(
              items = Schema.string(),
              description = "2 to 3 short self-check tips.",
            ),
        ),
    )

  private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = diagnosisSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val systemPrompt = content {
    text(
      """
      You are the OneClick AI Smart Network Engineer for OneClick Fiber broadband customers.
      Analyze ONLY the provided customer fiber telemetry, connected Wi-Fi devices, plan status, and question.
      Strict rules:
      1. NEVER reveal, invent, or mention any OLT IP, ACS IP, server IP, or router password.
      2. Optical Rx Power guidelines:
         - Optimal: -8.0 dBm to -24.0 dBm
         - Weak/Warning: -24.1 dBm to -27.5 dBm
         - Critical / Fiber Cut / LOS: below -27.5 dBm or status LOS / Offline / Down
      3. Decision rules for recommendedAction:
         - If ponStatus is LOS/Offline/Down OR rxPowerDbm < -24.0 OR hasAreaOutage is true -> choose RAISE_TECH_TICKET (unless plan is EXPIRED -> RENEW_PLAN).
         - If planStatusLabel is EXPIRED -> choose RENEW_PLAN.
         - If question involves gaming ping / lag / WFH video calls and gamingModeEnabled is false and optical signal is good -> choose ENABLE_GAMING_MODE.
         - If connectedDeviceCount >= 8 or symptom is slow internet with healthy Rx power -> choose REBOOT_ROUTER or REFRESH_ROUTER.
         - Keep explanationEn concise (2-3 sentences) and explanationHi natural Hinglish (2-3 sentences).
      """.trimIndent()
    )
  }

  private val primaryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
      systemInstruction = systemPrompt,
    )
  }

  private val fallbackModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
      systemInstruction = systemPrompt,
    )
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase(Locale.US)
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private suspend fun <T> runWithFallback(
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) {
        throw e
      }
      Log.w(TAG, "Primary model hit transient failure; falling back", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }

  suspend fun diagnoseConnection(
    question: String,
    snapshot: FiberEngineerTelemetrySnapshot,
    onStreamingChars: (Int) -> Unit = {},
  ): AiEngineerDiagnosis {
    val prompt = buildTelemetryPrompt(question = question, snapshot = snapshot)
    val jsonString =
      runWithFallback { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          val delta = chunk.text.orEmpty()
          if (delta.isNotEmpty()) {
            buffer.append(delta)
            onStreamingChars(buffer.length)
          }
        }
        buffer.toString()
      }
    if (jsonString.isBlank()) {
      throw IllegalStateException("AI Fiber Engineer returned an empty response.")
    }
    return parseDiagnosisJson(jsonString)
  }

  companion object {
    private const val TAG = "AiFiberEngineerRepo"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES =
      listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded",
      )

    fun buildTelemetryPrompt(
      question: String,
      snapshot: FiberEngineerTelemetrySnapshot,
    ): String {
      val cleanQuestion = OpticalPowerReading.stripIpAddresses(question.trim())
      val deviceListText =
        if (snapshot.connectedDeviceNames.isEmpty()) "None reported"
        else snapshot.connectedDeviceNames.joinToString(", ")
      return """
        Customer Question / Symptom: $cleanQuestion

        Live Telemetry Snapshot (Zero-IP Isolated):
        - Customer User ID: ${snapshot.userId.ifBlank { "Verified Subscriber" }}
        - OLT Optical Rx Power: ${snapshot.rxPowerText} (${snapshot.signalHealthLabel})
        - OLT Tx Power: ${snapshot.txPowerText}
        - PON Status: ${snapshot.ponStatus}
        - PON Port / ONU ID: ${snapshot.ponPort.ifBlank { "--" }} / ${snapshot.onuId.ifBlank { "--" }}
        - ONT Serial: ${snapshot.ontSerial.ifBlank { "Pending sync" }}
        - Wi-Fi SSID: ${snapshot.wifiSsid.ifBlank { "Default Wi-Fi" }}
        - Connected Wi-Fi Devices: ${snapshot.connectedDeviceCount} ($deviceListText)
        - Active Plan: ${snapshot.planName.ifBlank { "None" }} (${snapshot.speedMbps} Mbps)
        - Plan Health: ${snapshot.planStatusLabel}, Expiry: ${snapshot.expiryDateLabel.ifBlank { "--" }}, Days Remaining: ${snapshot.daysRemaining?.toString() ?: "N/A"}
        - Area Outage Detected: ${snapshot.hasAreaOutage} (${snapshot.areaOutageLine.ifBlank { "None" }})
        - Turbo Gaming & WFH Mode Enabled: ${snapshot.gamingModeEnabled}
        - Last Measured Ping: ${snapshot.livePingMs?.let { "$it ms" } ?: "Not measured"}
      """.trimIndent()
    }

    fun parseDiagnosisJson(rawJson: String): AiEngineerDiagnosis {
      val json = JSONObject(rawJson)
      val tipsArray = json.optJSONArray("quickTips")
      val tips =
        if (tipsArray != null) {
          (0 until tipsArray.length())
            .mapNotNull { idx ->
              OpticalPowerReading.stripIpAddresses(tipsArray.optString(idx)).takeIf { it.isNotBlank() }
            }
            .take(4)
        } else {
          emptyList()
        }
      val action = AiRecommendedAction.fromRaw(json.optString("recommendedAction"))
      val rawLabel = OpticalPowerReading.stripIpAddresses(json.optString("actionButtonLabel"))
      val fallbackLabel =
        when (action) {
          AiRecommendedAction.REBOOT_ROUTER -> "Auto-Fix: Reboot Router"
          AiRecommendedAction.REFRESH_ROUTER -> "Auto-Fix: Refresh Wi-Fi"
          AiRecommendedAction.ENABLE_GAMING_MODE -> "Enable Turbo Gaming Mode"
          AiRecommendedAction.RAISE_TECH_TICKET -> "Book Fiber Technician"
          AiRecommendedAction.RENEW_PLAN -> "Renew Plan Now"
          AiRecommendedAction.NONE -> ""
        }
      return AiEngineerDiagnosis(
        severity = AiDiagnosisSeverity.fromRaw(json.optString("severity")),
        rootCauseTitle =
          OpticalPowerReading.stripIpAddresses(json.optString("rootCauseTitle"))
            .ifBlank { "Live Fiber Diagnostics" },
        explanationEn = OpticalPowerReading.stripIpAddresses(json.optString("explanationEn")),
        explanationHi = OpticalPowerReading.stripIpAddresses(json.optString("explanationHi")),
        recommendedAction = action,
        actionButtonLabel = rawLabel.ifBlank { fallbackLabel },
        quickTips = tips,
      )
    }
  }
}
