package com.eventstracker.widgets

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log

/**
 * How the shared widget alarm is armed, plus a lateness log. Release builds always use [DEFAULT]
 * (auto);
 * debuggable builds read an override set over adb (see the debug-only DebugLabReceiver), so
 * strategies can be compared on a real phone without rebuilding.
 */
internal object WidgetAlarmLab {
    const val TAG = "WidgetAlarmLab"

    /** setExactAndAllowWhileIdle(RTC): no wakeup, exact when permitted. */
    const val MODE_EXACT = "exact"

    /** setExactAndAllowWhileIdle(RTC_WAKEUP). */
    const val MODE_EXACT_WAKEUP = "exact_wakeup"

    /** setAlarmClock(): never deferred by Doze / battery saver; may show an alarm icon. */
    const val MODE_ALARM_CLOCK = "alarmclock"

    /** Production policy: alarm clock at an event moment, non-wakeup exact otherwise. */
    const val MODE_AUTO = "auto"

    /** setAndAllowWhileIdle(RTC): used when exact alarms are not permitted. */
    const val MODE_INEXACT = "inexact"

    const val DEFAULT = MODE_AUTO
    val MODES = listOf(MODE_AUTO, MODE_EXACT, MODE_EXACT_WAKEUP, MODE_ALARM_CLOCK)

    /** The concrete arming method for [mode] (auto/override) at this trigger. Pure. */
    fun resolve(mode: String, isMoment: Boolean, canExact: Boolean): String = when {
        // setAlarmClock and setExact* both require the exact-alarm permission.
        !canExact -> MODE_INEXACT
        mode == MODE_AUTO -> if (isMoment) MODE_ALARM_CLOCK else MODE_EXACT
        mode in MODES -> mode
        else -> if (isMoment) MODE_ALARM_CLOCK else MODE_EXACT
    }

    private const val PREFS = "widget_alarm_lab"
    private const val KEY_MODE = "mode"
    private const val KEY_SCHEDULED_AT = "scheduled_at"
    private const val KEY_SCHEDULED_MODE = "scheduled_mode"
    private const val KEY_LOG = "log"
    private const val MAX_LOG = 30

    private fun isDebuggable(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mode(context: Context): String {
        if (!isDebuggable(context)) return DEFAULT
        return prefs(context).getString(KEY_MODE, DEFAULT)?.takeIf { it in MODES } ?: DEFAULT
    }

    fun setMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_MODE, mode).apply()
    }

    /** Remembers what was armed so the receiver can report how late it fired. Debug builds only. */
    fun recordArmed(context: Context, atMillis: Long, mode: String) {
        if (!isDebuggable(context)) return
        prefs(context).edit()
            .putLong(KEY_SCHEDULED_AT, atMillis)
            .putString(KEY_SCHEDULED_MODE, mode)
            .apply()
        Log.i(TAG, "armed mode=$mode at=${fmt(atMillis)}")
    }

    /** Logs the delay between the armed time and actual delivery. Debug builds only. */
    fun recordFired(context: Context, nowMillis: Long) {
        if (!isDebuggable(context)) return
        val p = prefs(context)
        val at = p.getLong(KEY_SCHEDULED_AT, 0L)
        val mode = p.getString(KEY_SCHEDULED_MODE, "?")
        val line = "fired=${fmt(nowMillis)} armed=${fmt(at)} lateMs=${nowMillis - at} mode=$mode"
        Log.i(TAG, line)
        val log = (p.getString(KEY_LOG, "") ?: "").lines().filter { it.isNotBlank() }
        p.edit().putString(KEY_LOG, (log + line).takeLast(MAX_LOG).joinToString("\n")).apply()
    }

    fun clearLog(context: Context) {
        prefs(context).edit().remove(KEY_LOG).apply()
    }

    private fun fmt(millis: Long): String =
        java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date(millis))
}
