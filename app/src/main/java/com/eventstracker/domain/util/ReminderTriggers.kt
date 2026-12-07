package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.ReminderType
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure trigger-time and label logic for reminders (no Android dependencies). */
object ReminderTriggers {

    private const val HOUR_MILLIS = 3_600_000L
    private const val DAY_MILLIS = 24 * HOUR_MILLIS

    /**
     * The next fixed-offset trigger strictly after [nowMillis] for [type] and the real-instant
     * [occurrenceMillis], or null when none is left (NONE, interval types, or all already passed).
     */
    fun nextOffsetTrigger(type: ReminderType, occurrenceMillis: Long, nowMillis: Long): Long? =
        type.offsetsMillis
            .map { occurrenceMillis - it }
            .filter { it > nowMillis }
            .minOrNull()

    /** The next interval-reminder trigger (window = 24h before the event) after [nowMillis], or null. */
    fun nextIntervalTrigger(type: ReminderType, occurrenceMillis: Long, nowMillis: Long): Long? {
        if (!type.isInterval) return null
        val interval = type.hours * HOUR_MILLIS
        var trigger = occurrenceMillis - DAY_MILLIS
        if (trigger <= nowMillis) {
            val steps = (nowMillis - trigger) / interval + 1
            trigger += steps * interval
        }
        return trigger.takeIf { it <= occurrenceMillis }
    }

    private fun offsetLabel(offsetMillis: Long): String = when {
        offsetMillis >= 7 * DAY_MILLIS -> "1 week before"
        offsetMillis >= DAY_MILLIS -> "24h before"
        else -> "On the day"
    }

    /**
     * Short label for the reminder row on an event card. Pending reminders show their schedule
     * ("24h before"); once the reminder time has passed for the upcoming occurrence it reads
     * "Reminded", or "Next reminder 6:00 PM" for interval types that still have a trigger left.
     */
    fun cardLabel(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val type = event.reminderType
        if (type == ReminderType.NONE) return "No reminder"

        // Use the occurrence the card displays (date-based: an event later today OR earlier today
        // is still "today"), not nextOccurrenceMillis, which rolls to next year once today's time passes.
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        val displayedDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
        val eventTime = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
        val occurrence = EventDateUtils.occurrenceToInstantMillis(displayedDate.atTime(eventTime), zoneId)

        if (type.isInterval) {
            val windowStart = occurrence - DAY_MILLIS
            if (nowMillis < windowStart) return "Every ${type.hours}h"
            val next = nextIntervalTrigger(type, occurrence, nowMillis) ?: return "Reminded"
            val formatter = DateTimeFormatter.ofPattern("h:mm a", locale)
            val time = EventDateUtils.instantToLocalDateTime(next, zoneId).format(formatter)
            return "Next reminder $time"
        }

        val pendingOffset = type.offsetsMillis
            .filter { occurrence - it > nowMillis }
            .maxOrNull()
        return if (pendingOffset != null) offsetLabel(pendingOffset) else "Reminded"
    }
}
