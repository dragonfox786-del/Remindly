package com.eventstracker.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EventModelTest {

    @Test
    fun eventCategory_fromString_handlesCaseTrimAndUnknownFallback() {
        assertEquals(EventCategory.BIRTHDAY, EventCategory.fromString("BIRTHDAY"))
        assertEquals(EventCategory.BIRTHDAY, EventCategory.fromString("birthday"))
        assertEquals(EventCategory.BIRTHDAY, EventCategory.fromString("  Birthday  "))

        assertEquals(EventCategory.ANNIVERSARY, EventCategory.fromString("ANNIVERSARY"))
        assertEquals(EventCategory.ANNIVERSARY, EventCategory.fromString("\tAnniversary\n"))

        assertEquals(EventCategory.OTHER, EventCategory.fromString("OTHER"))
        assertEquals(EventCategory.OTHER, EventCategory.fromString("other"))
        assertEquals(EventCategory.OTHER, EventCategory.fromString(""))
        assertEquals(EventCategory.OTHER, EventCategory.fromString("   "))
        assertEquals(EventCategory.OTHER, EventCategory.fromString("holiday"))
    }

    @Test
    fun reminderType_fromString_handlesCaseTrimAndUnknownFallback() {
        assertEquals(ReminderType.DEFAULT, ReminderType.fromString("DEFAULT"))
        assertEquals(ReminderType.TWO_HOURS, ReminderType.fromString("two_hours"))
        assertEquals(ReminderType.THREE_HOURS, ReminderType.fromString("  Three_Hours  "))
        assertEquals(ReminderType.SIX_HOURS, ReminderType.fromString("SIX_HOURS"))
        assertEquals(ReminderType.TWELVE_HOURS, ReminderType.fromString("\ttwelve_hours\n"))

        assertEquals(ReminderType.DEFAULT, ReminderType.fromString(""))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromString("   "))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromString("ONE_HOUR"))
    }

    @Test
    fun reminderType_fromHours_mapsKnownHoursAndFallsBackToDefault() {
        assertEquals(ReminderType.TWO_HOURS, ReminderType.fromHours(2))
        assertEquals(ReminderType.THREE_HOURS, ReminderType.fromHours(3))
        assertEquals(ReminderType.SIX_HOURS, ReminderType.fromHours(6))
        assertEquals(ReminderType.TWELVE_HOURS, ReminderType.fromHours(12))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(24))

        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(0))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(-1))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(1))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(48))
    }

    @Test
    fun repeatRule_fromString_handlesCaseTrimAndUnknownFallback() {
        assertEquals(RepeatRule.NONE, RepeatRule.fromString("NONE"))
        assertEquals(RepeatRule.YEARLY, RepeatRule.fromString("yearly"))
        assertEquals(RepeatRule.MONTHLY, RepeatRule.fromString("  Monthly  "))
        assertEquals(RepeatRule.WEEKLY, RepeatRule.fromString("\tweekly\n"))

        assertEquals(RepeatRule.NONE, RepeatRule.fromString(""))
        assertEquals(RepeatRule.NONE, RepeatRule.fromString("DAILY"))
    }

    @Test
    fun repeatRule_defaultFor_matchesCategory() {
        assertEquals(RepeatRule.YEARLY, RepeatRule.defaultFor(EventCategory.BIRTHDAY))
        assertEquals(RepeatRule.YEARLY, RepeatRule.defaultFor(EventCategory.ANNIVERSARY))
        assertEquals(RepeatRule.NONE, RepeatRule.defaultFor(EventCategory.OTHER))
    }

    @Test
    fun eventHelpers_effectiveIconAndCategoryLabel_resolveDefaultsAndCustomOverrides() {
        val defaultBirthday = Event(
            title = "Alex",
            category = EventCategory.BIRTHDAY,
            date = 1_700_000_000_000L
        )
        assertEquals(RepeatRule.YEARLY, defaultBirthday.repeatRule)
        assertEquals(EventCategory.BIRTHDAY.emoji, defaultBirthday.effectiveIcon())
        assertEquals(EventCategory.BIRTHDAY.displayName, defaultBirthday.effectiveCategoryLabel())

        val customEvent = Event(
            title = "Team Sync",
            category = EventCategory.OTHER,
            date = 1_700_000_000_000L,
            icon = "💼",
            repeatRule = RepeatRule.WEEKLY,
            customCategoryName = "Work"
        )
        assertEquals(RepeatRule.NONE, RepeatRule.defaultFor(EventCategory.OTHER))
        assertEquals(RepeatRule.WEEKLY, customEvent.repeatRule)
        assertEquals("💼", customEvent.effectiveIcon())
        assertEquals("Work", customEvent.effectiveCategoryLabel())
    }

    @Test
    fun reminderType_newOptionsParseAndDoNotLeakIntoHours() {
        assertEquals(ReminderType.NONE, ReminderType.fromString("none"))
        assertEquals(ReminderType.ON_THE_DAY, ReminderType.fromString("ON_THE_DAY"))
        assertEquals(ReminderType.ONE_WEEK_BEFORE, ReminderType.fromString("one_week_before"))
        assertEquals(ReminderType.WEEK_AND_DAY_BEFORE, ReminderType.fromString("WEEK_AND_DAY_BEFORE"))
        assertEquals(ReminderType.DEFAULT, ReminderType.fromHours(0))
        assertEquals(listOf(7 * 86_400_000L, 86_400_000L), ReminderType.WEEK_AND_DAY_BEFORE.offsetsMillis)
        assertEquals(emptyList<Long>(), ReminderType.NONE.offsetsMillis)
    }
}
