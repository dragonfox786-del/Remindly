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

    private fun customEvent(vararg minutes: Int) =
        event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.CUSTOM)
            .copy(reminderOffsetsMinutes = minutes.toList())

    @Test
    fun nextOffsetTrigger_overListPicksEarliestFutureTrigger() {
        val offsets = listOf(7 * day, day, 0L)
        assertEquals(occurrence - 7 * day, ReminderTriggers.nextOffsetTrigger(offsets, occurrence, 0L))
        assertEquals(occurrence - day, ReminderTriggers.nextOffsetTrigger(offsets, occurrence, occurrence - 7 * day))
        assertEquals(occurrence, ReminderTriggers.nextOffsetTrigger(offsets, occurrence, occurrence - day))
        assertNull(ReminderTriggers.nextOffsetTrigger(offsets, occurrence, occurrence))
        assertNull(ReminderTriggers.nextOffsetTrigger(emptyList(), occurrence, 0L))
    }

    @Test
    fun effectiveOffsets_customDedupesAndLegacyUsesTypeOffsets() {
        assertEquals(listOf(day, 0L), customEvent(1440, 0, 1440).effectiveOffsetsMillis())
        assertEquals(listOf(day), event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.DEFAULT).effectiveOffsetsMillis())
        assertEquals(emptyList<Long>(), customEvent().effectiveOffsetsMillis())
    }

    @Test
    fun offsetLabel_formatsPresetsAndOtherValues() {
        assertEquals("At event time", ReminderTriggers.offsetLabel(0))
        assertEquals("1 day before", ReminderTriggers.offsetLabel(1440))
        assertEquals("2 days before", ReminderTriggers.offsetLabel(2880))
        assertEquals("3 days before", ReminderTriggers.offsetLabel(4320))
        assertEquals("1 week before", ReminderTriggers.offsetLabel(10080))
        assertEquals("2 weeks before", ReminderTriggers.offsetLabel(20160))
        assertEquals("1 month before", ReminderTriggers.offsetLabel(43200))
        assertEquals("5 hours before", ReminderTriggers.offsetLabel(300))
        assertEquals("1 hour before", ReminderTriggers.offsetLabel(60))
        assertEquals("45 min before", ReminderTriggers.offsetLabel(45))
        assertEquals("21 days before", ReminderTriggers.offsetLabel(21 * 1440))
    }

    @Test
    fun cardLabel_customShowsLargestPendingWithPlusCount() {
        val e = customEvent(10080, 1440, 0)
        assertEquals("1 week before +2", ReminderTriggers.cardLabel(e, instant(LocalDateTime.of(2026, 6, 10, 9, 0)), utc, Locale.US))
        assertEquals("1 day before +1", ReminderTriggers.cardLabel(e, instant(LocalDateTime.of(2026, 6, 15, 9, 0)), utc, Locale.US))
        assertEquals("At event time", ReminderTriggers.cardLabel(e, instant(LocalDateTime.of(2026, 6, 19, 20, 0)), utc, Locale.US))
        assertEquals("Reminded", ReminderTriggers.cardLabel(e, instant(LocalDateTime.of(2026, 6, 20, 19, 0)), utc, Locale.US))
    }

    @Test
    fun cardLabel_customSingleAndEmpty() {
        val now = instant(LocalDateTime.of(2026, 6, 10, 9, 0))
        assertEquals("1 day before", ReminderTriggers.cardLabel(customEvent(1440), now, utc, Locale.US))
        assertEquals("No reminder", ReminderTriggers.cardLabel(customEvent(), now, utc, Locale.US))
    }

    @Test
    fun summary_listsCustomOffsetsLargestFirst() {
        assertEquals("1 week before, 1 day before", ReminderTriggers.summary(customEvent(1440, 10080)))
        assertEquals("No reminder", ReminderTriggers.summary(customEvent()))
        assertEquals("24 hours before", ReminderTriggers.summary(event(LocalDateTime.of(2026, 6, 20, 18, 0), ReminderType.DEFAULT)))
    }

    @Test
    fun reminderSelection_mapsLegacyTypesAndBack() {
        assertEquals(listOf(1440), ReminderSelection.from(ReminderType.DEFAULT, emptyList()).offsetsMinutes)
        assertEquals(listOf(0), ReminderSelection.from(ReminderType.ON_THE_DAY, emptyList()).offsetsMinutes)
        assertEquals(listOf(10080, 1440), ReminderSelection.from(ReminderType.WEEK_AND_DAY_BEFORE, emptyList()).offsetsMinutes)
        val nudge = ReminderSelection.from(ReminderType.SIX_HOURS, emptyList())
        assertEquals(ReminderType.SIX_HOURS, nudge.nudge)
        assertEquals(ReminderType.SIX_HOURS, nudge.toReminderType())
        assertEquals(emptyList<Int>(), nudge.toStoredOffsets())
        assertEquals(ReminderType.NONE, ReminderSelection(emptyList(), ReminderType.NONE).toReminderType())
        val custom = ReminderSelection(listOf(1440, 10080), ReminderType.NONE)
        assertEquals(ReminderType.CUSTOM, custom.toReminderType())
        assertEquals(listOf(10080, 1440), custom.toStoredOffsets())
    }

    @Test
    fun reminderLogRules_missedAfterTwoHoursOrPassedOccurrence() {
        val fired = 1_000_000_000L
        val future = fired + 10 * day
        assertEquals(false, ReminderLogRules.isMissed(fired, future, fired + 30 * 60_000L))
        assertEquals(true, ReminderLogRules.isMissed(fired, future, fired + 2 * hour + 1))
        assertEquals(true, ReminderLogRules.isMissed(fired, fired + hour, fired + hour + 10 * 60_000L))
        assertEquals(false, ReminderLogRules.isMissed(fired, fired, fired + 60_000L))
        assertEquals("reminded 3h ago", ReminderLogRules.agoLabel(fired, fired + 3 * hour))
    }

    @Test
    fun missedTrigger_picksPastTriggerInsideGrace() {
        val occ = 100 * day
        val now = occ - 20 * hour // the 24h-before trigger passed 4h ago
        val m = ReminderTriggers.missedTrigger(listOf(day), listOf(occ), now)
        assertEquals(ReminderTriggers.MissedTrigger(occ, occ - day), m)
    }

    @Test
    fun missedTrigger_ignoresOldOrNotifiedOrTooLateOccurrence() {
        val occ = 100 * day
        // trigger 30h ago: outside the 24h grace
        assertNull(ReminderTriggers.missedTrigger(listOf(day), listOf(occ), occ - day + 30 * hour))
        // already notified
        assertNull(ReminderTriggers.missedTrigger(listOf(day), listOf(occ), occ - 20 * hour, isNotified = { true }))
        // occurrence 13h in the past
        assertNull(ReminderTriggers.missedTrigger(listOf(0L), listOf(occ), occ + 13 * hour))
        // event created after the trigger
        assertNull(ReminderTriggers.missedTrigger(listOf(day), listOf(occ), occ - 20 * hour, notBeforeMillis = occ - 10 * hour))
    }

    @Test
    fun missedTrigger_returnsLatestTriggerOnly() {
        val occ = 100 * day
        val now = occ - 1 * hour
        val m = ReminderTriggers.missedTrigger(listOf(7 * day, day, 3 * hour), listOf(occ), now)
        assertEquals(occ - 3 * hour, m?.triggerMillis)
    }
}
