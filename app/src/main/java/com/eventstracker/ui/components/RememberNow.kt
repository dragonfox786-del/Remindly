package com.eventstracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * Current time that re-emits every second when [fast], otherwise every minute (aligned to the
 * minute). Ticking only runs while the lifecycle is at least STARTED.
 */
@Composable
fun rememberNowMillis(fast: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(fast, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val t = System.currentTimeMillis()
                now = t
                val period = if (fast) 1_000L else 60_000L
                delay(period - (t % period))
            }
        }
    }
    return now
}

/**
 * Renders [content] with the live detailed countdown text. The tick is read only inside this
 * composable, so just [content] recomposes each second, not the surrounding screen/list.
 */
@Composable
fun LiveCountdown(
    event: Event,
    zoneId: ZoneId = ZoneId.systemDefault(),
    content: @Composable (String) -> Unit
) {
    val fast = EventDateUtils.isWithinLiveCountdownWindow(event, System.currentTimeMillis(), zoneId)
    val now = rememberNowMillis(fast)
    content(EventDateUtils.getDetailedCountdownText(event, now, zoneId, withSeconds = true))
}
