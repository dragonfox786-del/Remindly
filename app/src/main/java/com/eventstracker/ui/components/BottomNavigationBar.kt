package com.eventstracker.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventstracker.ui.navigation.Screen

@Composable
fun BottomNavigationBar(
    currentRoute: String,
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    ) {
        NavigationBar(
            modifier = Modifier.height(76.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            val colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                selectedTextColor = MaterialTheme.colorScheme.primary,
                indicatorColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            NavigationBarItem(
                icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                label = { Text("Home", style = MaterialTheme.typography.labelSmall) },
                selected = currentRoute == Screen.Main.route,
                onClick = { if (currentRoute != Screen.Main.route) onNavigateToHome() },
                colors = colors
            )
            NavigationBarItem(
                icon = { Icon(Icons.Default.Favorite, contentDescription = "Favorites") },
                label = { Text("Favorites", style = MaterialTheme.typography.labelSmall) },
                selected = currentRoute == Screen.Favorites.route,
                onClick = { if (currentRoute != Screen.Favorites.route) onNavigateToFavorites() },
                colors = colors
            )
            NavigationBarItem(
                icon = { Icon(Icons.Default.CalendarMonth, contentDescription = "Calendar") },
                label = { Text("Calendar", style = MaterialTheme.typography.labelSmall) },
                selected = currentRoute == Screen.Calendar.route,
                onClick = { if (currentRoute != Screen.Calendar.route) onNavigateToCalendar() },
                colors = colors
            )
            NavigationBarItem(
                icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                label = { Text("Settings", style = MaterialTheme.typography.labelSmall) },
                selected = currentRoute == Screen.Settings.route,
                onClick = { if (currentRoute != Screen.Settings.route) onNavigateToSettings() },
                colors = colors
            )
        }
    }
}
