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
        nextOffsetTrigger(type.offsetsMillis, occurrenceMillis, nowMillis)

    /** The next trigger strictly after [nowMillis] over an explicit list of offsets (millis before the event). */
    fun nextOffsetTrigger(offsetsMillis: List<Long>, occurrenceMillis: Long, nowMillis: Long): Long? =
        offsetsMillis
            .map { occurrenceMillis - it }
            .filter { it > nowMillis }
            .minOrNull()

    /** A reminder trigger that came due while the device/app could not deliver it. */
    data class MissedTrigger(val occurrenceMillis: Long, val triggerMillis: Long)

    /**
     * All offsets (millis before the event) at which [event] would have fired a reminder, for catch-up:
     * DEFAULT = 24h before, interval types = every N hours inside the 24h window, others = their offsets.
     */
    fun catchUpOffsets(event: Event): List<Long> {
        val type = event.reminderType
        return when {
            type == ReminderType.NONE -> emptyList()
            type == ReminderType.DEFAULT -> listOf(DAY_MILLIS)
            type.isInterval -> {
                val interval = type.hours * HOUR_MILLIS
                generateSequence(DAY_MILLIS) { it - interval }.takeWhile { it >= 0L }.toList()
            }
            else -> event.effectiveOffsetsMillis()
        }
    }

    /**
     * The single most recent trigger (over [occurrences]) that is already in the past but within
     * [triggerGraceMillis], whose occurrence is not more than [occurrenceGraceMillis] in the past, that
     * was not created before the event existed ([notBeforeMillis]) and whose occurrence is not already
     * [isNotified]. Null when nothing was missed.
     */
    fun missedTrigger(
        offsetsMillis: List<Long>,
        occurrences: List<Long>,
        nowMillis: Long,
        notBeforeMillis: Long = Long.MIN_VALUE,
        isNotified: (Long) -> Boolean = { false },
        triggerGraceMillis: Long = DAY_MILLIS,
        occurrenceGraceMillis: Long = 12 * HOUR_MILLIS
    ): MissedTrigger? {
        var best: MissedTrigger? = null
        for (occurrence in occurrences.distinct()) {
            if (occurrence < nowMillis - occurrenceGraceMillis) continue
            if (isNotified(occurrence)) continue
            for (offset in offsetsMillis) {
                val trigger = occurrence - offset
                if (trigger > nowMillis || trigger < nowMillis - triggerGraceMillis) continue
                if (trigger < notBeforeMillis) continue
                if (best == null || trigger > best.triggerMillis) best = MissedTrigger(occurrence, trigger)
            }
        }
        return best
    }

    /** Human label for a reminder offset given in minutes before the event (0 = at event time). */
    fun offsetLabel(minutes: Int): String {
        val day = 1440
        return when {
            minutes <= 0 -> "At event time"
            minutes == day -> "1 day before"
            minutes == 3 * day -> "3 days before"
            minutes == 7 * day -> "1 week before"
            minutes == 14 * day -> "2 weeks before"
            minutes == 30 * day -> "1 month before"
            minutes % day == 0 -> "${minutes / day} days before"
            minutes % 60 == 0 -> {
                val h = minutes / 60
                if (h == 1) "1 hour before" else "$h hours before"
            }
            else -> "$minutes min before"
        }
    }

    /** Detailed one-line summary of all configured reminders (used in expanded event details). */
    fun summary(event: Event): String {
        if (event.reminderType != ReminderType.CUSTOM) return event.reminderType.displayName
        val offsets = event.reminderOffsetsMinutes.distinct().sortedDescending()
        if (offsets.isEmpty()) return ReminderType.NONE.displayName
        return offsets.joinToString(", ") { offsetLabel(it) }
    }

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

    private fun legacyOffsetLabel(offsetMillis: Long): String = when {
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
        if (type == ReminderType.CUSTOM && event.effectiveOffsetsMillis().isEmpty()) return "No reminder"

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

        if (type == ReminderType.CUSTOM) {
            val pending = event.effectiveOffsetsMillis().filter { occurrence - it > nowMillis }
            val largest = pending.maxOrNull() ?: return "Reminded"
            val base = offsetLabel((largest / 60_000L).toInt())
            return if (pending.size > 1) "$base +${pending.size - 1}" else base
        }

        val pendingOffset = type.offsetsMillis
            .filter { occurrence - it > nowMillis }
            .maxOrNull()
        return if (pendingOffset != null) legacyOffsetLabel(pendingOffset) else "Reminded"
    }
}
