package com.eventstracker.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity as appWidgetActionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.glance.background
import androidx.glance.color.ColorProvider as DayNightColorProvider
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
import androidx.glance.unit.ColorProvider
import com.eventstracker.MainActivity
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.ui.theme.categoryColor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class EventWidget : GlanceAppWidget() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun eventRepository(): EventRepository
        fun settingsDataStore(): SettingsDataStore
        fun appLockManager(): com.eventstracker.security.AppLockManager
    }

    private data class WidgetEventItem(
        val event: Event,
        val sortDate: LocalDate,
        val sortMillis: Long
    )

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE)
    )

    override val stateDefinition: GlanceStateDefinition<*>? = PreferencesGlanceStateDefinition

    private class EventModel(
        val upcomingEvents: List<Event>,
        val totalFavoritesCount: Int,
        val today: LocalDate,
        val nowMillis: Long,
        val zoneId: ZoneId
    )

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
                EventWidgetContent(
                    context = context,
                    upcomingEvents = model.upcomingEvents,
                    totalFavoritesCount = model.totalFavoritesCount,
                    today = model.today,
                    nowMillis = model.nowMillis,
                    zoneId = model.zoneId
                )
            }
        }
    }

    private suspend fun loadModel(context: Context, id: GlanceId): EventModel {
        val zoneId = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        val startOfTodayMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java
        )
        val favoritesOnly = entryPoint.settingsDataStore().widgetFavoritesOnly.first()
        val events = entryPoint.eventRepository().getAllEventsOnce()
            .filter { !favoritesOnly || it.isFavorite }
        val showFavoritesFirst = entryPoint.settingsDataStore().widgetShowFavoritesFirst.first()

        val comparator = if (showFavoritesFirst) {
            compareBy<WidgetEventItem> { it.sortDate }
                .thenByDescending { it.event.isFavorite }
                .thenBy { it.sortMillis }
                .thenBy { it.event.title.lowercase(Locale.US) }
        } else {
            compareBy<WidgetEventItem> { it.sortMillis }
                .thenBy { it.event.title.lowercase(Locale.US) }
        }

        val upcomingItems = events.mapNotNull { event ->
            val occurrenceDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
            if (occurrenceDate.isBefore(today)) {
                null
            } else {
                val rawMillis = EventDateUtils.nextOccurrenceMillis(
                    event = event,
                    nowMillis = startOfTodayMillis,
                    zoneId = zoneId
                )
                val sortMillis = if (occurrenceDate == today &&
                    EventDateUtils.instantToLocalDate(rawMillis, zoneId).isAfter(today)
                ) {
                    startOfTodayMillis
                } else {
                    rawMillis
                }
                WidgetEventItem(
                    event = event,
                    sortDate = occurrenceDate,
                    sortMillis = sortMillis
                )
            }
        }.sortedWith(comparator)

        val shown = upcomingItems.take(5)

        // Earliest instant at which any displayed text can change (see WidgetNextChange).
        val moments = shown.map { item ->
            val eventTime = EventDateUtils.toLocalDateTime(item.event.date).toLocalTime()
            EventDateUtils.occurrenceToInstantMillis(item.sortDate.atTime(eventTime), zoneId)
        }
        val nextChange = WidgetNextChange.eventsChange(moments, nowMillis, zoneId)
        runCatching {
            WidgetRefreshScheduler.report(
                context,
                WidgetRefreshScheduler.KIND_EVENTS,
                GlanceAppWidgetManager(context).getAppWidgetId(id),
                nextChange,
                nowMillis,
                atEventMoment = nextChange in moments
            )
        }

        return EventModel(
            upcomingEvents = shown.map { it.event },
            totalFavoritesCount = upcomingItems.count { it.event.isFavorite },
            today = today,
            nowMillis = nowMillis,
            zoneId = zoneId
        )
    }

    @Composable
    private fun EventWidgetContent(
        context: Context,
        upcomingEvents: List<Event>,
        totalFavoritesCount: Int,
        today: LocalDate,
        nowMillis: Long,
        zoneId: ZoneId
    ) {
        val size = LocalSize.current
        // Widget surfaces mirror the app's pastel light/dark system instead of a fixed purple.
        val widgetBackground = DayNightColorProvider(
            day = Color(0xFFF4F2FB),
            night = Color(0xFF2A2740)
        )
        val cardBackground = DayNightColorProvider(
            day = Color(0xAAFFFFFF),
            night = Color(0x22FFFFFF)
        )
        val whiteColor = DayNightColorProvider(
            day = Color(0xFF232033),
            night = Color(0xFFF1EEFF)
        )
        val secondaryWhiteColor = DayNightColorProvider(
            day = Color(0xFF5F5B73),
            night = Color(0xFFB9B5D0)
        )
        val goldColor = DayNightColorProvider(
            day = Color(0xFF6E8F14),
            night = Color(0xFFCCFE82)
        )

        when {
            size.width < 200.dp -> {
                SmallWidgetContent(
                    context = context,
                    nextEvent = upcomingEvents.firstOrNull(),
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    widgetBackground = widgetBackground,
                    whiteColor = whiteColor,
                    secondaryWhiteColor = secondaryWhiteColor,
                    goldColor = goldColor
                )
            }
            size.height < 200.dp -> {
                MediumWidgetContent(
                    context = context,
                    upcomingEvents = upcomingEvents.take(3),
                    today = today,
                    zoneId = zoneId,
                    widgetBackground = widgetBackground,
                    whiteColor = whiteColor,
                    secondaryWhiteColor = secondaryWhiteColor,
                    goldColor = goldColor
                )
            }
            else -> {
                LargeWidgetContent(
                    context = context,
                    upcomingEvents = upcomingEvents.take(5),
                    totalFavoritesCount = totalFavoritesCount,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    widgetBackground = widgetBackground,
                    cardBackground = cardBackground,
                    whiteColor = whiteColor,
                    secondaryWhiteColor = secondaryWhiteColor,
                    goldColor = goldColor
                )
            }
        }
    }

    @Composable
    private fun SmallWidgetContent(
        context: Context,
        nextEvent: Event?,
        nowMillis: Long,
        zoneId: ZoneId,
        widgetBackground: ColorProvider,
        whiteColor: ColorProvider,
        secondaryWhiteColor: ColorProvider,
        goldColor: ColorProvider
    ) {
        val clickAction = if (nextEvent != null) {
            openEventAction(context, nextEvent.id)
        } else {
            actionStartActivity<MainActivity>()
        }

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .padding(12.dp)
                .clickable(clickAction),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.Start
        ) {
            if (nextEvent == null) {
                Text(
                    text = "🎉",
                    style = TextStyle(fontSize = 22.sp, color = whiteColor)
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Text(
                    text = "Remindly",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = whiteColor
                    ),
                    maxLines = 1
                )
                Text(
                    text = "No upcoming events",
                    style = TextStyle(fontSize = 11.sp, color = secondaryWhiteColor),
                    maxLines = 2
                )
            } else {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EmojiBadge(nextEvent, size = 36.dp, fontSize = 18.sp)
                    if (nextEvent.isFavorite) {
                        Spacer(modifier = GlanceModifier.width(4.dp))
                        Text(
                            text = "⭐",
                            style = TextStyle(fontSize = 12.sp, color = goldColor)
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                Text(
                    text = nextEvent.displayTitle(),
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = whiteColor
                    ),
                    maxLines = 2
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                EventCountdownLine(
                    context = context,
                    event = nextEvent,
                    nowMillis = nowMillis,
                    zoneId = zoneId,
                    color = secondaryWhiteColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    @Composable
    private fun MediumWidgetContent(
        context: Context,
        upcomingEvents: List<Event>,
        today: LocalDate,
        zoneId: ZoneId,
        widgetBackground: ColorProvider,
        whiteColor: ColorProvider,
        secondaryWhiteColor: ColorProvider,
        goldColor: ColorProvider
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "🎉 Remindly",
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = whiteColor
                )
            )
            Spacer(modifier = GlanceModifier.height(6.dp))

            if (upcomingEvents.isEmpty()) {
                Text(
                    text = "No upcoming events",
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = secondaryWhiteColor
                    )
                )
            } else {
                upcomingEvents.forEachIndexed { index, event ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable(openEventAction(context, event.id)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val rowTitle = if (event.isFavorite) {
                            "${event.effectiveIcon()} ⭐ ${event.displayTitle()}"
                        } else {
                            "${event.effectiveIcon()} ${event.displayTitle()}"
                        }
                        if (index == 0) {
                            // Only one text per widget can scroll (it needs focus): the next event.
                            MarqueeTitle(
                                context = context,
                                text = rowTitle,
                                color = whiteColor,
                                textSizeSp = 13f,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        } else {
                            Text(
                                text = rowTitle,
                                style = TextStyle(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = whiteColor
                                ),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight()
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = EventDateUtils.getCountdownText(event, today, zoneId),
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = if (event.isFavorite) goldColor else eventAccentColor(event)
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun LargeWidgetContent(
        context: Context,
        upcomingEvents: List<Event>,
        totalFavoritesCount: Int,
        nowMillis: Long,
        zoneId: ZoneId,
        widgetBackground: ColorProvider,
        cardBackground: ColorProvider,
        whiteColor: ColorProvider,
        secondaryWhiteColor: ColorProvider,
        goldColor: ColorProvider
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetBackground)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🎉 Remindly",
                    style = TextStyle(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = whiteColor
                    ),
                    modifier = GlanceModifier.defaultWeight()
                )
                if (totalFavoritesCount > 0) {
                    Text(
                        text = "⭐ $totalFavoritesCount Fav",
                        style = TextStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = goldColor
                        )
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(8.dp))

            if (upcomingEvents.isEmpty()) {
                Text(
                    text = "No upcoming events",
                    style = TextStyle(
                        fontSize = 13.sp,
                        color = secondaryWhiteColor
                    )
                )
            } else {
                upcomingEvents.forEachIndexed { index, event ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(cardBackground)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .clickable(openEventAction(context, event.id)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EmojiBadge(event, size = 30.dp, fontSize = 14.sp)
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Column(
                            modifier = GlanceModifier.defaultWeight(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val rowTitle = if (event.isFavorite) "⭐ ${event.displayTitle()}" else event.displayTitle()
                            if (index == 0) {
                                // Only one text per widget can scroll (it needs focus): the next event.
                                MarqueeTitle(
                                    context = context,
                                    text = rowTitle,
                                    color = whiteColor,
                                    textSizeSp = 13f,
                                    modifier = GlanceModifier.fillMaxWidth()
                                )
                            } else {
                                Text(
                                    text = rowTitle,
                                    style = TextStyle(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = whiteColor
                                    ),
                                    maxLines = 1
                                )
                            }
                            EventCountdownLine(
                                context = context,
                                event = event,
                                nowMillis = nowMillis,
                                zoneId = zoneId,
                                color = eventAccentColor(event),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal
                            )
                        }
                    }
                    Spacer(modifier = GlanceModifier.height(4.dp))
                }
            }
        }
    }

    /**
     * "⏳ " + launcher-ticked chronometer when the moment is under 24h away, otherwise day-level text
     * ("Today!", "Tomorrow", "In N days"); never the hourly form, which would need hourly redraws.
     */
    @Composable
    private fun EventCountdownLine(
        context: Context,
        event: Event,
        nowMillis: Long,
        zoneId: ZoneId,
        color: ColorProvider,
        fontSize: androidx.compose.ui.unit.TextUnit,
        fontWeight: FontWeight
    ) {
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        val date = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
        val eventTime = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
        val moment = EventDateUtils.occurrenceToInstantMillis(date.atTime(eventTime), zoneId)
        val remaining = moment - nowMillis
        if (remaining > 0L && remaining < 24 * 60 * 60_000L) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "⏳ ",
                    style = TextStyle(fontSize = fontSize, fontWeight = fontWeight, color = color),
                    maxLines = 1
                )
                CountdownChronometer(
                    context = context,
                    momentMillis = moment,
                    color = color,
                    textSizeSp = fontSize.value,
                    modifier = GlanceModifier.defaultWeight(),
                    centered = false
                )
            }
        } else {
            val days = java.time.temporal.ChronoUnit.DAYS.between(today, date)
            Text(
                text = "⏳ ${CountdownFormat.dayLabel(days)}",
                style = TextStyle(fontSize = fontSize, fontWeight = fontWeight, color = color),
                maxLines = 1
            )
        }
    }

    private fun eventAccentColor(event: Event): ColorProvider = DayNightColorProvider(
        day = categoryColor(event.category, darkTheme = false),
        night = categoryColor(event.category, darkTheme = true)
    )

    private fun openEventAction(context: Context, eventId: Long): Action {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = "com.eventstracker.OPEN_EVENT_$eventId"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_EVENT_ID, eventId)
        }
        return appWidgetActionStartActivity(intent)
    }

    companion object {
        private val SMALL_SIZE = DpSize(110.dp, 110.dp)
        private val MEDIUM_SIZE = DpSize(240.dp, 110.dp)
        private val LARGE_SIZE = DpSize(240.dp, 220.dp)

        private val KEY_TICK = longPreferencesKey("event_widget_refresh_tick")

        /** Reloads every list widget, including ones whose Glance session is still running. */
        suspend fun refreshAll(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            val now = System.currentTimeMillis()
            manager.getGlanceIds(EventWidget::class.java).forEach { glanceId ->
                runCatching {
                    updateAppWidgetState(context, glanceId) { prefs -> prefs[KEY_TICK] = now }
                    EventWidget().update(context, glanceId)
                }
            }
        }

        /** Refreshes all three widgets (live sessions included). Name kept for existing callers. */
        suspend fun updateAllWidgets(context: Context) {
            WidgetRefresh.refreshAllWidgets(context)
        }
    }
}

class EventWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EventWidget()
}
