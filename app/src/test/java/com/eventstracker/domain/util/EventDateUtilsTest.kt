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
        zoneId: ZoneId = utcZone,
        repeatRule: RepeatRule = RepeatRule.defaultFor(category)
    ): Event = Event(
        id = 1L,
        title = "Test Event",
        category = category,
        date = EventDateUtils.toLocalEventMillis(date, hour = hour, minute = minute, zoneId = zoneId),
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
        assertEquals("1 day ago", EventDateUtils.getCountdownText(pastOtherOneDay, today, utcZone))

        val pastOtherFiveDays = eventAt(today.minusDays(5), EventCategory.OTHER, zoneId = utcZone)
        assertEquals("5 days ago", EventDateUtils.getCountdownText(pastOtherFiveDays, today, utcZone))
    }

    @Test
    fun repeatRule_monthlyAndWeekly_occursOnDateAndNextOccurrence() {
        val monthlyEndOfMonth = eventAt(
            date = LocalDate.of(2026, 1, 31),
            category = EventCategory.OTHER,
            hour = 9,
            zoneId = utcZone,
            repeatRule = RepeatRule.MONTHLY
        )
        assertTrue(EventDateUtils.isRecurring(monthlyEndOfMonth))
        assertFalse(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2025, 12, 31), utcZone))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 1, 31), utcZone))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 2, 28), utcZone))
        assertFalse(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 3, 28), utcZone))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 3, 31), utcZone))
        assertTrue(EventDateUtils.occursOnDate(monthlyEndOfMonth, LocalDate.of(2026, 4, 30), utcZone))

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
            EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 3, 31), hour = 9, zoneId = utcZone),
            EventDateUtils.nextOccurrenceMillis(monthlyEndOfMonth, feb28AfterNine, utcZone)
        )

        val weeklyEvent = eventAt(
            date = LocalDate.of(2026, 6, 1),
            category = EventCategory.OTHER,
            hour = 9,
            zoneId = utcZone,
            repeatRule = RepeatRule.WEEKLY
        )
        assertTrue(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 1), utcZone))
        assertTrue(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 15), utcZone))
        assertFalse(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 6, 16), utcZone))
        assertFalse(EventDateUtils.occursOnDate(weeklyEvent, LocalDate.of(2026, 5, 25), utcZone))
        assertEquals(
            LocalDate.of(2026, 6, 15),
            EventDateUtils.nextOccurrenceDate(weeklyEvent, LocalDate.of(2026, 6, 9), utcZone)
        )
        val jun8AtTen = ZonedDateTime.of(LocalDate.of(2026, 6, 8), LocalTime.of(10, 0), utcZone)
            .toInstant().toEpochMilli()
        assertEquals(
            EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 15), hour = 9, zoneId = utcZone),
            EventDateUtils.nextOccurrenceMillis(weeklyEvent, jun8AtTen, utcZone)
        )

        val nonRecurringBirthday = eventAt(
            date = LocalDate.of(2025, 6, 10),
            category = EventCategory.BIRTHDAY,
            zoneId = utcZone,
            repeatRule = RepeatRule.NONE
        )
        assertFalse(EventDateUtils.isRecurring(nonRecurringBirthday))
        assertFalse(EventDateUtils.occursOnDate(nonRecurringBirthday, LocalDate.of(2026, 6, 10), utcZone))
        assertEquals(
            LocalDate.of(2025, 6, 10),
            EventDateUtils.nextOccurrenceDate(nonRecurringBirthday, LocalDate.of(2026, 6, 10), utcZone)
        )
    }

    @Test
    fun getDetailedCountdownText_formatsSameDayTomorrowAndFallback() {
        val today = LocalDate.of(2026, 6, 15)
        val todayEvent = eventAt(today, EventCategory.OTHER, hour = 9, minute = 0, zoneId = utcZone)

        val twoHoursFifteenBefore = ZonedDateTime.of(today, LocalTime.of(6, 45), utcZone).toInstant().toEpochMilli()
        assertEquals("In 2h 15m", EventDateUtils.getDetailedCountdownText(todayEvent, twoHoursFifteenBefore, utcZone))

        val thirtyMinsBefore = ZonedDateTime.of(today, LocalTime.of(8, 30), utcZone).toInstant().toEpochMilli()
        assertEquals("In 30m", EventDateUtils.getDetailedCountdownText(todayEvent, thirtyMinsBefore, utcZone))

        val afterEventToday = ZonedDateTime.of(today, LocalTime.of(10, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("Today!", EventDateUtils.getDetailedCountdownText(todayEvent, afterEventToday, utcZone))

        val tomorrowEvent = eventAt(today.plusDays(1), EventCategory.OTHER, hour = 9, minute = 0, zoneId = utcZone)
        val todayAtSixAm = ZonedDateTime.of(today, LocalTime.of(6, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("1 day 3h left", EventDateUtils.getDetailedCountdownText(tomorrowEvent, todayAtSixAm, utcZone))

        val todayAtNineAm = ZonedDateTime.of(today, LocalTime.of(9, 0), utcZone).toInstant().toEpochMilli()
        assertEquals("Tomorrow", EventDateUtils.getDetailedCountdownText(tomorrowEvent, todayAtNineAm, utcZone))

        val fiveDaysEvent = eventAt(today.plusDays(5), EventCategory.OTHER, hour = 9, minute = 0, zoneId = utcZone)
        assertEquals("In 5 days", EventDateUtils.getDetailedCountdownText(fiveDaysEvent, todayAtNineAm, utcZone))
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

    @Test
    fun feb29BaseDateUsesBirthYearWhenKnown() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = 1996)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1), zoneId = utcZone)
        val base = EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        assertEquals(LocalDate.of(1996, 2, 29), EventDateUtils.toLocalDate(base, utcZone))
    }

    @Test
    fun feb29BaseDateUsesMostRecentLeapYearWhenYearUnknown() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = null)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1), zoneId = utcZone)
        val base = EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        assertEquals(LocalDate.of(2024, 2, 29), EventDateUtils.toLocalDate(base, utcZone))
        assertEquals(2024, EventDateUtils.mostRecentLeapYear(2026))
        assertEquals(2028, EventDateUtils.mostRecentLeapYear(2028))
    }

    @Test
    fun feb29EventFallsBackToFeb28InNonLeapYearsAndKeepsFeb29InLeapYears() {
        val parsed = ParsedContactDate(month = 2, day = 29, year = null)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1), zoneId = utcZone)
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
        assertTrue(EventDateUtils.occursOnDate(event, LocalDate.of(2029, 2, 28), utcZone))
        assertFalse(EventDateUtils.occursOnDate(event, LocalDate.of(2029, 3, 1), utcZone))
    }

    @Test
    fun nonFeb29BirthdayBaseMatchesNextBirthday() {
        val parsed = ParsedContactDate(month = 7, day = 4, year = 1990)
        val now = EventDateUtils.toLocalEventMillis(LocalDate.of(2026, 6, 1), zoneId = utcZone)
        assertEquals(
            EventDateUtils.nextBirthdayMillis(parsed, now, utcZone),
            EventDateUtils.birthdayBaseMillis(parsed, now, utcZone)
        )
    }
}
