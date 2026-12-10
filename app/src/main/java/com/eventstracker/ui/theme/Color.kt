package com.eventstracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory

// ---------------------------------------------------------------------------------------------
// Pastel-organic palette.
//
// Source strip: indigo #7479F9, lime #CCFE82, blush #FFD8E5, sky #CCE6FB,
// lavender #E1E1FE, mist #E3E1ED. The pastels are used as soft surfaces/tiles;
// glyphs, dots and bars use deepened variants of the same families so contrast
// stays strong on light surfaces, and dark surfaces use deepened tints of the
// same hues with light accents (never pastel text on a pastel surface).
// Indigo is the primary CTA accent. Custom per-event colors still win via
// [resolveEventAccentColor].
// ---------------------------------------------------------------------------------------------

val PastelIndigo = Color(0xFF777B9C)
val PastelLime = Color(0xFFDCE8B4)
val PastelBlush = Color(0xFFF2DCE2)
val PastelSky = Color(0xFFDCE7EF)
val PastelLavender = Color(0xFFE5E4EF)
val PastelMist = Color(0xFFE9E7E1)

/** Strong ink used on pastel (light) containers. */
val PastelInk = Color(0xFF292A32)

// Deepened variants of the pastel families, for text/dots/bars on light surfaces.
val IndigoStrong = Color(0xFF626783)
val BlushStrong = Color(0xFFAD657C)
val SkyStrong = Color(0xFF587D98)
val LavenderStrong = Color(0xFF73758F)
val LimeStrong = Color(0xFF687B3C)
val MistStrong = Color(0xFF77766F)

// Legacy category names kept for callers (notifications, onboarding, splash…).
// Values now point at the deepened pastel families above.
val BirthdayOrange = BlushStrong
val BirthdayPink = Color(0xFFDB5B84)
val AnniversaryPurple = IndigoStrong
val OtherBlue = SkyStrong
val OtherGreen = LimeStrong
private val FavoriteGoldLight = Color(0xFF9A6B07)
/** Lighter gold for dark surfaces (about 7.6:1 on SurfaceDark; the light gold was ~3.5:1). */
private val FavoriteGoldDark = Color(0xFFE0A93B)

/** Theme-aware favourite gold: deep gold on light surfaces, lighter gold on dark ones. */
val FavoriteGold: Color
    @Composable get() =
        if (MaterialTheme.colorScheme.background.luminance() < 0.5f) FavoriteGoldDark else FavoriteGoldLight

// Light scheme: neutral near-white background/surfaces, indigo primary,
// pastel containers carrying their deep-ink on-colors.
val PrimaryLight = IndigoStrong // white on it is 5.5:1 (PastelIndigo was 4.1:1)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = PastelLavender
val OnPrimaryContainerLight = Color(0xFF2E2F6B)
val SecondaryLight = Color(0xFF3B7DB8)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = PastelSky
val OnSecondaryContainerLight = Color(0xFF14476E)
val TertiaryLight = BlushStrong
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = PastelBlush
val OnTertiaryContainerLight = Color(0xFF701A3C)
val BackgroundLight = Color(0xFFF5F3EE)
val OnBackgroundLight = PastelInk
val SurfaceLight = Color(0xFFFFFEFB)
val OnSurfaceLight = PastelInk
val SurfaceVariantLight = Color(0xFFEDEAE3)
val OnSurfaceVariantLight = Color(0xFF5B5A6B)
val OutlineLight = Color(0xFF827F76)
val OutlineVariantLight = Color(0xFFE4E0D7)
val ErrorLight = Color(0xFFB3261E)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFF9DEDC)
val OnErrorContainerLight = Color(0xFF410E0B)

// Dark scheme: deep indigo-charcoal surfaces tinted per role, lightened
// indigo primary, pastel hues only as deep containers with light text.
val PrimaryDark = Color(0xFFB7B9D3)
val OnPrimaryDark = Color(0xFF1E1F4D)
val PrimaryContainerDark = Color(0xFF36394D)
val OnPrimaryContainerDark = PastelLavender
val SecondaryDark = Color(0xFF9ED1F7)
val OnSecondaryDark = Color(0xFF173F5F)
val SecondaryContainerDark = Color(0xFF2D414E)
val OnSecondaryContainerDark = PastelSky
val TertiaryDark = Color(0xFFFFAFCC)
val OnTertiaryDark = Color(0xFF5E1E36)
val TertiaryContainerDark = Color(0xFF49323B)
val OnTertiaryContainerDark = PastelBlush
val BackgroundDark = Color(0xFF17171D)
val OnBackgroundDark = Color(0xFFF2F0FA)
val SurfaceDark = Color(0xFF202027)
val OnSurfaceDark = Color(0xFFF2F0FA)
val SurfaceVariantDark = Color(0xFF2C2B34)
val OnSurfaceVariantDark = Color(0xFFC9C5DE)
val OutlineDark = Color(0xFF9A95B5)
val OutlineVariantDark = Color(0xFF41404A)
val ErrorDark = Color(0xFFF2B8B5)
val OnErrorDark = Color(0xFF601410)
val ErrorContainerDark = Color(0xFF8C1D18)
val OnErrorContainerDark = Color(0xFFF9DEDC)

/**
 * Deterministic category colours: [soft] is the pastel tile/container surface,
 * [strong] is the readable accent for dots/bars/icons, [onSoft] is the ink that
 * stays readable on [soft]. Dark variants are deepened tints of the same hues.
 */
data class CategoryPalette(val soft: Color, val strong: Color, val onSoft: Color)

fun categoryPalette(category: EventCategory, darkTheme: Boolean = false): CategoryPalette =
    if (darkTheme) {
        when (category) {
            EventCategory.BIRTHDAY -> CategoryPalette(
                soft = Color(0xFF49323B), strong = Color(0xFFE5B7C5), onSoft = Color(0xFFF2DCE2)
            )
            EventCategory.ANNIVERSARY -> CategoryPalette(
                soft = Color(0xFF36394D), strong = Color(0xFFB7B9D3), onSoft = Color(0xFFE5E4EF)
            )
            EventCategory.OTHER -> CategoryPalette(
                soft = Color(0xFF2D414E), strong = Color(0xFFA9C5D8), onSoft = Color(0xFFDCE7EF)
            )
        }
    } else {
        when (category) {
            EventCategory.BIRTHDAY -> CategoryPalette(
                soft = PastelBlush, strong = BlushStrong, onSoft = Color(0xFF701A3C)
            )
            EventCategory.ANNIVERSARY -> CategoryPalette(
                soft = PastelLavender, strong = IndigoStrong, onSoft = Color(0xFF2E2F6B)
            )
            EventCategory.OTHER -> CategoryPalette(
                soft = PastelSky, strong = SkyStrong, onSoft = Color(0xFF14476E)
            )
        }
    }

/** Strong, readable category accent. Pair with [categoryPalette]'s soft surface for tiles. */
fun categoryColor(category: EventCategory, darkTheme: Boolean = false): Color =
    categoryPalette(category, darkTheme).strong

/** Lime family reserved for favourites/count-up accents. */
fun favoritePalette(darkTheme: Boolean = false): CategoryPalette =
    if (darkTheme) {
        CategoryPalette(
            soft = Color(0xFF3A4430), strong = Color(0xFFC8D8A0), onSoft = Color(0xFFE0E8C9)
        )
    } else {
        CategoryPalette(
            soft = PastelLime, strong = LimeStrong, onSoft = Color(0xFF2E3B06)
        )
    }

/** Soft pastel tile colours in deterministic rotation (light, then deep-dark variants). */
val PastelTileColorsLight: List<Color> = listOf(
    PastelSky, PastelLavender, PastelBlush, PastelLime, PastelMist
)

val PastelTileColorsDark: List<Color> = listOf(
    Color(0xFF2D414E), Color(0xFF36394D), Color(0xFF49323B), Color(0xFF3A4430), Color(0xFF35343C)
)

fun pastelTileColor(index: Int, darkTheme: Boolean = false): Color {
    val palette = if (darkTheme) PastelTileColorsDark else PastelTileColorsLight
    return palette[Math.floorMod(index, palette.size)]
}

val EVENT_PRESET_ICONS: List<String> = listOf(
    "🎂", "💍", "🎉", "❤️", "🎁", "🎈", "🎓", "✈️",
    "💼", "🏠", "👶", "🏆", "🩺", "📅", "⭐", "🎵"
)

/** User-pickable accent swatches: deepened pastel families so each circle reads on white. */
val EVENT_PRESET_COLORS: List<Pair<String, String>> = listOf(
    "#5E63E6" to "Indigo",
    "#6E8F14" to "Lime",
    "#C2456F" to "Blush",
    "#3B7DB8" to "Sky",
    "#8B84C7" to "Lavender",
    "#77738F" to "Mist",
    "#D95F4B" to "Coral",
    "#9A6B07" to "Gold"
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
 * or falling back to its deterministic category colour.
 */
fun resolveEventAccentColor(event: Event): Color {
    val fallback = categoryColor(event.category)
    return parseHexColor(event.color, fallback)
}
