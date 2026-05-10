package com.eventstracker.data.contacts

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository
) {

    suspend fun importBirthdays(): Result<List<Event>> = withContext(Dispatchers.IO) {
        try {
            val events = mutableListOf<Event>()
            val contentResolver: ContentResolver = context.contentResolver

            val projection = arrayOf(
                ContactsContract.Contacts._ID,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.HAS_PHONE_NUMBER
            )

            val cursor: Cursor? = contentResolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                null,
                null,
                null
            )

            cursor?.use {
                while (it.moveToNext()) {
                    val contactId = it.getString(it.getColumnIndexOrThrow(ContactsContract.Contacts._ID))
                    val contactName = it.getString(it.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY))

                    if (contactName.isNullOrBlank()) continue

                    val birthday = getContactBirthday(contentResolver, contactId)
                    if (birthday != null) {
                        val eventDate = adjustBirthdayForCurrentYear(birthday)
                        if (eventDate > System.currentTimeMillis()) {
                            val event = Event(
                                title = contactName,
                                category = EventCategory.BIRTHDAY,
                                date = eventDate,
                                notes = "Imported from contacts",
                                isFavorite = false,
                                reminderType = ReminderType.DEFAULT,
                                source = "contacts"
                            )
                            events.add(event)
                        }
                    }
                }
            }

            events.forEach { event ->
                val existing = eventRepository.findDuplicate(event.title, event.date)
                if (existing == null) {
                    eventRepository.insertEvent(event)
                }
            }

            Result.success(events)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getContactBirthday(contentResolver: ContentResolver, contactId: String): String? {
        val birthdayCursor = contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Event.START_DATE),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(contactId, ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
            null
        )

        birthdayCursor?.use {
            if (it.moveToFirst()) {
                return it.getString(it.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Event.START_DATE))
            }
        }
        return null
    }

    private fun adjustBirthdayForCurrentYear(birthday: String): Long {
        return try {
            val parts = birthday.split("-")
            when {
                parts.size == 3 -> {
                    val calendar = Calendar.getInstance()
                    calendar.set(Calendar.YEAR, calendar.get(Calendar.YEAR))
                    calendar.set(Calendar.MONTH, parts[1].toInt() - 1)
                    calendar.set(Calendar.DAY_OF_MONTH, parts[2].toInt())
                    calendar.set(Calendar.HOUR_OF_DAY, 9)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.timeInMillis
                }
                parts.size == 2 -> {
                    val calendar = Calendar.getInstance()
                    calendar.set(Calendar.MONTH, parts[0].toInt() - 1)
                    calendar.set(Calendar.DAY_OF_MONTH, parts[1].toInt())
                    calendar.set(Calendar.YEAR, calendar.get(Calendar.YEAR))
                    calendar.set(Calendar.HOUR_OF_DAY, 9)
                    calendar.set(Calendar.MINUTE, 0)
                    calendar.set(Calendar.SECOND, 0)
                    calendar.timeInMillis
                }
                else -> 0L
            }
        } catch (e: Exception) {
            0L
        }
    }
}