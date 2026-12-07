package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.model.TimeFilter
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.Year
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

object EventDateUtils {

    data class ParsedContactDate(
        val month: Int,
        val day: Int,
        val year: Int?
    )

    private val ISO_YEAR_MONTH_DAY_REGEX = Regex("""^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?:T.*)?$""")
    private val DAY_OR_MONTH_YEAR_REGEX = Regex("""^(\d{1,2})[-/](\d{1,2})[-/](\d{4})$""")
    private val COMPACT_YEAR_MONTH_DAY_REGEX = Regex("""^(\d{4})(\d{2})(\d{2})$""")
    private val DASHED_NO_YEAR_REGEX = Regex("""^--(\d{2})-(\d{2})$""")
    private val COMPACT_NO_YEAR_REGEX = Regex("""^--(\d{2})(\d{2})$""")
    private val MONTH_DAY_REGEX = Regex("""^(\d{1,2})[-/](\d{1,2})$""")
    private val MONTH_NAME_DAY_YEAR_REGEX = Regex("""^([A-Za-z]+)\.?\s+(\d{1,2})(?:\s*,?\s*(\d{4}))?$""")
    private val DAY_MONTH_NAME_YEAR_REGEX = Regex("""^(\d{1,2})\s+([A-Za-z]+)\.?(?:\s*,?\s*(\d{4}))?$""")

    private val MONTH_NAME_MAP = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    fun isAnnualRecurring(category: EventCategory): Boolean =
        category == EventCategory.BIRTHDAY || category == EventCategory.ANNIVERSARY

    fun isRecurring(event: Event): Boolean = event.repeatRule != RepeatRule.NONE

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

    private fun resolveDateInYearMonth(baseDayOfMonth: Int, yearMonth: YearMonth): LocalDate =
        yearMonth.atDay(minOf(baseDayOfMonth, yearMonth.lengthOfMonth()))

    fun occursOnDate(
        event: Event,
        targetDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val baseDate = toLocalDate(event.date, zoneId)
        return when (event.repeatRule) {
            RepeatRule.NONE -> baseDate == targetDate
            RepeatRule.YEARLY -> {
                targetDate.year >= baseDate.year &&
                    resolveDateInYear(baseDate, targetDate.year) == targetDate
            }
            RepeatRule.MONTHLY -> {
                !targetDate.isBefore(baseDate) &&
                    targetDate.dayOfMonth == minOf(baseDate.dayOfMonth, targetDate.lengthOfMonth())
            }
            RepeatRule.WEEKLY -> {
                !targetDate.isBefore(baseDate) &&
                    ChronoUnit.DAYS.between(baseDate, targetDate) % 7L == 0L
            }
        }
    }

    fun nextOccurrenceDate(
        event: Event,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        val resolvedToday = today ?: LocalDate.now(zoneId)
        val baseDate = toLocalDate(event.date, zoneId)
        return when (event.repeatRule) {
            RepeatRule.NONE -> baseDate
            RepeatRule.YEARLY -> {
                val startYear = maxOf(resolvedToday.year, baseDate.year)
                val candidate = resolveDateInYear(baseDate, startYear)
                if (candidate.isBefore(resolvedToday)) {
                    resolveDateInYear(baseDate, startYear + 1)
                } else {
                    candidate
                }
            }
            RepeatRule.MONTHLY -> {
                val anchor = if (resolvedToday.isAfter(baseDate)) resolvedToday else baseDate
                val startMonth = YearMonth.from(anchor)
                val candidate = resolveDateInYearMonth(baseDate.dayOfMonth, startMonth)
                if (candidate.isBefore(resolvedToday)) {
                    resolveDateInYearMonth(baseDate.dayOfMonth, startMonth.plusMonths(1))
                } else {
                    candidate
                }
            }
            RepeatRule.WEEKLY -> {
                if (!baseDate.isBefore(resolvedToday)) {
                    baseDate
                } else {
                    val daysBetween = ChronoUnit.DAYS.between(baseDate, resolvedToday)
                    val weeksToAdd = (daysBetween + 6L) / 7L
                    baseDate.plusWeeks(weeksToAdd)
                }
            }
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

        if (event.repeatRule != RepeatRule.NONE && candidateMillis <= nowMillis) {
            val baseDate = toLocalDate(event.date, zoneId)
            val followingDate = when (event.repeatRule) {
                RepeatRule.NONE -> nextDate
                RepeatRule.YEARLY -> resolveDateInYear(baseDate, nextDate.year + 1)
                RepeatRule.MONTHLY -> resolveDateInYearMonth(
                    baseDate.dayOfMonth,
                    YearMonth.from(nextDate).plusMonths(1)
                )
                RepeatRule.WEEKLY -> nextDate.plusWeeks(1)
            }
            return followingDate.atTime(eventTime).atZone(zoneId).toInstant().toEpochMilli()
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
            days == -1L -> "1 day ago"
            else -> "${-days} days ago"
        }
    }

    fun getDetailedCountdownText(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val today = toLocalDate(nowMillis, zoneId)
        val nextDate = nextOccurrenceDate(event, today, zoneId)
        val days = ChronoUnit.DAYS.between(today, nextDate)
        val eventTime = Instant.ofEpochMilli(event.date).atZone(zoneId).toLocalTime()
        val targetMillis = nextDate.atTime(eventTime).atZone(zoneId).toInstant().toEpochMilli()
        val remainingMillis = targetMillis - nowMillis

        return when {
            days == 0L -> {
                if (remainingMillis <= 0L) {
                    "Today!"
                } else {
                    val totalMinutes = remainingMillis / 60_000L
                    val hours = totalMinutes / 60L
                    val minutes = totalMinutes % 60L
                    when {
                        hours > 0L -> "In ${hours}h ${minutes}m"
                        minutes > 0L -> "In ${minutes}m"
                        else -> "In 1m"
                    }
                }
            }
            days == 1L -> {
                val hours = if (remainingMillis > 0L) remainingMillis / 3_600_000L else 0L
                if (hours in 1L..48L) {
                    val remHours = hours % 24L
                    if (remHours == 0L) "Tomorrow" else "1 day ${remHours}h left"
                } else {
                    "Tomorrow"
                }
            }
            else -> getCountdownText(event, today, zoneId)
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
            DAY_OR_MONTH_YEAR_REGEX.matches(trimmed) -> {
                val (firstStr, secondStr, yearStr) = DAY_OR_MONTH_YEAR_REGEX.matchEntire(trimmed)!!.destructured
                val first = firstStr.toInt()
                val second = secondStr.toInt()
                val year = yearStr.toInt()
                when {
                    first > 12 -> Triple(year, second, first)
                    second > 12 -> Triple(year, first, second)
                    else -> Triple(year, second, first)
                }
            }
            COMPACT_YEAR_MONTH_DAY_REGEX.matches(trimmed) -> {
                val (y, m, d) = COMPACT_YEAR_MONTH_DAY_REGEX.matchEntire(trimmed)!!.destructured
                Triple(y.toInt(), m.toInt(), d.toInt())
            }
            MONTH_DAY_REGEX.matches(trimmed) -> {
                val (m, d) = MONTH_DAY_REGEX.matchEntire(trimmed)!!.destructured
                Triple(null, m.toInt(), d.toInt())
            }
            MONTH_NAME_DAY_YEAR_REGEX.matches(trimmed) -> {
                val (monthName, dayStr, yearStr) = MONTH_NAME_DAY_YEAR_REGEX.matchEntire(trimmed)!!.destructured
                val month = MONTH_NAME_MAP[monthName.lowercase(Locale.US)] ?: return null
                val year = yearStr.takeIf { it.isNotEmpty() }?.toInt()
                Triple(year, month, dayStr.toInt())
            }
            DAY_MONTH_NAME_YEAR_REGEX.matches(trimmed) -> {
                val (dayStr, monthName, yearStr) = DAY_MONTH_NAME_YEAR_REGEX.matchEntire(trimmed)!!.destructured
                val month = MONTH_NAME_MAP[monthName.lowercase(Locale.US)] ?: return null
                val year = yearStr.takeIf { it.isNotEmpty() }?.toInt()
                Triple(year, month, dayStr.toInt())
            }
            else -> return null
        }

        val (year, month, day) = matchResult
        if (year != null && year !in 1..9999) return null
        if (month !in 1..12 || day !in 1..31) return null

        return try {
            if (year != null) {
                LocalDate.of(year, month, day)
            } else {
                MonthDay.of(month, day)
            }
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

    /**
     * Base date to store for a contact birthday/anniversary. Unlike [nextBirthdayMillis] this preserves
     * Feb 29: the birth year is used when known, otherwise the most recent leap year (<= current year).
     * Recurrence math ([resolveDateInYear]) falls back to Feb 28 in non-leap years.
     * For all other dates it returns [nextBirthdayMillis].
     */
    fun birthdayBaseMillis(
        parsed: ParsedContactDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (parsed.month != 2 || parsed.day != 29) {
            return nextBirthdayMillis(parsed, nowMillis, zoneId)
        }
        val year = parsed.year ?: mostRecentLeapYear(toLocalDate(nowMillis, zoneId).year)
        val base = LocalDate.of(year, Month.FEBRUARY, 29)
        return toLocalEventMillis(base, hour = 9, minute = 0, zoneId = zoneId)
    }

    fun mostRecentLeapYear(fromYear: Int): Int {
        var y = fromYear
        while (!Year.isLeap(y.toLong())) y--
        return y
    }
}
