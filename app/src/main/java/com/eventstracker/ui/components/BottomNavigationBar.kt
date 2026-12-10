package com.eventstracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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
            // Frosted-glass look: translucent surface + a brighter top edge. No real blur
            // (Modifier.blur would blur the dock content, not what is behind it).
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            border = BorderStroke(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f)
                    )
                )
            ),
            shadowElevation = 12.dp
        ) {
            val routes = listOf(
                Screen.Main.route,
                Screen.Favorites.route,
                Screen.Calendar.route,
                Screen.Settings.route
            )
            val selectedIndex = routes.indexOf(currentRoute)
            val tabX = remember { mutableStateListOf(0f, 0f, 0f, 0f) }
            val tabW = remember { mutableStateListOf(0f, 0f, 0f, 0f) }
            val targetX = if (selectedIndex >= 0) tabX[selectedIndex] else 0f
            val targetW = if (selectedIndex >= 0) tabW[selectedIndex] else 0f
            val indicatorX = remember { Animatable(0f) }
            val indicatorW = remember { Animatable(0f) }
            var placed by remember { mutableStateOf(false) }
            LaunchedEffect(targetX, targetW, animationsOn) {
                if (targetW <= 0f) return@LaunchedEffect
                if (!placed || !animationsOn) {
                    // First measurement (or reduced motion): snap, never animate from 0.
                    indicatorX.snapTo(targetX)
                    indicatorW.snapTo(targetW)
                    placed = true
                } else {
                    val spec = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
                    launch { indicatorX.animateTo(targetX, spec) }
                    launch { indicatorW.animateTo(targetW, spec) }
                }
            }
            val density = LocalDensity.current

            Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
                if (placed && selectedIndex >= 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(indicatorX.value.roundToInt(), 0) }
                            .width(with(density) { indicatorW.value.toDp() })
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockItem(
                        icon = Icons.Default.Home,
                        label = "Home",
                        selected = currentRoute == Screen.Main.route,
                        onClick = { if (currentRoute != Screen.Main.route) onNavigateToHome() },
                        onPlaced = { x, w -> tabX[0] = x; tabW[0] = w }
                    )
                    DockItem(
                        icon = Icons.Default.Favorite,
                        label = "Favorites",
                        selected = currentRoute == Screen.Favorites.route,
                        onClick = { if (currentRoute != Screen.Favorites.route) onNavigateToFavorites() },
                        onPlaced = { x, w -> tabX[1] = x; tabW[1] = w }
                    )
                    DockItem(
                        icon = Icons.Default.CalendarMonth,
                        label = "Calendar",
                        selected = currentRoute == Screen.Calendar.route,
                        onClick = { if (currentRoute != Screen.Calendar.route) onNavigateToCalendar() },
                        onPlaced = { x, w -> tabX[2] = x; tabW[2] = w }
                    )
                    DockItem(
                        icon = Icons.Default.Settings,
                        label = "Settings",
                        selected = currentRoute == Screen.Settings.route,
                        onClick = { if (currentRoute != Screen.Settings.route) onNavigateToSettings() },
                        onPlaced = { x, w -> tabX[3] = x; tabW[3] = w }
                    )
                }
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
    onPlaced: (x: Float, width: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val animationsOn = rememberAnimationsEnabled()
    val colorSpec = tween<Color>(durationMillis = if (animationsOn) RemindlyMotion.Micro else 0)
    val contentColor = animateColorAsState(
        targetValue = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        animationSpec = colorSpec,
        label = "dockContentColor"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .onGloballyPositioned { onPlaced(it.positionInParent().x, it.size.width.toFloat()) }
            .pressScale()
            .height(48.dp)
            .clip(CircleShape)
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
