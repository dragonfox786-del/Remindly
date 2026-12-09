package com.eventstracker.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Heart icon that fills (outline -> filled, inactive -> active colour) and pops with a springy
 * 1 -> 1.3 -> 1 scale when [isFavorite] changes after the first composition. With reduced
 * motion the colour/shape change is instant and there is no pop.
 */
@Composable
fun AnimatedFavoriteIcon(
    isFavorite: Boolean,
    activeTint: Color,
    inactiveTint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    contentDescription: String? = null
) {
    val animationsOn = rememberAnimationsEnabled()
    val scale = remember { Animatable(1f) }
    var lastValue by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite) {
        if (isFavorite != lastValue) {
            lastValue = isFavorite
            if (animationsOn) {
                scale.snapTo(1f)
                scale.animateTo(1.3f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh))
                scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
            } else {
                scale.snapTo(1f)
            }
        }
    }
    val tint by animateColorAsState(
        targetValue = if (isFavorite) activeTint else inactiveTint,
        animationSpec = tween(if (animationsOn) RemindlyMotion.Standard else 0),
        label = "favoriteHeartTint"
    )
    Icon(
        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
    )
}

/** Duration of the list-item exit animation played before an event is actually deleted. */
const val DeleteExitMillis = 300

/**
 * Plays the exit animation for a deleted list item before running the real delete.
 * Hold one per screen; wrap each item in [RemovableItem] with `visible = state.removingId != id`.
 */
@Stable
class RemovalState internal constructor(
    private val scope: CoroutineScope,
    private val animationsOn: Boolean
) {
    var removingId: Long? by mutableStateOf(null)
        private set

    /** Animates item [id] out, then runs [action] (the real delete). Immediate under reduced motion. */
    fun remove(id: Long, action: () -> Unit) {
        if (!animationsOn) {
            action()
            return
        }
        removingId = id
        scope.launch {
            delay(DeleteExitMillis + 40L)
            action()
        }
    }
}

@Composable
fun rememberRemovalState(): RemovalState {
    val scope = rememberCoroutineScope()
    val animationsOn = rememberAnimationsEnabled()
    return remember(scope, animationsOn) { RemovalState(scope, animationsOn) }
}

/** Fade + shrink exit wrapper; [modifier] (e.g. animateItemPlacement) is applied to the wrapper. */
@Composable
fun RemovableItem(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        exit = fadeOut(tween(DeleteExitMillis)) + shrinkVertically(tween(DeleteExitMillis))
    ) {
        content()
    }
}
