package com.eventstracker.widgets

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Pure math: the next instant at which a widget's displayed text can change. No Android dependencies.
 * All results are strictly greater than the `nowMillis` passed in.
 */
object WidgetNextChange {
    private const val MINUTE_MILLIS = 60_000L
    private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
    private const val DAY_MILLIS = 24 * HOUR_MILLIS

    /** Start of the next local calendar day after [nowMillis]. */
    fun nextLocalMidnight(nowMillis: Long, zoneId: ZoneId): Long =
        Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
            .atStartOfDay(zoneId).toInstant().toEpochMilli()

    /**
     * Countdown widget. In hours mode (event moment within the next 24h) the text is
     * ceil(remaining minutes), so it changes when that ceiling steps down. Otherwise it changes when
     * hours mode begins (moment - 24h) or at local midnight, whichever is first.
     */
    fun countdownChange(momentMillis: Long?, nowMillis: Long, zoneId: ZoneId): Long {
        val midnight = nextLocalMidnight(nowMillis, zoneId)
        if (momentMillis == null) return midnight
        val remaining = momentMillis - nowMillis
        if (remaining <= 0L) return midnight
        if (remaining < DAY_MILLIS) {
            val minutesCeil = (remaining + MINUTE_MILLIS - 1) / MINUTE_MILLIS
            // Text switches to (minutesCeil - 1) once remaining <= (minutesCeil - 1) minutes.
            val next = momentMillis - (minutesCeil - 1) * MINUTE_MILLIS
            return minOf(midnight, if (next > nowMillis) next else nowMillis + 1)
        }
        val enterHours = momentMillis - DAY_MILLIS + 1
        return if (enterHours > nowMillis) minOf(midnight, enterHours) else midnight
    }

    /**
     * Matches EventDateUtils.getDetailedCountdownText: minute text on the event day while the moment
     * is still ahead, hourly "1 day Nh left" text the day before. Returns null when only a date
     * change (local midnight) can alter the text.
     */
    fun detailedCountdownChange(
        momentMillis: Long,
        eventDate: java.time.LocalDate,
        today: java.time.LocalDate,
        nowMillis: Long
    ): Long? {
        val days = ChronoUnit.DAYS.between(today, eventDate)
        val remaining = momentMillis - nowMillis
        if (remaining <= 0L) return null
        return when (days) {
            0L -> {
                val totalMinutes = remaining / MINUTE_MILLIS
                // Text is "In 1m" below one minute and flips to "Today!" at the moment itself.
                if (totalMinutes == 0L) momentMillis else momentMillis - totalMinutes * MINUTE_MILLIS + 1
            }
            1L -> {
                val hours = remaining / HOUR_MILLIS
                if (hours in 1L..48L) momentMillis - hours * HOUR_MILLIS + 1 else null
            }
            else -> null
        }
    }
}
