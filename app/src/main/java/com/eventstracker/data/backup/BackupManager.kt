package com.eventstracker.data.backup

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler
) {

    companion object {
        private const val BACKUP_VERSION = 1
    }

    suspend fun exportEventsToJson(): String = withContext(Dispatchers.IO) {
        val events = eventRepository.getAllEventsOnce()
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
                put("createdAt", event.createdAt)
            }
            jsonArray.put(jsonObject)
        }

        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("events", jsonArray)
        }

        root.toString(2)
    }

    suspend fun exportEventsToFile(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonString = exportEventsToJson()
            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
                .format(LocalDateTime.now())
            val fileName = "remindly_backup_$timestamp.json"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    ?: throw IllegalStateException("Failed to create backup file in Downloads")

                try {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(jsonString.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Failed to open output stream for backup file")

                    val completedValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, completedValues, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }

                "Saved to Downloads/$fileName"
            } else {
                val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: throw IllegalStateException("Downloads directory is unavailable")
                if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
                    throw IllegalStateException("Failed to create downloads directory")
                }
                val outFile = File(downloadsDir, fileName)
                outFile.writeText(jsonString, Charsets.UTF_8)
                "Saved to ${outFile.absolutePath}"
            }
        }
    }

    suspend fun importEventsFromJson(jsonString: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = jsonString.trim()
            val jsonArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    if (!root.has("events") || root.isNull("events")) {
                        throw IllegalArgumentException("Backup JSON missing 'events' array")
                    }
                    root.getJSONArray("events")
                }
                else -> throw IllegalArgumentException("Invalid backup JSON format")
            }

            val parsedEvents = ArrayList<Event>(jsonArray.length())
            val importTime = System.currentTimeMillis()

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)

                val title = obj.safeString("title").trim()
                if (title.isBlank()) {
                    throw IllegalArgumentException("Event at index $i has a blank or missing title")
                }

                if (!obj.has("date") || obj.isNull("date")) {
                    throw IllegalArgumentException("Event at index $i is missing 'date'")
                }
                val date = obj.getLong("date")
                if (date < 0L) {
                    throw IllegalArgumentException("Event at index $i has a negative date")
                }

                val category = EventCategory.fromString(obj.safeString("category", "OTHER"))
                val notes = obj.safeString("notes", "")
                val isFavorite = if (obj.has("isFavorite") && !obj.isNull("isFavorite")) {
                    obj.getBoolean("isFavorite")
                } else {
                    false
                }
                val reminderType = ReminderType.fromString(obj.safeString("reminderType", "DEFAULT"))
                val icon = obj.safeString("icon", "")
                val color = obj.safeString("color", "")
                val source = obj.safeString("source", "imported").ifBlank { "imported" }
                val createdAt = if (obj.has("createdAt") && !obj.isNull("createdAt")) {
                    obj.getLong("createdAt").takeIf { it >= 0L } ?: importTime
                } else {
                    importTime
                }

                parsedEvents.add(
                    Event(
                        title = title,
                        category = category,
                        date = date,
                        notes = notes,
                        isFavorite = isFavorite,
                        reminderType = reminderType,
                        icon = icon,
                        color = color,
                        source = source,
                        createdAt = createdAt
                    )
                )
            }

            val zoneId = ZoneId.systemDefault()
            val newEvents = mutableListOf<Event>()
            for (event in parsedEvents) {
                val existingInDb = eventRepository.findDuplicate(event.title, event.date, event.category)
                if (existingInDb != null) continue

                val candidateDate = EventDateUtils.toLocalDate(event.date, zoneId)
                val duplicateInBatch = newEvents.any { accepted ->
                    if (!accepted.title.trim().equals(event.title.trim(), ignoreCase = true)) {
                        false
                    } else {
                        val acceptedDate = EventDateUtils.toLocalDate(accepted.date, zoneId)
                        if (EventDateUtils.isAnnualRecurring(event.category) &&
                            EventDateUtils.isAnnualRecurring(accepted.category)
                        ) {
                            acceptedDate.month == candidateDate.month &&
                                acceptedDate.dayOfMonth == candidateDate.dayOfMonth
                        } else {
                            acceptedDate == candidateDate
                        }
                    }
                }
                if (!duplicateInBatch) {
                    newEvents.add(event)
                }
            }

            if (newEvents.isEmpty()) {
                return@runCatching 0
            }

            val insertedIds = eventRepository.insertEvents(newEvents)
            val insertedEvents = newEvents.zip(insertedIds) { event, id -> event.copy(id = id) }

            reminderScheduler.rescheduleAll(insertedEvents)
            EventWidget.updateAllWidgets(context)

            insertedEvents.size
        }
    }

    private fun JSONObject.safeString(key: String, default: String = ""): String {
        return if (!has(key) || isNull(key)) default else optString(key, default)
    }
}
