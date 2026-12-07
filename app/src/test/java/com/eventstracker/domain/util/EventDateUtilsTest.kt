package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.domain.util.EventDateUtils.ParsedContactDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime

class EventDateUtilsTest {

    private val utcZone: ZoneId = ZoneOffset.UTC
    private val newYorkZone: ZoneId = ZoneId.of("America/New_York")
    private val losAngelesZone: ZoneId = ZoneId.of("America/Los_Angeles")
    private val kolkataZone: ZoneId = ZoneId.of("Asia/Kolkata")

    private fun eventAt(
        date: LocalDate,
        category: EventCategory = EventCategory.BIRTHDAY,
        hour: Int = 9,
        minute: Int = 0,
        zoneId: ZoneId = utcZone
    ): Event = Event(
        id = 1L,
        title = "Test Event",
        category = category,
        date = EventDateUtils.toLocalEventMillis(date, hour = hour, minute = minute, zoneId = zoneId),
        createdAt = 0L
    )

    // --- parseContactBirthday ---

    @Test
    fun parseContactBirthday_validFormats_returnsExpectedParsedDate() {
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("1995-05-14")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("--05-14")
        )
        assertEquals(
            ParsedContactDate(month = 2, day = 29, year = null),
            EventDateUtils.parseContactBirthday("--02-29")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("05-14")
        )
        assertEquals(
            ParsedContactDate(month = 2, day = 29, year = 1992),
            EventDateUtils.parseContactBirthday("19920229")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("1995/05/14")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("1995-05-14T10:00:00Z")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("  --0514  ")
        )
    }

    @Test
    fun parseContactBirthday_invalidInputs_returnsNull() {
        val invalidInputs = listOf(
            "",
            "   ",
            "abc",
            "2000-13-01",
            "2000-02-30",
            "--02-30",
            "1995-00-10",
            "1995-04-31",
            "0000-05-14"
        )
        invalidInputs.forEach { input ->
            assertNull("Expected null for invalid input '$input'", EventDateUtils.parseContactBirthday(input))
        }
    }

    // --- resolveDateInYear ---

    @Test
    fun resolveDateInYear_feb29_resolvesToFeb29InLeapYearAndFeb28InNonLeapYear() {
        val leapBase = LocalDate.of(2000, Month.FEBRUARY, 29)

        assertEquals(LocalDate.of(2024, Month.FEBRUARY, 29), EventDateUtils.resolveDateInYear(leapBase, 2024))
        assertEquals(LocalDate.of(2028, Month.FEBRUARY, 29), EventDateUtils.resolveDateInYear(leapBase, 2028))
        assertEquals(LocalDate.of(2025, Month.FEBRUARY, 28), EventDateUtils.resolveDateInYear(leapBase, 2025))
        assertEquals(LocalDate.of(2026, Month.FEBRUARY, 28), EventDateUtils.resolveDateInYear(leapBase, 2026))
        assertEquals(LocalDate.of(2100, Month.FEBRUARY, 28), EventDateUtils.resolveDateInYear(leapBase, 2100))
    }

    @Test
    fun resolveDateInYear_regularDate_preservesMonthAndDay() {
        val regularBase = LocalDate.of(1995, Month.MAY, 14)
        assertEquals(LocalDate.of(2026, Month.MAY, 14), EventDateUtils.resolveDateInYear(regularBase, 2026))
    }

    // --- nextBirthdayMillis, nextOccurrenceDate & nextOccurrenceMillis ---

    @Test
    fun nextOccurrence_birthdayEarlierInCurrentYear_wrapsToNextYear() {
        val parsed = ParsedContactDate(month = 3, day = 10, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 3, 10), EventCategory.BIRTHDAY, zoneId = utcZone)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(8, 0), utcZone).toInstant().toEpochMilli()

        val expectedDate = LocalDate.of(2027, 3, 10)
        val expectedMillis = EventDateUtils.toLocalEventMillis(expectedDate, hour = 9, minute = 0, zoneId = utcZone)

        assertEquals(expectedDate, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, nowMillis, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextBirthdayMillis(parsed, nowMillis, utcZone))
    }

    @Test
    fun nextOccurrence_birthdayLaterInCurrentYear_staysInCurrentYear() {
        val parsed = ParsedContactDate(month = 11, day = 20, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 11, 20), EventCategory.BIRTHDAY, zoneId = utcZone)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(12, 0), utcZone).toInstant().toEpochMilli()

        val expectedDate = LocalDate.of(2026, 11, 20)
        val expectedMillis = EventDateUtils.toLocalEventMillis(expectedDate, hour = 9, minute = 0, zoneId = utcZone)

        assertEquals(expectedDate, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, nowMillis, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextBirthdayMillis(parsed, nowMillis, utcZone))
    }

    @Test
    fun nextOccurrence_birthdayTodayBeforeAndAfterNineAm_handlesTimeCutoff() {
        val parsed = ParsedContactDate(month = 6, day = 15, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 6, 15), EventCategory.BIRTHDAY, hour = 9, minute = 0, zoneId = utcZone)
        val today = LocalDate.of(2026, 6, 15)

        val beforeNineMillis = ZonedDateTime.of(today, LocalTime.of(8, 59), utcZone).toInstant().toEpochMilli()
        val atNineMillis = ZonedDateTime.of(today, LocalTime.of(9, 0), utcZone).toInstant().toEpochMilli()
        val afterNineMillis = ZonedDateTime.of(today, LocalTime.of(9, 1), utcZone).toInstant().toEpochMilli()

        val thisYearNineMillis = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 15), hour = 9, minute = 0, zoneId = utcZone)
        val nextYearNineMillis = EventDateUtils.toLocalEventMillis(LocalDate.of(2027, 6, 15), hour = 9, minute = 0, zoneId = utcZone)

        assertEquals(today, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))

        assertEquals(thisYearNineMillis, EventDateUtils.nextBirthdayMillis(parsed, beforeNineMillis, utcZone))
        assertEquals(thisYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, beforeNineMillis, utcZone))

        assertEquals(nextYearNineMillis, EventDateUtils.nextBirthdayMillis(parsed, atNineMillis, utcZone))
        assertEquals(nextYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, atNineMillis, utcZone))

        assertEquals(nextYearNineMillis, EventDateUtils.nextBirthdayMillis(parsed, afterNineMillis, utcZone))
        assertEquals(nextYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, afterNineMillis, utcZone))
    }

    @Test
    fun nextOccurrence_nonRecurringOtherInPast_doesNotWrapToNextYear() {
        val baseDate = LocalDate.of(2025, 3, 10)
        val otherEvent = eventAt(baseDate, EventCategory.OTHER, hour = 9, minute = 0, zoneId = utcZone)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(10, 0), utcZone).toInstant().toEpochMilli()

        assertEquals(baseDate, EventDateUtils.nextOccurrenceDate(otherEvent, today, utcZone))
        assertEquals(otherEvent.date, EventDateUtils.nextOccurrenceMillis(otherEvent, nowMillis, utcZone))
    }

    // --- occursOnDate ---

    @Test
    fun occursOnDate_pastAndFutureBirthdaysAndNonRecurringOther() {
        val pastBirthday = eventAt(LocalDate.of(1995, 6, 10), EventCategory.BIRTHDAY, zoneId = utcZone)
        assertTrue(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(2026, 6, 10), utcZone))
        assertFalse(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(2026, 6, 11), utcZone))
        assertFalse(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(1994, 6, 10), utcZone))

        val futureBirthday = eventAt(LocalDate.of(2028, 6, 10), EventCategory.BIRTHDAY, zoneId = utcZone)
        assertFalse(EventDateUtils.occursOnDate(futureBirthday, LocalDate.of(2026, 6, 10), utcZone))
        assertTrue(EventDateUtils.occursOnDate(futureBirthday, LocalDate.of(2028, 6, 10), utcZone))

        val otherEvent = eventAt(LocalDate.of(2025, 6, 10), EventCategory.OTHER, zoneId = utcZone)
        assertTrue(EventDateUtils.occursOnDate(otherEvent, LocalDate.of(2025, 6, 10), utcZone))
        assertFalse(EventDateUtils.occursOnDate(otherEvent, LocalDate.of(2026, 6, 10), utcZone))
    }

    @Test
    fun occursOnDate_leapDayBirthday_matchesFeb28InNonLeapYear() {
        val leapBirthday = eventAt(LocalDate.of(1996, 2, 29), EventCategory.BIRTHDAY, zoneId = utcZone)
        assertTrue(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2024, 2, 29), utcZone))
        assertTrue(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2025, 2, 28), utcZone))
        assertFalse(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2025, 3, 1), utcZone))
    }

    // --- getFilterRangeMillis ---

    @Test
    fun getFilterRangeMillis_inclusiveBoundariesForAllFilters() {
        val today = LocalDate.of(2026, 6, 10)

        fun assertRangeContainsDay(filter: TimeFilter, expectedStartDate: LocalDate, expectedEndDate: LocalDate) {
            val (start, end) = EventDateUtils.getFilterRangeMillis(filter, today, utcZone)
            val expectedStart = expectedStartDate.atStartOfDay(utcZone).toInstant().toEpochMilli()
            val expectedEnd = expectedEndDate.plusDays(1).atStartOfDay(utcZone).toInstant().toEpochMilli() - 1L
            assertEquals(expectedStart, start)
            assertEquals(expectedEnd, end)
            assertTrue(start in start..end)
            assertTrue(end in start..end)
            assertFalse((start - 1L) in start..end)
            assertFalse((end + 1L) in start..end)
        }

        assertRangeContainsDay(TimeFilter.TODAY, today, today)
        assertRangeContainsDay(TimeFilter.TOMORROW, today.plusDays(1), today.plusDays(1))
        assertRangeContainsDay(TimeFilter.FIFTEEN_DAYS, today, today.plusDays(15))
        assertRangeContainsDay(TimeFilter.SIXTY_DAYS, today, today.plusDays(60))

        // Verify day +15 at 23:59:59.999 is inside FIFTEEN_DAYS and day +16 00:00:00 is outside
        val (fifteenStart, fifteenEnd) = EventDateUtils.getFilterRangeMillis(TimeFilter.FIFTEEN_DAYS, today, utcZone)
        val day15LateMillis = ZonedDateTime.of(today.plusDays(15), LocalTime.of(23, 59, 59, 999_000_000), utcZone)
            .toInstant().toEpochMilli()
        val day16StartMillis = today.plusDays(16).atStartOfDay(utcZone).toInstant().toEpochMilli()
        assertTrue(day15LateMillis in fifteenStart..fifteenEnd)
        assertFalse(day16StartMillis in fifteenStart..fifteenEnd)
    }

    @Test
    fun getFilterRangeMillis_dstSpringForwardInNewYork_respectsCalendarDayBoundaries() {
        // 2026-03-08 is US DST spring-forward in America/New_York (23-hour day)
        val springForwardDay = LocalDate.of(2026, 3, 8)
        val (todayStart, todayEnd) = EventDateUtils.getFilterRangeMillis(
            TimeFilter.TODAY,
            today = springForwardDay,
            zoneId = newYorkZone
        )

        val expectedTodayStart = springForwardDay.atStartOfDay(newYorkZone).toInstant().toEpochMilli()
        val expectedTodayEnd = springForwardDay.plusDays(1).atStartOfDay(newYorkZone).toInstant().toEpochMilli() - 1L
        assertEquals(expectedTodayStart, todayStart)
        assertEquals(expectedTodayEnd, todayEnd)
        // Confirm the day spans 23 hours (82,800,000 ms) rather than 24 hours
        assertEquals(23L * 3_600_000L, (todayEnd + 1L) - todayStart)

        // Verify FIFTEEN_DAYS starting on 2026-03-08 ends at 2026-03-23 23:59:59.999 EDT
        val (fifteenStart, fifteenEnd) = EventDateUtils.getFilterRangeMillis(
            TimeFilter.FIFTEEN_DAYS,
            today = springForwardDay,
            zoneId = newYorkZone
        )
        val day15Evening = ZonedDateTime.of(
            springForwardDay.plusDays(15),
            LocalTime.of(23, 30),
            newYorkZone
        ).toInstant().toEpochMilli()
        val day16Midnight = springForwardDay.plusDays(16).atStartOfDay(newYorkZone).toInstant().toEpochMilli()

        assertEquals(expectedTodayStart, fifteenStart)
        assertTrue(day15Evening in fifteenStart..fifteenEnd)
        assertFalse(day16Midnight in fifteenStart..fifteenEnd)
    }

    // --- getCountdownText ---

    @Test
    fun getCountdownText_todayTomorrowFutureAndPastOther() {
        val today = LocalDate.of(2026, 6, 15)

        val todayEvent = eventAt(today, EventCategory.BIRTHDAY, zoneId = utcZone)
        assertEquals("Today!", EventDateUtils.getCountdownText(todayEvent, today, utcZone))

        val tomorrowEvent = eventAt(today.plusDays(1), EventCategory.OTHER, zoneId = utcZone)
        assertEquals("Tomorrow", EventDateUtils.getCountdownText(tomorrowEvent, today, utcZone))

        val futureEvent = eventAt(today.plusDays(7), EventCategory.OTHER, zoneId = utcZone)
        assertEquals("In 7 days", EventDateUtils.getCountdownText(futureEvent, today, utcZone))

        val pastOtherOneDay = eventAt(today.minusDays(1), EventCategory.OTHER, zoneId = utcZone)
        assertEquals("1 days ago", EventDateUtils.getCountdownText(pastOtherOneDay, today, utcZone))

        val pastOtherFiveDays = eventAt(today.minusDays(5), EventCategory.OTHER, zoneId = utcZone)
        assertEquals("5 days ago", EventDateUtils.getCountdownText(pastOtherFiveDays, today, utcZone))
    }

    // --- datePickerUtcMillisToLocalEventMillis & localEventMillisToDatePickerUtcMillis ---

    @Test
    fun datePickerRoundtrip_negativeAndPositiveUtcOffsets_preservesCalendarDate() {
        val testDates = listOf(
            LocalDate.of(2026, 1, 15),
            LocalDate.of(2026, 3, 8),
            LocalDate.of(2026, 7, 4),
            LocalDate.of(2026, 12, 31)
        )

        listOf(losAngelesZone, kolkataZone).forEach { zone ->
            testDates.forEach { date ->
                val pickerUtcMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val localEventMillis = EventDateUtils.datePickerUtcMillisToLocalEventMillis(
                    utcMillis = pickerUtcMillis,
                    hour = 9,
                    minute = 0,
                    zoneId = zone
                )

                val localZoned = Instant.ofEpochMilli(localEventMillis).atZone(zone)
                assertEquals(date, localZoned.toLocalDate())
                assertEquals(9, localZoned.hour)
                assertEquals(0, localZoned.minute)

                val roundtripUtcMillis = EventDateUtils.localEventMillisToDatePickerUtcMillis(
                    epochMillis = localEventMillis,
                    zoneId = zone
                )
                assertEquals(pickerUtcMillis, roundtripUtcMillis)
            }
        }

        // Also check late-night / early-morning local times where UTC date differs from local date
        val localDate = LocalDate.of(2026, 6, 15)
        val lateNightLaMillis = EventDateUtils.toLocalEventMillis(localDate, hour = 23, minute = 30, zoneId = losAngelesZone)
        val earlyMorningKolkataMillis = EventDateUtils.toLocalEventMillis(localDate, hour = 0, minute = 30, zoneId = kolkataZone)
        val expectedPickerUtc = localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        assertEquals(expectedPickerUtc, EventDateUtils.localEventMillisToDatePickerUtcMillis(lateNightLaMillis, losAngelesZone))
        assertEquals(expectedPickerUtc, EventDateUtils.localEventMillisToDatePickerUtcMillis(earlyMorningKolkataMillis, kolkataZone))
    }
}
