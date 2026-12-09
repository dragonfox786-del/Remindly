package com.eventstracker.domain.util

import com.eventstracker.domain.model.EventCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate

class EventDuplicateKeyTest {
    @Test
    fun recurringBirthdaysDedupeByPersonAndMonthDayAcrossYearsAndTitleForms() {
        val date2025 = EventDateUtils.fromLocalDate(LocalDate.of(2025, 7, 9))
        val date2026 = EventDateUtils.fromLocalDate(LocalDate.of(2026, 7, 9))
        assertEquals(
            EventDuplicateKey.create("Jane Doe", EventCategory.BIRTHDAY, date2025),
            EventDuplicateKey.create("Jane Doe's birthday", EventCategory.BIRTHDAY, date2026)
        )
    }

    @Test
    fun recurringAnniversariesDedupeByMonthDayButOtherEventsKeepTheYear() {
        val a = EventDateUtils.fromLocalDate(LocalDate.of(2025, 5, 10))
        val b = EventDateUtils.fromLocalDate(LocalDate.of(2026, 5, 10))
        assertEquals(
            EventDuplicateKey.create("Our anniversary", EventCategory.ANNIVERSARY, a),
            EventDuplicateKey.create("Our anniversary", EventCategory.ANNIVERSARY, b)
        )
        assertNotEquals(
            EventDuplicateKey.create("Project launch", EventCategory.OTHER, a),
            EventDuplicateKey.create("Project launch", EventCategory.OTHER, b)
        )
    }
}
