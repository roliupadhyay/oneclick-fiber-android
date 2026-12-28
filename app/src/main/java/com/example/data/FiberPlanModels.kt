package com.example.data

import androidx.compose.ui.graphics.Color

enum class PlanDuration(
  val days: Int,
  val label: String,
  val badge: String? = null,
  val shortLabel: String = "${days}d",
) {
  DAYS_30(30, "1 Month (30 Days)", "Net Price", "1M (30d)"),
  DAYS_180(180, "6 Months (180 Days)", "Save 27%-38%", "6M (180d)"),
  DAYS_365(365, "12 Months (365 Days)", "Best Value", "12M (365d)"),
  DAYS_730(730, "24 Months (730 Days)", "Max Savings", "24M (730d)"),
}

data class PlanRateOption(
  val duration: PlanDuration,
  val priceInr: Int,
  val savingsBadge: String,
  val monthlyRateText: String,
)

data class FiberPlan(
  val id: String,
  val speedMbps: Int,
  val subtitle: String,
  val headerColor: Color,
  val perks: List<String>,
  val rates: List<PlanRateOption>,
  val isPopular: Boolean = false,
  val dataPolicy: String = "Unlimited Data",
) {
  val title: String
    get() = "$speedMbps Mbps Unlimited"
}

object FiberPlanCatalog {
  val SPEED_TIERS = listOf(50, 100, 200, 300, 500)

  val defaultPerks = listOf(
    "✓ Unlimited Data",
    "✓ 100% Fiber Connection",
    "✓ 24×7 Local Support"
  )

  private val planSubtitles = mapOf(
    50 to "Best for Home Starter",
    100 to "Best for Basic Use",
    200 to "Best for HD Streaming",
    300 to "Best for Power Users",
    500 to "Best for Office / Heavy Use"
  )

  private val planColors = mapOf(
    50 to Color(0xFF0D9488),   // Teal
    100 to Color(0xFF2563EB),  // Royal Blue
    200 to Color(0xFF16A34A),  // Emerald Green
    300 to Color(0xFFEA580C),  // Vibrant Orange
    500 to Color(0xFF7C3AED)   // Deep Purple
  )

  // Exact published prices verified on oneclickinternetbroadbandservices.com
  private val exactRatesMap = mapOf(
    50 to listOf(
      PlanRateOption(PlanDuration.DAYS_30, 500, "Net Price", "₹500/mo"),
      PlanRateOption(PlanDuration.DAYS_180, 2200, "Save 27%", "₹367/mo"),
      PlanRateOption(PlanDuration.DAYS_365, 4100, "Save 32%", "₹342/mo"),
      PlanRateOption(PlanDuration.DAYS_730, 7600, "Save 37%", "₹317/mo"),
    ),
    100 to listOf(
      PlanRateOption(PlanDuration.DAYS_30, 650, "Net Price", "₹650/mo"),
      PlanRateOption(PlanDuration.DAYS_180, 2400, "Save 38%", "₹400/mo"),
      PlanRateOption(PlanDuration.DAYS_365, 4500, "Save 42%", "₹375/mo"),
      PlanRateOption(PlanDuration.DAYS_730, 8400, "Save 46%", "₹350/mo"),
    ),
    200 to listOf(
      PlanRateOption(PlanDuration.DAYS_30, 800, "Net Price", "₹800/mo"),
      PlanRateOption(PlanDuration.DAYS_180, 3000, "Save 38%", "₹500/mo"),
      PlanRateOption(PlanDuration.DAYS_365, 5700, "Save 41%", "₹475/mo"),
      PlanRateOption(PlanDuration.DAYS_730, 9600, "Save 50%", "₹400/mo"),
    ),
    300 to listOf(
      PlanRateOption(PlanDuration.DAYS_30, 1000, "Net Price", "₹1,000/mo"),
      PlanRateOption(PlanDuration.DAYS_180, 4800, "Save 20%", "₹800/mo"),
      PlanRateOption(PlanDuration.DAYS_365, 7200, "Save 40%", "₹600/mo"),
      PlanRateOption(PlanDuration.DAYS_730, 12000, "Save 50%", "₹500/mo"),
    ),
    500 to listOf(
      PlanRateOption(PlanDuration.DAYS_30, 1500, "Net Price", "₹1,500/mo"),
      PlanRateOption(PlanDuration.DAYS_180, 6000, "Save 33%", "₹1,000/mo"),
      PlanRateOption(PlanDuration.DAYS_365, 9600, "Save 47%", "₹800/mo"),
      PlanRateOption(PlanDuration.DAYS_730, 14400, "Save 60%", "₹600/mo"),
    ),
  )

  fun getCompletePlans(): List<FiberPlan> {
    return SPEED_TIERS.map { speed ->
      FiberPlan(
        id = "ocf_${speed}mbps_tier",
        speedMbps = speed,
        subtitle = planSubtitles[speed] ?: "High Speed Fiber",
        headerColor = planColors[speed] ?: Color(0xFF2563EB),
        perks = defaultPerks,
        rates = exactRatesMap[speed] ?: emptyList(),
        isPopular = speed == 100 || speed == 200,
      )
    }
  }
}
