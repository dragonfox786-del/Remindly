package com.eventstracker.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.eventstracker.R
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Stack widget: one card per upcoming event (swipe, or the launcher auto-advances). Classic
 * RemoteViews because Glance 1.0 has no StackView. Refreshed with the other widgets through
 * [WidgetRefresh] and timed by [WidgetRefreshScheduler] (kind "stack").
 */
class StackWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { manager.updateAppWidget(it, build(context, it)) }
        manager.notifyAppWidgetViewDataChanged(appWidgetIds, R.id.widget_stack_view)
        // Then rebind with the right empty-state text (depends on the Favorites Only setting).
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                refreshAll(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetRefreshScheduler.rearm(context.applicationContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, StackWidgetProvider::class.java))

        @Suppress("DEPRECATION") // setRemoteAdapter(int, Intent): the only form below API 31.
        fun build(context: Context, appWidgetId: Int): RemoteViews {
            val adapter = Intent(context, StackWidgetService::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            // Unique data per widget so each gets its own factory.
            adapter.data = Uri.parse(adapter.toUri(Intent.URI_INTENT_SCHEME))
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent().setPackage(context.packageName)
            // Mutable: the template is filled in per card.
            val template = PendingIntent.getActivity(
                context,
                REQUEST_CODE,
                launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            return RemoteViews(context.packageName, R.layout.widget_stack).apply {
                setRemoteAdapter(R.id.widget_stack_view, adapter)
                setEmptyView(R.id.widget_stack_view, R.id.widget_stack_empty)
                setPendingIntentTemplate(R.id.widget_stack_view, template)
            }
        }

        /** Rebinds and reloads every stack widget (cards are rebuilt by the factory). */
        suspend fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val ids = ids(appContext)
            if (ids.isEmpty()) return
            val favoritesOnly = runCatching {
                EntryPointAccessors.fromApplication(appContext, EventWidget.WidgetEntryPoint::class.java)
                    .settingsDataStore().widgetFavoritesOnly.first()
            }.getOrDefault(false)
            val manager = AppWidgetManager.getInstance(appContext)
            val locked = isWidgetLocked(appContext)
            ids.forEach { id ->
                val views = build(appContext, id)
                if (locked) {
                    // Neutral locked state: no cards (the factory returns none), tap opens the app.
                    views.setTextViewText(R.id.widget_stack_empty, "\uD83D\uDD12 Remindly\nUnlock app to view")
                    val launch = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
                    if (launch != null) {
                        views.setOnClickPendingIntent(
                            R.id.widget_stack_empty,
                            PendingIntent.getActivity(
                                appContext,
                                REQUEST_CODE + 1,
                                launch,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                        )
                    }
                } else {
                    views.setTextViewText(
                        R.id.widget_stack_empty,
                        appContext.getString(
                            if (favoritesOnly) R.string.widget_stack_empty_favorites else R.string.widget_stack_empty
                        )
                    )
                }
                manager.updateAppWidget(id, views)
            }
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_stack_view)
        }

        private const val REQUEST_CODE = 7431
    }
}

class StackWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        StackWidgetFactory(
            applicationContext,
            intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        )
}

private class StackWidgetFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {

    private var cards: List<StackCards.Card<Event>> = emptyList()

    override fun onCreate() {}

    /** Runs on a binder thread; blocking here is the documented way to load data. */
    override fun onDataSetChanged() {
        val zoneId = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(now, zoneId)
        runBlocking {
            val entryPoint = EntryPointAccessors.fromApplication(context, EventWidget.WidgetEntryPoint::class.java)
            val events = runCatching { entryPoint.eventRepository().getAllEventsOnce() }.getOrDefault(emptyList())
            val favoritesOnly = runCatching { entryPoint.settingsDataStore().widgetFavoritesOnly.first() }
                .getOrDefault(false)
            val candidates = events
                .filter { !favoritesOnly || it.isFavorite }
                .map { event ->
                    val date = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                    val time = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
                    StackCards.Card(event, event.title, date, EventDateUtils.occurrenceToInstantMillis(date.atTime(time), zoneId))
                }
            cards = if (isWidgetLocked(context)) emptyList() else StackCards.order(candidates, today, MAX_CARDS)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                runCatching {
                    val moments = cards.map { it.momentMillis }
                    val nextChange = WidgetNextChange.eventsChange(moments, now, zoneId)
                    WidgetRefreshScheduler.report(
                        context,
                        WidgetRefreshScheduler.KIND_STACK,
                        appWidgetId,
                        nextChange,
                        now,
                        atEventMoment = nextChange in moments
                    )
                }
            }
        }
    }

    override fun onDestroy() {}

    override fun getCount(): Int = cards.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_stack_item)
        val card = cards.getOrNull(position) ?: return views
        val tuning = StackTuning.values(context)
        val density = context.resources.displayMetrics.density
        val padH = (tuning.padHorizontalDp * density).toInt()
        val padV = (tuning.padVerticalDp * density).toInt()
        views.setViewPadding(R.id.widget_stack_item_root, padH, padV, padH, padV)
        views.setTextViewTextSize(R.id.widget_stack_emoji, TypedValue.COMPLEX_UNIT_SP, tuning.emojiSp)
        val event = card.item
        val now = System.currentTimeMillis()
        val today = EventDateUtils.instantToLocalDate(now, ZoneId.systemDefault())
        val remaining = card.momentMillis - now

        views.setTextViewText(R.id.widget_stack_emoji, event.effectiveIcon())
        val title = event.displayTitle()
        val pieces = TitleChunks.split(title, tuning.fits)
        // Long name: pieces slide in one after another (a ViewFlipper with exactly that many
        // children, started by the launcher). Short name: one line.
        val flipperId = pieces?.let { FLIPPERS[it.size] }
        views.setViewVisibility(R.id.widget_stack_title, if (flipperId == null) View.VISIBLE else View.GONE)
        FLIPPERS.forEach { (_, flipper) ->
            views.setViewVisibility(flipper.first, if (flipper.first == flipperId?.first) View.VISIBLE else View.GONE)
        }
        if (pieces == null || flipperId == null) {
            views.setTextViewText(R.id.widget_stack_title, title)
        } else {
            flipperId.second.forEachIndexed { i, id -> views.setTextViewText(id, pieces[i]) }
            views.setInt(flipperId.first, "setFlipInterval", tuning.flipMs)
            views.setContentDescription(flipperId.first, title)
        }
        views.setTextViewText(R.id.widget_stack_date, card.date.format(DATE_FORMAT))
        if (remaining in 1 until DAY_MILLIS) {
            // Ticked by the launcher; replaced at the moment by the scheduler's refresh.
            views.setViewVisibility(R.id.widget_stack_label, View.GONE)
            views.setViewVisibility(R.id.widget_stack_chrono, View.VISIBLE)
            views.setChronometer(R.id.widget_stack_chrono, SystemClock.elapsedRealtime() + remaining, null, true)
            views.setChronometerCountDown(R.id.widget_stack_chrono, true)
        } else {
            views.setViewVisibility(R.id.widget_stack_chrono, View.GONE)
            views.setViewVisibility(R.id.widget_stack_label, View.VISIBLE)
            val label = if (remaining <= 0) {
                "🎉 Today"
            } else {
                CountdownFormat.dayLabel(ChronoUnit.DAYS.between(today, card.date))
            }
            views.setTextViewText(R.id.widget_stack_label, label)
        }
        views.setOnClickFillInIntent(R.id.widget_stack_item_root, Intent())
        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = cards.getOrNull(position)?.item?.id ?: position.toLong()

    override fun hasStableIds(): Boolean = true

    companion object {
        private const val MAX_CARDS = 10
        /** Piece count -> (flipper id, its piece TextView ids). */
        private val FLIPPERS: Map<Int, Pair<Int, List<Int>>> = mapOf(
            2 to (R.id.widget_stack_title_flip2 to listOf(R.id.widget_stack_title_2_1, R.id.widget_stack_title_2_2)),
            3 to (
                R.id.widget_stack_title_flip3 to
                    listOf(R.id.widget_stack_title_3_1, R.id.widget_stack_title_3_2, R.id.widget_stack_title_3_3)
                ),
            4 to (
                R.id.widget_stack_title_flip4 to listOf(
                    R.id.widget_stack_title_4_1,
                    R.id.widget_stack_title_4_2,
                    R.id.widget_stack_title_4_3,
                    R.id.widget_stack_title_4_4
                )
                )
        )
        private const val DAY_MILLIS = 24 * 60 * 60_000L
        private val DATE_FORMAT: DateTimeFormatter =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
    }
}

/** Pure ordering of stack cards. No Android dependencies. */
object StackCards {
    data class Card<T>(val item: T, val title: String, val date: LocalDate, val momentMillis: Long)

    /**
     * Today's events first (by time; past ones keep their 🎉 until midnight), then later events
     * by time; ties by title. Events whose next date is before [today] are dropped.
     */
    fun <T> order(cards: List<Card<T>>, today: LocalDate, limit: Int): List<Card<T>> =
        cards
            .filter { !it.date.isBefore(today) }
            .sortedWith(
                compareBy<Card<T>>({ it.date != today }, { it.momentMillis }, { it.title.lowercase(Locale.US) })
            )
            .take(limit)
}
