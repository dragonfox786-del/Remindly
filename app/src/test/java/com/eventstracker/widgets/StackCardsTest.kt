package com.eventstracker.widgets

import com.eventstracker.widgets.StackCards.Card
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

class StackCardsTest {
    private val today = LocalDate.of(2026, 12, 9)

    private fun c(title: String, date: LocalDate, hour: Int) =
        Card(title, title, date, LocalDateTime.of(date, LocalTime.of(hour, 0)).toInstant(ZoneOffset.UTC).toEpochMilli())

    @Test
    fun `today first by time, then later days by time, past dates dropped`() {
        val cards = listOf(
            c("Next week", today.plusDays(7), 9),
            c("Today evening", today, 18),
            c("Yesterday", today.minusDays(1), 9),
            c("Tomorrow", today.plusDays(1), 8),
            c("Today morning", today, 9)
        )
        assertEquals(
            listOf("Today morning", "Today evening", "Tomorrow", "Next week"),
            StackCards.order(cards, today, 10).map { it.item }
        )
    }

    @Test
    fun `limit keeps the first cards and ties break by title`() {
        val cards = listOf(c("b", today, 10), c("a", today, 10), c("later", today.plusDays(3), 10))
        assertEquals(listOf("a", "b"), StackCards.order(cards, today, 2).map { it.item })
    }
}
