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
}
