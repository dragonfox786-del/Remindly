package com.eventstracker.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class TitleMatcherTest {

    @Test
    fun contactNameMatchesCalendarBirthdayTitle() {
        assertEquals(
            TitleMatcher.birthdayPersonKey("SHUBHAM WAN"),
            TitleMatcher.birthdayPersonKey("SHUBHAM WAN's birthday")
        )
    }

    @Test
    fun suffixVariantsAreStripped() {
        val expected = "jane doe"
        listOf(
            "Jane Doe's birthday",
            "Jane Doe’s Birthday",
            "jane doe birthday",
            "Jane Doe's bday",
            "Birthday of Jane Doe",
            "  Jane   Doe  "
        ).forEach { assertEquals(it, expected, TitleMatcher.birthdayPersonKey(it)) }
    }

    @Test
    fun pluralPossessiveIsStripped() {
        assertEquals("james", TitleMatcher.birthdayPersonKey("James' birthday"))
    }

    @Test
    fun differentPeopleStayDifferent() {
        assertNotEquals(
            TitleMatcher.birthdayPersonKey("Shubham Wan"),
            TitleMatcher.birthdayPersonKey("Shubham Bokde's birthday")
        )
    }

    @Test
    fun bareBirthdayTitleIsNotEmptied() {
        assertEquals("birthday", TitleMatcher.birthdayPersonKey("Birthday"))
    }
}
