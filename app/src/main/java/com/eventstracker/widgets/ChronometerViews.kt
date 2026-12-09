package com.eventstracker.widgets

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.unit.ColorProvider
import com.eventstracker.R

/**
 * Live H:MM:SS countdown drawn by the launcher (Chronometer in count-down mode), so the app never
 * has to wake up to tick it. It keeps counting below zero, so the widget must be redrawn at the moment.
 */
internal object ChronometerViews {
    fun build(
        context: Context,
        momentMillis: Long,
        colorArgb: Int,
        textSizeSp: Float,
        centered: Boolean
    ): RemoteViews {
        // Width is match_parent: a wrap_content Chronometer inside Glance was measured to the width
        // of its sibling text (seen on device: 39px wide, digits clipped away), so callers must give
        // the container a width (fillMaxWidth / defaultWeight).
        val layout = if (centered) R.layout.widget_chronometer else R.layout.widget_chronometer_start
        val views = RemoteViews(context.packageName, layout)
        val base = SystemClock.elapsedRealtime() + (momentMillis - System.currentTimeMillis())
        views.setChronometer(R.id.widget_chronometer, base, null, true)
        views.setChronometerCountDown(R.id.widget_chronometer, true)
        views.setTextColor(R.id.widget_chronometer, colorArgb)
        views.setTextViewTextSize(R.id.widget_chronometer, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        return views
    }
}

/** Chronometer countdown to [momentMillis]; [color] is resolved for the current day/night mode. */
@Composable
internal fun CountdownChronometer(
    context: Context,
    momentMillis: Long,
    color: ColorProvider,
    textSizeSp: Float,
    modifier: GlanceModifier,
    centered: Boolean
) {
    AndroidRemoteViews(
        remoteViews = ChronometerViews.build(
            context,
            momentMillis,
            color.getColor(context).toArgb(),
            textSizeSp,
            centered
        ),
        modifier = modifier
    )
}
