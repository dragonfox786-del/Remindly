package com.eventstracker.domain.util

import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarEventClassifierTest {
    @Test
    fun birthdayCalendarClassifiesSimplePersonNameAsYearlyBirthday() {
        assertEquals(
            EventCategory.BIRTHDAY to RepeatRule.YEARLY,
            CalendarEventClassifier.classify("Ashish", null, "Birthdays")
        )
    }

    @Test
    fun anniversaryCalendarClassifiesSimpleTitleAsYearlyAnniversary() {
        assertEquals(
            EventCategory.ANNIVERSARY to RepeatRule.YEARLY,
            CalendarEventClassifier.classify("Wedding", "", "Family Anniversaries")
        )
    }

    @Test
    fun pluralAnniversariesCalendarNameIsRecognized() {
        assertEquals(
            EventCategory.ANNIVERSARY to RepeatRule.YEARLY,
            CalendarEventClassifier.classify("Wedding", null, "Anniversaries")
        )
    }

    @Test
    fun ordinaryCalendarHonorsOnlyExactlySupportedRRule() {
        assertEquals(
            EventCategory.OTHER to RepeatRule.WEEKLY,
            CalendarEventClassifier.classify("Team sync", "RRULE:FREQ=WEEKLY", "Work")
        )
        assertEquals(
            EventCategory.OTHER to RepeatRule.NONE,
            CalendarEventClassifier.classify("Team sync", "RRULE:FREQ=DAILY", "Work")
        )
    }

    @Test
    fun explicitTitleWinsWhenCalendarNameIsGeneric() {
        assertEquals(
            EventCategory.BIRTHDAY to RepeatRule.YEARLY,
            CalendarEventClassifier.classify("Maya Birthday", null, "Personal")
        )
    }
}
