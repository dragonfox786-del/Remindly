package com.eventstracker.domain.util

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class SnoozeOptionsTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun millis(dt: LocalDateTime): Long = dt.atZone(zone).toInstant().toEpochMilli()

    @Test
    fun hourOptionsAddFixedDelays() {
        val now = millis(LocalDateTime.of(2026, 6, 10, 9, 15))
        assertEquals(now + 3_600_000L, SnoozeOptions.inOneHour(now))
        assertEquals(now + 3 * 3_600_000L, SnoozeOptions.inThreeHours(now))
    }

    @Test
    fun tomorrowMorningIsNextDayNineAm() {
        val now = millis(LocalDateTime.of(2026, 6, 10, 23, 30))
        assertEquals(millis(LocalDateTime.of(2026, 6, 11, 9, 0)), SnoozeOptions.tomorrowMorning(now, zone))
        val early = millis(LocalDateTime.of(2026, 6, 10, 1, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 11, 9, 0)), SnoozeOptions.tomorrowMorning(early, zone))
    }

    @Test
    fun weekendFromMidweekIsComingSaturdayTenAm() {
        // 2026-06-10 is a Wednesday; Saturday is 2026-06-13.
        val now = millis(LocalDateTime.of(2026, 6, 10, 15, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 13, 10, 0)), SnoozeOptions.thisWeekend(now, zone))
    }

    @Test
    fun weekendOnSaturdayBeforeAndAfterTen() {
        val before = millis(LocalDateTime.of(2026, 6, 13, 8, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 13, 10, 0)), SnoozeOptions.thisWeekend(before, zone))
        val after = millis(LocalDateTime.of(2026, 6, 13, 11, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 20, 10, 0)), SnoozeOptions.thisWeekend(after, zone))
    }

    @Test
    fun weekendOnSundayBeforeTenUsesTodayElseNextSaturday() {
        val before = millis(LocalDateTime.of(2026, 6, 14, 9, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 14, 10, 0)), SnoozeOptions.thisWeekend(before, zone))
        val after = millis(LocalDateTime.of(2026, 6, 14, 12, 0))
        assertEquals(millis(LocalDateTime.of(2026, 6, 20, 10, 0)), SnoozeOptions.thisWeekend(after, zone))
    }

    @Test
    fun customCombinesDateAndTime() {
        assertEquals(
            millis(LocalDateTime.of(2026, 12, 24, 18, 45)),
            SnoozeOptions.custom(LocalDate.of(2026, 12, 24), 18, 45, zone)
        )
    }
}
