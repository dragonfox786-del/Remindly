package com.eventstracker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Small editorial eyebrow label: short accent rule + letterspaced uppercase text.
 * Used for in-content headers instead of a default TopAppBar.
 */
@Composable
fun EditorialEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.4.sp),
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Small inset category accent used by event cards. It replaces full-bleed top
 * stripes with a restrained 44dp pill, centered 14dp below the card edge.
 */
@Composable
fun InsetCardAccent(
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 20.dp)
                .size(width = 26.dp, height = 3.dp)
                .clip(RoundedCornerShape(50))
                .background(color.copy(alpha = 0.78f))
        )
    }
}

/**
 * In-content page header replacing TopAppBar: eyebrow, serif title, helper subtitle,
 * and an optional trailing slot (search, today, icon tiles...).
 */
@Composable
fun PageHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val subtitleInDuration = if (animationsEnabled) RemindlyMotion.Standard else 0
    val subtitleOutDuration = if (animationsEnabled) RemindlyMotion.Micro else 0
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            EditorialEyebrow(text = eyebrow)
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge.copy(letterSpacing = (-0.65).sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                // Subtitle changes (e.g. switching Today / 15 Days) glide in instead of snapping.
                AnimatedContent(
                    targetState = subtitle,
                    transitionSpec = {
                        (fadeIn(tween(subtitleInDuration, delayMillis = if (animationsEnabled) 40 else 0)) +
                            slideInVertically(tween(subtitleInDuration)) { if (animationsEnabled) it / 4 else 0 })
                            .togetherWith(
                                fadeOut(tween(subtitleOutDuration)) +
                                    slideOutVertically(tween(subtitleOutDuration)) { if (animationsEnabled) -it / 4 else 0 }
                            )
                            .using(SizeTransform(clip = false))
                    },
                    label = "pageHeaderSubtitle"
                ) { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/** Section heading with optional helper text and a trailing text action. */
@Composable
fun SectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(letterSpacing = (-0.2).sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(text = actionLabel)
            }
        }
    }
}

/**
 * Accent tile holding an emoji or an icon, rendered through [PastelIconTile]
 * so callers inherit the organic blob outline. Pass [shape] to override
 * (EventCard's date rail does); [corner] is retained for source compatibility.
 * The accent is carried by the tinted background; foreground stays ink based
 * for contrast.
 */
@Composable
fun AccentTile(
    modifier: Modifier = Modifier,
    emoji: String? = null,
    icon: ImageVector? = null,
    accentColor: Color? = null,
    size: Dp = 48.dp,
    corner: Dp = 16.dp,
    shape: Shape? = null
) {
    val container = if (accentColor != null) {
        accentColor.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    PastelIconTile(
        modifier = modifier,
        emoji = emoji,
        icon = icon,
        containerColor = container,
        contentColor = if (accentColor != null) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        },
        size = size,
        shape = shape ?: BlobShape(lobes = 8, amplitude = 0.05f)
    )
}

/** Icon button rendered as a bordered organic-blob tile (header/search/back actions). */
@Composable
fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerColor: Color = MaterialTheme.colorScheme.surface
) {
    val haptics = rememberHaptics()
    Surface(
        onClick = { haptics.tick(); onClick() },
        modifier = modifier
            .pressScale()
            .size(48.dp)
            .semantics { this.contentDescription = contentDescription },
        shape = BlobShape(lobes = 8, amplitude = 0.045f),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

/** Small pill with an accent dot (or icon) and semibold ink text; used for countdowns/meta. */
@Composable
fun MetaPill(
    text: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    icon: ImageVector? = null
) {
    val dotColor = accentColor ?: MaterialTheme.colorScheme.primary
    val container = if (accentColor != null) {
        accentColor.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(percent = 50),
        color = container
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(dotColor)
                )
            }
            RollingText(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Purposeful empty state inside a bordered warm surface, with an optional primary action. */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    emoji: String? = null,
    icon: ImageVector? = null,
    accentColor: Color? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BlobCharacter(
                color = accentColor?.copy(alpha = 0.28f) ?: MaterialTheme.colorScheme.primaryContainer,
                size = 96.dp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onActionClick != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val haptics = rememberHaptics()
                Button(
                    onClick = { haptics.tick(); onActionClick() },
                    modifier = Modifier.pressScale().height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(text = actionLabel)
                }
            }
        }
    }
}
