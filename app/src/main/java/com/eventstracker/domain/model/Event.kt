package com.eventstracker.domain.model

import com.eventstracker.domain.util.TitleMatcher

enum class EventCategory(val displayName: String, val emoji: String) {
    BIRTHDAY("Birthday", "🎂"),
    ANNIVERSARY("Anniversary", "💍"),
    OTHER("Other", "🎉");

    companion object {
        fun fromString(value: String): EventCategory {
            val normalized = value.trim()
            return entries.find { it.name.equals(normalized, ignoreCase = true) } ?: OTHER
        }
    }
}

enum class ReminderType(val displayName: String, val hours: Int) {
    DEFAULT("24 hours before", 24),
    TWO_HOURS("Every 2 hours", 2),
    THREE_HOURS("Every 3 hours", 3),
    SIX_HOURS("Every 6 hours", 6),
    TWELVE_HOURS("Every 12 hours", 12),
    NONE("No reminder", 0),
    ON_THE_DAY("On the day", 0),
    ONE_WEEK_BEFORE("1 week before", 0),
    WEEK_AND_DAY_BEFORE("1 week + 1 day before", 0),

    /** Any set of offsets stored in [Event.reminderOffsetsMinutes] (0 = at event time). */
    CUSTOM("Custom", 0);

    /** Repeating reminders during the 24h before the event (every N hours). */
    val isInterval: Boolean get() = this in HOUR_TYPES && this != DEFAULT

    /** Fixed offsets before the event (millis) at which a one-shot reminder fires. Empty for NONE/interval types. */
    val offsetsMillis: List<Long>
        get() = when (this) {
            DEFAULT -> listOf(DAY_MILLIS)
            ON_THE_DAY -> listOf(0L)
            ONE_WEEK_BEFORE -> listOf(7 * DAY_MILLIS)
            WEEK_AND_DAY_BEFORE -> listOf(7 * DAY_MILLIS, DAY_MILLIS)
            else -> emptyList()
        }

    companion object {
        private const val DAY_MILLIS = 24 * 3_600_000L

        /** Legacy hour-based types, the only ones [fromHours] / backup validation consider. */
        private val HOUR_TYPES = listOf(DEFAULT, TWO_HOURS, THREE_HOURS, SIX_HOURS, TWELVE_HOURS)

        fun fromString(value: String): ReminderType {
            val normalized = value.trim()
            return entries.find { it.name.equals(normalized, ignoreCase = true) } ?: DEFAULT
        }

        fun fromHours(hours: Int): ReminderType {
            return HOUR_TYPES.find { it.hours == hours } ?: DEFAULT
        }

        /** True when [hours] is one of the legacy hour-based settings. */
        fun isSupportedHours(hours: Int): Boolean = HOUR_TYPES.any { it.hours == hours }
    }
}

enum class RepeatRule(val displayName: String) {
    NONE("Does not repeat"),
    YEARLY("Yearly"),
    MONTHLY("Monthly"),
    WEEKLY("Weekly");

    companion object {
        fun fromString(value: String): RepeatRule {
            val normalized = value.trim()
            return entries.find { it.name.equals(normalized, ignoreCase = true) } ?: NONE
        }

        fun defaultFor(category: EventCategory): RepeatRule =
            if (category == EventCategory.BIRTHDAY || category == EventCategory.ANNIVERSARY) {
                YEARLY
            } else {
                NONE
            }
    }
}

data class CustomCategory(
    val id: Long = 0,
    val name: String,
    val icon: String,
    val colorHex: String
)

data class Event(
    val id: Long = 0,
    val title: String,
    val category: EventCategory,
    /** FLOATING local date-time: wall clock encoded as epoch millis at UTC (see EventDateUtils). */
    val date: Long,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: ReminderType = ReminderType.DEFAULT,
    val icon: String = "",
    val color: String = "",
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
    val repeatRule: RepeatRule = RepeatRule.defaultFor(category),
    val customCategoryName: String = "",
    val contactPhone: String = "",
    /** Year of birth / first occurrence when actually known (e.g. from Contacts); null otherwise. */
    val birthYear: Int? = null,
    /** Stable source identifiers used to reconcile imported device-calendar events. */
    val sourceCalendarId: Long? = null,
    val sourceCalendarEventId: Long? = null,
    /** Minutes before the event for each reminder; only used when [reminderType] is CUSTOM (0 = at event time). */
    val reminderOffsetsMinutes: List<Int> = emptyList()
) {
    /** Fixed reminder offsets (millis before the event) that apply to this event. */
    fun effectiveOffsetsMillis(): List<Long> =
        if (reminderType == ReminderType.CUSTOM) {
            reminderOffsetsMinutes.map { it * 60_000L }.distinct()
        } else {
            reminderType.offsetsMillis
        }

    /** True for the classic single "24 hours before" reminder (legacy DEFAULT or CUSTOM [1440]). */
    fun hasDefaultDayBeforeReminder(): Boolean =
        reminderType == ReminderType.DEFAULT ||
            (reminderType == ReminderType.CUSTOM && reminderOffsetsMinutes.distinct() == listOf(1440))

    fun effectiveIcon(): String = icon.ifBlank { category.emoji }

    fun effectiveCategoryLabel(): String = customCategoryName.ifBlank { category.displayName }

    /** Title for notifications: "<Name>'s birthday" for birthdays. */
    fun notificationTitle(): String =
        if (category == EventCategory.BIRTHDAY) TitleMatcher.birthdayLabel(title) else title

    /** Title for display: person name only for birthdays (stored title is unchanged). */
    fun displayTitle(): String =
        if (category == EventCategory.BIRTHDAY) TitleMatcher.displayName(title) else title
}

enum class TimeFilter {
    TODAY,
    TOMORROW,
    FIFTEEN_DAYS,
    SIXTY_DAYS
}