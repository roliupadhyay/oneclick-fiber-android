package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

enum class LatencyTier {
  IDLE,
  ULTRA_LOW,
  GOOD_WFH,
  HIGH,
  UNREACHABLE,
}

data class PingMeasurementResult(
  val minMs: Int? = null,
  val avgMs: Int? = null,
  val maxMs: Int? = null,
  val jitterMs: Int? = null,
  val targetLabel: String = "",
  val measuredAtMillis: Long = 0L,
  val errorMessage: String? = null,
) {
  val tier: LatencyTier
    get() = classifyLatency(avgMs = avgMs, errorMessage = errorMessage)

  val badgeLabel: String
    get() =
      when (tier) {
        LatencyTier.IDLE -> "TAP TEST PING"
        LatencyTier.ULTRA_LOW -> "ULTRA LOW PING"
        LatencyTier.GOOD_WFH -> "SMOOTH WFH & CALLS"
        LatencyTier.HIGH -> "HIGH LATENCY"
        LatencyTier.UNREACHABLE -> "OFFLINE / TIMEOUT"
      }

  companion object {
    fun classifyLatency(avgMs: Int?, errorMessage: String? = null): LatencyTier {
      if (!errorMessage.isNullOrBlank()) return LatencyTier.UNREACHABLE
      val ms = avgMs ?: return LatencyTier.IDLE
      return when {
        ms <= 25 -> LatencyTier.ULTRA_LOW
        ms <= 60 -> LatencyTier.GOOD_WFH
        else -> LatencyTier.HIGH
      }
    }
  }
}

/**
 * Measures real TCP handshake latency on Dispatchers.IO against public HTTPS endpoints
 * (never connects to or exposes internal OLT/VPS IPs).
 */
class PingLatencyTester {

  suspend fun measurePing(): PingMeasurementResult =
    withContext(Dispatchers.IO) {
      val probes = listOf("oneclickinternetbroadbandservices.com", "dns.google", "cloudflare-dns.com")
      for (host in probes) {
        val samples = mutableListOf<Int>()
        repeat(3) {
          val elapsed = probeTcpMillis(host, 443, timeoutMs = 2_200)
          if (elapsed != null) {
            samples.add(elapsed)
          }
        }
        if (samples.isNotEmpty()) {
          val min = samples.min()
          val max = samples.max()
          val avg = samples.sum() / samples.size
          val jitter =
            if (samples.size > 1) {
              samples.zipWithNext { a, b -> abs(b - a) }.sum() / (samples.size - 1)
            } else {
              0
            }
          return@withContext PingMeasurementResult(
            minMs = min,
            avgMs = avg,
            maxMs = max,
            jitterMs = jitter,
            targetLabel = host,
            measuredAtMillis = System.currentTimeMillis(),
          )
        }
      }
      PingMeasurementResult(
        measuredAtMillis = System.currentTimeMillis(),
        errorMessage = "Could not measure ping. Check Wi-Fi or mobile internet.",
      )
    }

  private fun probeTcpMillis(host: String, port: Int, timeoutMs: Int): Int? {
    val socket = Socket()
    return try {
      val startNs = System.nanoTime()
      socket.connect(InetSocketAddress(host, port), timeoutMs)
      val rttMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt().coerceAtLeast(1)
      rttMs
    } catch (_: Exception) {
      null
    } finally {
      runCatching { socket.close() }
    }
  }
}
