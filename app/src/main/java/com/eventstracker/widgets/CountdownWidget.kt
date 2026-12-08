package com.eventstracker.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.eventstracker.MainActivity
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** 1x1 (resizable to 2x1) countdown to the next upcoming event. */
class CountdownWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, WIDE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            EventWidget.WidgetEntryPoint::class.java
        )
        val events = entryPoint.eventRepository().getAllEventsOnce()
        val next = events
            .map { it to EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
            .filter { !it.second.isBefore(today) }
            .minWithOrNull(
                compareBy<Pair<Event, LocalDate>> { it.second }
                    .thenBy { it.first.title.lowercase(Locale.US) }
            )
        val days = next?.let { ChronoUnit.DAYS.between(today, it.second).toInt() }

        provideContent {
            CountdownContent(context, next?.first, next?.second, days)
        }
    }

    @Composable
    private fun DaysBadge(event: Event, days: Int, size: androidx.compose.ui.unit.Dp) {
        val accent = accentFor(event)
        ScallopBadge(tint = accent.scallop, size = size) {
            if (days == 0) {
                Text(text = "🎉", style = TextStyle(fontSize = 22.sp, color = accent.onScallop))
            } else {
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

    @Composable
    private fun CountdownContent(
        context: Context,
        event: Event?,
        date: LocalDate?,
        days: Int?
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

        if (event == null || days == null || date == null) {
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
                DaysBadge(event, days, 56.dp)
                Spacer(modifier = GlanceModifier.width(10.dp))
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
                        text = if (days == 0) "Today" else date.format(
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
                DaysBadge(event, days, 48.dp)
                Text(
                    text = if (days == 0) "Today" else event.displayTitle(),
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
    }
}

class CountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CountdownWidget()
}
