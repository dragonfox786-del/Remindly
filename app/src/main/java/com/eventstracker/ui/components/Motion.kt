package com.eventstracker.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** True unless the user turned system animations off (animator duration scale == 0). */
fun Context.areAnimationsEnabled(): Boolean = try {
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
} catch (_: Throwable) {
    true
}

/** Use to skip infinite / purely decorative animations when reduced motion is requested. */
@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.areAnimationsEnabled() }
}
