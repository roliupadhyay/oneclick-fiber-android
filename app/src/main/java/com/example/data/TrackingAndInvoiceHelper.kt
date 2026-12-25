package com.example.data

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TrackingAndInvoiceHelper {
  private val secureRandom = SecureRandom()

  fun generateTrackId(prefix: String): String {
    val suffix = String.format(Locale.US, "%05d", 10000 + secureRandom.nextInt(90000))
    return "$prefix/$suffix"
  }

  /**
   * Generates an invoice number strictly in the corporate format:
   * `OCF-INV-{YYYYMMDD}-{6DigitRandom}` (e.g. `OCF-INV-20261225-482913`).
   */
  fun generateInvoiceNo(date: Date = Date()): String {
    val dayStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(date)
    val suffix = String.format(Locale.US, "%06d", 100000 + secureRandom.nextInt(900000))
    return "OCF-INV-$dayStamp-$suffix"
  }

  fun formatFallbackInvoiceNo(seed: String, date: Date? = null): String {
    val dayStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(date ?: Date())
    val numericSeed = (kotlin.math.abs(seed.hashCode()) % 900000) + 100000
    return "OCF-INV-$dayStamp-${String.format(Locale.US, "%06d", numericSeed)}"
  }

  const val PREFIX_NEW = "NEW"
  const val PREFIX_RENEW = "RENEW"
  const val PREFIX_TEST = "TEST"
  const val PREFIX_COMP = "COMP"
  const val PREFIX_REQ = "REQ"
}
