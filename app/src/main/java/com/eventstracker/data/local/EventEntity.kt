package com.eventstracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType

@Entity(
    tableName = "events",
    indices = [
        Index(value = ["date"]),
        Index(value = ["isFavorite"]),
        Index(value = ["title", "date"])
    ]
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val category: String,
    val date: Long,
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: String = "DEFAULT",
    val icon: String = "",
    val color: String = "",
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): Event = Event(
        id = id,
        title = title,
        category = EventCategory.fromString(category),
        date = date,
        notes = notes,
        isFavorite = isFavorite,
        reminderType = ReminderType.fromString(reminderType),
        icon = icon,
        color = color,
        source = source,
        createdAt = createdAt
    )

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
            createdAt = event.createdAt
        )
    }
}