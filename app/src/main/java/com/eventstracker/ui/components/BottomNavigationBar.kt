package com.eventstracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventstracker.ui.navigation.Screen

/**
 * Floating pill dock: a centred, rounded capsule above the gesture bar with four icon tabs.
 * Only the selected tab shows its label, inside a primary pill that animates width and colour.
 * The dock slides down out of view while content scrolls down ([LocalDockVisibility]) and
 * comes back on scroll up. It stays in layout (translated via graphicsLayer) so Scaffold's
 * bottom inset, and therefore list padding, never changes while it hides.
 * Destinations and callbacks are unchanged.
 */
@Composable
fun BottomNavigationBar(
    currentRoute: String,
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dock = LocalDockVisibility.current
    val hidden = dock != null && !dock.visible
    val animationsOn = rememberAnimationsEnabled()
    val hideFraction = animateFloatAsState(
        targetValue = if (hidden) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsOn) RemindlyMotion.Standard else 0),
        label = "dockHide"
    )

    // The box has no background; only the pill itself is drawn. The layer translates by the
    // full box height (dock + margins + nav-bar inset) so it leaves the screen completely.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = size.height * hideFraction.value }
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
            ),
            shadowElevation = 12.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockItem(
                    icon = Icons.Default.Home,
                    label = "Home",
                    selected = currentRoute == Screen.Main.route,
                    onClick = { if (currentRoute != Screen.Main.route) onNavigateToHome() }
                )
                DockItem(
                    icon = Icons.Default.Favorite,
                    label = "Favorites",
                    selected = currentRoute == Screen.Favorites.route,
                    onClick = { if (currentRoute != Screen.Favorites.route) onNavigateToFavorites() }
                )
                DockItem(
                    icon = Icons.Default.CalendarMonth,
                    label = "Calendar",
                    selected = currentRoute == Screen.Calendar.route,
                    onClick = { if (currentRoute != Screen.Calendar.route) onNavigateToCalendar() }
                )
                DockItem(
                    icon = Icons.Default.Settings,
                    label = "Settings",
                    selected = currentRoute == Screen.Settings.route,
                    onClick = { if (currentRoute != Screen.Settings.route) onNavigateToSettings() }
                )
            }
        }
    }
}

@Composable
private fun DockItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val animationsOn = rememberAnimationsEnabled()
    val colorSpec = tween<Color>(durationMillis = if (animationsOn) RemindlyMotion.Micro else 0)
    val pillColor = animateColorAsState(
        targetValue = if (selected) colors.primary else Color.Transparent,
        animationSpec = colorSpec,
        label = "dockPillColor"
    )
    val contentColor = animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "dockContentColor"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .pressScale()
            .height(48.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(pillColor.value) }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab
            ) {
                haptics.tick()
                onClick()
            }
            .semantics(mergeDescendants = true) {
                this.selected = selected
                contentDescription = label
            }
            .animateContentSize(animationSpec = tween(if (animationsOn) RemindlyMotion.Micro else 0))
            .padding(horizontal = if (selected) 18.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor.value,
            modifier = Modifier.size(22.dp)
        )
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor.value,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
