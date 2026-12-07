package com.eventstracker.ui.theme

import androidx.compose.ui.graphics.Color
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory

val BirthdayOrange = Color(0xFFFF9800)
val BirthdayPink = Color(0xFFE91E63)
val AnniversaryPurple = Color(0xFF9C27B0)
val OtherBlue = Color(0xFF2196F3)
val OtherGreen = Color(0xFF4CAF50)
val FavoriteGold = Color(0xFFFFD700)

val PrimaryLight = Color(0xFF6750A4)
val OnPrimaryLight = Color(0xFFFFFFFF)
val SecondaryLight = Color(0xFF625B71)
val SurfaceLight = Color(0xFFFFFBFE)
val BackgroundLight = Color(0xFFFFFBFE)

val OnSurfaceLight = Color(0xFF1C1B1F)
val SurfaceVariantLight = Color(0xFFE7E0EC)
val OnSurfaceVariantLight = Color(0xFF49454F)
val PrimaryContainerLight = Color(0xFFEADDFF)
val OnPrimaryContainerLight = Color(0xFF21005D)

val PrimaryDark = Color(0xFFD0BCFF)
val OnPrimaryDark = Color(0xFF381E72)
val SecondaryDark = Color(0xFFCCC2DC)
val SurfaceDark = Color(0xFF1C1B1F)
val BackgroundDark = Color(0xFF1C1B1F)

val OnSurfaceDark = Color(0xFFE6E1E5)
val SurfaceVariantDark = Color(0xFF49454F)
val OnSurfaceVariantDark = Color(0xFFCAC4D0)
val PrimaryContainerDark = Color(0xFF4F378B)
val OnPrimaryContainerDark = Color(0xFFEADDFF)

val EVENT_PRESET_ICONS: List<String> = listOf(
    "🎂", "💍", "🎉", "❤️", "🎁", "🎈", "🎓", "✈️",
    "💼", "🏠", "👶", "🏆", "🩺", "📅", "⭐", "🎵"
)

val EVENT_PRESET_COLORS: List<Pair<String, String>> = listOf(
    "#FF9800" to "Orange",
    "#E91E63" to "Pink",
    "#9C27B0" to "Purple",
    "#2196F3" to "Blue",
    "#4CAF50" to "Green",
    "#009688" to "Teal",
    "#FFB300" to "Gold",
    "#FF5722" to "Coral"
)

/**
 * Safely parses a #RRGGBB or #AARRGGBB hex string into a Compose [Color],
 * returning [fallback] when blank or invalid.
 */
fun parseHexColor(hex: String, fallback: Color): Color {
    val trimmed = hex.trim()
    if (trimmed.isEmpty()) return fallback
    if (!trimmed.startsWith("#") || (trimmed.length != 7 && trimmed.length != 9)) {
        return fallback
    }
    return try {
        Color(android.graphics.Color.parseColor(trimmed))
    } catch (_: IllegalArgumentException) {
        fallback
    }
}

/**
 * Resolves the accent [Color] for [event], using its custom hex color if valid
 * or falling back to its category default color.
 */
fun resolveEventAccentColor(event: Event): Color {
    val fallback = when (event.category) {
        EventCategory.BIRTHDAY -> BirthdayOrange
        EventCategory.ANNIVERSARY -> AnniversaryPurple
        EventCategory.OTHER -> OtherBlue
    }
    return parseHexColor(event.color, fallback)
}
