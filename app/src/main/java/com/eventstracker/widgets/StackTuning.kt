package com.eventstracker.widgets

import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * Stack widget card sizes. Release builds always use the defaults; debuggable builds read
 * overrides set over adb (DebugLabReceiver SET_STACK) so card layout can be tuned on a real
 * launcher without rebuilding. Only values RemoteViews can change at runtime live here
 * (auto-size limits are XML-only).
 */
internal object StackTuning {
    data class Values(
        /** Max rendered width of one name piece, see [TitleChunks.width]. */
        val fits: Double = TitleChunks.FITS,
        /** Time each name piece stays before the next slides in. */
        val flipMs: Int = 2200,
        val padHorizontalDp: Int = 8,
        val padVerticalDp: Int = 12,
        val emojiSp: Float = 28f
    )

    private const val PREFS = "stack_widget_tuning"

    fun values(context: Context): Values {
        val defaults = Values()
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return defaults
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Values(
            fits = p.getFloat("fits", defaults.fits.toFloat()).toDouble(),
            flipMs = p.getInt("flipMs", defaults.flipMs),
            padHorizontalDp = p.getInt("padH", defaults.padHorizontalDp),
            padVerticalDp = p.getInt("padV", defaults.padVerticalDp),
            emojiSp = p.getFloat("emojiSp", defaults.emojiSp)
        )
    }

    /** Debug only: stores overrides; null leaves a value unchanged. [reset] clears all first. */
    fun set(
        context: Context,
        reset: Boolean,
        fits: Float?,
        flipMs: Int?,
        padH: Int?,
        padV: Int?,
        emojiSp: Float?
    ): Values {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().apply {
            if (reset) clear()
            fits?.let { putFloat("fits", it) }
            flipMs?.let { putInt("flipMs", it) }
            padH?.let { putInt("padH", it) }
            padV?.let { putInt("padV", it) }
            emojiSp?.let { putFloat("emojiSp", it) }
        }.commit()
        return values(context)
    }
}
