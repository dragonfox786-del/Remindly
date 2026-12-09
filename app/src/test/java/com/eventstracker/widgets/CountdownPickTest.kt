package com.eventstracker.widgets

import com.eventstracker.widgets.CountdownPick.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class CountdownPickTest {
    private val today = LocalDate.of(2026, 12, 9)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun c(title: String, date: LocalDate, hour: Int, minute: Int = 0) =
        Candidate(title, title, date, at(date, hour, minute))

    private fun pick(now: Long, vararg cs: Candidate<String>) =
        CountdownPick.automatic(cs.toList(), today, now)?.item

    @Test
    fun `later event today wins over an earlier one that already happened, even if its name sorts first`() {
        val now = at(today, 12)
        assertEquals("Zed evening", pick(now, c("Alpha morning", today, 10), c("Zed evening", today, 18)))
    }

    @Test
    fun `before both, the earlier one today is shown`() {
        val now = at(today, 8)
        assertEquals("Zed morning", pick(now, c("Alpha evening", today, 18), c("Zed morning", today, 10)))
    }

    @Test
    fun `after the last event today it stays on that event until midnight`() {
        val now = at(today, 20)
        val tomorrow = today.plusDays(1)
        assertEquals(
            "Evening",
            pick(now, c("Morning", today, 10), c("Evening", today, 18), c("Tomorrow", tomorrow, 9))
        )
    }

    @Test
    fun `nothing today picks the soonest future event by time`() {
        val now = at(today, 12)
        val tomorrow = today.plusDays(1)
        assertEquals("Early", pick(now, c("Late", tomorrow, 20), c("Early", tomorrow, 7), c("Next week", today.plusDays(7), 1)))
    }

    @Test
    fun `same instant ties break by title`() {
        val now = at(today, 8)
        assertEquals("apple", pick(now, c("banana", today, 10), c("apple", today, 10)))
    }

    @Test
    fun `empty list gives nothing`() {
        assertNull(CountdownPick.automatic(emptyList<Candidate<String>>(), today, at(today, 12)))
    }
}
