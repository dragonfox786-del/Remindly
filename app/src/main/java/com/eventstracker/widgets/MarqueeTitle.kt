package com.eventstracker.widgets

import android.content.Context
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.unit.ColorProvider
import com.eventstracker.R

/**
 * Single-line title that scrolls (marquee, 3 loops then stops) when it does not fit. Glance Text
 * cannot marquee, so this is a RemoteViews TextView. Only one per widget can scroll (it needs focus).
 */
@Composable
internal fun MarqueeTitle(
    context: Context,
    text: String,
    color: ColorProvider,
    textSizeSp: Float,
    modifier: GlanceModifier
) {
    val views = RemoteViews(context.packageName, R.layout.widget_marquee_title).apply {
        setTextViewText(R.id.widget_marquee_title, text)
        setTextColor(R.id.widget_marquee_title, color.getColor(context).toArgb())
        setTextViewTextSize(R.id.widget_marquee_title, TypedValue.COMPLEX_UNIT_SP, textSizeSp)
    }
    AndroidRemoteViews(remoteViews = views, modifier = modifier)
}
