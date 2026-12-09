package com.eventstracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Scales the content down slightly while a pointer is held on it. The press is observed
 * without consuming events (so a sibling/child clickable still works) and the scale is
 * applied in the graphicsLayer, so nothing recomposes while it animates.
 */
fun Modifier.pressScale(pressedScale: Float = 0.95f): Modifier = composed {
    if (!rememberAnimationsEnabled()) return@composed this
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    this
        .graphicsLayer {
            val s = scale.value
            scaleX = s
            scaleY = s
        }
        .pointerInput(pressedScale) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                scope.launch {
                    scale.animateTo(
                        pressedScale,
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                    )
                }
                waitForUpOrCancellation()
                scope.launch {
                    scale.animateTo(
                        1f,
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
                    )
                }
            }
        }
}

private const val STAGGER_STEP_MS = 40L
private const val STAGGER_MAX_INDEX = 8

/**
 * One-time fade + slight slide-up on first appearance, delayed ~40ms per index (capped).
 * The "already shown" flag is saveable, so lazy items that scroll out and back in (or
 * recompose) do not replay the animation.
 */
fun Modifier.staggeredAppear(index: Int): Modifier = composed {
    if (!rememberAnimationsEnabled()) return@composed this
    val shown = rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (shown.value) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown.value) {
            if (index < STAGGER_MAX_INDEX) delay(index.coerceAtLeast(0) * STAGGER_STEP_MS)
            progress.animateTo(1f, tween(durationMillis = 320))
            shown.value = true
        }
    }
    this.graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * 18.dp.toPx()
    }
}

/** Soft organic "cookie / flower" outline with gentle lobes. */
class BlobShape(
    private val lobes: Int = 8,
    private val amplitude: Float = 0.055f
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val base = minOf(size.width, size.height) / 2f / (1f + amplitude)
        val steps = 96
        val path = Path()
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * (2f * PI.toFloat())
            val r = base * (1f + amplitude * cos(lobes * t))
            val x = cx + r * cos(t)
            val y = cy + r * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Shared "is the floating dock visible" state. A NestedScrollConnection hosted above the
 * NavHost flips it: scrolling content down hides the dock, scrolling up shows it.
 */
@Stable
class DockVisibility {
    var visible by mutableStateOf(true)

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -DOCK_SCROLL_THRESHOLD) {
                visible = false
            } else if (available.y > DOCK_SCROLL_THRESHOLD) {
                visible = true
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (consumed.y < -DOCK_SCROLL_THRESHOLD) {
                visible = false
            } else if (consumed.y > DOCK_SCROLL_THRESHOLD) {
                visible = true
            }
            return Offset.Zero
        }
    }

    private companion object {
        const val DOCK_SCROLL_THRESHOLD = 2f
    }
}

val LocalDockVisibility = staticCompositionLocalOf<DockVisibility?> { null }

/** Bottom content padding so the last item can scroll above the floating dock. */
val DockClearance: Dp = 96.dp
