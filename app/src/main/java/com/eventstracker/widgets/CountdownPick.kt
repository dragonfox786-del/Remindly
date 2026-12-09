package com.eventstracker.widgets

import java.time.LocalDate
import java.util.Locale

/** Pure choice of the event an automatic Countdown widget shows. No Android dependencies. */
object CountdownPick {

    /** One event's next occurrence: its calendar [date] and exact [momentMillis]. */
    data class Candidate<T>(val item: T, val title: String, val date: LocalDate, val momentMillis: Long)

    /**
     * By time, not name:
     * 1. the next event still to come today;
     * 2. otherwise the event that most recently happened today (keeps its 🎉 until midnight);
     * 3. otherwise the next event to come on a later day.
     * Ties at the same instant are broken by title.
     */
    fun <T> automatic(candidates: List<Candidate<T>>, today: LocalDate, nowMillis: Long): Candidate<T>? {
        val upcoming = candidates
            .filter { it.momentMillis > nowMillis }
            .minWithOrNull(compareBy<Candidate<T>> { it.momentMillis }.thenBy { it.title.lowercase(Locale.US) })
        if (upcoming != null && upcoming.date == today) return upcoming
        val passedToday = candidates
            .filter { it.date == today && it.momentMillis <= nowMillis }
            .maxWithOrNull(
                compareBy<Candidate<T>> { it.momentMillis }
                    .then(compareByDescending { it.title.lowercase(Locale.US) })
            )
        return passedToday ?: upcoming
    }
}
