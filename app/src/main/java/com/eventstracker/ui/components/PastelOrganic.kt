package com.eventstracker.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.ui.theme.CategoryPalette
import com.eventstracker.ui.theme.PastelInk
import com.eventstracker.ui.theme.PastelLime
import com.eventstracker.ui.theme.categoryPalette
import com.eventstracker.ui.theme.parseHexColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Flower/scallop outline: a softly petalled disc. Used for small badges and
 * date cells where a scalloped seal reads better than a plain circle.
 */
class ScallopShape(
    private val lobes: Int = 10,
    private val amplitude: Float = 0.045f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        // Elliptical scallop: disc-like on square cells, a wavy pill on wide badges.
        val rx = size.width / 2f / (1f + amplitude)
        val ry = size.height / 2f / (1f + amplitude)
        val steps = 120
        val path = Path()
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2f * PI.toFloat())
            val wobble = 1f + amplitude * cos(lobes * t)
            val x = cx + rx * wobble * cos(t)
            val y = cy + ry * wobble * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Decorative pastel wash for [OrganicBlob]s: full [lightAlpha] on light surfaces,
 * about a third of it on dark ones so blobs read as soft texture, not paint.
 */
@Composable
fun pastelWash(color: Color, lightAlpha: Float): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return color.copy(alpha = if (dark) lightAlpha * 0.35f else lightAlpha)
}

/**
 * Soft organic blob surface for decorative areas and tiles. Vector-only,
 * reuses the gentle lobed [BlobShape] from Expressive.kt.
 */
@Composable
fun OrganicBlob(
    modifier: Modifier = Modifier,
    color: Color,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit = {}
) {
    Box(
        modifier = modifier.clip(BlobShape(lobes = 8, amplitude = 0.06f)).background(color),
        contentAlignment = contentAlignment
    ) {
        content()
    }
}

/**
 * Icon/emoji tile in a pastel container with an organic blob outline.
 * Foreground colour defaults by container luminance (dark ink on pastels,
 * white on deep containers) so contrast never relies on the caller remembering.
 */
@Composable
fun PastelIconTile(
    modifier: Modifier = Modifier,
    emoji: String? = null,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color? = null,
    size: Dp = 48.dp,
    shape: Shape = BlobShape(lobes = 8, amplitude = 0.05f)
) {
    val foreground = contentColor ?: if (containerColor.luminance() > 0.45f) {
        PastelInk
    } else {
        Color.White
    }
    Surface(
        modifier = modifier.size(size),
        shape = shape,
        color = containerColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                emoji != null -> Text(
                    text = emoji,
                    style = MaterialTheme.typography.titleLarge
                )
                icon != null -> Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(size * 0.48f)
                )
            }
        }
    }
}

/**
 * Small scalloped seal badge for a short label (count, "TODAY", category tag).
 * Keep labels short: the scallop outline is disc-based.
 */
@Composable
fun ScallopBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = PastelLime,
    contentColor: Color? = null,
    icon: ImageVector? = null
) {
    val foreground = contentColor ?: if (containerColor.luminance() > 0.45f) {
        PastelInk
    } else {
        Color.White
    }
    Surface(
        modifier = modifier,
        shape = ScallopShape(lobes = 12, amplitude = 0.04f),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Theme-aware deterministic palette for [category]. */
@Composable
fun rememberCategoryPalette(category: EventCategory): CategoryPalette {
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return categoryPalette(category, darkTheme)
}

/**
 * Readable category accent, honouring a valid custom hex when supplied.
 * Deterministic per category otherwise (see [categoryPalette]).
 */
@Composable
fun CategoryColor(category: EventCategory, customHex: String? = null): Color {
    val palette = rememberCategoryPalette(category)
    if (customHex.isNullOrBlank()) return palette.strong
    return parseHexColor(customHex, palette.strong)
}

/**
 * Calendar day cell with pastel-organic identity: selected days get a scallop
 * seal filled with the primary indigo, today gets a soft blob in the primary
 * container with an indigo outline, ordinary days stay quiet rounded cells.
 * Event dots keep their (strong) category/custom colours; the overflow count
 * sits in a lime scallop badge with dark ink for contrast in both themes.
 */
@Composable
fun CalendarDateIndicator(
    day: Int,
    isSelected: Boolean,
    isToday: Boolean,
    dotColors: List<Color>,
    eventCount: Int,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val animationsEnabled = rememberAnimationsEnabled()
    // The selected seal grows in / shrinks out with a spring unless reduced motion is enabled.
    val selection by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (animationsEnabled) spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ) else tween(0),
        label = "daySelection"
    )
    val baseColor by animateColorAsState(
        targetValue = if (isToday) scheme.primaryContainer else scheme.surfaceVariant.copy(alpha = 0.45f),
        animationSpec = tween(if (animationsEnabled) RemindlyMotion.Micro else 0),
        label = "dayBase"
    )
    val numberColor by animateColorAsState(
        targetValue = when {
            isSelected -> scheme.onPrimary
            isToday -> scheme.onPrimaryContainer
            else -> scheme.onSurface
        },
        animationSpec = tween(if (animationsEnabled) RemindlyMotion.Micro else 0),
        label = "dayNumber"
    )
    val baseShape = if (isToday) BlobShape(lobes = 8, amplitude = 0.04f) else RoundedCornerShape(16.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pressScale(0.96f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(baseShape)
                .background(baseColor)
                .then(
                    if (isToday && !isSelected) {
                        Modifier.border(
                            width = 1.5.dp,
                            color = scheme.primary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    } else {
                        Modifier
                    }
                )
        )
        // Morphing selection pill (scallop seal) drawn above the base cell.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = 0.55f + 0.45f * selection
                    scaleX = scale
                    scaleY = scale
                    alpha = selection.coerceIn(0f, 1f)
                }
                .clip(ScallopShape(lobes = 10, amplitude = 0.05f))
                .background(scheme.primary)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .clickable(role = Role.Button) {
                    haptics.tick()
                    onClick()
                }
                .semantics { this.contentDescription = contentDescription; selected = isSelected },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = day.toString(),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                    color = numberColor,
                    maxLines = 1
                )
                if (dotColors.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        dotColors.forEach { dotColor ->
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(if (isSelected) scheme.onPrimary else dotColor)
                            )
                        }
                    }
                }
            }
        }
        if (eventCount > 3) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(17.dp)
                    .clip(ScallopShape(lobes = 10, amplitude = 0.06f))
                    .background(PastelLime),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (eventCount > 9) "9+" else eventCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize * 0.8f,
                        lineHeight = MaterialTheme.typography.labelSmall.lineHeight * 0.8f
                    ),
                    fontWeight = FontWeight.Bold,
                    color = PastelInk,
                    maxLines = 1
                )
            }
        }
    }
}
