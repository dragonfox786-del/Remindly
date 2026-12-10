package com.eventstracker.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Friendly pastel blob "character": an [OrganicBlob] with two eyes that blink now and then,
 * a small smile, and a gentle float. Motion is skipped when system animations are off.
 */
@Composable
fun BlobCharacter(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
    eyeColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val animationsOn = rememberAnimationsEnabled()
    val transition = rememberInfiniteTransition(label = "blobCharacter")
    val float = transition.animateFloat(
        initialValue = if (animationsOn) -1f else 0f,
        targetValue = if (animationsOn) 1f else 0f,
        animationSpec = infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "blobFloat"
    )
    val blink = transition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            if (animationsOn) keyframes {
                durationMillis = 4200
                1f at 0
                1f at 3800
                0.08f at 3920
                1f at 4040
            } else tween(4200),
            RepeatMode.Restart
        ),
        label = "blobBlink"
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                translationY = float.value * 5.dp.toPx()
                val squash = 1f + float.value * 0.015f
                scaleX = squash
                scaleY = 2f - squash
            },
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        OrganicBlob(modifier = Modifier.fillMaxSize(), color = color)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val eyeW = w * 0.075f
            val eyeH = w * 0.11f * (if (animationsOn) blink.value else 1f)
            val eyeY = h * 0.44f
            for (cx in listOf(w * 0.36f, w * 0.64f)) {
                drawRoundRect(
                    color = eyeColor,
                    topLeft = Offset(cx - eyeW / 2f, eyeY - eyeH / 2f),
                    size = Size(eyeW, eyeH),
                    cornerRadius = CornerRadius(eyeW / 2f)
                )
            }
            // Smile: a short arc under the eyes.
            drawArc(
                color = eyeColor,
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.43f, h * 0.52f),
                size = Size(w * 0.14f, h * 0.10f),
                style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
            )
        }
    }
}
