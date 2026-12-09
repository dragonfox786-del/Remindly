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
        try { WidgetRefreshScheduler.rearm(appContext) } catch (_: Exception) {}
    }
}

/**
 * Keeps ONE non-wakeup RTC alarm at the earliest "next change" instant reported by any widget.
 * Each widget reports its own instant after loading its model; entries are stored per appWidgetId.
 */
internal object WidgetRefreshScheduler {
    const val ACTION = "com.eventstracker.action.WIDGET_REFRESH_TICK"
    const val KIND_EVENTS = "events"
    const val KIND_COUNTDOWN = "countdown"
    const val KIND_WISHES = "wishes"

    private const val REQUEST_CODE = 7422
    private const val PREFS = "widget_refresh_schedule"
    private const val KEY_ENTRIES = "entries" // "kind:appWidgetId|millis"
    private val lock = Any()

    private val widgetClasses: Map<String, Class<out GlanceAppWidget>> = mapOf(
        KIND_EVENTS to EventWidget::class.java,
        KIND_COUNTDOWN to CountdownWidget::class.java,
        KIND_WISHES to WishesWidget::class.java
    )

    /** Records when [kind]/[appWidgetId] next needs a redraw, then re-arms the shared alarm. */
    suspend fun report(
        context: Context,
        kind: String,
        appWidgetId: Int,
        nextChangeAtMillis: Long?,
        nowMillis: Long
    ) = update(context, "$kind:$appWidgetId", nextChangeAtMillis, nowMillis, record = true)

    /** Recomputes the alarm from stored entries (after a refresh, boot, time change, worker run). */
    suspend fun rearm(context: Context) =
        update(context, null, null, System.currentTimeMillis(), record = false)

    private suspend fun update(
        context: Context,
        key: String?,
        nextChange: Long?,
        nowMillis: Long,
        record: Boolean
    ) {
        val appContext = context.applicationContext
        // null = could not query (do not prune)
        val liveKeys: Set<String>? = try {
            val manager = GlanceAppWidgetManager(appContext)
            widgetClasses.flatMap { (kind, cls) ->
                manager.getGlanceIds(cls).map { "$kind:${manager.getAppWidgetId(it)}" }
            }.toSet()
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
                    if (parts.size == 2 && millis != null) parts[0] to millis else null
                }
                .toMap()
                .toMutableMap()
            if (record && key != null) {
                if (nextChange != null) entries[key] = nextChange else entries.remove(key)
            }
            if (liveKeys != null) entries.keys.retainAll(liveKeys)
            entries.entries.removeAll { it.value <= nowMillis }
            prefs.edit()
                .putStringSet(KEY_ENTRIES, entries.map { "${it.key}|${it.value}" }.toSet())
                .apply()
            val triggerAt: Long? = when {
                liveKeys != null && liveKeys.isEmpty() -> null
                entries.isNotEmpty() -> entries.values.minOrNull()
                // Live widgets exist but none reported yet: fall back to the next local midnight.
                else -> WidgetNextChange.nextLocalMidnight(nowMillis, ZoneId.systemDefault())
            }
            if (triggerAt != null) {
                // RTC (not RTC_WAKEUP): never wakes the device. allowWhileIdle is required because
                // battery saver defers plain background alarms indefinitely (seen on a OnePlus:
                // policy pushed the tick ~365 days out). Exact when permitted, so the launcher's
                // Chronometer is replaced right at the event moment instead of running negative
                // for the inexact window (seen: up to ~2m). Only a few of these fire per day.
                val at = maxOf(triggerAt, nowMillis + 1_000L)
                val mode = if (PermissionHelper.canScheduleExactAlarms(appContext)) {
                    WidgetAlarmLab.mode(appContext)
                } else {
                    "inexact"
                }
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
                WidgetAlarmLab.recordArmed(appContext, at, mode)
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
