package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class CountdownFormatTest {

    private fun instant(dt: LocalDateTime): Long = dt.toInstant(ZoneOffset.UTC).toEpochMilli()

    private val eventAt = LocalDateTime.of(2026, 6, 20, 18, 0)
    private val eventDate = LocalDate.of(2026, 6, 20)

    private fun compute(now: LocalDateTime) = CountdownFormat.compute(
        eventMomentMillis = instant(eventAt),
        eventDate = eventDate,
        today = now.toLocalDate(),
        nowMillis = instant(now)
    )

    @Test
    fun multiDayShowsDays() {
        assertEquals(CountdownDisplay.Days(5), compute(LocalDateTime.of(2026, 6, 15, 8, 0)))
    }

    @Test
    fun justOverTwentyFourHoursStillShowsDays() {
        assertEquals(CountdownDisplay.Days(1), compute(LocalDateTime.of(2026, 6, 19, 17, 59)))
    }

    @Test
    fun exactlyTwentyFourHoursShowsDays() {
        assertEquals(CountdownDisplay.Days(1), compute(LocalDateTime.of(2026, 6, 19, 18, 0)))
    }

    @Test
    fun underTwentyFourHoursShowsHoursAcrossMidnight() {
        assertEquals(CountdownDisplay.Hours(18, 1), compute(LocalDateTime.of(2026, 6, 19, 23, 59)))
    }

    @Test
    fun hoursAndMinutesOnEventDay() {
        assertEquals(CountdownDisplay.Hours(5, 20), compute(LocalDateTime.of(2026, 6, 20, 12, 40)))
    }

    @Test
    fun underAnHourShowsMinutesOnly() {
        assertEquals(CountdownDisplay.Hours(0, 45), compute(LocalDateTime.of(2026, 6, 20, 17, 15)))
    }

    @Test
    fun partialMinuteRoundsUp() {
        assertEquals(
            CountdownDisplay.Hours(0, 1),
            compute(LocalDateTime.of(2026, 6, 20, 17, 59, 10))
        )
    }

    @Test
    fun momentPassedOnEventDayShowsToday() {
        assertEquals(CountdownDisplay.Today, compute(LocalDateTime.of(2026, 6, 20, 18, 0)))
        assertEquals(CountdownDisplay.Today, compute(LocalDateTime.of(2026, 6, 20, 21, 30)))
    }

    @Test
    fun midnightEventDayStartShowsTodayAfterwards() {
        val midnight = LocalDateTime.of(2026, 6, 20, 0, 0)
        val result = CountdownFormat.compute(
            eventMomentMillis = instant(midnight),
            eventDate = eventDate,
            today = eventDate,
            nowMillis = instant(midnight.plusHours(3))
        )
        assertEquals(CountdownDisplay.Today, result)
    }

    @Test
    fun labels() {
        assertEquals("5h 20m", CountdownFormat.hoursLabel(5, 20))
        assertEquals("1h 0m", CountdownFormat.hoursLabel(1, 0))
        assertEquals("45m", CountdownFormat.hoursLabel(0, 45))
    }

    @Test
    fun nextMinuteBoundaryIsStrictlyAfterNow() {
        assertEquals(120_000L, CountdownFormat.nextMinuteBoundary(60_001L))
        assertEquals(120_000L, CountdownFormat.nextMinuteBoundary(60_000L))
    }
}
