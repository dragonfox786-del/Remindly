package com.eventstracker.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.eventstracker.MainActivity
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.ZoneId

class EventWidget : GlanceAppWidget() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun eventRepository(): EventRepository
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val startOfTodayMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val nowMillis = System.currentTimeMillis()

        val events = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java
        ).eventRepository().getAllEventsOnce()

        val upcomingEvents = events
            .map { event -> event to EventDateUtils.nextOccurrenceMillis(event, nowMillis, zoneId) }
            .filter { (_, nextMillis) -> nextMillis >= startOfTodayMillis }
            .sortedBy { (_, nextMillis) -> nextMillis }
            .take(3)
            .map { (event, _) -> event }

        provideContent {
            EventWidgetContent(
                upcomingEvents = upcomingEvents,
                today = today,
                zoneId = zoneId
            )
        }
    }

    @Composable
    private fun EventWidgetContent(
        upcomingEvents: List<Event>,
        today: LocalDate,
        zoneId: ZoneId
    ) {
        val widgetBackground = ColorProvider(
            day = Color(0xFF6750A4),
            night = Color(0xFF6750A4)
        )
        val whiteColor = ColorProvider(
            day = Color.White,
            night = Color.White
        )
        val secondaryWhiteColor = ColorProvider(
            day = Color(0xFFEADDFF),
            night = Color(0xFFEADDFF)
        )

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
                upcomingEvents.forEach { event ->
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${event.category.emoji} ${event.title}",
                            style = TextStyle(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = whiteColor
                            ),
                            maxLines = 1,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(modifier = GlanceModifier.width(8.dp))
                        Text(
                            text = EventDateUtils.getCountdownText(event, today, zoneId),
                            style = TextStyle(
                                fontSize = 12.sp,
                                color = secondaryWhiteColor
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    companion object {
        suspend fun updateAllWidgets(context: Context) {
            try {
                EventWidget().updateAll(context)
            } catch (_: Exception) {
            }
        }
    }
}

class EventWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = EventWidget()
}