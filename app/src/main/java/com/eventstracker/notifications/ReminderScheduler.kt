package com.eventstracker.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.ReminderTriggers
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val eventRepository: EventRepository,
    private val stateStore: ReminderStateStore,
    private val reminderLogRepository: ReminderLogRepository
) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    /**
     * Schedules the next regular reminder alarm for [event] (replacing any previous regular alarm).
     * A pending snooze is NOT cancelled; it is restored if it is still in the future.
     * Idempotent: safe to call on app start, boot, edit, etc.
     */
    suspend fun scheduleReminder(
        event: Event,
        fromDefault24hTrigger: Boolean = false,
        triggeredOccurrenceMillis: Long = -1L
    ) {
        cancelRegularAlarms(event.id)

        if (!settingsDataStore.notificationsEnabled.first()) {
            cancelSnooze(event.id)
            return
        }

        scheduleRegularReminder(event, fromDefault24hTrigger, triggeredOccurrenceMillis)
        restoreSnoozeIfPending(event)
    }

    private fun scheduleRegularReminder(
        event: Event,
        fromDefault24hTrigger: Boolean,
        triggeredOccurrenceMillis: Long
    ) {

        val now = System.currentTimeMillis()
        var effectiveNow = now

        if (fromDefault24hTrigger && event.reminderType == ReminderType.DEFAULT) {
            if (!EventDateUtils.isRecurring(event)) {
                // One-time event already fired its 24h-before reminder; do not schedule a duplicate 0h alarm.
                return
            }
            val baseOccurrence = if (triggeredOccurrenceMillis > 0L) {
                triggeredOccurrenceMillis
            } else {
                EventDateUtils.nextOccurrenceMillis(event, now)
            }
            if (baseOccurrence - now < TWENTY_FOUR_HOURS_MILLIS + CLOCK_DRIFT_GRACE_MILLIS) {
                effectiveNow = maxOf(now, baseOccurrence + OCCURRENCE_ADVANCE_MILLIS)
            }
        } else if (triggeredOccurrenceMillis > 0L && now >= triggeredOccurrenceMillis - 5_000L) {
            if (!EventDateUtils.isRecurring(event)) {
                return
            }
            effectiveNow = maxOf(now, triggeredOccurrenceMillis + OCCURRENCE_ADVANCE_MILLIS)
        }

        when (event.reminderType) {
            ReminderType.NONE -> return
            ReminderType.ON_THE_DAY,
            ReminderType.ONE_WEEK_BEFORE,
            ReminderType.WEEK_AND_DAY_BEFORE -> {
                scheduleOffsetReminder(event, now, effectiveNow)
                return
            }
            ReminderType.CUSTOM -> {
                // CUSTOM with no offsets behaves like NONE.
                if (event.effectiveOffsetsMillis().isNotEmpty()) {
                    scheduleOffsetReminder(event, now, effectiveNow)
                }
                return
            }
            else -> Unit
        }

        var occurrenceMillis = EventDateUtils.nextOccurrenceMillis(event, effectiveNow)
        if (!EventDateUtils.isRecurring(event) && occurrenceMillis <= effectiveNow) return

        // A DEFAULT reminder was already delivered for this occurrence (24h-before or at-time):
        // do not schedule an at-time duplicate; move on to the next occurrence if recurring.
        if (event.reminderType == ReminderType.DEFAULT && stateStore.isNotified(event.id, occurrenceMillis)) {
            if (!EventDateUtils.isRecurring(event)) return
            effectiveNow = maxOf(now, occurrenceMillis + OCCURRENCE_ADVANCE_MILLIS)
            occurrenceMillis = EventDateUtils.nextOccurrenceMillis(event, effectiveNow)
        }

        if (event.reminderType == ReminderType.DEFAULT) {
            val trigger = occurrenceMillis - TWENTY_FOUR_HOURS_MILLIS
            when {
                trigger > now -> {
                    scheduleAlarmForEvent(
                        event = event,
                        triggerTime = trigger,
                        occurrenceMillis = occurrenceMillis,
                        isRepeating = false,
                        isDefault24h = true
                    )
                }
                occurrenceMillis > now -> {
                    scheduleAlarmForEvent(
                        event = event,
                        triggerTime = occurrenceMillis,
                        occurrenceMillis = occurrenceMillis,
                        isRepeating = false,
                        isDefault24h = false
                    )
                }
            }
        } else {
            if (!event.reminderType.isInterval) return
            val interval = event.reminderType.hours * 3_600_000L

            val windowStart = occurrenceMillis - TWENTY_FOUR_HOURS_MILLIS
            var trigger = windowStart
            while (trigger <= effectiveNow) {
                trigger += interval
            }

            if (trigger <= occurrenceMillis && trigger > now) {
                scheduleAlarmForEvent(
                    event = event,
                    triggerTime = trigger,
                    occurrenceMillis = occurrenceMillis,
                    isRepeating = true,
                    isDefault24h = false
                )
            }
        }
    }

    /**
     * Fixed-offset reminders (on the day, 1 week before, 1 week + 1 day before). Only the next strictly
     * future trigger is armed, so a stage that already fired is never armed again; once every stage of an
     * occurrence has passed, a recurring event moves on to its next occurrence.
     */
    private fun scheduleOffsetReminder(event: Event, now: Long, effectiveNow: Long) {
        var occurrenceMillis = EventDateUtils.nextOccurrenceMillis(event, effectiveNow)
        repeat(MAX_OCCURRENCE_LOOKAHEAD) {
            val trigger = ReminderTriggers.nextOffsetTrigger(event.effectiveOffsetsMillis(), occurrenceMillis, now)
            if (trigger != null) {
                scheduleAlarmForEvent(
                    event = event,
                    triggerTime = trigger,
                    occurrenceMillis = occurrenceMillis,
                    isRepeating = false,
                    isDefault24h = false
                )
                return
            }
            if (!EventDateUtils.isRecurring(event)) return
            occurrenceMillis = EventDateUtils.nextOccurrenceMillis(
                event,
                maxOf(now, occurrenceMillis + OCCURRENCE_ADVANCE_MILLIS)
            )
        }
    }

    fun scheduleSnooze(event: Event, delayMillis: Long = 3_600_000L) {
        scheduleSnoozeAt(event, System.currentTimeMillis() + delayMillis.coerceAtLeast(60_000L))
    }

    /**
     * Arms the snooze alarm at an absolute [triggerMillis] (at least a minute from now).
     * [occurrenceMillis] (when known) is carried to the re-fired reminder so it stays tied to the same occurrence.
     */
    fun scheduleSnoozeAt(event: Event, triggerMillis: Long, occurrenceMillis: Long = -1L) {
        val triggerTime = maxOf(triggerMillis, System.currentTimeMillis() + 60_000L)
        stateStore.setSnoozeTrigger(event.id, triggerTime)
        scheduleSnoozeAlarm(event, triggerTime, occurrenceMillis)
    }

    private fun scheduleSnoozeAlarm(event: Event, triggerTime: Long, knownOccurrenceMillis: Long = -1L) {
        val occurrenceMillis = if (knownOccurrenceMillis > 0L) {
            knownOccurrenceMillis
        } else {
            EventDateUtils.nextOccurrenceMillis(event, System.currentTimeMillis())
        }

        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra(EXTRA_EVENT_TITLE, event.title)
            putExtra(EXTRA_EVENT_CATEGORY, event.category.name)
            putExtra(EXTRA_EVENT_ICON, event.effectiveIcon())
            putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis)
            putExtra(EXTRA_IS_SNOOZE, true)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(event.id, SLOT_SNOOZE),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarm(pendingIntent, triggerTime)
    }

    private fun restoreSnoozeIfPending(event: Event) {
        val trigger = stateStore.getSnoozeTrigger(event.id)
        if (trigger <= 0L) return
        if (trigger > System.currentTimeMillis()) {
            scheduleSnoozeAlarm(event, trigger)
        } else {
            stateStore.clearSnooze(event.id)
        }
    }

    /** Loads every event and reschedules its reminder. Idempotent; call after permission/setting changes. */
    suspend fun rescheduleAllEvents() {
        rescheduleAll(eventRepository.getAllEventsOnce())
    }

    suspend fun rescheduleAll(events: List<Event>) {
        if (!settingsDataStore.notificationsEnabled.first()) {
            cancelAll(events)
            return
        }
        events.forEach { event ->
            scheduleReminder(event)
        }
        postMissedReminders(events)
    }

    /**
     * Catch-up for reminders that came due while the phone was off / the app was force-stopped: for each
     * event, at most one missed trigger (within the 24h grace window, occurrence not >12h past, not yet
     * delivered) is delivered now through the normal [ReminderReceiver] path.
     */
    suspend fun postMissedReminders(events: List<Event>) {
        if (!settingsDataStore.notificationsEnabled.first()) return
        val now = System.currentTimeMillis()
        events.forEach { event ->
            runCatching {
                if (stateStore.getSnoozeTrigger(event.id) > 0L) return@runCatching
                val offsets = ReminderTriggers.catchUpOffsets(event)
                if (offsets.isEmpty()) return@runCatching
                val occurrences = listOf(
                    EventDateUtils.nextOccurrenceMillis(event, now - CATCH_UP_OCCURRENCE_GRACE_MILLIS),
                    EventDateUtils.nextOccurrenceMillis(event, now)
                )
                val missed = ReminderTriggers.missedTrigger(
                    offsetsMillis = offsets,
                    occurrences = occurrences,
                    nowMillis = now,
                    notBeforeMillis = event.createdAt,
                    isNotified = { stateStore.isNotified(event.id, it) },
                    triggerGraceMillis = TWENTY_FOUR_HOURS_MILLIS,
                    occurrenceGraceMillis = CATCH_UP_OCCURRENCE_GRACE_MILLIS
                ) ?: return@runCatching
                // Mark first so a concurrent reschedule can't post the same catch-up twice.
                stateStore.markNotified(event.id, missed.occurrenceMillis)
                val intent = Intent(context, ReminderReceiver::class.java).apply {
                    putExtra(EXTRA_EVENT_ID, event.id)
                    putExtra(EXTRA_EVENT_TITLE, event.title)
                    putExtra(EXTRA_EVENT_CATEGORY, event.category.name)
                    putExtra(EXTRA_EVENT_ICON, event.effectiveIcon())
                    putExtra(EXTRA_OCCURRENCE_MILLIS, missed.occurrenceMillis)
                    if (event.reminderType == ReminderType.DEFAULT) putExtra(EXTRA_IS_DEFAULT_24H, true)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    suspend fun cancelAll(events: List<Event>) {
        events.forEach { event ->
            cancelReminder(event.id)
        }
    }

    /** Cancels all alarms for the event, including a pending snooze. */
    fun cancelReminder(eventId: Long) {
        cancelRegularAlarms(eventId)
        cancelSnooze(eventId)
    }

    /**
     * Single clean-up entry point to call when an event is deleted: cancels reminder alarms and snooze,
     * clears delivered/snooze tracking, and removes any delivered reminder and countdown notification.
     * Call it before or after removing the event from the repository.
     */
    fun cancelAllForEvent(eventId: Long) {
        cancelReminder(eventId)
        stateStore.clearEvent(eventId)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { reminderLogRepository.deleteForEvent(eventId) }
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_TAG_REMINDER, eventId.toInt())
        manager.cancel(NOTIFICATION_TAG_COUNTDOWN, eventId.toInt())
        context.getSharedPreferences(CountdownNotificationManager.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(CountdownNotificationManager.dismissedKey(eventId))
            .remove(CountdownNotificationManager.snoozedKey(eventId))
            .apply()
    }

    private fun cancelSnooze(eventId: Long) {
        cancelSlot(eventId, SLOT_SNOOZE)
        stateStore.clearSnooze(eventId)
    }

    private fun cancelRegularAlarms(eventId: Long) {
        cancelSlot(eventId, SLOT_DEFAULT)
        cancelSlot(eventId, SLOT_INTERVAL)
    }

    private fun cancelSlot(eventId: Long, slot: Int) {
        val intent = Intent(context, ReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(eventId, slot),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        pendingIntent?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun scheduleAlarmForEvent(
        event: Event,
        triggerTime: Long,
        occurrenceMillis: Long,
        isRepeating: Boolean,
        isDefault24h: Boolean
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_EVENT_ID, event.id)
            putExtra(EXTRA_EVENT_TITLE, event.title)
            putExtra(EXTRA_EVENT_CATEGORY, event.category.name)
            putExtra(EXTRA_EVENT_ICON, event.effectiveIcon())
            putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis)
            if (isRepeating) {
                putExtra(EXTRA_IS_INTERVAL, true)
            }
            if (isDefault24h) {
                putExtra(EXTRA_IS_DEFAULT_24H, true)
            }
        }

        val slot = if (isRepeating) SLOT_INTERVAL else SLOT_DEFAULT
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(event.id, slot),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        scheduleExactAlarm(pendingIntent, triggerTime)
    }

    private fun requestCodeFor(eventId: Long, slot: Int): Int {
        return (eventId.hashCode() * 31) + slot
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

    companion object {
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_EVENT_TITLE = "event_title"
        const val EXTRA_EVENT_CATEGORY = "event_category"
        const val EXTRA_EVENT_ICON = "event_icon"
        const val EXTRA_OCCURRENCE_MILLIS = "occurrence_millis"
        const val EXTRA_IS_INTERVAL = "is_interval"
        const val EXTRA_IS_DEFAULT_24H = "is_default_24h"
        const val EXTRA_IS_SNOOZE = "is_snooze"

        /** Notification tags keep reminder and countdown notifications for the same event id apart. */
        const val NOTIFICATION_TAG_REMINDER = "remindly.reminder"
        const val NOTIFICATION_TAG_COUNTDOWN = "remindly.countdown"

        private const val SLOT_DEFAULT = 0
        private const val SLOT_INTERVAL = 1
        private const val SLOT_SNOOZE = 2

        private const val TWENTY_FOUR_HOURS_MILLIS = 24 * 3_600_000L
        private const val OCCURRENCE_ADVANCE_MILLIS = 60_000L
        private const val CATCH_UP_OCCURRENCE_GRACE_MILLIS = 12 * 3_600_000L
        private const val CLOCK_DRIFT_GRACE_MILLIS = 60_000L
        private const val MAX_OCCURRENCE_LOOKAHEAD = 3
    }
}
