package com.eventstracker.domain.model

enum class EventCategory(val displayName: String, val emoji: String) {
    BIRTHDAY("Birthday", "🎂"),
    ANNIVERSARY("Anniversary", "💍"),
    OTHER("Other", "🎉");

    companion object {
        fun fromString(value: String): EventCategory {
            return entries.find { it.name == value } ?: OTHER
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
            return entries.find { it.name == value } ?: DEFAULT
        }
    }
}

data class Event(
    val id: Long = 0,
    val title: String,
    val category: EventCategory,
    val date: Long,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: ReminderType = ReminderType.DEFAULT,
    val icon: String = "",
    val color: String = "",
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis()
)

enum class TimeFilter {
    TODAY,
    TOMORROW,
    FIFTEEN_DAYS,
    SIXTY_DAYS
}