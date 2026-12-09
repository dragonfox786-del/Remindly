package com.eventstracker.widgets

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the countdown widget badge should show. */
sealed interface CountdownDisplay {
    /** [days] >= 1 whole calendar days away. */
    data class Days(val days: Int) : CountdownDisplay

    /** Event moment is in the future and less than 24h away. */
    data class Hours(val momentMillis: Long) : CountdownDisplay

    /** Event day, and the event moment has already passed (or no earlier hours state applies). */
    data object Today : CountdownDisplay
}

/** Pure countdown calculation for the widget (no Android dependencies). */
object CountdownFormat {
    private const val DAY_MILLIS = 24 * 60 * 60_000L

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
            return CountdownDisplay.Hours(eventMomentMillis)
        }
        val days = ChronoUnit.DAYS.between(today, eventDate).toInt()
        return if (days <= 0) CountdownDisplay.Today else CountdownDisplay.Days(days)
    }

    /** Day-level text for widgets (no hourly/minute forms, so no frequent redraws are needed). */
    fun dayLabel(days: Long): String = when {
        days <= 0L -> "Today!"
        days == 1L -> "Tomorrow"
        else -> "In $days days"
    }
}
