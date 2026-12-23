package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RoyalBluePrimary

enum class AppBottomTab(val label: String, val icon: ImageVector) {
  HOME("Home", Icons.Rounded.Home),
  PLANS("Plans", Icons.Rounded.Speed),
  RENEW("Renew", Icons.Rounded.Bolt),
  SUPPORT("Support", Icons.Rounded.HeadsetMic),
  ACCOUNT("Account", Icons.Rounded.Person),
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
        icon = {
          Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
          )
        },
        label = {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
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
