package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.TimeFilter
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.Year
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

object EventDateUtils {

    data class ParsedContactDate(
        val month: Int,
        val day: Int,
        val year: Int?
    )

    private val ISO_YEAR_MONTH_DAY_REGEX = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:T.*)?$""")
    private val COMPACT_YEAR_MONTH_DAY_REGEX = Regex("""^(\d{4})(\d{2})(\d{2})$""")
    private val DASHED_NO_YEAR_REGEX = Regex("""^--(\d{2})-(\d{2})$""")
    private val COMPACT_NO_YEAR_REGEX = Regex("""^--(\d{2})(\d{2})$""")
    private val MONTH_DAY_REGEX = Regex("""^(\d{1,2})[-/](\d{1,2})$""")

    fun isAnnualRecurring(category: EventCategory): Boolean =
        category == EventCategory.BIRTHDAY || category == EventCategory.ANNIVERSARY

    fun toLocalDate(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()

    fun toLocalEventMillis(
        localDate: LocalDate,
        hour: Int = 9,
        minute: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = localDate
        .atTime(hour, minute, 0, 0)
        .atZone(zoneId)
        .toInstant()
        .toEpochMilli()

    fun datePickerUtcMillisToLocalEventMillis(
        utcMillis: Long,
        hour: Int = 9,
        minute: Int = 0,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
        return toLocalEventMillis(localDate, hour, minute, zoneId)
    }

    fun localEventMillisToDatePickerUtcMillis(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = toLocalDate(epochMillis, zoneId)
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    fun resolveDateInYear(baseDate: LocalDate, year: Int): LocalDate {
        val monthDay = MonthDay.from(baseDate)
        return if (monthDay.month == Month.FEBRUARY &&
            monthDay.dayOfMonth == 29 &&
            !Year.isLeap(year.toLong())
        ) {
            LocalDate.of(year, Month.FEBRUARY, 28)
        } else {
            monthDay.atYear(year)
        }
    }

    fun occursOnDate(
        event: Event,
        targetDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val baseDate = toLocalDate(event.date, zoneId)
        return if (isAnnualRecurring(event.category)) {
            targetDate.year >= baseDate.year &&
                resolveDateInYear(baseDate, targetDate.year) == targetDate
        } else {
            baseDate == targetDate
        }
    }

    fun nextOccurrenceDate(
        event: Event,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        val resolvedToday = today ?: LocalDate.now(zoneId)
        val baseDate = toLocalDate(event.date, zoneId)
        if (!isAnnualRecurring(event.category)) {
            return baseDate
        }
        val startYear = maxOf(resolvedToday.year, baseDate.year)
        val candidate = resolveDateInYear(baseDate, startYear)
        return if (candidate.isBefore(resolvedToday)) {
            resolveDateInYear(baseDate, startYear + 1)
        } else {
            candidate
        }
    }

    fun nextOccurrenceMillis(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = toLocalDate(nowMillis, zoneId)
        val eventTime = Instant.ofEpochMilli(event.date).atZone(zoneId).toLocalTime()
        val nextDate = nextOccurrenceDate(event, today, zoneId)
        val candidateMillis = nextDate.atTime(eventTime).atZone(zoneId).toInstant().toEpochMilli()

        if (isAnnualRecurring(event.category) && candidateMillis <= nowMillis) {
            val baseDate = toLocalDate(event.date, zoneId)
            val nextYearDate = resolveDateInYear(baseDate, nextDate.year + 1)
            return nextYearDate.atTime(eventTime).atZone(zoneId).toInstant().toEpochMilli()
        }
        return candidateMillis
    }

    fun getFilterRangeMillis(
        filter: TimeFilter,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val resolvedToday = today ?: LocalDate.now(zoneId)
        fun startOfDay(date: LocalDate): Long =
            date.atStartOfDay(zoneId).toInstant().toEpochMilli()

        fun endOfDay(date: LocalDate): Long =
            date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

        return when (filter) {
            TimeFilter.TODAY -> startOfDay(resolvedToday) to endOfDay(resolvedToday)
            TimeFilter.TOMORROW -> {
                val tomorrow = resolvedToday.plusDays(1)
                startOfDay(tomorrow) to endOfDay(tomorrow)
            }
            TimeFilter.FIFTEEN_DAYS -> startOfDay(resolvedToday) to endOfDay(resolvedToday.plusDays(15))
            TimeFilter.SIXTY_DAYS -> startOfDay(resolvedToday) to endOfDay(resolvedToday.plusDays(60))
        }
    }

    fun getCountdownText(
        event: Event,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val resolvedToday = today ?: LocalDate.now(zoneId)
        val days = ChronoUnit.DAYS.between(resolvedToday, nextOccurrenceDate(event, resolvedToday, zoneId))
        return when {
            days == 0L -> "Today!"
            days == 1L -> "Tomorrow"
            days > 1L -> "In $days days"
            else -> "${-days} days ago"
        }
    }

    fun parseContactBirthday(rawDate: String): ParsedContactDate? {
        val trimmed = rawDate.trim()
        if (trimmed.isEmpty()) return null

        val matchResult: Triple<Int?, Int, Int> = when {
            DASHED_NO_YEAR_REGEX.matches(trimmed) -> {
                val (m, d) = DASHED_NO_YEAR_REGEX.matchEntire(trimmed)!!.destructured
                Triple(null, m.toInt(), d.toInt())
            }
            COMPACT_NO_YEAR_REGEX.matches(trimmed) -> {
                val (m, d) = COMPACT_NO_YEAR_REGEX.matchEntire(trimmed)!!.destructured
                Triple(null, m.toInt(), d.toInt())
            }
            ISO_YEAR_MONTH_DAY_REGEX.matches(trimmed) -> {
                val (y, m, d) = ISO_YEAR_MONTH_DAY_REGEX.matchEntire(trimmed)!!.destructured
                Triple(y.toInt(), m.toInt(), d.toInt())
            }
            COMPACT_YEAR_MONTH_DAY_REGEX.matches(trimmed) -> {
                val (y, m, d) = COMPACT_YEAR_MONTH_DAY_REGEX.matchEntire(trimmed)!!.destructured
                Triple(y.toInt(), m.toInt(), d.toInt())
            }
            MONTH_DAY_REGEX.matches(trimmed) -> {
                val (m, d) = MONTH_DAY_REGEX.matchEntire(trimmed)!!.destructured
                Triple(null, m.toInt(), d.toInt())
            }
            else -> return null
        }

        val (year, month, day) = matchResult
        if (year != null && year !in 1..9999) return null
        if (month !in 1..12 || day !in 1..31) return null

        return try {
            MonthDay.of(month, day)
            ParsedContactDate(month = month, day = day, year = year)
        } catch (_: DateTimeException) {
            null
        }
    }

    fun nextBirthdayMillis(
        parsed: ParsedContactDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = toLocalDate(nowMillis, zoneId)
        val leapSafeBase = LocalDate.of(2000, parsed.month, parsed.day)
        val thisYearDate = resolveDateInYear(leapSafeBase, today.year)
        val thisYearMillis = toLocalEventMillis(thisYearDate, hour = 9, minute = 0, zoneId = zoneId)
        return if (thisYearMillis <= nowMillis) {
            val nextYearDate = resolveDateInYear(leapSafeBase, today.year + 1)
            toLocalEventMillis(nextYearDate, hour = 9, minute = 0, zoneId = zoneId)
        } else {
            thisYearMillis
        }
    }
}
