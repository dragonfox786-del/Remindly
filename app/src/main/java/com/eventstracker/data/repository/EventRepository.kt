package com.eventstracker.data.repository

import com.eventstracker.data.local.CustomCategoryDao
import com.eventstracker.data.local.CustomCategoryEntity
import com.eventstracker.data.local.EventDao
import com.eventstracker.data.local.EventEntity
import com.eventstracker.data.local.RemindlyDatabase
import com.eventstracker.domain.model.CustomCategory
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.EventDuplicateKey
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepository @Inject constructor(
    private val eventDao: EventDao,
    private val customCategoryDao: CustomCategoryDao,
    private val database: RemindlyDatabase
) {
    fun getAllEvents(): Flow<List<Event>> =
        eventDao.getAllEvents().map { entities ->
            entities.map { it.toDomain() }
        }

    fun getFavoriteEvents(): Flow<List<Event>> =
        eventDao.getFavoriteEvents().map { entities ->
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            entities
                .map { it.toDomain() }
                .sortedWith(
                    compareBy<Event> { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                        .thenBy { it.title.lowercase() }
                )
        }

    fun getEventsByDateRange(startDate: Long, endDate: Long): Flow<List<Event>> =
        eventDao.getEventsByDateRange(startDate, endDate).map { entities ->
            entities.map { it.toDomain() }
        }

    fun getUpcomingEvents(limit: Int = 10): Flow<List<Event>> =
        getAllEvents().map { events ->
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val todayStartMillis = EventDateUtils.occurrenceToInstantMillis(today.atStartOfDay(), zoneId)
            events
                .mapNotNull { event ->
                    val occurrenceDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                    if (occurrenceDate.isBefore(today)) {
                        null
                    } else {
                        // Real instant of the next occurrence, computed from the start of today.
                        val rawMillis = EventDateUtils.nextOccurrenceMillis(
                            event = event,
                            nowMillis = todayStartMillis,
                            zoneId = zoneId
                        )
                        val sortMillis = if (occurrenceDate == today &&
                            EventDateUtils.instantToLocalDate(rawMillis, zoneId).isAfter(today)
                        ) {
                            todayStartMillis
                        } else {
                            rawMillis
                        }
                        event to sortMillis
                    }
                }
                .sortedBy { (_, sortMillis) -> sortMillis }
                .take(limit)
                .map { (event, _) -> event }
        }

    suspend fun getEventById(id: Long): Event? =
        eventDao.getEventById(id)?.toDomain()

    suspend fun getAllEventsOnce(): List<Event> =
        eventDao.getAllEventsOnce().map { it.toDomain() }

    /** Persist restore events and custom categories atomically in the same Room transaction. */
    suspend fun importSnapshot(events: List<Event>, categories: List<CustomCategory>) {
        database.withTransaction {
            if (events.isNotEmpty()) {
                eventDao.insertEvents(events.map { EventEntity.fromDomain(it) })
            }
            val existingNames = customCategoryDao.getAllCategoriesOnce()
                .map { it.name.trim().lowercase(java.util.Locale.US) }
                .toMutableSet()
            categories.forEach { category ->
                val normalized = category.name.trim().lowercase(java.util.Locale.US)
                if (normalized.isNotBlank() && existingNames.add(normalized)) {
                    customCategoryDao.insertCategory(CustomCategoryEntity.fromDomain(category.copy(id = 0)))
                }
            }
        }
    }

    suspend fun insertEvent(event: Event): Long =
        eventDao.insertEvent(EventEntity.fromDomain(event))

    suspend fun insertEvents(events: List<Event>): List<Long> {
        if (events.isEmpty()) return emptyList()
        return eventDao.insertEventsInTransaction(events.map { EventEntity.fromDomain(it) })
    }

    suspend fun updateEvent(event: Event) =
        eventDao.updateEvent(EventEntity.fromDomain(event))

    suspend fun deleteEvent(event: Event) =
        eventDao.deleteEvent(EventEntity.fromDomain(event))

    suspend fun deleteEventById(id: Long) =
        eventDao.deleteEventById(id)

    suspend fun deleteAllEvents() =
        eventDao.deleteAllEvents()

    suspend fun findDuplicate(title: String, date: Long, category: EventCategory): Event? {
        val targetKey = EventDuplicateKey.create(title, category, date)
        return eventDao.getAllEventsOnce()
            .asSequence()
            .map { it.toDomain() }
            .firstOrNull { EventDuplicateKey.create(it.title, it.category, it.date) == targetKey }
    }

    suspend fun findDuplicate(title: String, date: Long): Event? =
        eventDao.findDuplicate(title, date)?.toDomain()

    fun getCustomCategories(): Flow<List<CustomCategory>> =
        customCategoryDao.getAllCategories().map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun getCustomCategoriesOnce(): List<CustomCategory> =
        customCategoryDao.getAllCategoriesOnce().map { it.toDomain() }

    suspend fun insertCustomCategory(category: CustomCategory): Long =
        customCategoryDao.insertCategory(CustomCategoryEntity.fromDomain(category))

    suspend fun deleteCustomCategory(id: Long) =
        customCategoryDao.deleteCategoryById(id)

    suspend fun deleteAllCustomCategories() =
        customCategoryDao.deleteAllCategories()
}
