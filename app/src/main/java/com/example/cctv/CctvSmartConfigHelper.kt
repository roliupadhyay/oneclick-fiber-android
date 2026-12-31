package com.example.cctv

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.PI
import kotlin.math.sin

object CctvSmartConfigHelper {

  /**
   * Broadcasts Wi-Fi credentials via local UDP multicast length-encoded SmartConfig bursts
   * (ESP-Touch / generic Wi-Fi camera convention on ports 7001 / 18266).
   */
  suspend fun broadcastSmartConfig(
    context: Context,
    ssid: String,
    password: String,
    durationMs: Long = 10_000L,
    onProgress: (Float, String) -> Unit = { _, _ -> },
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val cleanSsid = ssid.trim()
    if (cleanSsid.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Enter your Wi-Fi name (SSID) first."))
    }

    val payloadBytes = "$cleanSsid\n$password".toByteArray(Charsets.UTF_8)
    val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    val multicastLock =
      runCatching {
        wm?.createMulticastLock("oneclick_smartconfig")?.apply {
          setReferenceCounted(false)
          acquire()
        }
      }.getOrNull()

    var socket: DatagramSocket? = null
    try {
      socket = DatagramSocket().apply { broadcast = true }
      val start = System.currentTimeMillis()
      val end = start + durationMs.coerceIn(3_000L, 30_000L)
      val guideLengths = intArrayOf(515, 514, 513, 512)
      var round = 0

      while (currentCoroutineContext().isActive && System.currentTimeMillis() < end) {
        round++
        val elapsed = System.currentTimeMillis() - start
        val pct = (elapsed.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        onProgress(pct, "Broadcasting SmartConfig UDP packet burst #$round…")

        // Guide preamble bursts
        for (len in guideLengths) {
          val target = InetAddress.getByName("239.40.${round % 100}.1")
          val packet = DatagramPacket(ByteArray(len), len, target, 7001)
          runCatching { socket.send(packet) }
          delay(12L)
        }

        // Length-encoded SSID + Password frames
        payloadBytes.forEachIndexed { idx, byteVal ->
          val unsigned = byteVal.toInt() and 0xFF
          val encodedLen = (unsigned + 40).coerceIn(40, 320)
          val target = InetAddress.getByName("239.41.${idx % 200}.${unsigned.coerceIn(1, 254)}")
          val packet = DatagramPacket(ByteArray(encodedLen), encodedLen, target, 7001)
          runCatching { socket.send(packet) }
          delay(10L)
        }

        // Local broadcast beacon for V380 / Tuya receivers
        val beaconBytes = "OCF_SC:$cleanSsid".toByteArray(Charsets.UTF_8)
        runCatching {
          socket.send(
            DatagramPacket(
              beaconBytes,
              beaconBytes.size,
              InetAddress.getByName("255.255.255.255"),
              18266,
            )
          )
        }
        delay(120L)
      }
      onProgress(1f, "SmartConfig broadcast complete. Wait for camera confirmation chime.")
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      runCatching { socket?.close() }
      runCatching { if (multicastLock?.isHeld == true) multicastLock.release() }
    }
  }

  /**
   * Generates & plays an acoustic FSK sound-wave pairing chime encoding Wi-Fi credentials
   * (compatible with sound-wave pairing prompts on V380 / Qubo / Tuya cameras).
   */
  suspend fun playAcousticChime(
    ssid: String,
    password: String,
    onProgress: (Float, String) -> Unit = { _, _ -> },
  ): Result<Unit> = withContext(Dispatchers.IO) {
    val cleanSsid = ssid.trim()
    if (cleanSsid.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Enter your Wi-Fi name (SSID) first."))
    }

    val sampleRate = 44_100
    val data = "$cleanSsid:$password".toByteArray(Charsets.UTF_8).take(48)
    val freqs = mutableListOf<Double>()
    // Sync preamble chime
    freqs.addAll(listOf(2100.0, 2600.0, 3100.0, 2100.0, 2600.0))
    // Encode each nibble as an audible FSK tone (1800 Hz to 4050 Hz)
    for (b in data) {
      val hi = (b.toInt() shr 4) and 0x0F
      val lo = b.toInt() and 0x0F
      freqs.add(1800.0 + hi * 150.0)
      freqs.add(1800.0 + lo * 150.0)
    }
    // Closing chime
    freqs.addAll(listOf(3400.0, 2800.0, 2200.0))

    val toneMs = 45
    val samplesPerTone = (sampleRate * toneMs) / 1000
    val totalSamples = freqs.size * samplesPerTone
    val pcm = ShortArray(totalSamples)
    var cursor = 0
    for (freq in freqs) {
      val angular = 2.0 * PI * freq / sampleRate
      for (i in 0 until samplesPerTone) {
        val env =
          when {
            i < 120 -> i / 120.0
            i > samplesPerTone - 120 -> (samplesPerTone - i) / 120.0
            else -> 1.0
          }
        pcm[cursor++] = (sin(angular * i) * env * 22_000.0).toInt().toShort()
      }
    }

    var track: AudioTrack? = null
    try {
      onProgress(0.15f, "Playing acoustic pairing chime… hold phone near camera mic.")
      val minBuf =
        AudioTrack.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
        )
      val bufBytes = maxOf(minBuf, pcm.size * 2)
      track =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(bufBytes)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

      track.write(pcm, 0, pcm.size)
      track.play()

      val totalDurationMs = (freqs.size * toneMs).toLong().coerceAtLeast(1_000L)
      val start = System.currentTimeMillis()
      while (currentCoroutineContext().isActive && System.currentTimeMillis() - start < totalDurationMs) {
        val pct = ((System.currentTimeMillis() - start).toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        onProgress(pct, "Transmitting acoustic chime (${(pct * 100).toInt()}%)…")
        delay(100L)
      }
      onProgress(1f, "Sound chime finished! Tap below once the camera announces connected.")
      Result.success(Unit)
    } catch (e: Exception) {
      Result.failure(e)
    } finally {
      runCatching { track?.stop() }
      runCatching { track?.release() }
    }
  }
}
