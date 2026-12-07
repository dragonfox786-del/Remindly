package com.eventstracker.notifications

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists small bits of per-event reminder state that must survive reboots/reschedules:
 *  - the last occurrence a reminder was delivered for (prevents duplicate "Today!" alarms)
 *  - the pending snooze trigger time (so a snooze survives reboot/edit)
 *
 * Excluded from cloud backup (see res/xml/backup_rules.xml) because it is device/time specific.
 */
@Singleton
class ReminderStateStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }

    fun markNotified(eventId: Long, occurrenceMillis: Long) {
        if (occurrenceMillis <= 0L) return
        prefs.edit().putLong(notifiedKey(eventId), occurrenceMillis).apply()
    }

    fun isNotified(eventId: Long, occurrenceMillis: Long): Boolean =
        occurrenceMillis > 0L && prefs.getLong(notifiedKey(eventId), -1L) == occurrenceMillis

    fun setSnoozeTrigger(eventId: Long, triggerMillis: Long) {
        prefs.edit().putLong(snoozeKey(eventId), triggerMillis).apply()
    }

    fun getSnoozeTrigger(eventId: Long): Long = prefs.getLong(snoozeKey(eventId), -1L)

    fun clearSnooze(eventId: Long) {
        prefs.edit().remove(snoozeKey(eventId)).apply()
    }

    fun clearEvent(eventId: Long) {
        prefs.edit().remove(notifiedKey(eventId)).remove(snoozeKey(eventId)).apply()
    }

    private fun notifiedKey(eventId: Long) = "notified_occ_$eventId"
    private fun snoozeKey(eventId: Long) = "snooze_at_$eventId"

    companion object {
        const val PREFS_NAME = "remindly_reminder_state"
    }
}
