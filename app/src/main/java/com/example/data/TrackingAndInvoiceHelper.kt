package com.example.data

import java.util.Locale
import kotlin.random.Random

object TrackingAndInvoiceHelper {
  fun generateTrackId(prefix: String): String {
    val suffix = String.format(Locale.US, "%05d", Random.nextInt(10000, 99999))
    return "$prefix/$suffix"
  }

  fun generateInvoiceNo(): String {
    val suffix = String.format(Locale.US, "%06d", Random.nextInt(100000, 999999))
    return "OCF-INV-$suffix"
  }

  const val PREFIX_NEW = "NEW"
  const val PREFIX_RENEW = "RENEW"
  const val PREFIX_TEST = "TEST"
  const val PREFIX_COMP = "COMP"
  const val PREFIX_REQ = "REQ"
}
