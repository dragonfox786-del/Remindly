package com.eventstracker.data.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

    suspend fun exportEventsToFile(context: Context): String {
        val jsonString = exportEventsToJson()
        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        val fileName = "remindly_backup_${dateFormat.format(Date())}.json"

        val contentValues = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
            ?: throw Exception("Failed to create file")

        resolver.openOutputStream(uri)?.use { outputStream ->
            outputStream.write(jsonString.toByteArray())
        } ?: throw Exception("Failed to write to file")

        return "Saved to Downloads/$fileName"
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