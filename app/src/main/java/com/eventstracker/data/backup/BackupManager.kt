package com.eventstracker.data.backup

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.AtomicFile
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.CustomCategory
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.ReminderSelection
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.BackupValidation
import com.eventstracker.domain.util.EventDuplicateKey
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
    private val reminderScheduler: ReminderScheduler,
    private val settingsDataStore: SettingsDataStore,
    private val countdownNotificationManager: CountdownNotificationManager
) {

    /** A restore reports partial preference failures without hiding already committed event data. */
    data class ImportSummary(
        val imported: Int,
        val skipped: Int,
        val duplicates: Int,
        val settingsRestored: Boolean = true,
        val warning: String? = null
    )

    companion object {
        private const val BACKUP_VERSION = 3
        const val DATE_ENCODING_KEY = "dateEncoding"
        const val DATE_ENCODING_FLOATING_UTC = "floating-utc"
        private const val AUTO_BACKUP_FILE_NAME = "remindly_auto_backup.json"
    }

    suspend fun exportEventsToJson(): String = withContext(Dispatchers.IO) {
        val events = eventRepository.getAllEventsOnce()
        val customCategories = eventRepository.getCustomCategoriesOnce()

        val eventsArray = JSONArray()
        events.forEach { event ->
            val jsonObject = JSONObject().apply {
                put("title", event.title)
                put("category", event.category.name)
                put("date", event.date)
                put("notes", event.notes)
                put("isFavorite", event.isFavorite)
                put("reminderType", event.reminderType.name)
                put("reminderOffsets", JSONArray(event.reminderOffsetsMinutes))
                put("icon", event.icon)
                put("color", event.color)
                put("source", event.source)
                put("createdAt", event.createdAt)
                put("repeatRule", event.repeatRule.name)
                put("customCategoryName", event.customCategoryName)
                put("contactPhone", event.contactPhone)
                event.birthYear?.let { put("birthYear", it) }
            }
            eventsArray.put(jsonObject)
        }

        val customCategoriesArray = JSONArray()
        customCategories.forEach { category ->
            val catObject = JSONObject().apply {
                put("name", category.name)
                put("icon", category.icon)
                put("colorHex", category.colorHex)
            }
            customCategoriesArray.put(catObject)
        }

        val settingsObject = JSONObject().apply {
            put("userName", settingsDataStore.userName.first())
            put("theme", settingsDataStore.theme.first())
            put("dynamicColor", settingsDataStore.dynamicColor.first())
            put("notificationsEnabled", settingsDataStore.notificationsEnabled.first())
            put("defaultReminderHours", settingsDataStore.defaultReminderHours.first())
            put("countdownNotificationsEnabled", settingsDataStore.countdownNotificationsEnabled.first())
            put("autoBackupEnabled", settingsDataStore.autoBackupEnabled.first())
            put("widgetShowFavoritesFirst", settingsDataStore.widgetShowFavoritesFirst.first())
            put("calendarMondayFirst", settingsDataStore.calendarMondayFirst.first())
        }

        val root = JSONObject().apply {
            put("version", BACKUP_VERSION)
            put(DATE_ENCODING_KEY, DATE_ENCODING_FLOATING_UTC)
            put("exportedAt", System.currentTimeMillis())
            put("events", eventsArray)
            put("customCategories", customCategoriesArray)
            put("settings", settingsObject)
        }

        root.toString(2)
    }

    suspend fun exportEventsToFile(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val jsonString = exportEventsToJson()
            val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
                .format(LocalDateTime.now())
            val fileName = "remindly_backup_$timestamp.json"

            val resultMessage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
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

            settingsDataStore.setLastBackupTimestamp(System.currentTimeMillis())
            resultMessage
        }
    }

    suspend fun exportAutoBackup(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            // Keep the automatic copy in app-private internal storage (the previous good copy is kept as
            // a ".prev" file). This is a same-device safety net; users use Export Backup for a portable
            // JSON file in Downloads.
            val backupDir = File(context.filesDir, "backups")
            if (!backupDir.exists() && !backupDir.mkdirs()) {
                throw IllegalStateException("Failed to create private auto-backup directory")
            }
            val primaryFile = File(backupDir, AUTO_BACKUP_FILE_NAME)
            // Never overwrite a good backup with an empty snapshot (e.g. after a wipe or failed migration).
            if (eventRepository.getAllEventsOnce().isEmpty()) {
                return@runCatching primaryFile.absolutePath
            }
            val jsonString = exportEventsToJson()
            if (primaryFile.exists()) {
                primaryFile.copyTo(File(backupDir, "$AUTO_BACKUP_FILE_NAME.prev"), overwrite = true)
            }
            val atomicFile = AtomicFile(primaryFile)
            var stream: java.io.FileOutputStream? = null
            try {
                stream = atomicFile.startWrite()
                stream.write(jsonString.toByteArray(Charsets.UTF_8))
                stream.flush()
                stream.fd.sync()
                atomicFile.finishWrite(stream)
                stream = null
            } catch (error: Exception) {
                stream?.let { atomicFile.failWrite(it) }
                throw error
            }
            settingsDataStore.setLastBackupTimestamp(System.currentTimeMillis())
            atomicFile.baseFile.absolutePath
        }
    }

    suspend fun importEventsFromJson(jsonString: String, restoreSettings: Boolean = false): Result<Int> =
        importEventsFromJsonDetailed(jsonString, restoreSettings).map { it.imported }

    /** Like [importEventsFromJson] but also reports how many invalid events were skipped. */
    suspend fun importEventsFromJsonDetailed(
        jsonString: String,
        restoreSettings: Boolean = false
    ): Result<ImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = jsonString.trim()
            var rootObject: JSONObject? = null
            val jsonArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val root = JSONObject(trimmed)
                    if (!root.has("events") || root.isNull("events")) {
                        throw IllegalArgumentException("Backup JSON missing 'events' array")
                    }
                    rootObject = root
                    root.getJSONArray("events")
                }
                else -> throw IllegalArgumentException("Invalid backup JSON format")
            }

            rootObject?.let { root ->
                val backupVersion = root.optInt("version", 1)
                require(backupVersion in 1..BACKUP_VERSION) {
                    "Unsupported backup version: $backupVersion"
                }
            }

            // Backups without the marker (old format / bare arrays) hold absolute instants; convert them to
            // floating dates using this device's current zone (same formula as the DB migration).
            val isFloating = rootObject?.optString(DATE_ENCODING_KEY, "") == DATE_ENCODING_FLOATING_UTC
            val legacyZone = ZoneId.systemDefault()

            val parsedEvents = ArrayList<Event>(jsonArray.length())
            val importTime = System.currentTimeMillis()

            var skipped = 0
            for (i in 0 until jsonArray.length()) {
                val event = runCatching { parseEvent(jsonArray.getJSONObject(i), importTime, isFloating, legacyZone) }.getOrNull()
                if (event == null) {
                    skipped++
                } else {
                    parsedEvents.add(event)
                }
            }

            if (parsedEvents.isEmpty() && skipped > 0) {
                throw IllegalArgumentException("No valid events found in backup ($skipped skipped)")
            }

            val knownDuplicateKeys = eventRepository.getAllEventsOnce().mapTo(mutableSetOf()) {
                EventDuplicateKey.create(it.title, it.category, it.date)
            }
            val newEvents = mutableListOf<Event>()
            var duplicates = 0
            for (event in parsedEvents) {
                val key = EventDuplicateKey.create(event.title, event.category, event.date)
                if (!knownDuplicateKeys.add(key)) {
                    duplicates++
                } else {
                    newEvents.add(event)
                }
            }

            val categories = rootObject?.let(::parseCustomCategories).orEmpty()
            // Room records and categories commit or roll back together. No "failed" result can now
            // leave only half the database portion of a restore written.
            eventRepository.importSnapshot(newEvents, categories)

            var settingsRestored = true
            var warning: String? = null
            rootObject?.takeIf { restoreSettings }?.let { root ->
                try {
                    restoreSettingsIfPresent(root)
                } catch (error: Exception) {
                    settingsRestored = false
                    warning = "Events and categories were restored, but some settings could not be restored: ${error.message ?: "storage error"}"
                }
            }

            // Settings (e.g. notifications) may have changed, so reschedule everything (idempotent).
            // Best-effort side effects: the data is already stored, so don't fail the import over them.
            runCatching { reminderScheduler.rescheduleAllEvents() }
            runCatching { countdownNotificationManager.refreshCountdowns() }
            runCatching { EventWidget.updateAllWidgets(context) }

            ImportSummary(
                imported = newEvents.size,
                skipped = skipped,
                duplicates = duplicates,
                settingsRestored = settingsRestored,
                warning = warning
            )
        }
    }

    private fun parseEvent(obj: JSONObject, importTime: Long, isFloating: Boolean, legacyZone: ZoneId): Event {
        val title = obj.safeString("title").trim()
        require(title.isNotBlank()) { "blank or missing title" }

        require(obj.has("date") && !obj.isNull("date")) { "missing 'date'" }
        val rawDate = obj.getLong("date")
        // Negative values are valid (pre-1970 dates); only reject values outside the supported range.
        require(BackupValidation.isValidEventDate(rawDate)) { "date out of range" }
        val date = if (isFloating) rawDate else EventDateUtils.instantToFloatingMillis(rawDate, legacyZone)

        val category = EventCategory.fromString(obj.safeString("category", "OTHER"))
        val isFavorite = obj.safeBoolean("isFavorite", false)
        val createdAt = if (obj.has("createdAt") && !obj.isNull("createdAt")) {
            runCatching { obj.getLong("createdAt") }.getOrNull()?.takeIf { it >= 0L } ?: importTime
        } else {
            importTime
        }
        val rawRepeatRule = obj.safeString("repeatRule", "").trim()
        val repeatRule = RepeatRule.entries.find {
            it.name.equals(rawRepeatRule, ignoreCase = true)
        } ?: RepeatRule.defaultFor(category)

        return Event(
            title = title,
            category = category,
            date = date,
            notes = obj.safeString("notes", ""),
            isFavorite = isFavorite,
            reminderType = ReminderType.fromString(obj.safeString("reminderType", "DEFAULT")),
            icon = obj.safeString("icon", ""),
            color = obj.safeString("color", ""),
            source = obj.safeString("source", "imported").ifBlank { "imported" },
            createdAt = createdAt,
            repeatRule = repeatRule,
            customCategoryName = obj.safeString("customCategoryName", ""),
            contactPhone = obj.safeString("contactPhone", ""),
            birthYear = obj.optInt("birthYear", 0).takeIf { it in 1..9999 },
            reminderOffsetsMinutes = parseReminderOffsets(obj)
        )
    }

    /** Optional "reminderOffsets" int array; missing or malformed entries are ignored. */
    private fun parseReminderOffsets(obj: JSONObject): List<Int> {
        val array = obj.optJSONArray("reminderOffsets") ?: return emptyList()
        val result = mutableListOf<Int>()
        for (i in 0 until array.length()) {
            val value = array.optInt(i, -1)
            if (value in 0..525_600 && value !in result) result.add(value)
        }
        return result.take(ReminderSelection.MAX_OFFSETS)
    }

    private fun parseCustomCategories(root: JSONObject): List<CustomCategory> {
        val categoriesArray = root.optJSONArray("customCategories") ?: return emptyList()
        val parsed = mutableListOf<CustomCategory>()
        val names = mutableSetOf<String>()
        for (i in 0 until categoriesArray.length()) {
            val catObj = categoriesArray.optJSONObject(i) ?: continue
            val name = catObj.safeString("name").trim().take(80)
            if (name.isBlank()) continue
            val normalizedName = name.lowercase(Locale.US)
            if (!names.add(normalizedName)) continue
            parsed.add(
                CustomCategory(
                    name = name,
                    icon = catObj.safeString("icon").take(16),
                    colorHex = catObj.safeString("colorHex").take(16)
                )
            )
        }
        return parsed
    }

    private suspend fun restoreSettingsIfPresent(root: JSONObject) {
        if (!root.has("settings") || root.isNull("settings")) return
        val settingsObj = root.optJSONObject("settings") ?: return

        // Every value is validated; invalid or missing values leave the current setting untouched.
        if (settingsObj.has("userName") && !settingsObj.isNull("userName")) {
            settingsDataStore.setUserName(BackupValidation.normalizeUserName(settingsObj.safeString("userName")))
        }
        BackupValidation.normalizeTheme(settingsObj.safeString("theme"))?.let {
            settingsDataStore.setTheme(it)
        }
        settingsObj.safeBooleanOrNull("dynamicColor")?.let {
            settingsDataStore.setDynamicColor(it)
        }
        settingsObj.safeBooleanOrNull("notificationsEnabled")?.let {
            settingsDataStore.setNotificationsEnabled(it)
        }
        if (settingsObj.has("defaultReminderHours") && !settingsObj.isNull("defaultReminderHours")) {
            val hours = runCatching { settingsObj.getInt("defaultReminderHours") }.getOrNull()
            hours?.let { BackupValidation.normalizeReminderHours(it) }?.let {
                settingsDataStore.setDefaultReminderHours(it)
            }
        }
        settingsObj.safeBooleanOrNull("countdownNotificationsEnabled")?.let {
            settingsDataStore.setCountdownNotificationsEnabled(it)
        }
        settingsObj.safeBooleanOrNull("autoBackupEnabled")?.let {
            settingsDataStore.setAutoBackupEnabled(it)
        }
        settingsObj.safeBooleanOrNull("widgetShowFavoritesFirst")?.let {
            settingsDataStore.setWidgetShowFavoritesFirst(it)
        }
        settingsObj.safeBooleanOrNull("calendarMondayFirst")?.let {
            settingsDataStore.setCalendarMondayFirst(it)
        }
    }

    private fun JSONObject.safeBooleanOrNull(key: String): Boolean? {
        if (!has(key) || isNull(key)) return null
        return runCatching { getBoolean(key) }.getOrNull()
    }

    private fun JSONObject.safeBoolean(key: String, default: Boolean): Boolean =
        safeBooleanOrNull(key) ?: default

    private fun JSONObject.safeString(key: String, default: String = ""): String {
        return if (!has(key) || isNull(key)) default else optString(key, default)
    }
}
