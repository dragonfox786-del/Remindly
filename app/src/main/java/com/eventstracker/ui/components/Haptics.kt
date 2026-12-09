package com.eventstracker.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView

/** Small semantic haptics: a light tick, a success confirm and a failure/destructive reject. */
@Stable
class Haptics(
    private val view: View,
    private val compose: HapticFeedback
) {
    /** Light tick for taps, toggles and selection. */
    fun tick() {
        compose.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    /** Positive outcome (save, favourite on). */
    fun confirm() {
        if (Build.VERSION.SDK_INT >= 30) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            compose.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    /** Negative / destructive outcome (delete, error). */
    fun reject() {
        if (Build.VERSION.SDK_INT >= 30) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
        } else {
            compose.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    val compose = LocalHapticFeedback.current
    return remember(view, compose) { Haptics(view, compose) }
}
