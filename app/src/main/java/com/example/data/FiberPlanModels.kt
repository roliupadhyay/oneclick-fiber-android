package com.example.data

enum class PlanDuration(val days: Int, val label: String, val badge: String? = null) {
  DAYS_30(30, "30 Days", null),
  DAYS_180(180, "180 Days", "6 Months"),
  DAYS_365(365, "365 Days", "Best Value"),
  DAYS_730(730, "730 Days", "2 Years"),
}

data class FiberPlan(
  val id: String,
  val speedMbps: Int,
  val durationDays: Int,
  val priceInr: Int?,
  val isPopular: Boolean = false,
  val dataPolicy: String = "Unlimited Data",
  val taxNote: String = "Final Price • No Extra GST",
  val highlights: List<String> = emptyList(),
) {
  val title: String
    get() = "$speedMbps Mbps Unlimited"

  val productInfo: String
    get() = "OneClick Fiber $speedMbps Mbps - $durationDays Days"

  val hasPublishedPrice: Boolean
    get() = priceInr != null && priceInr > 0
}

/**
 * Verified published baseline tariff from oneclickinternetbroadbandservices.com.
 * Slots without a published website price remain null (never fabricated) and merge automatically
 * whenever live plans are present in Firestore `(default)` DB `plans` collection.
 */
object FiberPlanCatalog {
  val SPEED_TIERS_MBPS = listOf(50, 100, 150, 200, 300, 500)

  private val defaultHighlights =
    listOf(
      "True FTTH Fiber • Unlimited Data",
      "Final Price • No Extra GST",
      "Free standard installation & router terms as per plan",
    )

  // Exact published prices verified on oneclickinternetbroadbandservices.com
  private val verifiedWebsitePrices: Map<Pair<Int, Int>, Int> =
    mapOf(
      (50 to 30) to 500,
      (100 to 30) to 650,
      (200 to 30) to 800,
      (300 to 30) to 1000,
      (500 to 30) to 1500,
      (50 to 365) to 4100,
      (100 to 365) to 4500,
      (200 to 365) to 5700,
      (300 to 365) to 7200,
      (500 to 365) to 9600,
    )

  fun baselinePlansForDuration(duration: PlanDuration): List<FiberPlan> {
    return SPEED_TIERS_MBPS.map { speed ->
      val price = verifiedWebsitePrices[speed to duration.days]
      FiberPlan(
        id = "ocf_${speed}mbps_${duration.days}d",
        speedMbps = speed,
        durationDays = duration.days,
        priceInr = price,
        isPopular = speed == 200 || (speed == 100 && duration == PlanDuration.DAYS_365),
        highlights = defaultHighlights,
      )
    }
  }

  fun mergeWithRemote(
    duration: PlanDuration,
    remotePlans: List<FiberPlan>,
  ): List<FiberPlan> {
    val baseline = baselinePlansForDuration(duration).associateBy { it.speedMbps }.toMutableMap()
    remotePlans
      .filter { it.durationDays == duration.days && it.speedMbps > 0 && it.hasPublishedPrice }
      .forEach { remote ->
        baseline[remote.speedMbps] = remote
      }
    return baseline.values.sortedBy { it.speedMbps }
  }
}
