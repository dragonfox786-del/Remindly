package com.eventstracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventstracker.ui.theme.PastelBlush
import com.eventstracker.ui.theme.PastelIndigo
import com.eventstracker.ui.theme.PastelLime
import com.eventstracker.ui.theme.PastelSky
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class ParticleStyle { Confetti, Hearts }

private val ParticlePalette = listOf(
    PastelIndigo,
    PastelLime,
    PastelBlush,
    PastelSky,
    Color(0xFFFFB3C7),
    Color(0xFFB9BCFF)
)

private class Particle(
    val x: Float,
    val delay: Float,
    val drift: Float,
    val speed: Float,
    val size: Float,
    val rotation: Float,
    val spin: Float,
    val phase: Float,
    val round: Boolean,
    val color: Color
)

private fun makeParticles(count: Int, seed: Int): List<Particle> {
    val random = Random(seed)
    return List(count) { i ->
        Particle(
            x = random.nextFloat(),
            delay = random.nextFloat() * 0.45f,
            drift = (random.nextFloat() - 0.5f) * 0.25f,
            speed = 0.75f + random.nextFloat() * 0.5f,
            size = 0.6f + random.nextFloat() * 0.8f,
            rotation = random.nextFloat() * 360f,
            spin = (random.nextFloat() - 0.5f) * 720f,
            phase = random.nextFloat() * (2f * PI.toFloat()),
            round = i % 3 == 0,
            color = ParticlePalette[random.nextInt(ParticlePalette.size)]
        )
    }
}

private fun heartPath(size: Float): Path {
    val s = size
    return Path().apply {
        moveTo(0f, s * 0.35f)
        cubicTo(-s * 0.9f, -s * 0.35f, -s * 0.35f, -s * 0.95f, 0f, -s * 0.35f)
        cubicTo(s * 0.35f, -s * 0.95f, s * 0.9f, -s * 0.35f, 0f, s * 0.35f)
        close()
    }
}

private fun DrawScope.drawParticles(
    particles: List<Particle>,
    progress: Float,
    style: ParticleStyle,
    baseSizePx: Float
) {
    val w = size.width
    val h = size.height
    for (p in particles) {
        val t = ((progress - p.delay) / (1f - p.delay)).coerceIn(0f, 1f)
        if (t <= 0f || t >= 1f) continue
        val fadeIn = (t / 0.12f).coerceIn(0f, 1f)
        val fadeOut = ((1f - t) / 0.25f).coerceIn(0f, 1f)
        val alpha = fadeIn * fadeOut
        when (style) {
            ParticleStyle.Confetti -> {
                val x = (p.x + p.drift * t) * w + sin(t * 9f + p.phase) * baseSizePx
                val y = (-0.08f + t * 1.15f * p.speed) * h
                val s = baseSizePx * p.size
                rotate(p.rotation + p.spin * t, pivot = Offset(x, y)) {
                    if (p.round) {
                        drawCircle(p.color.copy(alpha = alpha), radius = s * 0.5f, center = Offset(x, y))
                    } else {
                        drawRect(
                            p.color.copy(alpha = alpha),
                            topLeft = Offset(x - s * 0.5f, y - s * 0.25f),
                            size = Size(s, s * 0.5f)
                        )
                    }
                }
            }
            ParticleStyle.Hearts -> {
                val x = p.x * w + sin(t * 6f + p.phase) * baseSizePx * 1.5f
                val y = (1.05f - t * 1.15f * p.speed) * h
                val s = baseSizePx * 1.4f * p.size
                val path = heartPath(s)
                translateAndFill(path, Offset(x, y), p.color.copy(alpha = alpha * 0.85f), p.rotation * 0.08f - 4f)
            }
        }
    }
}

private fun DrawScope.translateAndFill(path: Path, at: Offset, color: Color, degrees: Float) {
    rotate(degrees, pivot = at) {
        translate(at.x, at.y) {
            drawPath(path, color)
        }
    }
}

/**
 * Draws a lightweight Canvas particle effect (confetti or floating hearts, no assets, no
 * libraries) over the content. With [loop] false it plays once for [durationMillis] each time
 * [trigger] changes while [active], then stops; with [loop] true it keeps going gently.
 * Does nothing when system animations are disabled.
 */
fun Modifier.celebrate(
    active: Boolean,
    style: ParticleStyle = ParticleStyle.Confetti,
    loop: Boolean = false,
    trigger: Any? = Unit,
    particleCount: Int = 40,
    durationMillis: Int = 3600
): Modifier {
    if (!active) return this
    return composed {
        val animationsOn = rememberAnimationsEnabled()
        val particles = remember(particleCount) { makeParticles(particleCount, seed = particleCount * 31 + style.ordinal) }
        val progress = remember { Animatable(0f) }
        LaunchedEffect(trigger, loop, animationsOn) {
            if (!animationsOn) return@LaunchedEffect
            progress.snapTo(0f)
            if (loop) {
                progress.animateTo(
                    1f,
                    infiniteRepeatable(tween(durationMillis, easing = LinearEasing), RepeatMode.Restart)
                )
            } else {
                progress.animateTo(1f, tween(durationMillis, easing = LinearEasing))
            }
        }
        this.drawWithContent {
            drawContent()
            val p = progress.value
            if (animationsOn && p > 0f && p < 1f) {
                drawParticles(particles, p, style, 7.dp.toPx())
            }
        }
    }
}

/** Full-size particle overlay for use inside a Box (e.g. after saving). */
@Composable
fun CelebrationOverlay(
    modifier: Modifier = Modifier,
    trigger: Any? = Unit,
    style: ParticleStyle = ParticleStyle.Confetti,
    particleCount: Int = 40,
    durationMillis: Int = 2400
) {
    val animationsOn = rememberAnimationsEnabled()
    if (!animationsOn) return
    val particles = remember(particleCount) { makeParticles(particleCount, seed = 7 + particleCount) }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis, easing = LinearEasing))
    }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p > 0f && p < 1f) drawParticles(particles, p, style, 7.dp.toPx())
    }
}

/**
 * Soft pulsing glow ring around a rounded shape, used to mark "today" cards.
 * The pulse is skipped (static ring) when system animations are off.
 */
fun Modifier.softGlowRing(
    active: Boolean,
    color: Color,
    cornerRadius: Dp = 28.dp
): Modifier {
    if (!active) return this
    return composed {
        val animationsOn = rememberAnimationsEnabled()
        val transition = rememberInfiniteTransition(label = "glowRing")
        val pulse = transition.animateFloat(
            initialValue = 0.35f,
            targetValue = if (animationsOn) 0.9f else 0.35f,
            animationSpec = if (animationsOn) infiniteRepeatable(tween(1800), RepeatMode.Reverse) else tween(0),
            label = "glowPulse"
        )
        this.drawBehind {
            val r = cornerRadius.toPx()
            val a = pulse.value
            // Feathered halo: many thin concentric strokes whose alpha falls off
            // quadratically, so the outer edge dissolves instead of ending in a hard line.
            val spread = 14.dp.toPx()
            val layers = 14
            val step = spread / layers
            for (i in 0 until layers) {
                val inset = step * (i + 0.5f)
                val falloff = 1f - (i + 1f) / (layers + 1f)
                drawRoundRect(
                    color = color.copy(alpha = 0.16f * a * falloff * falloff),
                    topLeft = Offset(-inset, -inset),
                    size = Size(size.width + inset * 2, size.height + inset * 2),
                    cornerRadius = CornerRadius(r + inset),
                    style = Stroke(width = step + 0.5f)
                )
            }
            drawRoundRect(
                color = color.copy(alpha = 0.45f * a),
                size = size,
                cornerRadius = CornerRadius(r),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}
