package com.eventstracker.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.eventstracker.ui.permissions.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Refreshes every home-screen widget type, including live Glance sessions, then re-arms the alarm. */
object WidgetRefresh {
    suspend fun refreshAllWidgets(context: Context) {
        val appContext = context.applicationContext
        try { EventWidget.refreshAll(appContext) } catch (_: Exception) {}
        try { CountdownWidget.refreshAll(appContext) } catch (_: Exception) {}
        try { WishesWidget.refreshAll(appContext) } catch (_: Exception) {}
        try { StackWidgetProvider.refreshAll(appContext) } catch (_: Exception) {}
        try { WidgetRefreshScheduler.rearm(appContext) } catch (_: Exception) {}
    }
}

/**
 * Keeps ONE alarm at the earliest "next change" instant reported by any widget (non-wakeup exact,
 * or an alarm clock when that instant is an event moment; see [WidgetAlarmLab.resolve]).
 * Each widget reports its own instant after loading its model; entries are stored per appWidgetId.
 */
internal object WidgetRefreshScheduler {
    const val ACTION = "com.eventstracker.action.WIDGET_REFRESH_TICK"
    const val KIND_EVENTS = "events"
    const val KIND_COUNTDOWN = "countdown"
    const val KIND_WISHES = "wishes"
    const val KIND_STACK = "stack"

    private const val REQUEST_CODE = 7422
    private const val PREFS = "widget_refresh_schedule"
    // "kind:appWidgetId|millis" or "kind:appWidgetId|millis|m" (m = the instant is an event moment)
    private const val KEY_ENTRIES = "entries"
    private const val MOMENT_FLAG = "m"
    private val lock = Any()

    private val widgetClasses: Map<String, Class<out GlanceAppWidget>> = mapOf(
        KIND_EVENTS to EventWidget::class.java,
        KIND_COUNTDOWN to CountdownWidget::class.java,
        KIND_WISHES to WishesWidget::class.java
    )

    /**
     * Records when [kind]/[appWidgetId] next needs a redraw, then re-arms the shared alarm.
     * [atEventMoment] = that instant is an event moment, where a live Chronometer reaches zero.
     */
    suspend fun report(
        context: Context,
        kind: String,
        appWidgetId: Int,
        nextChangeAtMillis: Long?,
        nowMillis: Long,
        atEventMoment: Boolean = false
    ) = update(context, "$kind:$appWidgetId", nextChangeAtMillis, atEventMoment, nowMillis, record = true)

    /** Recomputes the alarm from stored entries (after a refresh, boot, time change, worker run). */
    suspend fun rearm(context: Context) =
        update(context, null, null, false, System.currentTimeMillis(), record = false)

    private data class Entry(val millis: Long, val moment: Boolean)

    private suspend fun update(
        context: Context,
        key: String?,
        nextChange: Long?,
        atEventMoment: Boolean,
        nowMillis: Long,
        record: Boolean
    ) {
        val appContext = context.applicationContext
        // null = could not query (do not prune)
        val liveKeys: Set<String>? = try {
            val manager = GlanceAppWidgetManager(appContext)
            val glance = widgetClasses.flatMap { (kind, cls) ->
                manager.getGlanceIds(cls).map { "$kind:${manager.getAppWidgetId(it)}" }
            }
            // The stack widget is a classic AppWidgetProvider, not Glance.
            val stack = StackWidgetProvider.ids(appContext).map { "$KIND_STACK:$it" }
            (glance + stack).toSet()
        } catch (_: Exception) {
            null
        }

        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = pendingIntent(appContext)
        // Compute and arm under one lock so a concurrent caller with older data cannot win last.
        synchronized(lock) {
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val entries = (prefs.getStringSet(KEY_ENTRIES, emptySet()) ?: emptySet())
                .mapNotNull { raw ->
                    val parts = raw.split('|')
                    val millis = parts.getOrNull(1)?.toLongOrNull()
                    if ((parts.size == 2 || parts.size == 3) && millis != null) {
                        parts[0] to Entry(millis, parts.getOrNull(2) == MOMENT_FLAG)
                    } else {
                        null
                    }
                }
                .toMap()
                .toMutableMap()
            if (record && key != null) {
                if (nextChange != null) entries[key] = Entry(nextChange, atEventMoment) else entries.remove(key)
            }
            if (liveKeys != null) entries.keys.retainAll(liveKeys)
            entries.entries.removeAll { it.value.millis <= nowMillis }
            prefs.edit()
                .putStringSet(
                    KEY_ENTRIES,
                    entries.map { (k, e) -> "$k|${e.millis}" + if (e.moment) "|$MOMENT_FLAG" else "" }.toSet()
                )
                .apply()
            val triggerAt: Long? = when {
                liveKeys != null && liveKeys.isEmpty() -> null
                entries.isNotEmpty() -> entries.values.minOf { it.millis }
                // Live widgets exist but none reported yet: fall back to the next local midnight.
                else -> WidgetNextChange.nextLocalMidnight(nowMillis, ZoneId.systemDefault())
            }
            if (triggerAt != null) {
                // allowWhileIdle is required because battery saver defers plain background alarms
                // indefinitely (seen on a OnePlus: ~365 days out). Even exact allow-while-idle alarms
                // get an OEM window (OnePlus: up to ~2m), during which a live Chronometer would run
                // negative; so an event moment uses setAlarmClock (measured on-time, ~40ms), and
                // midnight / 24h-before switches stay non-wakeup exact. See WidgetAlarmLab.
                val at = maxOf(triggerAt, nowMillis + 1_000L)
                val isMoment = entries.values.any { it.millis == triggerAt && it.moment }
                val mode = WidgetAlarmLab.resolve(
                    WidgetAlarmLab.mode(appContext),
                    isMoment = isMoment,
                    canExact = PermissionHelper.canScheduleExactAlarms(appContext)
                )
                when (mode) {
                    WidgetAlarmLab.MODE_ALARM_CLOCK -> alarmManager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(at, showIntent(appContext)),
                        pendingIntent
                    )
                    WidgetAlarmLab.MODE_EXACT_WAKEUP ->
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent)
                    WidgetAlarmLab.MODE_EXACT ->
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC, at, pendingIntent)
                    else -> alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, at, pendingIntent)
                }
                WidgetAlarmLab.recordArmed(appContext, at, if (isMoment) "$mode(moment)" else mode)
            } else {
                alarmManager.cancel(pendingIntent)
            }
        }
    }

    /** Opened when the user taps the system's "next alarm" entry (alarm-clock mode only). */
    private fun showIntent(context: Context): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setPackage(context.packageName)
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WidgetRefreshReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Receives the shared widget alarm and redraws all widgets. */
class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WidgetRefreshScheduler.ACTION) return
        WidgetAlarmLab.recordFired(context, System.currentTimeMillis())
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WidgetRefresh.refreshAllWidgets(appContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
