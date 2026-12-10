package com.eventstracker.widgets

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity as appWidgetActionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.eventstracker.MainActivity
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/** 4x1 (resizable to 4x2) widget: today's events with call / WhatsApp wish buttons. */
class WishesWidget : GlanceAppWidget() {

    private data class Upcoming(val event: Event, val days: Int)

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(ONE_ROW, TWO_ROWS, THREE_ROWS))

    override val stateDefinition: GlanceStateDefinition<*>? = PreferencesGlanceStateDefinition

    private class WishesModel(val todays: List<Event>, val next: Upcoming?)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = loadModel(context, id)
        provideContent {
            // Glance 1.0 keeps a live session and only recomposes on update(); reload data from
            // inside the composition, keyed on the refresh tick bumped by refreshAll().
            val tick = currentState<Preferences>()[KEY_TICK]
            val model by produceState(initial, tick) {
                value = loadModel(context, id)
            }
            if (isWidgetLocked(context)) {
                LockedWidgetContent(context)
            } else {
                WishesContent(context, model.todays, model.next)
            }
        }
    }

    private suspend fun loadModel(context: Context, id: GlanceId): WishesModel {
        val zoneId = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            EventWidget.WidgetEntryPoint::class.java
        )
        val events = entryPoint.eventRepository().getAllEventsOnce()
        val dated = events
            .map { it to EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
            .filter { !it.second.isBefore(today) }
        val todays = dated.filter { it.second == today }
            .map { it.first }
            .sortedWith(
                compareByDescending<Event> { it.isFavorite }
                    .thenBy { it.title.lowercase(Locale.US) }
            )
        val next = if (todays.isEmpty()) {
            dated.minWithOrNull(
                compareBy<Pair<Event, LocalDate>> { it.second }
                    .thenBy { it.first.title.lowercase(Locale.US) }
            )?.let { Upcoming(it.first, ChronoUnit.DAYS.between(today, it.second).toInt()) }
        } else {
            null
        }

        // Everything shown is date-based ("Today", "in N days"), so only local midnight changes it.
        runCatching {
            WidgetRefreshScheduler.report(
                context,
                WidgetRefreshScheduler.KIND_WISHES,
                GlanceAppWidgetManager(context).getAppWidgetId(id),
                WidgetNextChange.nextLocalMidnight(nowMillis, zoneId),
                nowMillis
            )
        }
        return WishesModel(todays, next)
    }

    @Composable
    private fun WishesContent(context: Context, todays: List<Event>, next: Upcoming?) {
        val height = LocalSize.current.height
        val maxRows = when {
            height < 100.dp -> 1
            height < 150.dp -> 2
            else -> 3
        }
        val base = GlanceModifier
            .fillMaxSize()
            .background(WidgetColors.container)
            .cornerRadius(24.dp)
            .padding(8.dp)

        when {
            todays.isNotEmpty() -> {
                val shown = todays.take(maxRows)
                val extra = todays.size - shown.size
                Column(
                    modifier = base.clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    shown.forEachIndexed { index, event ->
                        if (index > 0) Spacer(modifier = GlanceModifier.height(4.dp))
                        TodayRow(context, event)
                    }
                    if (extra > 0) {
                        Text(
                            text = "+$extra more today",
                            style = TextStyle(fontSize = 11.sp, color = WidgetColors.subInk),
                            modifier = GlanceModifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            next != null -> {
                Row(
                    modifier = base.clickable(openEventAction(context, next.event.id)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EmojiBadge(next.event, size = 40.dp, fontSize = 18.sp)
                    Spacer(modifier = GlanceModifier.width(10.dp))
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "No wishes today 🎈",
                            style = TextStyle(fontSize = 11.sp, color = WidgetColors.subInk),
                            maxLines = 1
                        )
                        Text(
                            text = next.event.displayTitle(),
                            style = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = WidgetColors.ink
                            ),
                            maxLines = 1
                        )
                        Text(
                            text = if (next.days == 1) "in 1 day" else "in ${next.days} days",
                            style = TextStyle(fontSize = 12.sp, color = WidgetColors.subInk),
                            maxLines = 1
                        )
                    }
                }
            }
            else -> {
                Row(
                    modifier = base.clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "No wishes today 🎈",
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = WidgetColors.ink
                        )
                    )
                }
            }
        }
    }

    @Composable
    private fun TodayRow(context: Context, event: Event) {
        val phone = event.contactPhone.trim()
        val digits = phone.filter { it.isDigit() }.removePrefix("00")
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(WidgetColors.rowCard)
                .cornerRadius(18.dp)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .clickable(openEventAction(context, event.id)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EmojiBadge(event, size = 36.dp, fontSize = 16.sp)
            Spacer(modifier = GlanceModifier.width(8.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = event.displayTitle(),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = WidgetColors.ink
                    ),
                    maxLines = 1
                )
                Text(
                    text = "Today · ${event.effectiveCategoryLabel()}",
                    style = TextStyle(fontSize = 11.sp, color = WidgetColors.subInk),
                    maxLines = 1
                )
            }
            if (phone.isNotBlank()) {
                ActionButton("📞", dialAction(phone))
                if (digits.isNotEmpty()) {
                    Spacer(modifier = GlanceModifier.width(4.dp))
                    ActionButton("💬", whatsAppAction(digits))
                }
            }
        }
    }

    @Composable
    private fun ActionButton(label: String, action: Action) {
        ScallopBadge(
            tint = WidgetColors.buttonScallop,
            size = 34.dp,
            modifier = GlanceModifier.clickable(action)
        ) {
            Text(text = label, style = TextStyle(fontSize = 14.sp, color = WidgetColors.ink))
        }
    }

    private fun dialAction(phone: String): Action {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return appWidgetActionStartActivity(intent)
    }

    private fun whatsAppAction(digits: String): Action {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return appWidgetActionStartActivity(intent)
    }

    companion object {
        private val ONE_ROW = DpSize(250.dp, 57.dp)
        private val TWO_ROWS = DpSize(250.dp, 110.dp)
        private val THREE_ROWS = DpSize(250.dp, 160.dp)

        private val KEY_TICK = longPreferencesKey("wishes_widget_refresh_tick")

        /** Reloads every wishes widget, including ones whose Glance session is still running. */
        suspend fun refreshAll(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            val now = System.currentTimeMillis()
            manager.getGlanceIds(WishesWidget::class.java).forEach { glanceId ->
                runCatching {
                    updateAppWidgetState(context, glanceId) { prefs -> prefs[KEY_TICK] = now }
                    WishesWidget().update(context, glanceId)
                }
            }
        }
    }
}

class WishesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WishesWidget()
}
