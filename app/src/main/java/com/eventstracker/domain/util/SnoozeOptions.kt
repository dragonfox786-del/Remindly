package com.eventstracker.domain.util

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Pure snooze trigger-time helpers (no Android dependencies). All results are epoch millis. */
object SnoozeOptions {

    private const val HOUR_MILLIS = 3_600_000L
    private val MORNING = LocalTime.of(9, 0)
    private val WEEKEND_TIME = LocalTime.of(10, 0)

    fun inOneHour(nowMillis: Long): Long = nowMillis + HOUR_MILLIS

    fun inThreeHours(nowMillis: Long): Long = nowMillis + 3 * HOUR_MILLIS

    /** Next day at 09:00 local. */
    fun tomorrowMorning(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return today.plusDays(1).atTime(MORNING).atZone(zone).toInstant().toEpochMilli()
    }

    /**
     * Saturday 10:00 local. Today if it is Saturday before 10:00; Sunday before 10:00 uses Sunday 10:00;
     * otherwise the next Saturday.
     */
    fun thisWeekend(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDateTime()
        val today = now.toLocalDate()
        val date: LocalDate = when (today.dayOfWeek) {
            DayOfWeek.SATURDAY ->
                if (now.toLocalTime().isBefore(WEEKEND_TIME)) today else today.plusDays(7)
            DayOfWeek.SUNDAY ->
                if (now.toLocalTime().isBefore(WEEKEND_TIME)) today else today.plusDays(6)
            else -> {
                val daysUntilSaturday = (DayOfWeek.SATURDAY.value - today.dayOfWeek.value).toLong()
                today.plusDays(daysUntilSaturday)
            }
        }
        return date.atTime(WEEKEND_TIME).atZone(zone).toInstant().toEpochMilli()
    }

    /** A user-picked local date and time. */
    fun custom(date: LocalDate, hour: Int, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDateTime.of(date, LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()
}
