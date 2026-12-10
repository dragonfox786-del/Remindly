package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.domain.util.EventDateUtils.ParsedContactDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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
        repeatRule: RepeatRule = RepeatRule.defaultFor(category)
    ): Event = Event(
        id = 1L,
        title = "Test Event",
        category = category,
        date = EventDateUtils.toLocalEventMillis(date, hour = hour, minute = minute),
        createdAt = 0L,
        repeatRule = repeatRule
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
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("05/14")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("14/05/1995")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("05-14-1995")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 4, year = 1995),
            EventDateUtils.parseContactBirthday("04/05/1995")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("May 14, 1995")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = 1995),
            EventDateUtils.parseContactBirthday("14 May 1995")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("May 14")
        )
        assertEquals(
            ParsedContactDate(month = 5, day = 14, year = null),
            EventDateUtils.parseContactBirthday("14 May")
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
            "1995-02-29",
            "1995-00-10",
            "1995-04-31",
            "0000-05-14",
            "14/13/1995",
            "32/05/1995",
            "05/14/0000",
            "Feb 30, 2000",
            "31 April 1995",
            "Notamonth 14, 1995"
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

    // --- nextBirthdayFloatingMillis, nextOccurrenceDate & nextOccurrenceMillis ---

    @Test
    fun nextOccurrence_birthdayEarlierInCurrentYear_wrapsToNextYear() {
        val parsed = ParsedContactDate(month = 3, day = 10, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 3, 10), EventCategory.BIRTHDAY)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(8, 0), utcZone).toInstant().toEpochMilli()

        val expectedDate = LocalDate.of(2027, 3, 10)
        val expectedMillis = EventDateUtils.toLocalEventMillis(expectedDate, hour = 9, minute = 0)

        assertEquals(expectedDate, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, nowMillis, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextBirthdayFloatingMillis(parsed, nowMillis, utcZone))
    }

    @Test
    fun nextOccurrence_birthdayLaterInCurrentYear_staysInCurrentYear() {
        val parsed = ParsedContactDate(month = 11, day = 20, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 11, 20), EventCategory.BIRTHDAY)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(12, 0), utcZone).toInstant().toEpochMilli()

        val expectedDate = LocalDate.of(2026, 11, 20)
        val expectedMillis = EventDateUtils.toLocalEventMillis(expectedDate, hour = 9, minute = 0)

        assertEquals(expectedDate, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, nowMillis, utcZone))
        assertEquals(expectedMillis, EventDateUtils.nextBirthdayFloatingMillis(parsed, nowMillis, utcZone))
    }

    @Test
    fun nextOccurrence_birthdayTodayBeforeAndAfterNineAm_handlesTimeCutoff() {
        val parsed = ParsedContactDate(month = 6, day = 15, year = 1995)
        val birthdayEvent = eventAt(LocalDate.of(1995, 6, 15), EventCategory.BIRTHDAY, hour = 9, minute = 0)
        val today = LocalDate.of(2026, 6, 15)

        val beforeNineMillis = ZonedDateTime.of(today, LocalTime.of(8, 59), utcZone).toInstant().toEpochMilli()
        val atNineMillis = ZonedDateTime.of(today, LocalTime.of(9, 0), utcZone).toInstant().toEpochMilli()
        val afterNineMillis = ZonedDateTime.of(today, LocalTime.of(9, 1), utcZone).toInstant().toEpochMilli()

        val thisYearNineMillis = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 15), hour = 9, minute = 0)
        val nextYearNineMillis = EventDateUtils.toLocalEventMillis(LocalDate.of(2027, 6, 15), hour = 9, minute = 0)

        assertEquals(today, EventDateUtils.nextOccurrenceDate(birthdayEvent, today, utcZone))

        assertEquals(thisYearNineMillis, EventDateUtils.nextBirthdayFloatingMillis(parsed, beforeNineMillis, utcZone))
        assertEquals(thisYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, beforeNineMillis, utcZone))

        assertEquals(nextYearNineMillis, EventDateUtils.nextBirthdayFloatingMillis(parsed, atNineMillis, utcZone))
        assertEquals(nextYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, atNineMillis, utcZone))

        assertEquals(nextYearNineMillis, EventDateUtils.nextBirthdayFloatingMillis(parsed, afterNineMillis, utcZone))
        assertEquals(nextYearNineMillis, EventDateUtils.nextOccurrenceMillis(birthdayEvent, afterNineMillis, utcZone))
    }

    @Test
    fun nextOccurrence_nonRecurringOtherInPast_doesNotWrapToNextYear() {
        val baseDate = LocalDate.of(2025, 3, 10)
        val otherEvent = eventAt(baseDate, EventCategory.OTHER, hour = 9, minute = 0)
        val today = LocalDate.of(2026, 6, 15)
        val nowMillis = ZonedDateTime.of(today, LocalTime.of(10, 0), utcZone).toInstant().toEpochMilli()

        assertEquals(baseDate, EventDateUtils.nextOccurrenceDate(otherEvent, today, utcZone))
        assertEquals(otherEvent.date, EventDateUtils.nextOccurrenceMillis(otherEvent, nowMillis, utcZone))
    }

    // --- occursOnDate ---

    @Test
    fun occursOnDate_pastAndFutureBirthdaysAndNonRecurringOther() {
        val pastBirthday = eventAt(LocalDate.of(1995, 6, 10), EventCategory.BIRTHDAY)
        assertTrue(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(2026, 6, 10)))
        assertFalse(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(2026, 6, 11)))
        assertFalse(EventDateUtils.occursOnDate(pastBirthday, LocalDate.of(1994, 6, 10)))

        val futureBirthday = eventAt(LocalDate.of(2028, 6, 10), EventCategory.BIRTHDAY)
        assertFalse(EventDateUtils.occursOnDate(futureBirthday, LocalDate.of(2026, 6, 10)))
        assertTrue(EventDateUtils.occursOnDate(futureBirthday, LocalDate.of(2028, 6, 10)))

        val otherEvent = eventAt(LocalDate.of(2025, 6, 10), EventCategory.OTHER)
        assertTrue(EventDateUtils.occursOnDate(otherEvent, LocalDate.of(2025, 6, 10)))
        assertFalse(EventDateUtils.occursOnDate(otherEvent, LocalDate.of(2026, 6, 10)))
    }

    @Test
    fun occursOnDate_leapDayBirthday_matchesFeb28InNonLeapYear() {
        val leapBirthday = eventAt(LocalDate.of(1996, 2, 29), EventCategory.BIRTHDAY)
        assertTrue(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2024, 2, 29)))
        assertTrue(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2025, 2, 28)))
        assertFalse(EventDateUtils.occursOnDate(leapBirthday, LocalDate.of(2025, 3, 1)))
    }

    // --- getFilterRangeFloatingMillis ---

    @Test
    fun getFilterRangeFloatingMillis_inclusiveBoundariesForAllFilters() {
        val today = LocalDate.of(2026, 6, 10)

        fun assertRangeContainsDay(filter: TimeFilter, expectedStartDate: LocalDate, expectedEndDate: LocalDate) {
            val (start, end) = EventDateUtils.getFilterRangeFloatingMillis(filter, today, utcZone)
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
        val (fifteenStart, fifteenEnd) = EventDateUtils.getFilterRangeFloatingMillis(TimeFilter.FIFTEEN_DAYS, today, utcZone)
        val day15LateMillis = ZonedDateTime.of(today.plusDays(15), LocalTime.of(23, 59, 59, 999_000_000), utcZone)
            .toInstant().toEpochMilli()
        val day16StartMillis = today.plusDays(16).atStartOfDay(utcZone).toInstant().toEpochMilli()
        assertTrue(day15LateMillis in fifteenStart..fifteenEnd)
        assertFalse(day16StartMillis in fifteenStart..fifteenEnd)
    }

    @Test
    fun getFilterRangeFloatingMillis_isZoneIndependentAndAlways24Hours() {
        // Floating bounds are wall-clock days encoded at UTC, so DST days are still 24h wide.
        val springForwardDay = LocalDate.of(2026, 3, 8)
        listOf(utcZone, newYorkZone, kolkataZone).forEach { zone ->
            val (start, end) = EventDateUtils.getFilterRangeFloatingMillis(TimeFilter.TODAY, springForwardDay, zone)
            assertEquals(EventDateUtils.fromLocalDate(springForwardDay), start)
            assertEquals(24L * 3_600_000L, (end + 1L) - start)
        }
    }

    // --- getCountdownText ---

    @Test
    fun getCountdownText_todayTomorrowFutureAndPastOther() {
        val today = LocalDate.of(2026, 6, 15)

        val todayEvent = eventAt(today, EventCategory.BIRTHDAY)
        assertEquals("Today!", EventDateUtils.getCountdownText(todayEvent, today, utcZone))

        val tomorrowEvent = eventAt(today.plusDays(1), EventCategory.OTHER)
        assertEquals("Tomorrow", EventDateUtils.getCountdownText(tomorrowEvent, today, utcZone))

        val futureEvent = eventAt(today.plusDays(7), EventCategory.OTHER)
        assertEquals("In 7 days", EventDateUtils.getCountdownText(futureEvent, today, utcZone))

        val pastOtherOneDay = eventAt(today.minusDays(1), EventCategory.OTHER)
        assertEquals("1 day ago", EventDateUtils.getCountdownText(pastOtherOneDay, today, utcZone))

        val pastOtherFiveDays = eventAt(today.minusDays(5), EventCategory.OTHER)
        assertEquals("5 days ago", EventDateUtils.getCountdownText(pastOtherFiveDays, today, utcZone))
    }

    @Test
    fun repeatRule_monthlyAndWeekly_occursOnDateAndNextOccurrence() {
        val monthlyEndOfMonth = eventAt(
            date = LocalDate.of(2026, 1, 31),
            category = EventCategory.OTHER,
            hour = 9,
            repeatRule = RepeatRule.MONTHLY
        )
        assertTrue(EventDateUtils.isRecurring(monthlyEndOfMonth))
        assertFalse(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2025, 12, 31)))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 1, 31)))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 2, 28)))
        assertFalse(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 3, 28)))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 3, 31)))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 4, 30)))

        assertEquals(
            LocalDate.of(2026, 2, 28),
            EventDateUtils.nextOccurrenceDate(monthlyEndOfMonth, LocalDate.of(2026, 2, 10), utcZone)
        )
        assertEquals(
            LocalDate.of(2026, 3, 31),
            EventDateUtils.nextOccurrenceDate(monthlyEndOfMonth, LocalDate.of(2026, 3, 1), utcZone)
        )
        val feb28AfterNine = ZonedDateTime.of(LocalDate.of(2026, 2, 28), LocalTime.of(10, 0), utcZone)
            .toInstant().toEpochMilli()
        assertEquals(
            EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 3, 31), hour = 9),
            EventDateUtils.nextOccurrenceMillis(monthlyEndOfMonth, feb28AfterNine, utcZone)
        )

        val weeklyEvent = eventAt(
            date = LocalDate.of(2026, 6, 1),
            category = EventCategory.OTHER,
            hour = 9,
            repeatRule = RepeatRule.WEEKLY
        )
        assertTrue(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 1)))
        assertTrue(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 15)))
        assertFalse(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 16)))
        assertFalse(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 5, 25)))
        assertEquals(
            LocalDate.of(2026, 6, 15),
            EventDateUtils.nextOccurrenceDate(weeklyEvent, LocalDate.of(2026, 6, 9), utcZone)
        )
        val jun8AtTen = ZonedDateTime.of(LocalDate.of(2026, 6, 8), LocalTime.of(10, 0), utcZone)
            .toInstant().toEpochMilli()
        assertEquals(
            EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 15), hour = 9),
            EventDateUtils.nextOccurrenceMillis(weeklyEvent, jun8AtTen, utcZone)
        )

        val nonRecurringBirthday = eventAt(
            date = LocalDate.of(2025, 6, 10),
            category = EventCategory.BIRTHDAY,
            repeatRule = RepeatRule.NONE
        )
        assertFalse(EventDateUtils.isRecurring(nonRecurringBirthday))
        assertFalse(EventDateUtils.occursOnDate(nonRecurringBirthday, LocalDate.of(2026, 6, 10)))
        assertEquals(
            LocalDate.of(2025, 6, 10),
            EventDateUtils.nextOccurrenceDate(nonRecurringBirthday, LocalDate.of(2026, 6, 10), utcZone)
        )
    }

    @Test
    fun getDetailedCountdownText_formatsSameDayTomorrowAndFallback() {
        val today = LocalDate.of(2026, 6, 15)
        val todayEvent = eventAt(today, EventCategory.OTHER, hour = 9, minute = 0)

        val twoHoursFifteenBefore = ZonedDateTime.of(today, LocalTime.of(6, 45), utcZone).toInstant().toEpochMilli()
        assertEquals("In 2h 15m", EventDateUtils.getDetailedCountdownText(todayEvent, twoHoursFifteenBefore, utcZone))
        assertEquals("In 2:15:00", EventDateUtils.getDetailedCountdownText(todayEvent, twoHoursFifteenBefore, utcZone, withSeconds = true))

        val thirtyMinsBefore = ZonedDateTime.of(today, LocalTime.of(8, 30), utcZone).toInstant().toEpochMilli()
        assertEquals("In 30m", EventDateUtils.getDetailedCountdownText(todayEvent, thirtyMinsBefore, utcZone))
        assertEquals("In 0:30:00", EventDateUtils.getDetailedCountdownText(todayEvent, thirtyMinsBefore, utcZone, withSeconds = true))

        val atFiveTwentyLeft = ZonedDateTime.of(today, LocalTime.of(3, 39, 47), utcZone).toInstant().toEpochMilli()
        assertEquals("In 5:20:13", EventDateUtils.getDetailedCountdownText(todayEvent, atFiveTwentyLeft, utcZone, withSeconds = true))
        assertTrue(EventDateUtils.isWithinLiveCountdownWindow(todayEvent, atFiveTwentyLeft, utcZone))

        val nineHoursBeforeTomorrow = ZonedDateTime.of(today, LocalTime.of(0, 0), utcZone).toInstant().toEpochMilli()
        assertEquals(
            "In 9:00:00",
            EventDateUtils.getDetailedCountdownText(todayEvent, nineHoursBeforeTomorrow, utcZone, withSeconds = true)
        )

        val crossMidnightEvent = eventAt(today.plusDays(1), EventCategory.OTHER, hour = 1, minute = 0)
        val elevenPm = ZonedDateTime.of(today, LocalTime.of(23, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("In 2:00:00", EventDateUtils.getDetailedCountdownText(crossMidnightEvent, elevenPm, utcZone, withSeconds = true))

        val afterEventToday = ZonedDateTime.of(today, LocalTime.of(10, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("Today!", EventDateUtils.getDetailedCountdownText(todayEvent, afterEventToday, utcZone))

        val tomorrowEvent = eventAt(today.plusDays(1), EventCategory.OTHER, hour = 9, minute = 0)
        val todayAtSixAm = ZonedDateTime.of(today, LocalTime.of(6, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("1 day 3h left", EventDateUtils.getDetailedCountdownText(tomorrowEvent, todayAtSixAm, utcZone))

        val todayAtNineAm = ZonedDateTime.of(today, LocalTime.of(9, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("Tomorrow", EventDateUtils.getDetailedCountdownText(tomorrowEvent, todayAtNineAm, utcZone))

        val fiveDaysEvent = eventAt(today.plusDays(5), EventCategory.OTHER, hour = 9, minute = 0)
        assertEquals("In 5 days", EventDateUtils.getDetailedCountdownText(fiveDaysEvent, todayAtNineAm, utcZone))
    }

    // --- datePickerUtcMillisToLocalEventMillis & localEventMillisToDatePickerUtcMillis ---

    @Test
    fun datePickerRoundtrip_preservesCalendarDateAndTimeExactly() {
        val testDates = listOf(
            LocalDate.of(2026, 1, 15),
            LocalDate.of(2026, 3, 8),
            LocalDate.of(2026, 7, 4),
            LocalDate.of(2026, 12, 31),
            LocalDate.of(1900, 1, 1)
        )
        val times = listOf(0 to 0, 0 to 30, 9 to 0, 12 to 5, 23 to 59)

        testDates.forEach { date ->
            val pickerUtcMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            times.forEach { (hour, minute) ->
                val eventMillis = EventDateUtils.datePickerUtcMillisToLocalEventMillis(pickerUtcMillis, hour, minute)
                val ldt = EventDateUtils.toLocalDateTime(eventMillis)
                assertEquals(date, ldt.toLocalDate())
                assertEquals(hour, ldt.hour)
                assertEquals(minute, ldt.minute)
                assertEquals(pickerUtcMillis, EventDateUtils.localEventMillisToDatePickerUtcMillis(eventMillis))
            }
        }
    }

    // --- floating encoding ---

    @Test
    fun floatingEncoding_roundTripsDateTime() {
        val ldt = LocalDateTime.of(2026, 3, 5, 9, 0)
        val millis = EventDateUtils.fromLocalDateTime(ldt)
        assertEquals(ldt.toInstant(ZoneOffset.UTC).toEpochMilli(), millis)
        assertEquals(ldt, EventDateUtils.toLocalDateTime(millis))
        assertEquals(ldt.toLocalDate(), EventDateUtils.toLocalDate(millis))
        assertEquals(LocalDate.of(2026, 3, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            EventDateUtils.fromLocalDate(LocalDate.of(2026, 3, 5)))
    }

    @Test
    fun floatingEncoding_preEpochDatesRoundTrip() {
        val ldt = LocalDateTime.of(1955, 7, 21, 6, 45)
        val millis = EventDateUtils.fromLocalDateTime(ldt)
        assertTrue(millis < 0L)
        assertEquals(ldt, EventDateUtils.toLocalDateTime(millis))
        assertEquals(LocalDate.of(1955, 7, 21), EventDateUtils.toLocalDate(millis))

        val base = EventDateUtils.fromLocalDate(LocalDate.of(1900, 1, 1))
        assertTrue(base < 0L)
        assertEquals(LocalDate.of(1900, 1, 1), EventDateUtils.toLocalDate(base))
        assertEquals(base, EventDateUtils.datePickerUtcMillisToLocalEventMillis(base, 0, 0))
    }

    @Test
    fun legacyInstantToFloating_usesGivenZoneWallClock() {
        // Old semantic: absolute instant. 2026-03-05T09:00 in Kolkata == 03:30Z.
        val oldInstant = ZonedDateTime.of(LocalDateTime.of(2026, 3, 5, 9, 0), kolkataZone).toInstant().toEpochMilli()
        assertEquals(
            EventDateUtils.fromLocalDateTime(LocalDateTime.of(2026, 3, 5, 9, 0)),
            EventDateUtils.instantToFloatingMillis(oldInstant, kolkataZone)
        )
        // Same formula as the DB migration / old-backup import.
        val migrationFormula = LocalDateTime.ofInstant(Instant.ofEpochMilli(oldInstant), kolkataZone)
            .toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(migrationFormula, EventDateUtils.instantToFloatingMillis(oldInstant, kolkataZone))

        // Pre-1970 instant.
        val oldNegative = ZonedDateTime.of(LocalDateTime.of(1960, 12, 31, 23, 30), newYorkZone).toInstant().toEpochMilli()
        assertTrue(oldNegative < 0L)
        assertEquals(
            EventDateUtils.fromLocalDateTime(LocalDateTime.of(1960, 12, 31, 23, 30)),
            EventDateUtils.instantToFloatingMillis(oldNegative, newYorkZone)
        )
    }

    @Test
    fun nineAmEvent_occursAtNineAmLocalInAnySystemZone() {
        val event = eventAt(LocalDate.of(2026, 3, 5), EventCategory.OTHER, hour = 9, minute = 0, repeatRule = RepeatRule.NONE)
        listOf(kolkataZone, newYorkZone, losAngelesZone, utcZone).forEach { zone ->
            val now = ZonedDateTime.of(LocalDateTime.of(2026, 3, 1, 12, 0), zone).toInstant().toEpochMilli()
            val occurrence = EventDateUtils.nextOccurrenceMillis(event, now, zone)
            val local = Instant.ofEpochMilli(occurrence).atZone(zone)
            assertEquals(LocalDateTime.of(2026, 3, 5, 9, 0), local.toLocalDateTime())
            assertEquals(LocalDate.of(2026, 3, 5), EventDateUtils.nextOccurrenceDate(event, LocalDate.of(2026, 3, 1), zone))
        }
    }

    @Test
    fun yearlyBirthday_keepsDateAndTimeAcrossZoneChange() {
        val birthday = eventAt(LocalDate.of(1990, 3, 5), EventCategory.BIRTHDAY, hour = 9, minute = 0)
        listOf(kolkataZone, newYorkZone).forEach { zone ->
            val now = ZonedDateTime.of(LocalDateTime.of(2026, 1, 10, 12, 0), zone).toInstant().toEpochMilli()
            val occurrence = Instant.ofEpochMilli(EventDateUtils.nextOccurrenceMillis(birthday, now, zone)).atZone(zone)
            assertEquals(LocalDateTime.of(2026, 3, 5, 9, 0), occurrence.toLocalDateTime())
        }
    }

    @Test
    fun feb29_birthdayStillResolvesWithFloatingDates() {
        val leap = eventAt(LocalDate.of(1996, 2, 29), EventCategory.BIRTHDAY, hour = 9, minute = 0)
        listOf(kolkataZone, newYorkZone).forEach { zone ->
            val now = ZonedDateTime.of(LocalDateTime.of(2026, 1, 10, 12, 0), zone).toInstant().toEpochMilli()
            val next = Instant.ofEpochMilli(EventDateUtils.nextOccurrenceMillis(leap, now, zone)).atZone(zone)
            assertEquals(LocalDateTime.of(2026, 2, 28, 9, 0), next.toLocalDateTime())
            val now2027 = ZonedDateTime.of(LocalDateTime.of(2027, 3, 1, 12, 0), zone).toInstant().toEpochMilli()
            val next2 = Instant.ofEpochMilli(EventDateUtils.nextOccurrenceMillis(leap, now2027, zone)).atZone(zone)
            assertEquals(LocalDateTime.of(2028, 2, 29, 9, 0), next2.toLocalDateTime())
        }
        assertTrue(EventDateUtils.occursOnDate(leap, LocalDate.of(2025, 2, 28)))
    }

    @Test
    fun feb29BaseDateUsesBirthYearWhenKnown() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = 1996)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1))
        val base = EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        assertEquals(LocalDate.of(1996, 2, 29), EventDateUtils.toLocalDate(base))
    }

    @Test
    fun feb29BaseDateUsesMostRecentLeapYearWhenYearUnknown() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = null)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1))
        val base = EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        assertEquals(LocalDate.of(2024, 2, 29), EventDateUtils.toLocalDate(base))
        assertEquals(2024, EventDateUtils.mostRecentLeapYear(2026))
        assertEquals(2028, EventDateUtils.mostRecentLeapYear(2028))
    }

    @Test
    fun feb29EventFallsBackToFeb28InNonLeapYearsAndKeepsFeb29InLeapYears() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = null)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1))
        val event = Event(
            id = 1L,
            title = "Leap",
            category = EventCategory.BIRTHDAY,
            date = EventDateUtils.birthdayBaseMillis(parsed, now, utcZone),
            createdAt = 0L,
            repeatRule = RepeatRule.YEARLY
        )
        assertEquals(
            LocalDate.of(2027, 2, 28),
            EventDateUtils.nextOccurrenceDate(event, LocalDate.of(2026, 6, 1), utcZone)
        )
        assertEquals(
            LocalDate.of(2028, 2, 29),
            EventDateUtils.nextOccurrenceDate(event, LocalDate.of(2027, 3, 1), utcZone)
        )
        assertTrue(EventDateUtils.occursOnDate(event, LocalDate.of(2029, 2, 28)))
        assertFalse(EventDateUtils.occursOnDate(event, LocalDate.of(2029, 3, 1)))
    }

    @Test
    fun nonFeb29BirthdayBaseMatchesNextBirthday() {
        val parsed = ParsedContactDate(month = 7, day = 4, year = 1990)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1))
        assertEquals(
            EventDateUtils.nextBirthdayFloatingMillis(parsed, now, utcZone),
            EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        )
    }
}
