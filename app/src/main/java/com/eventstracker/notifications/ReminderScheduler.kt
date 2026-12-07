package com.eventstracker.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.EventDateUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore
) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    suspend fun scheduleReminder(event: Event) {
        cancelReminder(event.id)

        if (!settingsDataStore.notificationsEnabled.first()) return

        val now = System.currentTimeMillis()
        val occurrenceMillis = EventDateUtils.nextOccurrenceMillis(event, now)
        if (!EventDateUtils.isAnnualRecurring(event.category) && occurrenceMillis <= now) return

        if (event.reminderType == ReminderType.DEFAULT) {
            val trigger = occurrenceMillis - (24 * 3600000L)
            when {
                trigger > now -> {
                    scheduleAlarmForEvent(
                        event = event,
                        triggerTime = trigger,
                        occurrenceMillis = occurrenceMillis,
                        isRepeating = false
                    )
                }
                occurrenceMillis > now -> {
                    scheduleAlarmForEvent(
                        event = event,
                        triggerTime = occurrenceMillis,
                        occurrenceMillis = occurrenceMillis,
                        isRepeating = false
                    )
                }
            }
        } else {
            val interval = event.reminderType.hours * 3600000L
            if (interval <= 0L) return

            val windowStart = occurrenceMillis - (24 * 3600000L)
            var trigger = windowStart
            while (trigger <= now) {
                trigger += interval
            }

            if (trigger <= occurrenceMillis) {
                scheduleAlarmForEvent(
                    event = event,
                    triggerTime = trigger,
                    occurrenceMillis = occurrenceMillis,
                    isRepeating = true
                )
            }
        }
    }

    suspend fun rescheduleAll(events: List<Event>) {
        if (!settingsDataStore.notificationsEnabled.first()) {
            cancelAll(events)
            return
        }
        events.forEach { event ->
            scheduleReminder(event)
        }
    }

    suspend fun cancelAll(events: List<Event>) {
        events.forEach { event ->
            cancelReminder(event.id)
        }
    }

    fun cancelReminder(eventId: Long) {
        listOf(false, true).forEach { isRepeating ->
            val intent = Intent(context, ReminderReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCodeFor(eventId, isRepeating),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            pendingIntent?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
        }
    }

    private fun scheduleAlarmForEvent(
        event: Event,
        triggerTime: Long,
        occurrenceMillis: Long,
        isRepeating: Boolean
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("event_id", event.id)
            putExtra("event_title", event.title)
            putExtra("event_category", event.category.name)
            putExtra("occurrence_millis", occurrenceMillis)
            if (isRepeating) {
                putExtra("is_interval", true)
            }
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(event.id, isRepeating),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarm(pendingIntent, triggerTime)
    }

    private fun requestCodeFor(eventId: Long, isRepeating: Boolean): Int {
        return (eventId.hashCode() * 31) + if (isRepeating) 1 else 0
    }

    private fun scheduleExactAlarm(pendingIntent: PendingIntent, triggerTime: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    pendingIntent
                )
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerTime,
                pendingIntent
            )
        }
    }
}