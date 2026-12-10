package com.eventstracker.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.eventstracker.MainActivity
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** 1x1 (resizable to 2x1) countdown to a chosen event (or the next upcoming one). */
class CountdownWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, WIDE_SIZE))

    override val stateDefinition: GlanceStateDefinition<*>? = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = loadModel(
            context,
            id,
            getAppWidgetState(context, PreferencesGlanceStateDefinition, id)[KEY_EVENT_ID]
        )
        provideContent {
            // Glance 1.0 keeps a live session for a while and only recomposes on update(), without
            // re-running provideGlance. So the data must be reloaded from inside the composition,
            // keyed on the widget state (chosen event + refresh tick) that callers bump.
            val prefs = currentState<Preferences>()
            val selectedId = prefs[KEY_EVENT_ID]
            val tick = prefs[KEY_TICK]
            val model by produceState(initial, selectedId, tick) {
                value = loadModel(context, id, selectedId)
            }
            if (isWidgetLocked(context)) {
                LockedWidgetContent(context)
            } else {
                CountdownContent(context, model.event, model.date, model.display)
            }
        }
    }

    private class CountdownModel(
        val event: Event?,
        val date: LocalDate?,
        val display: CountdownDisplay?
    )

    private suspend fun loadModel(context: Context, id: GlanceId, selectedId: Long?): CountdownModel {
        val zoneId = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            EventWidget.WidgetEntryPoint::class.java
        )
        val events = entryPoint.eventRepository().getAllEventsOnce()

        val chosen = selectedId
            ?.let { sel -> events.firstOrNull { it.id == sel } }
            ?.let { it to EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
            ?.takeIf { !it.second.isBefore(today) }

        fun momentOf(event: Event, date: LocalDate): Long {
            val eventTime = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
            return EventDateUtils.occurrenceToInstantMillis(date.atTime(eventTime), zoneId)
        }

        // Automatic: pick by time (see CountdownPick), so a later event today is not hidden
        // behind one that already happened.
        val favoritesOnly = runCatching { entryPoint.settingsDataStore().widgetFavoritesOnly.first() }
            .getOrDefault(false)
        val next = chosen ?: CountdownPick.automatic(
            events
                .filter { !favoritesOnly || it.isFavorite }
                .map { it to EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                .filter { !it.second.isBefore(today) }
                .map { (event, date) ->
                    CountdownPick.Candidate(event, event.title, date, momentOf(event, date))
                },
            today,
            nowMillis
        )?.let { it.item to it.date }
        val momentMillis = next?.let { (event, date) -> momentOf(event, date) }
        val display = if (next != null && momentMillis != null) {
            CountdownFormat.compute(momentMillis, next.second, today, nowMillis)
        } else {
            null
        }

        runCatching {
            val nextChange = WidgetNextChange.countdownChange(momentMillis, nowMillis, zoneId)
            WidgetRefreshScheduler.report(
                context,
                WidgetRefreshScheduler.KIND_COUNTDOWN,
                GlanceAppWidgetManager(context).getAppWidgetId(id),
                nextChange,
                nowMillis,
                atEventMoment = nextChange == momentMillis
            )
        }
        return CountdownModel(next?.first, next?.second, display)
    }

    @Composable
    private fun DaysBadge(context: Context, event: Event, display: CountdownDisplay, size: androidx.compose.ui.unit.Dp) {
        val accent = accentFor(event)
        ScallopBadge(tint = accent.scallop, size = size) {
            when (display) {
                is CountdownDisplay.Today -> {
                    Text(text = "🎉", style = TextStyle(fontSize = 22.sp, color = accent.onScallop))
                }
                is CountdownDisplay.Hours -> {
                    Column(
                        modifier = GlanceModifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CountdownChronometer(
                            context = context,
                            momentMillis = display.momentMillis,
                            color = accent.onScallop,
                            textSizeSp = if (size >= 56.dp) 11f else 10f,
                            modifier = GlanceModifier.fillMaxWidth(),
                            centered = true
                        )
                        Text(
                            text = "left",
                            style = TextStyle(fontSize = 9.sp, color = accent.onScallop),
                            maxLines = 1
                        )
                    }
                }
                is CountdownDisplay.Days -> {
                    val days = display.days
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = days.toString(),
                            style = TextStyle(
                                fontSize = if (days >= 100) 16.sp else 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = accent.onScallop
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = if (days == 1) "day" else "days",
                            style = TextStyle(fontSize = 9.sp, color = accent.onScallop),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun CountdownContent(
        context: Context,
        event: Event?,
        date: LocalDate?,
        display: CountdownDisplay?
    ) {
        val wide = LocalSize.current.width >= 120.dp
        val click = if (event != null) {
            openEventAction(context, event.id)
        } else {
            actionStartActivity<MainActivity>()
        }
        val base = GlanceModifier
            .fillMaxSize()
            .background(WidgetColors.container)
            .cornerRadius(24.dp)
            .padding(8.dp)
            .clickable(click)

        if (event == null || display == null || date == null) {
            Column(
                modifier = base,
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "🎈", style = TextStyle(fontSize = 22.sp, color = WidgetColors.ink))
                Text(
                    text = "No upcoming",
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = WidgetColors.subInk,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 2
                )
            }
            return
        }

        if (wide) {
            Row(modifier = base, verticalAlignment = Alignment.CenterVertically) {
                DaysBadge(context, event, display, 56.dp)
                Spacer(modifier = GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    // Scrolls when the name is too long for the widget.
                    MarqueeTitle(
                        context = context,
                        text = event.displayTitle(),
                        color = WidgetColors.ink,
                        textSizeSp = 14f,
                        modifier = GlanceModifier.fillMaxWidth()
                    )
                    Text(
                        text = if (display is CountdownDisplay.Today) "Today" else date.format(
                            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                        ),
                        style = TextStyle(fontSize = 11.sp, color = WidgetColors.subInk),
                        maxLines = 1
                    )
                }
            }
        } else {
            Column(
                modifier = base,
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                DaysBadge(context, event, display, 48.dp)
                Text(
                    text = if (display is CountdownDisplay.Today) "Today" else event.displayTitle(),
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = WidgetColors.ink,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.fillMaxWidth()
                )
            }
        }
    }

    companion object {
        private val COMPACT_SIZE = DpSize(57.dp, 57.dp)
        private val WIDE_SIZE = DpSize(120.dp, 57.dp)

        /** Per-widget chosen event id (absent = automatic next upcoming event). */
        val KEY_EVENT_ID = longPreferencesKey("countdown_event_id")

        /** Bumped by [refreshAll] so a live Glance session reloads its data. */
        private val KEY_TICK = longPreferencesKey("countdown_refresh_tick")

        /** Reloads every countdown widget, including ones whose Glance session is still running. */
        suspend fun refreshAll(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            val now = System.currentTimeMillis()
            manager.getGlanceIds(CountdownWidget::class.java).forEach { glanceId ->
                runCatching {
                    updateAppWidgetState(context, glanceId) { prefs -> prefs[KEY_TICK] = now }
                    CountdownWidget().update(context, glanceId)
                }
            }
        }
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}
