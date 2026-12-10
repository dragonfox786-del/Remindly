package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.model.TimeFilter
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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

    // ---------------------------------------------------------------------------------------------
    // Floating date encoding.
    //
    // Event.date / EventEntity.date is a FLOATING local date-time: the wall-clock LocalDateTime the user
    // picked, encoded as epoch millis AS IF it were UTC. It never changes when the device time zone
    // changes. Reading wall-clock values from event.date therefore ALWAYS uses UTC. Real instants
    // (now, alarm triggers, createdAt, snooze times) use the system zone.
    // ---------------------------------------------------------------------------------------------

    /** Wall-clock date-time of a floating event date (always decoded at UTC). */
    fun toLocalDateTime(dateMillis: Long): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(dateMillis), ZoneOffset.UTC)

    /** Calendar date of a floating event date (always decoded at UTC). */
    fun toLocalDate(dateMillis: Long): LocalDate = toLocalDateTime(dateMillis).toLocalDate()

    /** Encodes a wall-clock date-time as a floating event date. */
    fun fromLocalDateTime(dateTime: LocalDateTime): Long =
        dateTime.toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Encodes a date-only value (local midnight) as a floating event date. */
    fun fromLocalDate(date: LocalDate): Long = fromLocalDateTime(date.atStartOfDay())

    /** Converts a REAL instant (e.g. System.currentTimeMillis) to its wall-clock date-time in [zoneId]. */
    fun instantToLocalDateTime(
        instantMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(instantMillis), zoneId)

    /** Converts a REAL instant to its calendar date in [zoneId]. */
    fun instantToLocalDate(
        instantMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate = instantToLocalDateTime(instantMillis, zoneId).toLocalDate()

    /** Converts a REAL instant to a floating event date using the wall clock of [zoneId]. */
    fun instantToFloatingMillis(
        instantMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = fromLocalDateTime(instantToLocalDateTime(instantMillis, zoneId))

    /** Real alarm/notification instant at which the wall-clock [dateTime] occurs in [zoneId]. */
    fun occurrenceToInstantMillis(
        dateTime: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long = dateTime.atZone(zoneId).toInstant().toEpochMilli()

    /** Floating event date for [localDate] at [hour]:[minute]. */
    fun toLocalEventMillis(
        localDate: LocalDate,
        hour: Int = 9,
        minute: Int = 0
    ): Long = fromLocalDateTime(localDate.atTime(hour, minute, 0, 0))

    /**
     * The Material DatePicker reports the selected day as UTC midnight millis. With floating encoding
     * that already maps directly onto the local date, so only the time of day is added.
     */
    fun datePickerUtcMillisToLocalEventMillis(
        utcMillis: Long,
        hour: Int = 9,
        minute: Int = 0
    ): Long = toLocalEventMillis(toLocalDate(utcMillis), hour, minute)

    /** Date picker preselection (UTC midnight of the event's calendar date). */
    fun localEventMillisToDatePickerUtcMillis(epochMillis: Long): Long =
        fromLocalDate(toLocalDate(epochMillis))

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
        targetDate: LocalDate
    ): Boolean {
        val baseDate = toLocalDate(event.date)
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
        val baseDate = toLocalDate(event.date)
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

    /**
     * Next occurrence of [event] as a REAL instant (epoch millis) in [zoneId], suitable for alarms and
     * notifications. The wall-clock date/time comes from the floating event date; only the final
     * conversion uses the (current) system zone.
     */
    fun nextOccurrenceMillis(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = instantToLocalDate(nowMillis, zoneId)
        val eventTime = toLocalDateTime(event.date).toLocalTime()
        val nextDate = nextOccurrenceDate(event, today, zoneId)
        val candidateMillis = occurrenceToInstantMillis(nextDate.atTime(eventTime), zoneId)

        if (event.repeatRule != RepeatRule.NONE && candidateMillis <= nowMillis) {
            val baseDate = toLocalDate(event.date)
            val followingDate = when (event.repeatRule) {
                RepeatRule.NONE -> nextDate
                RepeatRule.YEARLY -> resolveDateInYear(baseDate, nextDate.year + 1)
                RepeatRule.MONTHLY -> resolveDateInYearMonth(
                    baseDate.dayOfMonth,
                    YearMonth.from(nextDate).plusMonths(1)
                )
                RepeatRule.WEEKLY -> nextDate.plusWeeks(1)
            }
            return occurrenceToInstantMillis(followingDate.atTime(eventTime), zoneId)
        }
        return candidateMillis
    }

    /**
     * Inclusive [start, end] bounds of [filter] as FLOATING event dates (local day boundaries encoded
     * at UTC), for comparing against Event.date / the DAO's `date` column. Not real instants.
     */
    fun getFilterRangeFloatingMillis(
        filter: TimeFilter,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val resolvedToday = today ?: LocalDate.now(zoneId)
        fun startOfDay(date: LocalDate): Long = fromLocalDate(date)

        fun endOfDay(date: LocalDate): Long = fromLocalDate(date.plusDays(1)) - 1L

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

    /** Age turned at the next occurrence ("Turns N") when [Event.birthYear] is known and plausible, else null. */
    fun turnsAge(
        event: Event,
        today: LocalDate? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int? {
        val birthYear = event.birthYear ?: return null
        if (event.category != EventCategory.BIRTHDAY) return null
        val resolvedToday = today ?: LocalDate.now(zoneId)
        val age = nextOccurrenceDate(event, resolvedToday, zoneId).year - birthYear
        return age.takeIf { it in 1..130 }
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

    private const val MILLIS_PER_DAY = 86_400_000L

    private fun formatHms(remainingMillis: Long): String {
        val totalSeconds = remainingMillis / 1_000L
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return "In $hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }

    /** True when the next occurrence is in the future and less than 24h away (countdown shows seconds). */
    fun isWithinLiveCountdownWindow(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val today = instantToLocalDate(nowMillis, zoneId)
        val nextDate = nextOccurrenceDate(event, today, zoneId)
        val eventTime = toLocalDateTime(event.date).toLocalTime()
        val remaining = occurrenceToInstantMillis(nextDate.atTime(eventTime), zoneId) - nowMillis
        return remaining in 1L until MILLIS_PER_DAY
    }

    /**
     * [withSeconds] = true only for text that is redrawn every second (the in-app live countdown).
     * Notifications and other one-shot text keep the minute-level form so they never show a
     * frozen seconds value.
     */
    fun getDetailedCountdownText(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        withSeconds: Boolean = false
    ): String {
        val today = instantToLocalDate(nowMillis, zoneId)
        val nextDate = nextOccurrenceDate(event, today, zoneId)
        val days = ChronoUnit.DAYS.between(today, nextDate)
        val eventTime = toLocalDateTime(event.date).toLocalTime()
        val targetMillis = occurrenceToInstantMillis(nextDate.atTime(eventTime), zoneId)
        val remainingMillis = targetMillis - nowMillis

        if (withSeconds && remainingMillis in 1L until MILLIS_PER_DAY) {
            return formatHms(remainingMillis)
        }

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

    /**
     * Next birthday (09:00 local wall clock) as a FLOATING event date. "Now" is interpreted in [zoneId].
     */
    fun nextBirthdayFloatingMillis(
        parsed: ParsedContactDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val nowLocal = instantToLocalDateTime(nowMillis, zoneId)
        val leapSafeBase = LocalDate.of(2000, parsed.month, parsed.day)
        val thisYearDate = resolveDateInYear(leapSafeBase, nowLocal.year)
        val thisYear = thisYearDate.atTime(9, 0)
        return if (!thisYear.isAfter(nowLocal)) {
            fromLocalDateTime(resolveDateInYear(leapSafeBase, nowLocal.year + 1).atTime(9, 0))
        } else {
            fromLocalDateTime(thisYear)
        }
    }

    /**
     * Base date (floating) to store for a contact birthday/anniversary. Unlike [nextBirthdayFloatingMillis]
     * this preserves Feb 29: the birth year is used when known, otherwise the most recent leap year
     * (<= current year). Recurrence math ([resolveDateInYear]) falls back to Feb 28 in non-leap years.
     * For all other dates it returns [nextBirthdayFloatingMillis].
     */
    fun birthdayBaseMillis(
        parsed: ParsedContactDate,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        if (parsed.month != 2 || parsed.day != 29) {
            return nextBirthdayFloatingMillis(parsed, nowMillis, zoneId)
        }
        val year = parsed.year ?: mostRecentLeapYear(instantToLocalDate(nowMillis, zoneId).year)
        val base = LocalDate.of(year, Month.FEBRUARY, 29)
        return toLocalEventMillis(base, hour = 9, minute = 0)
    }

    fun mostRecentLeapYear(fromYear: Int): Int {
        var y = fromYear
        while (!Year.isLeap(y.toLong())) y--
        return y
    }
}
