package com.eventstracker.data.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event as ContactEvent
import androidx.core.content.ContextCompat
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val settingsDataStore: SettingsDataStore,
    private val reminderScheduler: ReminderScheduler
) {

    suspend fun importBirthdays(): Result<List<Event>> = withContext(Dispatchers.IO) {
        runCatching {
            val permissionGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED

            if (!permissionGranted) {
                throw SecurityException("Contacts permission not granted")
            }

            val defaultHours = settingsDataStore.defaultReminderHours.first()
            val defaultReminderType = ReminderType.entries.find { it.hours == defaultHours }
                ?: ReminderType.DEFAULT
            val nowMillis = System.currentTimeMillis()
            val zoneId = ZoneId.systemDefault()

            val projection = arrayOf(
                ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                ContactEvent.START_DATE
            )
            val selection = "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactEvent.TYPE} = ?"
            val selectionArgs = arrayOf(
                ContactEvent.CONTENT_ITEM_TYPE,
                ContactEvent.TYPE_BIRTHDAY.toString()
            )

            val candidateEvents = mutableListOf<Event>()
            val resolver = context.contentResolver

            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Data.DISPLAY_NAME_PRIMARY)
                val dateIndex = cursor.getColumnIndexOrThrow(ContactEvent.START_DATE)

                while (cursor.moveToNext()) {
                    val contactName = cursor.getString(nameIndex)?.trim()
                    if (contactName.isNullOrBlank()) continue

                    val rawStartDate = cursor.getString(dateIndex)
                    if (rawStartDate.isNullOrBlank()) continue

                    val parsedDate = EventDateUtils.parseContactBirthday(rawStartDate) ?: continue
                    val eventDate = EventDateUtils.nextBirthdayMillis(
                        parsed = parsedDate,
                        nowMillis = nowMillis,
                        zoneId = zoneId
                    )

                    candidateEvents.add(
                        Event(
                            title = contactName,
                            category = EventCategory.BIRTHDAY,
                            date = eventDate,
                            notes = "Imported from contacts",
                            isFavorite = false,
                            reminderType = defaultReminderType,
                            source = "contacts"
                        )
                    )
                }
            }

            val newEvents = mutableListOf<Event>()
            for (event in candidateEvents) {
                val existing = eventRepository.findDuplicate(event.title, event.date, event.category)
                if (existing != null) continue

                val candidateDate = EventDateUtils.toLocalDate(event.date, zoneId)
                val duplicateInBatch = newEvents.any { accepted ->
                    if (!accepted.title.trim().equals(event.title.trim(), ignoreCase = true)) {
                        false
                    } else {
                        val acceptedDate = EventDateUtils.toLocalDate(accepted.date, zoneId)
                        acceptedDate.month == candidateDate.month &&
                            acceptedDate.dayOfMonth == candidateDate.dayOfMonth
                    }
                }
                if (!duplicateInBatch) {
                    newEvents.add(event)
                }
            }

            if (newEvents.isEmpty()) {
                return@runCatching emptyList()
            }

            val insertedIds = eventRepository.insertEvents(newEvents)
            val insertedEvents = newEvents.zip(insertedIds) { event, id -> event.copy(id = id) }

            reminderScheduler.rescheduleAll(insertedEvents)
            EventWidget.updateAllWidgets(context)

            insertedEvents
        }
    }
}
