package com.eventstracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule

@Entity(
    tableName = "events",
    indices = [
        Index(value = ["date"]),
        Index(value = ["isFavorite"]),
        Index(value = ["title", "date"]),
        Index(value = ["sourceCalendarId", "sourceCalendarEventId"], unique = true)
    ]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val category: String,
    /** FLOATING local date-time: wall clock encoded as epoch millis at UTC (see EventDateUtils). */
    val date: Long,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: String = "DEFAULT",
    val icon: String = "",
    val color: String = "",
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
    val repeatRule: String = "YEARLY",
    val customCategoryName: String = "",
    val contactPhone: String = "",
    val birthYear: Int? = null,
    val sourceCalendarId: Long? = null,
    val sourceCalendarEventId: Long? = null,
    /** Comma-separated minutes-before offsets for CUSTOM reminders. */
    val reminderOffsets: String = ""
) {
    fun toDomain(): Event {
        val resolvedCategory = EventCategory.fromString(category)
        val normalizedRepeat = repeatRule.trim()
        val resolvedRepeatRule = RepeatRule.entries.find {
            it.name.equals(normalizedRepeat, ignoreCase = true)
        } ?: RepeatRule.defaultFor(resolvedCategory)

        return Event(
            id = id,
            title = title,
            category = resolvedCategory,
            date = date,
            notes = notes,
            isFavorite = isFavorite,
            reminderType = ReminderType.fromString(reminderType),
            icon = icon,
            color = color,
            source = source,
            createdAt = createdAt,
            repeatRule = resolvedRepeatRule,
            customCategoryName = customCategoryName,
            contactPhone = contactPhone,
            birthYear = birthYear,
            sourceCalendarId = sourceCalendarId,
            sourceCalendarEventId = sourceCalendarEventId,
            reminderOffsetsMinutes = parseOffsets(reminderOffsets)
        )
    }

    companion object {
        fun fromDomain(event: Event): EventEntity = EventEntity(
            id = event.id,
            title = event.title,
            category = event.category.name,
            date = event.date,
            notes = event.notes,
            isFavorite = event.isFavorite,
            reminderType = event.reminderType.name,
            icon = event.icon,
            color = event.color,
            source = event.source,
            createdAt = event.createdAt,
            repeatRule = event.repeatRule.name,
            customCategoryName = event.customCategoryName,
            contactPhone = event.contactPhone,
            birthYear = event.birthYear,
            sourceCalendarId = event.sourceCalendarId,
            sourceCalendarEventId = event.sourceCalendarEventId,
            reminderOffsets = formatOffsets(event.reminderOffsetsMinutes)
        )

        /** "1440,10080" -> [1440, 10080]; unparsable or negative parts are ignored. */
        fun parseOffsets(raw: String): List<Int> =
            raw.split(',')
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it >= 0 }

        fun formatOffsets(offsets: List<Int>): String = offsets.joinToString(",")
    }
}