package com.example.data

import androidx.compose.ui.graphics.Color

data class IptvPlan(
  val id: String,
  val title: String,
  val subtitle: String,
  val headerColor: Color,
  val priceInr: Int,
  val validityLabel: String,
  val isBestValue: Boolean = false,
  val perks: List<String>,
)

object IptvPlanCatalog {
  val categories = listOf(
    "Live TV HD Channels",
    "Sports",
    "Movies",
    "News",
    "Kids",
    "Devotional",
    "Music"
  )

  val channelTicker = "Star Sports • Sony Six • Colors • Zee TV • Zee Cinema • Aaj Tak • NDTV India • Star Plus • Sun TV • Asianet • Discovery"

  val plans = listOf(
    IptvPlan(
      id = "iptv_hd_plat_3m",
      title = "One IPTV – HD Platinum",
      subtitle = "3 Month • Best Value Pack",
      headerColor = Color(0xFF1E3A8A), // Deep Navy
      priceInr = 950,
      validityLabel = "3 Month Validity",
      isBestValue = true,
      perks = listOf(
        "✓ All Live TV HD Channels: Sports, Movies, News, Kids, Devotional & Music",
        "✓ 3 Months validity - Best value pack",
        "✓ Supported on Google Android TV & Amazon Fire Stick"
      ),
    ),
    IptvPlan(
      id = "iptv_hd_gold_3m",
      title = "One IPTV – HD Gold",
      subtitle = "3 Month Validity Pack",
      headerColor = Color(0xFF2563EB), // Royal Blue
      priceInr = 850,
      validityLabel = "3 Month Validity",
      isBestValue = false,
      perks = listOf(
        "✓ Popular Live TV HD Channels: Sports, Movies, News & Entertainment",
        "✓ 3 Months validity - Savings over monthly pack",
        "✓ Supported on Google Android TV & Amazon Fire Stick"
      ),
    ),
    IptvPlan(
      id = "iptv_hd_gold_1m",
      title = "One IPTV – HD Gold",
      subtitle = "1 Month Flexible Pack",
      headerColor = Color(0xFF3B82F6), // Vibrant Blue
      priceInr = 300,
      validityLabel = "1 Month Validity",
      isBestValue = false,
      perks = listOf(
        "✓ Popular Live TV HD Channels: Sports, Movies, News & Kids",
        "✓ 1 Month flexible validity",
        "✓ Supported on Google Android TV & Amazon Fire Stick"
      ),
    ),
    IptvPlan(
      id = "iptv_hd_plat_1m",
      title = "One IPTV – HD Platinum",
      subtitle = "1 Month Premium Pack",
      headerColor = Color(0xFF1D4ED8), // Indigo
      priceInr = 400,
      validityLabel = "1 Month Validity",
      isBestValue = false,
      perks = listOf(
        "✓ Complete Live TV HD Platinum bouquet - All Sports, Movies & News",
        "✓ 1 Month flexible validity",
        "✓ Supported on Google Android TV & Amazon Fire Stick"
      ),
    ),
    IptvPlan(
      id = "iptv_sd_base_1m",
      title = "One IPTV – SD Baseplan",
      subtitle = "1 Month Starter Pack",
      headerColor = Color(0xFF0D9488), // Teal
      priceInr = 250,
      validityLabel = "1 Month Validity",
      isBestValue = false,
      perks = listOf(
        "✓ Essential Live TV SD Channels: News, Movies, Kids, Devotional & Music",
        "✓ 1 Month starter pack at ₹250",
        "✓ Supported on Google Android TV & Amazon Fire Stick"
      ),
    ),
  )
}
