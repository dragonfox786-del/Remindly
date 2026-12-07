package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class GreetingHelperTest {

    private val utcZone = ZoneOffset.UTC

    private fun eventOn(
        id: Long,
        title: String,
        date: LocalDate,
        category: EventCategory = EventCategory.BIRTHDAY,
        isFavorite: Boolean = false,
        reminderType: ReminderType = ReminderType.DEFAULT,
        customCategoryName: String = "",
        repeatRule: RepeatRule = RepeatRule.defaultFor(category)
    ): Event = Event(
        id = id,
        title = title,
        category = category,
        date = EventDateUtils.toLocalEventMillis(date, zoneId = utcZone),
        isFavorite = isFavorite,
        reminderType = reminderType,
        customCategoryName = customCategoryName,
        repeatRule = repeatRule
    )

    @Test
    fun generateWishes_returnsFourDistinctPersonalizedMessagesPerCategory() {
        val birthdayWishes = GreetingHelper.generateWishes(
            eventOn(1L, "Alice", LocalDate.of(1995, 5, 14), EventCategory.BIRTHDAY)
        )
        assertEquals(4, birthdayWishes.size)
        assertEquals(4, birthdayWishes.distinct().size)
        assertTrue(birthdayWishes.all { it.contains("Alice") })

        val anniversaryWishes = GreetingHelper.generateWishes(
            eventOn(2L, "Sam & Maya", LocalDate.of(2020, 6, 1), EventCategory.ANNIVERSARY)
        )
        assertEquals(4, anniversaryWishes.size)
        assertEquals(4, anniversaryWishes.distinct().size)
        assertTrue(anniversaryWishes.all { it.contains("Sam & Maya") })

        val customWishes = GreetingHelper.generateWishes(
            eventOn(
                id = 3L,
                title = "Graduation",
                date = LocalDate.of(2026, 6, 15),
                category = EventCategory.OTHER,
                customCategoryName = "Milestone"
            )
        )
        assertEquals(4, customWishes.size)
        assertEquals(4, customWishes.distinct().size)
        assertTrue(customWishes.all { it.contains("Graduation") })
        assertTrue(customWishes.any { it.contains("Milestone") })

        val otherWishes = GreetingHelper.generateWishes(
            eventOn(4L, "Project Launch", LocalDate.of(2026, 6, 15), EventCategory.OTHER)
        )
        assertEquals(4, otherWishes.size)
        assertEquals(4, otherWishes.distinct().size)
        assertTrue(otherWishes.all { it.contains("Project Launch") })
    }

    @Test
    fun buildSmartSuggestions_generatesExpectedActionsAndLimitsToTopThree() {
        val today = LocalDate.of(2026, 6, 15)
        val events = listOf(
            eventOn(1L, "Today Birthday", today, EventCategory.BIRTHDAY, isFavorite = false, reminderType = ReminderType.DEFAULT),
            eventOn(2L, "Tomorrow Anniversary", today.plusDays(1), EventCategory.ANNIVERSARY, isFavorite = true, reminderType = ReminderType.SIX_HOURS),
            eventOn(3L, "In Three Days", today.plusDays(3), EventCategory.OTHER, isFavorite = false, reminderType = ReminderType.DEFAULT),
            eventOn(4L, "In Five Days", today.plusDays(5), EventCategory.OTHER, isFavorite = false, reminderType = ReminderType.DEFAULT),
            eventOn(5L, "Past NonRecurring", today.minusDays(2), EventCategory.OTHER, isFavorite = false, reminderType = ReminderType.DEFAULT)
        )

        val suggestions = GreetingHelper.buildSmartSuggestions(events, today, utcZone)
        assertEquals(3, suggestions.size)
        assertTrue(suggestions.all { it.eventId == 1L })
        assertEquals(
            setOf(
                SuggestionAction.SEND_WISHES,
                SuggestionAction.ENABLE_COUNTDOWN,
                SuggestionAction.UPGRADE_REMINDER
            ),
            suggestions.map { it.actionType }.toSet()
        )
    }

    @Test
    fun buildSmartSuggestions_filtersOutStaleAndAlreadyConfiguredEvents() {
        val today = LocalDate.of(2026, 6, 15)
        val events = listOf(
            eventOn(10L, "Configured Tomorrow", today.plusDays(1), EventCategory.BIRTHDAY, isFavorite = true, reminderType = ReminderType.TWO_HOURS),
            eventOn(11L, "Day Two Reminder", today.plusDays(2), EventCategory.OTHER, isFavorite = false, reminderType = ReminderType.DEFAULT),
            eventOn(12L, "Day Four Reminder", today.plusDays(4), EventCategory.OTHER, isFavorite = false, reminderType = ReminderType.DEFAULT)
        )

        val suggestions = GreetingHelper.buildSmartSuggestions(events, today, utcZone)
        assertEquals(1, suggestions.size)
        assertEquals(11L, suggestions.first().eventId)
        assertEquals(SuggestionAction.UPGRADE_REMINDER, suggestions.first().actionType)
    }
}
