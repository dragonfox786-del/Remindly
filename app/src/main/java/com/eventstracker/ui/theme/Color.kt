package com.eventstracker.ui.theme

import androidx.compose.ui.graphics.Color
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory

// ---------------------------------------------------------------------------------------------
// Editorial warm palette.
//
// Light: warm paper background, warm-white surfaces, deep plum-ink text, restrained violet
// primary and a warm sand/peach secondary family. Dark: deep plum-charcoal surfaces with the
// same violet family lifted for contrast. Category accents are muted/warm so cards read as a
// personal memory book rather than flat Material defaults; custom per-event colors still win
// via [resolveEventAccentColor].
// ---------------------------------------------------------------------------------------------

val BirthdayOrange = Color(0xFFD97732)
val BirthdayPink = Color(0xFFD95F76)
val AnniversaryPurple = Color(0xFF8E4A9E)
val OtherBlue = Color(0xFF4F7FA6)
val OtherGreen = Color(0xFF639A67)
val FavoriteGold = Color(0xFFC9930A)

// Light scheme
val PrimaryLight = Color(0xFF5B3AA6)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFEDE6FA)
val OnPrimaryContainerLight = Color(0xFF2E1A5E)
val SecondaryLight = Color(0xFF7A6A68)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFF3E8DD)
val OnSecondaryContainerLight = Color(0xFF3E2F2A)
val TertiaryLight = Color(0xFFB85C33)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFFBE3D3)
val OnTertiaryContainerLight = Color(0xFF4A2410)
val BackgroundLight = Color(0xFFFAF4E9)
val OnBackgroundLight = Color(0xFF29202F)
val SurfaceLight = Color(0xFFFFFDF8)
val OnSurfaceLight = Color(0xFF29202F)
val SurfaceVariantLight = Color(0xFFF0E7D8)
val OnSurfaceVariantLight = Color(0xFF645A6B)
val OutlineLight = Color(0xFF8B7F93)
val OutlineVariantLight = Color(0xFFDAD0C2)
val ErrorLight = Color(0xFFB3261E)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFF9DEDC)
val OnErrorContainerLight = Color(0xFF410E0B)

// Dark scheme
val PrimaryDark = Color(0xFFCDBCF7)
val OnPrimaryDark = Color(0xFF33205E)
val PrimaryContainerDark = Color(0xFF46306E)
val OnPrimaryContainerDark = Color(0xFFEDE6FF)
val SecondaryDark = Color(0xFFD8C3B8)
val OnSecondaryDark = Color(0xFF3A2A24)
val SecondaryContainerDark = Color(0xFF564739)
val OnSecondaryContainerDark = Color(0xFFF5E7DC)
val TertiaryDark = Color(0xFFF0B08A)
val OnTertiaryDark = Color(0xFF4A2410)
val TertiaryContainerDark = Color(0xFF7A4326)
val OnTertiaryContainerDark = Color(0xFFFBE3D3)
val BackgroundDark = Color(0xFF161118)
val OnBackgroundDark = Color(0xFFF3ECF2)
val SurfaceDark = Color(0xFF211A26)
val OnSurfaceDark = Color(0xFFF3ECF2)
val SurfaceVariantDark = Color(0xFF342B3E)
val OnSurfaceVariantDark = Color(0xFFCFC4D8)
val OutlineDark = Color(0xFF9A8DA8)
val OutlineVariantDark = Color(0xFF4B405A)
val ErrorDark = Color(0xFFF2B8B5)
val OnErrorDark = Color(0xFF601410)
val ErrorContainerDark = Color(0xFF8C1D18)
val OnErrorContainerDark = Color(0xFFF9DEDC)

val EVENT_PRESET_ICONS: List<String> = listOf(
    "🎂", "💍", "🎉", "❤️", "🎁", "🎈", "🎓", "✈️",
    "💼", "🏠", "👶", "🏆", "🩺", "📅", "⭐", "🎵"
)

val EVENT_PRESET_COLORS: List<Pair<String, String>> = listOf(
    "#D97732" to "Terracotta",
    "#D95F76" to "Rose",
    "#8E4A9E" to "Plum",
    "#4F7FA6" to "Slate Blue",
    "#639A67" to "Sage",
    "#2F8F83" to "Teal",
    "#C9930A" to "Gold",
    "#C65D4E" to "Coral"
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
