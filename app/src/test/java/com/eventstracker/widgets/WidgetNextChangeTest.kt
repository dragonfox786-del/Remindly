package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WidgetNextChangeTest {
    private val zone = ZoneOffset.UTC
    private fun ms(dt: LocalDateTime): Long = dt.toInstant(ZoneOffset.UTC).toEpochMilli()
    private val minute = 60_000L
    private val hour = 60 * minute

    @Test
    fun midnightIsStartOfNextDay() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 23, 59, 30))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.nextLocalMidnight(now, zone))
    }

    @Test
    fun countdownNoEventUsesMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.countdownChange(null, now, zone))
    }

    @Test
    fun countdownFarEventUsesMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        val moment = ms(LocalDateTime.of(2026, 6, 20, 18, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun countdownEntersHoursModeBeforeMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        val moment = now + 26 * hour // hours mode starts 2h from now, before midnight (14h away)
        assertEquals(moment - 24 * hour + 1, WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun countdownInHoursModeWaitsForMomentNotMinutes() {
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        val now = moment - 5 * hour - 20 * minute
        assertEquals(moment, WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun countdownHoursModeCrossingMidnightUsesMidnightFirst() {
        val moment = ms(LocalDateTime.of(2026, 6, 16, 6, 0))
        val now = ms(LocalDateTime.of(2026, 6, 15, 20, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun countdownPastMomentUsesMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 19, 0))
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun eventsNoneUsesMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.eventsChange(emptyList(), now, zone))
    }

    @Test
    fun eventsPicksEarliestMomentOrChronometerStart() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        val soon = now + 3 * hour
        val later = now + 30 * hour // chronometer starts in 6h
        val far = now + 10 * 24 * hour
        assertEquals(soon, WidgetNextChange.eventsChange(listOf(far, later, soon), now, zone))
        assertEquals(later - 24 * hour + 1, WidgetNextChange.eventsChange(listOf(far, later), now, zone))
    }

    @Test
    fun eventsIgnorePastMoments() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        assertEquals(
            ms(LocalDateTime.of(2026, 6, 16, 0, 0)),
            WidgetNextChange.eventsChange(listOf(now - hour), now, zone)
        )
    }
}
