package com.eventstracker.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.color.ColorProvider as DayNightColorProvider
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.text.FontWeight
import dagger.hilt.android.EntryPointAccessors
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.eventstracker.MainActivity
import com.eventstracker.R
import com.eventstracker.domain.model.Event
import com.eventstracker.ui.theme.PastelInk
import com.eventstracker.ui.theme.categoryPalette
import com.eventstracker.ui.theme.parseHexColor

/** Shared pastel container / text colours for all Remindly widgets. */
internal object WidgetColors {
    val container: ColorProvider =
        DayNightColorProvider(day = Color(0xFFF4F2FB), night = Color(0xFF2A2740))
    val ink: ColorProvider =
        DayNightColorProvider(day = PastelInk, night = Color(0xFFF1EEFF))
    val subInk: ColorProvider =
        DayNightColorProvider(day = Color(0xFF5F5B73), night = Color(0xFFB9B5D0))
    val rowCard: ColorProvider =
        DayNightColorProvider(day = Color(0xAAFFFFFF), night = Color(0x22FFFFFF))
    val buttonScallop: ColorProvider =
        DayNightColorProvider(day = Color(0xFFE1E1FE), night = Color(0xFF34397A))
}

/** Scallop tint + readable text colour for an event (custom hex wins over category palette). */
internal data class WidgetAccent(val scallop: ColorProvider, val onScallop: ColorProvider)

internal fun accentFor(event: Event): WidgetAccent {
    val custom = parseHexColor(event.color, Color.Unspecified)
    if (custom != Color.Unspecified) {
        val text = if (custom.luminance() < 0.5f) Color.White else PastelInk
        return WidgetAccent(
            scallop = DayNightColorProvider(day = custom, night = custom),
            onScallop = DayNightColorProvider(day = text, night = text)
        )
    }
    val light = categoryPalette(event.category, darkTheme = false)
    val dark = categoryPalette(event.category, darkTheme = true)
    return WidgetAccent(
        scallop = DayNightColorProvider(day = light.soft, night = dark.soft),
        onScallop = DayNightColorProvider(day = light.onSoft, night = dark.onSoft)
    )
}

/** Scalloped badge (tinted vector drawn behind [content]). */
@Composable
internal fun ScallopBadge(
    tint: ColorProvider,
    size: Dp,
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_scallop),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            colorFilter = ColorFilter.tint(tint)
        )
        content()
    }
}

/** Event emoji on a category-tinted scallop. */
@Composable
internal fun EmojiBadge(event: Event, size: Dp, fontSize: TextUnit) {
    val accent = accentFor(event)
    ScallopBadge(tint = accent.scallop, size = size) {
        Text(
            text = event.effectiveIcon(),
            style = TextStyle(fontSize = fontSize, color = accent.onScallop)
        )
    }
}

internal fun openEventAction(context: Context, eventId: Long): Action {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = "com.eventstracker.OPEN_EVENT_$eventId"
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_OPEN_EVENT_ID, eventId)
    }
    return actionStartActivity(intent)
}

/** True while the app lock is on: widgets must not reveal event details. Fails open to "not locked" only if DI is unavailable. */
internal fun isWidgetLocked(context: Context): Boolean = runCatching {
    EntryPointAccessors.fromApplication(
        context.applicationContext,
        EventWidget.WidgetEntryPoint::class.java
    ).appLockManager().isEnabled
}.getOrDefault(false)

/** Neutral placeholder shown by every widget while the app lock is on; tapping opens the app (and its lock screen). */
@Composable
internal fun LockedWidgetContent(context: Context) {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(WidgetColors.container)
            .padding(12.dp)
            .clickable(actionStartActivity(intent)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = "\uD83D\uDD12", style = TextStyle(fontSize = 22.sp, color = WidgetColors.ink))
        Text(
            text = "Remindly",
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = WidgetColors.ink)
        )
        Text(
            text = "Unlock app to view",
            style = TextStyle(fontSize = 11.sp, color = WidgetColors.subInk)
        )
    }
}
