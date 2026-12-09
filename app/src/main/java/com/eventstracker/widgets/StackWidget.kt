package com.eventstracker.debug.stack

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.eventstracker.R
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.widgets.CountdownFormat
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * DEBUG-ONLY prototype of a stack widget (classic RemoteViews StackView; Glance 1.0 has none).
 * Used to check on a real launcher: swipe between cards, auto-advance, and whether a countdown
 * Chronometer ticks inside a collection item. Not wired into the production refresh scheduler.
 */
class StackLabWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, build(context, it)) }
        manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.stack_lab_stack)
    }

    companion object {
        @Suppress("DEPRECATION")
        fun build(context: Context, appWidgetId: Int): RemoteViews {
            val adapter = Intent(context, StackLabService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            adapter.data = Uri.parse(adapter.toUri(Intent.URI_INTENT_SCHEME))
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent().setPackage(context.packageName)
            val template = PendingIntent.getActivity(
                context,
                9101,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            return RemoteViews(context.packageName, R.layout.stack_lab_widget).apply {
                setRemoteAdapter(R.id.stack_lab_stack, adapter)
                setEmptyView(R.id.stack_lab_stack, R.id.stack_lab_empty)
                setPendingIntentTemplate(R.id.stack_lab_stack, template)
            }
        }

        /** Reloads the cards of every stack-lab widget (called by the debug adb hooks). */
        fun notifyChanged(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StackLabWidgetProvider::class.java))
            if (ids.isNotEmpty()) manager.notifyAppWidgetViewDataChanged(ids, R.id.stack_lab_stack)
        }
    }
}

class StackLabService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = StackLabFactory(applicationContext)
}

private class StackLabFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {

    private data class Card(val event: Event, val date: LocalDate, val momentMillis: Long)

    private var cards: List<Card> = emptyList()

    override fun onCreate() {}

    override fun onDataSetChanged() {
        val zoneId = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(now, zoneId)
        val events = runCatching {
            runBlocking {
                EntryPointAccessors.fromApplication(context, EventWidget.WidgetEntryPoint::class.java)
                    .eventRepository()
                    .getAllEventsOnce()
            }
        }.getOrDefault(emptyList())
        val all = events.map { event ->
            val date = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
            val time = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
            Card(event, date, EventDateUtils.occurrenceToInstantMillis(date.atTime(time), zoneId))
        }.filter { !it.date.isBefore(today) }
        // Today's events first (they keep their 🎉 until midnight), then the rest by time.
        cards = all.sortedWith(compareBy<Card>({ it.date != today }, { it.momentMillis })).take(MAX_CARDS)
    }

    override fun onDestroy() {}

    override fun getCount(): Int = cards.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.stack_lab_item)
        val card = cards.getOrNull(position) ?: return views
        val now = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        val today = EventDateUtils.instantToLocalDate(now, zoneId)
        val remaining = card.momentMillis - now

        views.setTextViewText(R.id.stack_lab_emoji, card.event.effectiveIcon())
        views.setTextViewText(R.id.stack_lab_title, card.event.displayTitle())
        views.setTextViewText(R.id.stack_lab_date, card.date.format(DATE_FORMAT))
        if (remaining in 1 until DAY_MILLIS) {
            views.setViewVisibility(R.id.stack_lab_label, View.GONE)
            views.setViewVisibility(R.id.stack_lab_chrono, View.VISIBLE)
            views.setChronometer(R.id.stack_lab_chrono, SystemClock.elapsedRealtime() + remaining, null, true)
            views.setChronometerCountDown(R.id.stack_lab_chrono, true)
        } else {
            views.setViewVisibility(R.id.stack_lab_chrono, View.GONE)
            views.setViewVisibility(R.id.stack_lab_label, View.VISIBLE)
            val label = if (remaining <= 0) "🎉 Today" else CountdownFormat.dayLabel(ChronoUnit.DAYS.between(today, card.date))
            views.setTextViewText(R.id.stack_lab_label, label)
        }
        views.setOnClickFillInIntent(R.id.stack_lab_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = cards.getOrNull(position)?.event?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true

    companion object {
        private const val MAX_CARDS = 10
        private const val DAY_MILLIS = 24 * 60 * 60_000L
        private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US)
    }
}
