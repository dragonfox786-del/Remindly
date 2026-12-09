package com.eventstracker.widgets

import java.time.Instant
import java.time.ZoneId

/**
 * Pure math: the next instant at which a widget's displayed text can change. No Android dependencies.
 * All results are strictly greater than the `nowMillis` passed in.
 */
object WidgetNextChange {
    private const val DAY_MILLIS = 24 * 60 * 60_000L

    /** Start of the next local calendar day after [nowMillis]. */
    fun nextLocalMidnight(nowMillis: Long, zoneId: ZoneId): Long =
        Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate().plusDays(1)
            .atStartOfDay(zoneId).toInstant().toEpochMilli()

    /**
     * Instants at which an event's widget text must change: when the live chronometer should start
     * (moment - 24h, +1ms so remaining is strictly under 24h) and at the moment itself. Only those still in the future (> [nowMillis]).
     */
    private fun momentChanges(momentMillis: Long, nowMillis: Long): List<Long> =
        listOf(momentMillis - DAY_MILLIS + 1, momentMillis).filter { it > nowMillis }

    /**
     * Countdown widget: min(next local midnight, moment - 24h, moment), considering only future
     * instants. The hours-mode countdown itself is ticked by the launcher (Chronometer).
     */
    fun countdownChange(momentMillis: Long?, nowMillis: Long, zoneId: ZoneId): Long {
        val midnight = nextLocalMidnight(nowMillis, zoneId)
        if (momentMillis == null) return midnight
        return (momentChanges(momentMillis, nowMillis) + midnight).min()
    }

    /** Event list widget: min(next local midnight, per shown event moment - 24h and moment). */
    fun eventsChange(momentsMillis: List<Long>, nowMillis: Long, zoneId: ZoneId): Long =
        (momentsMillis.flatMap { momentChanges(it, nowMillis) } + nextLocalMidnight(nowMillis, zoneId)).min()
}
