package com.example.data

object KalyanEastData {
  const val SERVICE_PIN = "421306"
  const val CONNECTION_AMOUNT_INR = 300

  val AREAS: List<String> =
    listOf(
      "Katemanivali (421306)",
      "Tisgaon Naka (421306)",
      "Kolsewadi (421306)",
      "Chakkinaka (421306)",
      "Netivali (421306)",
      "Poona Link Road (421306)",
      "Hajimalang Road (421306)",
      "Vitthalwadi East (421306)",
      "Lokgram / Suchak Naka (421306)",
      "Hanuman Nagar (421306)",
    )

  val BUILDINGS: List<String> =
    listOf(
      "Sai Krupa Apt",
      "Shreeji Darshan",
      "Om Sai Residency",
      "Gajanan Krupa",
      "Matoshree Heights",
      "Shivneri Heights",
      "Laxmi Narayan Complex",
      "Balaji Residency",
      "Samarth Krupa",
      "Siddhivinayak Apt",
      "Shree Ganesh Krupa",
      "Tulsi Dham",
      "Aashirwad Complex",
      "Gurukrupa Apt",
      "Swami Samarth Residency",
      "Mahalaxmi Apt",
      "Trimurti Complex",
      "Narmada Niketan",
    )

  fun matchAreaFromAddress(rawAddressText: String): String? {
    val normalized = rawAddressText.lowercase()
    return when {
      normalized.contains("katemanivali") -> AREAS[0]
      normalized.contains("tisgaon") -> AREAS[1]
      normalized.contains("kolsewadi") -> AREAS[2]
      normalized.contains("chakkinaka") || normalized.contains("chakki naka") -> AREAS[3]
      normalized.contains("netivali") -> AREAS[4]
      normalized.contains("poona link") -> AREAS[5]
      normalized.contains("hajimalang") || normalized.contains("haji malang") -> AREAS[6]
      normalized.contains("vitthalwadi") -> AREAS[7]
      normalized.contains("lokgram") || normalized.contains("suchak") -> AREAS[8]
      normalized.contains("hanuman nagar") -> AREAS[9]
      else -> null
    }
  }
}
