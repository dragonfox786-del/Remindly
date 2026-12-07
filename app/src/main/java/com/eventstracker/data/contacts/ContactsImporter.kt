package com.eventstracker.data.contacts

import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event as ContactEvent
import android.provider.ContactsContract.CommonDataKinds.Phone
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class ContactCandidate(
    val contactId: Long,
    val lookupKey: String,
    val name: String,
    val category: EventCategory,
    val rawDate: String,
    val eventDateMillis: Long,
    val phoneNumber: String,
    val alreadyImported: Boolean
)

@Singleton
class ContactsImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val settingsDataStore: SettingsDataStore,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager
) {

    private data class ScanDedupeKey(
        val normalizedName: String,
        val month: Int,
        val day: Int,
        val category: EventCategory
    )

    suspend fun scanContacts(): Result<List<ContactCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!PermissionHelper.hasContactsPermission(context)) {
                throw SecurityException("Contacts permission not granted")
            }

            val resolver = context.contentResolver
            val phoneMap = loadPhoneNumbersMap(resolver)

            val nowMillis = System.currentTimeMillis()
            val zoneId = ZoneId.systemDefault()

            val projection = arrayOf(
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.LOOKUP_KEY,
                ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                ContactEvent.START_DATE,
                ContactEvent.TYPE,
                ContactEvent.LABEL
            )
            val selection = "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactEvent.TYPE} IN (?, ?, ?)"
            val selectionArgs = arrayOf(
                ContactEvent.CONTENT_ITEM_TYPE,
                ContactEvent.TYPE_BIRTHDAY.toString(),
                ContactEvent.TYPE_ANNIVERSARY.toString(),
                ContactEvent.TYPE_CUSTOM.toString()
            )

            val seenKeys = mutableSetOf<ScanDedupeKey>()
            val candidates = mutableListOf<ContactCandidate>()
            val sortKeys = mutableMapOf<Triple<Long, EventCategory, String>, Long>()

            resolver.query(
                ContactsContract.Data.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                null
            )?.use { cursor ->
                val contactIdIndex = cursor.getColumnIndexOrThrow(ContactsContract.Data.CONTACT_ID)
                val lookupKeyIndex = cursor.getColumnIndex(ContactsContract.Data.LOOKUP_KEY)
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Data.DISPLAY_NAME_PRIMARY)
                val dateIndex = cursor.getColumnIndexOrThrow(ContactEvent.START_DATE)
                val typeIndex = cursor.getColumnIndexOrThrow(ContactEvent.TYPE)
                val labelIndex = cursor.getColumnIndex(ContactEvent.LABEL)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(contactIdIndex)
                    val lookupKey = if (lookupKeyIndex >= 0) {
                        cursor.getString(lookupKeyIndex).orEmpty()
                    } else {
                        ""
                    }
                    val contactName = cursor.getString(nameIndex)?.trim()
                    if (contactName.isNullOrBlank()) continue

                    val rawDate = cursor.getString(dateIndex)?.trim()
                    if (rawDate.isNullOrBlank()) continue

                    val eventType = cursor.getInt(typeIndex)
                    val label = if (labelIndex >= 0) cursor.getString(labelIndex).orEmpty() else ""

                    val category = when (eventType) {
                        ContactEvent.TYPE_BIRTHDAY -> EventCategory.BIRTHDAY
                        ContactEvent.TYPE_ANNIVERSARY -> EventCategory.ANNIVERSARY
                        ContactEvent.TYPE_CUSTOM -> when {
                            label.contains("anniversary", ignoreCase = true) -> EventCategory.ANNIVERSARY
                            label.contains("birthday", ignoreCase = true) -> EventCategory.BIRTHDAY
                            else -> continue
                        }
                        else -> continue
                    }

                    val parsedDate = EventDateUtils.parseContactBirthday(rawDate) ?: continue
                    val dedupeKey = ScanDedupeKey(
                        normalizedName = contactName.lowercase(Locale.US),
                        month = parsedDate.month,
                        day = parsedDate.day,
                        category = category
                    )
                    if (!seenKeys.add(dedupeKey)) continue

                    // Stored base date preserves Feb 29 (see EventDateUtils.birthdayBaseMillis).
                    val eventDateMillis = EventDateUtils.birthdayBaseMillis(
                        parsed = parsedDate,
                        nowMillis = nowMillis,
                        zoneId = zoneId
                    )
                    sortKeys[Triple(contactId, category, rawDate)] = EventDateUtils.nextBirthdayMillis(
                        parsed = parsedDate,
                        nowMillis = nowMillis,
                        zoneId = zoneId
                    )
                    val alreadyImported = eventRepository.findDuplicate(
                        title = contactName,
                        date = eventDateMillis,
                        category = category
                    ) != null
                    val phoneNumber = phoneMap[contactId].orEmpty()

                    candidates.add(
                        ContactCandidate(
                            contactId = contactId,
                            lookupKey = lookupKey,
                            name = contactName,
                            category = category,
                            rawDate = rawDate,
                            eventDateMillis = eventDateMillis,
                            phoneNumber = phoneNumber,
                            alreadyImported = alreadyImported
                        )
                    )
                }
            }

            candidates.sortedWith(
                compareBy<ContactCandidate> { it.alreadyImported }
                    .thenBy { sortKeys[Triple(it.contactId, it.category, it.rawDate)] ?: it.eventDateMillis }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    suspend fun importSelected(candidates: List<ContactCandidate>): Result<List<Event>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val eligible = candidates.filter { !it.alreadyImported && it.name.isNotBlank() }
                if (eligible.isEmpty()) {
                    return@runCatching emptyList()
                }

                val defaultHours = settingsDataStore.defaultReminderHours.first()
                val defaultReminderType = ReminderType.fromHours(defaultHours)
                val zoneId = ZoneId.systemDefault()

                val newEvents = mutableListOf<Event>()
                for (candidate in eligible) {
                    val existing = eventRepository.findDuplicate(
                        title = candidate.name,
                        date = candidate.eventDateMillis,
                        category = candidate.category
                    )
                    if (existing != null) continue

                    val candidateDate = EventDateUtils.toLocalDate(candidate.eventDateMillis, zoneId)
                    val duplicateInBatch = newEvents.any { accepted ->
                        if (!accepted.title.trim().equals(candidate.name.trim(), ignoreCase = true) ||
                            accepted.category != candidate.category
                        ) {
                            false
                        } else {
                            val acceptedDate = EventDateUtils.toLocalDate(accepted.date, zoneId)
                            acceptedDate.month == candidateDate.month &&
                                acceptedDate.dayOfMonth == candidateDate.dayOfMonth
                        }
                    }
                    if (!duplicateInBatch) {
                        newEvents.add(
                            Event(
                                title = candidate.name.trim(),
                                category = candidate.category,
                                date = candidate.eventDateMillis,
                                notes = "Imported from contacts",
                                isFavorite = false,
                                reminderType = defaultReminderType,
                                source = "contacts",
                                repeatRule = RepeatRule.YEARLY,
                                contactPhone = candidate.phoneNumber
                            )
                        )
                    }
                }

                if (newEvents.isEmpty()) {
                    return@runCatching emptyList()
                }

                val insertedIds = eventRepository.insertEvents(newEvents)
                val insertedEvents = newEvents.zip(insertedIds) { event, id -> event.copy(id = id) }

                reminderScheduler.rescheduleAll(insertedEvents)
                countdownNotificationManager.refreshCountdowns()
                EventWidget.updateAllWidgets(context)

                insertedEvents
            }
        }

    suspend fun importBirthdays(): Result<List<Event>> = withContext(Dispatchers.IO) {
        runCatching {
            val candidates = scanContacts().getOrThrow()
            val toImport = candidates.filter { !it.alreadyImported }
            if (toImport.isEmpty()) {
                emptyList()
            } else {
                importSelected(toImport).getOrThrow()
            }
        }
    }

    private fun loadPhoneNumbersMap(resolver: android.content.ContentResolver): Map<Long, String> {
        val phoneMap = mutableMapOf<Long, String>()
        val priorityMap = mutableMapOf<Long, Int>()

        val projection = arrayOf(
            Phone.CONTACT_ID,
            Phone.NUMBER,
            Phone.NORMALIZED_NUMBER,
            Phone.IS_SUPER_PRIMARY,
            Phone.IS_PRIMARY
        )

        runCatching {
            resolver.query(
                Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                val contactIdIndex = cursor.getColumnIndex(Phone.CONTACT_ID)
                if (contactIdIndex < 0) return@use
                val numberIndex = cursor.getColumnIndex(Phone.NUMBER)
                val normalizedIndex = cursor.getColumnIndex(Phone.NORMALIZED_NUMBER)
                val superPrimaryIndex = cursor.getColumnIndex(Phone.IS_SUPER_PRIMARY)
                val primaryIndex = cursor.getColumnIndex(Phone.IS_PRIMARY)

                while (cursor.moveToNext()) {
                    val contactId = cursor.getLong(contactIdIndex)
                    val normalized = if (normalizedIndex >= 0) {
                        cursor.getString(normalizedIndex)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val raw = if (numberIndex >= 0) {
                        cursor.getString(numberIndex)?.trim().orEmpty()
                    } else {
                        ""
                    }
                    val phone = normalized.ifBlank { raw }
                    if (phone.isBlank()) continue

                    val isSuperPrimary = superPrimaryIndex >= 0 && cursor.getInt(superPrimaryIndex) == 1
                    val isPrimary = primaryIndex >= 0 && cursor.getInt(primaryIndex) == 1
                    val priority = when {
                        isSuperPrimary -> 2
                        isPrimary -> 1
                        else -> 0
                    }

                    val currentPriority = priorityMap[contactId] ?: -1
                    if (priority > currentPriority) {
                        phoneMap[contactId] = phone
                        priorityMap[contactId] = priority
                    }
                }
            }
        }

        return phoneMap
    }
}
