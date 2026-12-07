package com.eventstracker.ui.screens.home

import com.eventstracker.domain.model.TimeFilter
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSubtitleTest {

    @Test
    fun subtitleMatchesFilterAndPluralisation() {
        assertEquals("1 event today", homeSubtitle(TimeFilter.TODAY, 1))
        assertEquals("No events tomorrow", homeSubtitle(TimeFilter.TOMORROW, 0))
        assertEquals("5 events in the next 15 days", homeSubtitle(TimeFilter.FIFTEEN_DAYS, 5))
        assertEquals("12 events in the next 60 days", homeSubtitle(TimeFilter.SIXTY_DAYS, 12))
    }

    @Test
    fun parseHomeFilterFallsBackToFifteenDays() {
        assertEquals(TimeFilter.FIFTEEN_DAYS, parseHomeFilter(null))
        assertEquals(TimeFilter.FIFTEEN_DAYS, parseHomeFilter("bogus"))
        assertEquals(TimeFilter.SIXTY_DAYS, parseHomeFilter("SIXTY_DAYS"))
    }
}
