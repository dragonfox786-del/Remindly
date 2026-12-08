package com.eventstracker.data.calendar

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.EventDuplicateKey
import com.eventstracker.domain.util.CalendarEventClassifier
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceCalendar(
    val id: Long,
    val displayName: String,
    val accountName: String,
    val color: Int,
    val isPrimary: Boolean
)

data class CalendarEventCandidate(
    val calendarEventId: Long,
    val calendarId: Long,
    val calendarName: String,
    val title: String,
    val category: EventCategory,
    /** Floating event date (wall clock encoded at UTC), not a real instant. */
    val startMillis: Long,
    val isAllDay: Boolean,
    val repeatRule: RepeatRule,
    val notes: String,
    val alreadyImported: Boolean,
    /** Set for an existing calendar-linked event whose source record has changed. */
    val existingEventId: Long? = null,
    /** True for birthdays/anniversaries and entries in a device celebrations calendar. */
    val isCelebration: Boolean = true
)

@Singleton
class CalendarImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val settingsDataStore: SettingsDataStore,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager
) {

    suspend fun getAvailableCalendars(): Result<List<DeviceCalendar>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!PermissionHelper.hasCalendarPermission(context)) {
                throw SecurityException("Calendar permission not granted")
            }
            queryCalendarsInternal()
        }
    }

    suspend fun scanCalendarEvents(
        selectedCalendarIds: Set<Long> = emptySet(),
        daysAhead: Int = 365
    ): Result<List<CalendarEventCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!PermissionHelper.hasCalendarPermission(context)) {
                throw SecurityException("Calendar permission not granted")
            }

            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val safeDaysAhead = daysAhead.coerceAtLeast(1)
            val endDate = today.plusDays(safeDaysAhead.toLong())

            val startOfTodayMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val endOfWindowMillis = endDate.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

            // Pad query bounds by 1 day so UTC midnight all-day events across all timezones are included.
            val queryBeginMillis = startOfTodayMillis - ONE_DAY_MILLIS
            val queryEndMillis = endOfWindowMillis + ONE_DAY_MILLIS

            val calendarNames = queryCalendarsInternal().associate { it.id to it.displayName }
            // Snapshot once. Source IDs reconcile previously imported records; normalized keys
            // prevent duplicates against hand-created events and within large import batches.
            val existingEvents = eventRepository.getAllEventsOnce()
            val existingByCalendarSource = existingEvents
                .filter { it.sourceCalendarId != null && it.sourceCalendarEventId != null }
                .associateBy { it.sourceCalendarId!! to it.sourceCalendarEventId!! }
            val existingByDuplicateKey = existingEvents.associateBy {
                EventDuplicateKey.create(it.title, it.category, it.date)
            }

            val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(uriBuilder, queryBeginMillis)
            ContentUris.appendId(uriBuilder, queryEndMillis)
            val instancesUri = uriBuilder.build()

            val projection = arrayOf(
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.EVENT_TIMEZONE,
                CalendarContract.Instances.RRULE,
                CalendarContract.Instances.DESCRIPTION,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS,
                CalendarContract.Instances.VISIBLE
            )

            val earliestByEventId = linkedMapOf<Long, CalendarEventCandidate>()

            context.contentResolver.query(
                instancesUri,
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                val eventIdIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.EVENT_ID)
                val calendarIdIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.CALENDAR_ID)
                val calendarNameIndex = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_DISPLAY_NAME)
                val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.TITLE)
                val beginIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.BEGIN)
                val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Instances.ALL_DAY)
                val eventTimezoneIndex = cursor.getColumnIndex(CalendarContract.Instances.EVENT_TIMEZONE)
                val rruleIndex = cursor.getColumnIndex(CalendarContract.Instances.RRULE)
                val descriptionIndex = cursor.getColumnIndex(CalendarContract.Instances.DESCRIPTION)
                val attendeeStatusIndex = cursor.getColumnIndex(CalendarContract.Instances.SELF_ATTENDEE_STATUS)
                val visibleIndex = cursor.getColumnIndex(CalendarContract.Instances.VISIBLE)

                while (cursor.moveToNext()) {
                    val calendarId = cursor.getLong(calendarIdIndex)
                    if (selectedCalendarIds.isNotEmpty() && calendarId !in selectedCalendarIds) {
                        continue
                    }

                    // Skip events the user declined and events from calendars hidden in the calendar app.
                    if (attendeeStatusIndex >= 0 && !cursor.isNull(attendeeStatusIndex) &&
                        cursor.getInt(attendeeStatusIndex) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                    ) {
                        continue
                    }
                    if (visibleIndex >= 0 && !cursor.isNull(visibleIndex) && cursor.getInt(visibleIndex) == 0) {
                        continue
                    }

                    val title = cursor.getString(titleIndex)?.trim()
                    if (title.isNullOrBlank()) continue

                    val calendarEventId = cursor.getLong(eventIdIndex)
                    val rawBeginMillis = cursor.getLong(beginIndex)
                    val isAllDay = cursor.getInt(allDayIndex) == 1

                    // Floating event date (wall clock encoded at UTC). All-day instances are UTC midnight of
                    // the intended date, so the UTC date is taken directly (kept at 09:00 like before).
                    // Timed instances are real instants: use the event's own timezone if known.
                    val normalizedStartMillis = if (isAllDay) {
                        EventDateUtils.datePickerUtcMillisToLocalEventMillis(
                            utcMillis = rawBeginMillis,
                            hour = 9,
                            minute = 0
                        )
                    } else {
                        val eventZoneId: String? =
                            if (eventTimezoneIndex >= 0) cursor.getString(eventTimezoneIndex) else null
                        val eventZone = resolveZoneOrNull(eventZoneId) ?: zoneId
                        EventDateUtils.instantToFloatingMillis(rawBeginMillis, eventZone)
                    }

                    val eventDate = EventDateUtils.toLocalDate(normalizedStartMillis)
                    if (eventDate.isBefore(today) || eventDate.isAfter(endDate)) {
                        continue
                    }

                    val existingForEvent = earliestByEventId[calendarEventId]
                    if (existingForEvent != null && existingForEvent.startMillis <= normalizedStartMillis) {
                        continue
                    }

                    val rrule = if (rruleIndex >= 0) cursor.getString(rruleIndex).orEmpty() else ""
                    val description = if (descriptionIndex >= 0) {
                        cursor.getString(descriptionIndex)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val rowCalendarName = if (calendarNameIndex >= 0) {
                        cursor.getString(calendarNameIndex)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val calendarName = rowCalendarName.ifBlank {
                        calendarNames[calendarId] ?: "Calendar"
                    }

                    val (category, repeatRule) = CalendarEventClassifier.classify(
                        title = title,
                        rrule = rrule,
                        calendarName = calendarName
                    )
                    val sourceExisting = existingByCalendarSource[calendarId to calendarEventId]
                    val duplicateExisting = existingByDuplicateKey[
                        EventDuplicateKey.create(title, category, normalizedStartMillis)
                    ]
                    // Rows imported before source IDs were added can be linked on the first rescan,
                    // but only when their provenance already says they came from Calendar.
                    val legacyCalendarExisting = duplicateExisting?.takeIf {
                        it.source.equals("calendar", ignoreCase = true)
                    }
                    val matchedExisting = sourceExisting ?: legacyCalendarExisting
                    val normalizedNotes = description.ifBlank {
                        if (calendarName.isNotBlank()) "Imported from $calendarName" else "Imported from calendar"
                    }
                    val isSameAsImported = matchedExisting != null &&
                        matchedExisting.title == title &&
                        matchedExisting.category == category &&
                        matchedExisting.date == normalizedStartMillis &&
                        matchedExisting.repeatRule == repeatRule &&
                        matchedExisting.notes == normalizedNotes

                    earliestByEventId[calendarEventId] = CalendarEventCandidate(
                        calendarEventId = calendarEventId,
                        calendarId = calendarId,
                        calendarName = calendarName,
                        title = title,
                        category = category,
                        startMillis = normalizedStartMillis,
                        isAllDay = isAllDay,
                        repeatRule = repeatRule,
                        notes = normalizedNotes,
                        alreadyImported = isSameAsImported ||
                            (matchedExisting == null && duplicateExisting != null),
                        existingEventId = matchedExisting?.id?.takeIf { !isSameAsImported },
                        isCelebration = category == EventCategory.BIRTHDAY ||
                            category == EventCategory.ANNIVERSARY ||
                            calendarName.contains("birthday", ignoreCase = true) ||
                            calendarName.contains("anniversary", ignoreCase = true)
                    )
                }
            }

            earliestByEventId.values
                .sortedWith(
                    compareBy<CalendarEventCandidate> { it.alreadyImported }
                        .thenBy { it.startMillis }
                        .thenBy { it.title.lowercase(Locale.US) }
                )
        }
    }

    private fun resolveZoneOrNull(id: String?): ZoneId? {
        if (id.isNullOrBlank()) return null
        return try {
            ZoneId.of(id)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun importSelected(candidates: List<CalendarEventCandidate>): Result<List<Event>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val eligible = candidates.filter { !it.alreadyImported && it.title.isNotBlank() }
                if (eligible.isEmpty()) return@runCatching emptyList()

                val defaultHours = settingsDataStore.defaultReminderHours.first()
                val defaultReminderType = ReminderType.fromHours(defaultHours)
                val existingEvents = eventRepository.getAllEventsOnce()
                val existingById = existingEvents.associateBy { it.id }
                val knownDuplicateKeys = existingEvents.mapTo(mutableSetOf()) {
                    EventDuplicateKey.create(it.title, it.category, it.date)
                }
                val newEvents = mutableListOf<Event>()
                val updatedEvents = mutableListOf<Event>()

                for (candidate in eligible) {
                    val noteText = candidate.notes.trim().ifBlank {
                        if (candidate.calendarName.isNotBlank()) "Imported from ${candidate.calendarName}"
                        else "Imported from calendar"
                    }
                    val existing = candidate.existingEventId?.let { existingById[it] }
                    if (existing != null) {
                        val updated = existing.copy(
                            title = candidate.title.trim(),
                            category = candidate.category,
                            date = candidate.startMillis,
                            notes = noteText,
                            source = "calendar",
                            repeatRule = candidate.repeatRule,
                            sourceCalendarId = candidate.calendarId,
                            sourceCalendarEventId = candidate.calendarEventId
                        )
                        if (updated != existing) {
                            eventRepository.updateEvent(updated)
                            updatedEvents.add(updated)
                        }
                        knownDuplicateKeys.add(
                            EventDuplicateKey.create(candidate.title, candidate.category, candidate.startMillis)
                        )
                        continue
                    }

                    val duplicateKey = EventDuplicateKey.create(
                        candidate.title,
                        candidate.category,
                        candidate.startMillis
                    )
                    if (!knownDuplicateKeys.add(duplicateKey)) continue
                    newEvents.add(
                        Event(
                            title = candidate.title.trim(),
                            category = candidate.category,
                            date = candidate.startMillis,
                            notes = noteText,
                            isFavorite = false,
                            reminderType = defaultReminderType,
                            source = "calendar",
                            repeatRule = candidate.repeatRule,
                            sourceCalendarId = candidate.calendarId,
                            sourceCalendarEventId = candidate.calendarEventId
                        )
                    )
                }

                val insertedEvents = if (newEvents.isEmpty()) {
                    emptyList()
                } else {
                    val insertedIds = eventRepository.insertEvents(newEvents)
                    newEvents.zip(insertedIds) { event, id -> event.copy(id = id) }
                }
                val changedEvents = insertedEvents + updatedEvents
                if (changedEvents.isNotEmpty()) {
                    reminderScheduler.rescheduleAll(changedEvents)
                    countdownNotificationManager.refreshCountdowns()
                    EventWidget.updateAllWidgets(context)
                }
                changedEvents
            }
        }

    private fun queryCalendarsInternal(): List<DeviceCalendar> {
        val calendars = mutableListOf<DeviceCalendar>()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.IS_PRIMARY
        )

        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            "${CalendarContract.Calendars.VISIBLE} = 1",
            null,
            null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(CalendarContract.Calendars._ID)
            val displayNameIndex = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val accountNameIndex = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
            val colorIndex = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_COLOR)
            val isPrimaryIndex = cursor.getColumnIndex(CalendarContract.Calendars.IS_PRIMARY)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val accountName = if (accountNameIndex >= 0) {
                    cursor.getString(accountNameIndex)?.trim().orEmpty()
                } else {
                    ""
                }
                val displayName = if (displayNameIndex >= 0) {
                    cursor.getString(displayNameIndex)?.trim().orEmpty()
                } else {
                    ""
                }.ifBlank { accountName.ifBlank { "Calendar $id" } }
                val color = if (colorIndex >= 0 && !cursor.isNull(colorIndex)) {
                    cursor.getInt(colorIndex)
                } else {
                    DEFAULT_CALENDAR_COLOR
                }
                val isPrimary = isPrimaryIndex >= 0 && cursor.getInt(isPrimaryIndex) == 1

                calendars.add(
                    DeviceCalendar(
                        id = id,
                        displayName = displayName,
                        accountName = accountName,
                        color = color,
                        isPrimary = isPrimary
                    )
                )
            }
        }

        return calendars.sortedWith(
            compareByDescending<DeviceCalendar> { it.isPrimary }
                .thenBy { it.displayName.lowercase(Locale.US) }
        )
    }

    companion object {
        private const val ONE_DAY_MILLIS = 86_400_000L
        private const val DEFAULT_CALENDAR_COLOR = 0xFF6750A4.toInt()
    }
}
