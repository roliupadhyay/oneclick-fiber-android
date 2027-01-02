package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RoyalBluePrimary

enum class AppBottomTab(
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val contentDescription: String,
  val testTag: String,
) {
  HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "Home", "bottom_nav_home"),
  PLANS("Plans", Icons.Rounded.Speed, Icons.Outlined.Speed, "Fiber Plans and IPTV", "bottom_nav_plans"),
  LIVE_TV("Live TV", Icons.Rounded.LiveTv, Icons.Outlined.LiveTv, "ULKA TV and Live Channels", "bottom_nav_live_tv"),
  BILLS("Bills", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "Bills and Live Track", "bottom_nav_bills"),
  SUPPORT("Support", Icons.Rounded.HeadsetMic, Icons.Outlined.HeadsetMic, "Support and Tools", "bottom_nav_support"),
  ACCOUNT("Account", Icons.Rounded.Person, Icons.Outlined.Person, "Account and Login", "bottom_nav_account"),
}

@Composable
fun OneClickBottomNavigationBar(
  currentTab: AppBottomTab,
  onTabSelected: (AppBottomTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  NavigationBar(
    modifier = modifier,
    containerColor = colorScheme.surface,
    tonalElevation = 8.dp,
  ) {
    AppBottomTab.entries.forEach { tab ->
      val isSelected = currentTab == tab
      NavigationBarItem(
        selected = isSelected,
        onClick = { onTabSelected(tab) },
        modifier = Modifier.testTag(tab.testTag),
        icon = {
          Icon(
            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
            contentDescription = tab.contentDescription,
          )
        },
        label = {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              fontSize = 10.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        colors = NavigationBarItemDefaults.colors(
          selectedIconColor = RoyalBluePrimary,
          selectedTextColor = RoyalBluePrimary,
          indicatorColor = RoyalBluePrimary.copy(alpha = 0.12f),
          unselectedIconColor = colorScheme.onSurfaceVariant,
          unselectedTextColor = colorScheme.onSurfaceVariant,
        ),
      )
    }
  }
}
