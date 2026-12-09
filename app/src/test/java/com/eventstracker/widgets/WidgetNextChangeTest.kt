package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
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
    fun countdownHoursModeStepsEveryMinute() {
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        val now = moment - 5 * hour - 20 * minute // exactly 320 min left
        // ceil(remaining) = 320; text becomes 319 once remaining <= 319 min.
        assertEquals(moment - 319 * minute, WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun countdownPastMomentUsesMidnight() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 19, 0))
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        assertEquals(ms(LocalDateTime.of(2026, 6, 16, 0, 0)), WidgetNextChange.countdownChange(moment, now, zone))
    }

    @Test
    fun detailedSameDayIsMinuteGranular() {
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        val now = moment - 90 * minute - 30_000L // 90.5 min left -> "In 1h 30m"
        val date = LocalDate.of(2026, 6, 15)
        assertEquals(moment - 90 * minute + 1, WidgetNextChange.detailedCountdownChange(moment, date, date, now))
    }

    @Test
    fun detailedLastMinuteChangesAtMoment() {
        val moment = ms(LocalDateTime.of(2026, 6, 15, 18, 0))
        val date = LocalDate.of(2026, 6, 15)
        assertEquals(moment, WidgetNextChange.detailedCountdownChange(moment, date, date, moment - 20_000L))
    }

    @Test
    fun detailedTomorrowIsHourly() {
        val moment = ms(LocalDateTime.of(2026, 6, 16, 18, 0))
        val now = ms(LocalDateTime.of(2026, 6, 15, 20, 30)) // 21.5h left
        val next = WidgetNextChange.detailedCountdownChange(moment, LocalDate.of(2026, 6, 16), LocalDate.of(2026, 6, 15), now)
        assertEquals(moment - 21 * hour + 1, next)
    }

    @Test
    fun detailedFarOrPastNeedsNoSpecialTick() {
        val now = ms(LocalDateTime.of(2026, 6, 15, 10, 0))
        val today = LocalDate.of(2026, 6, 15)
        assertNull(WidgetNextChange.detailedCountdownChange(now + 5 * 24 * hour, today.plusDays(5), today, now))
        assertNull(WidgetNextChange.detailedCountdownChange(now - hour, today, today, now))
    }
}
