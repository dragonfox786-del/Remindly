package com.eventstracker.widgets

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the countdown widget badge should show. */
sealed interface CountdownDisplay {
    /** [days] >= 1 whole calendar days away. */
    data class Days(val days: Int) : CountdownDisplay

    /** Event moment is in the future and less than 24h away. */
    data class Hours(val hours: Int, val minutes: Int) : CountdownDisplay

    /** Event day, and the event moment has already passed (or no earlier hours state applies). */
    data object Today : CountdownDisplay
}

/** Pure countdown calculation for the widget (no Android dependencies). */
object CountdownFormat {
    private const val MINUTE_MILLIS = 60_000L
    private const val DAY_MILLIS = 24 * 60 * MINUTE_MILLIS

    /**
     * @param eventMomentMillis real instant of the occurrence (date + time of day)
     * @param eventDate calendar date of the occurrence
     * @param today current local calendar date
     * @param nowMillis current real instant
     */
    fun compute(
        eventMomentMillis: Long,
        eventDate: LocalDate,
        today: LocalDate,
        nowMillis: Long
    ): CountdownDisplay {
        val remaining = eventMomentMillis - nowMillis
        if (remaining > 0L && remaining < DAY_MILLIS) {
            // Round up so the widget never shows 0m while the event is still in the future.
            val totalMinutes = ((remaining + MINUTE_MILLIS - 1) / MINUTE_MILLIS).toInt()
            return CountdownDisplay.Hours(totalMinutes / 60, totalMinutes % 60)
        }
        val days = ChronoUnit.DAYS.between(today, eventDate).toInt()
        return if (days <= 0) CountdownDisplay.Today else CountdownDisplay.Days(days)
    }

    /** "5h 20m", or "45m" under an hour. */
    fun hoursLabel(hours: Int, minutes: Int): String =
        if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"

    /** Next whole-minute boundary strictly after [nowMillis]. */
    fun nextMinuteBoundary(nowMillis: Long): Long =
        (nowMillis / MINUTE_MILLIS + 1) * MINUTE_MILLIS
}
