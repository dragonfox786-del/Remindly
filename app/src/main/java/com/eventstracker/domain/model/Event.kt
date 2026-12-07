package com.eventstracker.domain.model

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
    TWELVE_HOURS("Every 12 hours", 12);

    companion object {
        fun fromString(value: String): ReminderType {
            val normalized = value.trim()
            return entries.find { it.name.equals(normalized, ignoreCase = true) } ?: DEFAULT
        }

        fun fromHours(hours: Int): ReminderType {
            return entries.find { it.hours == hours } ?: DEFAULT
        }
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
    val contactPhone: String = ""
) {
    fun effectiveIcon(): String = icon.ifBlank { category.emoji }

    fun effectiveCategoryLabel(): String = customCategoryName.ifBlank { category.displayName }
}

enum class TimeFilter {
    TODAY,
    TOMORROW,
    FIFTEEN_DAYS,
    SIXTY_DAYS
}