package com.example.data

import androidx.compose.ui.graphics.Color

data class ComboPlan(
  val id: String,
  val speedMbps: Int,
  val iptvPackTitle: String,
  val subtitle: String,
  val headerColor: Color,
  val priceInr: Int,
  val validityLabel: String,
  val isPopular: Boolean = false,
  val perks: List<String>,
) {
  val title: String
    get() = "$speedMbps Mbps + $iptvPackTitle"
}

object ComboPlanCatalog {
  val defaultPerks = listOf(
    "✓ High-Speed FTTH Fiber Internet",
    "✓ All Live TV HD Channels & OTT",
    "✓ Single Combined Monthly Bill",
    "✓ 24×7 Local Priority Support"
  )

  val comboPlans = listOf(
    ComboPlan(
      id = "combo_50_iptv",
      speedMbps = 50,
      iptvPackTitle = "One IPTV SD/HD",
      subtitle = "Starter Fiber + Live TV Bundle",
      headerColor = Color(0xFF0D9488), // Teal
      priceInr = 700,
      validityLabel = "1 Month (30 Days)",
      isPopular = false,
      perks = defaultPerks,
    ),
    ComboPlan(
      id = "combo_100_iptv_gold",
      speedMbps = 100,
      iptvPackTitle = "One IPTV HD Gold",
      subtitle = "Best for Streaming & Family TV",
      headerColor = Color(0xFF2563EB), // Royal Blue
      priceInr = 900,
      validityLabel = "1 Month (30 Days)",
      isPopular = true,
      perks = defaultPerks,
    ),
    ComboPlan(
      id = "combo_200_iptv_plat",
      speedMbps = 200,
      iptvPackTitle = "One IPTV HD Platinum",
      subtitle = "High Performance Fiber + Platinum TV",
      headerColor = Color(0xFF16A34A), // Emerald Green
      priceInr = 1100,
      validityLabel = "1 Month (30 Days)",
      isPopular = true,
      perks = defaultPerks,
    ),
    ComboPlan(
      id = "combo_300_iptv_plat",
      speedMbps = 300,
      iptvPackTitle = "One IPTV HD Platinum",
      subtitle = "Ultra Speed Fiber + Ultimate TV Pack",
      headerColor = Color(0xFFEA580C), // Vibrant Orange
      priceInr = 1300,
      validityLabel = "1 Month (30 Days)",
      isPopular = false,
      perks = defaultPerks,
    ),
  )
}
