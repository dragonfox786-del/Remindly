package com.eventstracker.data.backup

import android.content.Context
import android.net.Uri
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository
) {

    suspend fun exportEventsToJson(): String {
        val events = eventRepository.getAllEvents().first()
        val jsonArray = JSONArray()

        events.forEach { event ->
            val jsonObject = JSONObject().apply {
                put("title", event.title)
                put("category", event.category.name)
                put("date", event.date)
                put("notes", event.notes)
                put("isFavorite", event.isFavorite)
                put("reminderType", event.reminderType.name)
                put("icon", event.icon)
                put("color", event.color)
                put("source", event.source)
            }
            jsonArray.put(jsonObject)
        }

        return jsonArray.toString(2)
    }

    suspend fun importEventsFromJson(jsonString: String): Result<Int> {
        return try {
            val jsonArray = JSONArray(jsonString)
            var importedCount = 0

            for (i in 0 until jsonArray.length()) {
                val jsonObject = jsonArray.getJSONObject(i)
                val event = Event(
                    title = jsonObject.getString("title"),
                    category = EventCategory.fromString(jsonObject.optString("category", "OTHER")),
                    date = jsonObject.getLong("date"),
                    notes = jsonObject.optString("notes", ""),
                    isFavorite = jsonObject.optBoolean("isFavorite", false),
                    reminderType = ReminderType.fromString(jsonObject.optString("reminderType", "DEFAULT")),
                    icon = jsonObject.optString("icon", ""),
                    color = jsonObject.optString("color", ""),
                    source = jsonObject.optString("source", "imported")
                )
                eventRepository.insertEvent(event)
                importedCount++
            }

            Result.success(importedCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}