package com.eventstracker.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Minute-level refresh for countdown widgets showing hours/minutes. Uses a NON-wakeup inexact alarm,
 * so it only fires while the device is awake (when the widget can actually be seen).
 */
internal object CountdownRefresh {
    const val ACTION = "com.eventstracker.action.COUNTDOWN_WIDGET_TICK"
    private const val REQUEST_CODE = 7421
    private const val PREFS = "countdown_widget_refresh"
    private const val KEY_HOURS_IDS = "hours_mode_widget_ids"
    private const val KEY_SWITCH_AT = "hours_switch_at" // entries "appWidgetId:millis"
    private val lock = Any()

    /**
     * Records whether [appWidgetId] is in hours mode (or when it will enter it: [switchAtMillis] =
     * event moment minus 24h), then schedules or cancels the shared alarm.
     */
    suspend fun sync(
        context: Context,
        appWidgetId: Int,
        hoursMode: Boolean,
        switchAtMillis: Long?,
        nowMillis: Long
    ) {
        val appContext = context.applicationContext
        val liveIds = try {
            val manager = GlanceAppWidgetManager(appContext)
            manager.getGlanceIds(CountdownWidget::class.java)
                .map { manager.getAppWidgetId(it).toString() }
                .toSet()
        } catch (_: Exception) {
            null
        }
        val triggerAt: Long? = synchronized(lock) {
            val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val idStr = appWidgetId.toString()
            val ids = (prefs.getStringSet(KEY_HOURS_IDS, emptySet()) ?: emptySet()).toMutableSet()
            if (hoursMode) ids.add(idStr) else ids.remove(idStr)
            if (liveIds != null) ids.retainAll(liveIds)

            val switches = (prefs.getStringSet(KEY_SWITCH_AT, emptySet()) ?: emptySet())
                .mapNotNull { entry ->
                    val parts = entry.split(':')
                    val millis = parts.getOrNull(1)?.toLongOrNull()
                    if (parts.size == 2 && millis != null) parts[0] to millis else null
                }
                .toMap()
                .toMutableMap()
            switches.remove(idStr)
            if (!hoursMode && switchAtMillis != null && switchAtMillis > nowMillis) {
                switches[idStr] = switchAtMillis
            }
            if (liveIds != null) switches.keys.retainAll(liveIds)
            switches.entries.removeAll { it.value <= nowMillis }

            prefs.edit()
                .putStringSet(KEY_HOURS_IDS, ids)
                .putStringSet(KEY_SWITCH_AT, switches.map { "${it.key}:${it.value}" }.toSet())
                .apply()
            when {
                ids.isNotEmpty() -> CountdownFormat.nextMinuteBoundary(nowMillis)
                switches.isNotEmpty() -> switches.values.minOrNull()
                else -> null
            }
        }
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = pendingIntent(appContext)
        if (triggerAt != null) {
            // RTC (not RTC_WAKEUP) + inexact set(): no permission needed, no device wake-ups.
            alarmManager.set(AlarmManager.RTC, triggerAt, pendingIntent)
        } else {
            alarmManager.cancel(pendingIntent)
        }
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, CountdownRefreshReceiver::class.java).setAction(ACTION)
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Receives the minute tick and redraws all countdown widgets. */
class CountdownRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CountdownRefresh.ACTION) return
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                CountdownWidget().updateAll(appContext)
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }
    }
}
