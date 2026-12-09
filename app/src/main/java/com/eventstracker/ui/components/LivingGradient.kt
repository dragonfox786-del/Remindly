package com.eventstracker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import java.time.LocalDate

/** True when the next occurrence of [event] is today. */
fun isEventToday(event: Event): Boolean =
    EventDateUtils.nextOccurrenceDate(event) == LocalDate.now()

/**
 * Slowly shifting mesh-like background: two radial blobs of [primary] / [secondary] whose
 * centres drift on 9s / 12s loops, over a soft diagonal wash. Everything is drawn in the
 * draw phase (no recomposition). Static when system animations are off.
 */
fun Modifier.livingGradient(
    primary: Color,
    secondary: Color,
    wash: Color = primary
): Modifier = composed {
    val animationsOn = rememberAnimationsEnabled()
    val transition = rememberInfiniteTransition(label = "livingGradient")
    val a = transition.animateFloat(
        initialValue = 0f,
        targetValue = if (animationsOn) 1f else 0f,
        animationSpec = if (animationsOn) infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Reverse) else tween(0),
        label = "gradientA"
    )
    val b = transition.animateFloat(
        initialValue = 0f,
        targetValue = if (animationsOn) 1f else 0f,
        animationSpec = if (animationsOn) infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Reverse) else tween(0),
        label = "gradientB"
    )
    this.drawBehind {
        val w = size.width
        val h = size.height
        val pa = a.value
        val pb = b.value
        val radius = maxOf(w, h) * 0.75f
        // Diagonal wash whose end points slide a little.
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(wash.copy(alpha = 0.22f), Color.Transparent, wash.copy(alpha = 0.12f)),
                start = Offset(w * (0.1f * pb), 0f),
                end = Offset(w * (1f - 0.1f * pa), h)
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.55f), Color.Transparent),
                center = Offset(w * (0.15f + 0.55f * pa), h * (0.15f + 0.45f * pb)),
                radius = radius
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.32f), Color.Transparent),
                center = Offset(w * (0.9f - 0.5f * pb), h * (0.95f - 0.55f * pa)),
                radius = radius * 0.8f
            )
        )
    }
}
