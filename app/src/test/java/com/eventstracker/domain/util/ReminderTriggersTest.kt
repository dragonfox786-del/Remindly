package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

class ReminderTriggersTest {

    private val utc = ZoneOffset.UTC
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun instant(dt: LocalDateTime): Long = dt.toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun event(
        dt: LocalDateTime,
        type: ReminderType,
        repeat: RepeatRule = RepeatRule.NONE
    ) = Event(
        id = 1,
        title = "Party",
        category = EventCategory.OTHER,
        date = EventDateUtils.fromLocalDateTime(dt),
        reminderType = type,
        repeatRule = repeat
    )

    private val occurrence = instant(LocalDateTime.of(2026, 6, 20, 18, 0))

    @Test
    fun noneAndIntervalTypesHaveNoOffsetTrigger() {
        assertNull(ReminderTriggers.nextOffsetTrigger(ReminderType.NONE, occurrence, 0L))
        assertNull(ReminderTriggers.nextOffsetTrigger(ReminderType.SIX_HOURS, occurrence, 0L))
    }

    @Test
    fun onTheDayFiresAtEventTime() {
        assertEquals(occurrence, ReminderTriggers.nextOffsetTrigger(ReminderType.ON_THE_DAY, occurrence, occurrence - day))
        assertNull(ReminderTriggers.nextOffsetTrigger(ReminderType.ON_THE_DAY, occurrence, occurrence))
    }

    @Test
    fun oneWeekBeforeFiresSevenDaysEarlier() {
        assertEquals(occurrence - 7 * day, ReminderTriggers.nextOffsetTrigger(ReminderType.ONE_WEEK_BEFORE, occurrence, 0L))
        assertNull(ReminderTriggers.nextOffsetTrigger(ReminderType.ONE_WEEK_BEFORE, occurrence, occurrence - 6 * day))
    }

    @Test
    fun weekAndDayBeforeFiresTwiceInOrderWithoutRepeating() {
        val type = ReminderType.WEEK_AND_DAY_BEFORE
        val weekTrigger = occurrence - 7 * day
        val dayTrigger = occurrence - day
        assertEquals(weekTrigger, ReminderTriggers.nextOffsetTrigger(type, occurrence, weekTrigger - 1))
        // After the week reminder fired, only the 24h one remains.
        assertEquals(dayTrigger, ReminderTriggers.nextOffsetTrigger(type, occurrence, weekTrigger))
        assertNull(ReminderTriggers.nextOffsetTrigger(type, occurrence, dayTrigger))
    }

    @Test
    fun intervalTriggerSkipsPastSlots() {
        val type = ReminderType.SIX_HOURS
        val now = occurrence - 17 * hour
        // window starts 24h before: slots at -24, -18, -12, -6, 0 -> next after -17h is -12h
        assertEquals(occurrence - 12 * hour, ReminderTriggers.nextIntervalTrigger(type, occurrence, now))
        assertNull(ReminderTriggers.nextIntervalTrigger(type, occurrence, occurrence))
    }

    @Test
    fun cardLabel_keepsTwentyFourHoursBeforeForFutureEvents() {
        val now = instant(LocalDateTime.of(2026, 6, 10, 9, 0))
        val e = event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.DEFAULT)
        assertEquals("24h before", ReminderTriggers.cardLabel(e, now, utc, Locale.US))
    }

    @Test
    fun cardLabel_saysRemindedWhenTwentyFourHourTimePassedToday() {
        val now = instant(LocalDateTime.of(2026, 6, 20, 12, 0))
        val e = event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.DEFAULT)
        assertEquals("Reminded", ReminderTriggers.cardLabel(e, now, utc, Locale.US))
    }

    @Test
    fun cardLabel_saysRemindedForYearlyEventEarlierToday() {
        // Birthday at 09:00 today, viewed at 22:30: the card still shows today, so the reminder is done.
        val now = instant(LocalDateTime.of(2026, 12, 7, 22, 30))
        val e = event(LocalDateTime.of(2000, 12, 7, 9, 0), ReminderType.DEFAULT, RepeatRule.YEARLY)
        assertEquals("Reminded", ReminderTriggers.cardLabel(e, now, utc, Locale.US))
    }

    @Test
    fun cardLabel_intervalShowsNextReminderTime() {
        val now = instant(LocalDateTime.of(2026, 6, 20, 12, 30))
        val e = event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.SIX_HOURS)
        // window starts 18:00 the day before; slots every 6h -> 18:00 today is next (the event itself).
        assertEquals("Next reminder 6:00 PM", ReminderTriggers.cardLabel(e, now, utc, Locale.US))
    }

    @Test
    fun cardLabel_intervalFarAwayShowsEveryNh() {
        val now = instant(LocalDateTime.of(2026, 6, 1, 12, 0))
        val e = event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.SIX_HOURS)
        assertEquals("Every 6h", ReminderTriggers.cardLabel(e, now, utc, Locale.US))
    }

    @Test
    fun cardLabel_noneAndNewTypes() {
        val now = instant(LocalDateTime.of(2026, 6, 10, 9, 0))
        val dt = LocalDateTime.of(2026, 6, 20, 18, 0)
        assertEquals("No reminder", ReminderTriggers.cardLabel(event(dt, ReminderType.NONE), now, utc, Locale.US))
        assertEquals("On the day", ReminderTriggers.cardLabel(event(dt, ReminderType.ON_THE_DAY), now, utc, Locale.US))
        assertEquals("1 week before", ReminderTriggers.cardLabel(event(dt, ReminderType.ONE_WEEK_BEFORE), now, utc, Locale.US))
        // 7 days before is 13 Jun (future) -> first pending stage is the week reminder
        assertEquals("1 week before", ReminderTriggers.cardLabel(event(dt, ReminderType.WEEK_AND_DAY_BEFORE), now, utc, Locale.US))
        val later = instant(LocalDateTime.of(2026, 6, 15, 9, 0))
        assertEquals("24h before", ReminderTriggers.cardLabel(event(dt, ReminderType.WEEK_AND_DAY_BEFORE), later, utc, Locale.US))
    }

    @Test
    fun turnsAge_usesOccurrenceYearAndPlausibleRange() {
        val today = LocalDate.of(2026, 6, 10)
        val base = Event(
            title = "Jane",
            category = EventCategory.BIRTHDAY,
            date = EventDateUtils.toLocalEventMillis(LocalDate.of(1990, 8, 1)),
            birthYear = 1990
        )
        assertEquals(36, EventDateUtils.turnsAge(base, today, utc))
        assertEquals(37, EventDateUtils.turnsAge(base, LocalDate.of(2026, 9, 1), utc))
        assertNull(EventDateUtils.turnsAge(base.copy(birthYear = null), today, utc))
        assertNull(EventDateUtils.turnsAge(base.copy(birthYear = 2026), today, utc))
        assertNull(EventDateUtils.turnsAge(base.copy(birthYear = 1800), today, utc))
    }
}
