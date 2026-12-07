package com.eventstracker.data.repository

import com.eventstracker.data.local.EventDao
import com.eventstracker.data.local.EventEntity
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.util.EventDateUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepository @Inject constructor(
    private val eventDao: EventDao
) {
    fun getAllEvents(): Flow<List<Event>> =
        eventDao.getAllEvents().map { entities ->
            entities.map { it.toDomain() }
        }

    fun getFavoriteEvents(): Flow<List<Event>> =
        eventDao.getFavoriteEvents().map { entities ->
            entities.map { it.toDomain() }
        }

    fun getEventsByDateRange(startDate: Long, endDate: Long): Flow<List<Event>> =
        eventDao.getEventsByDateRange(startDate, endDate).map { entities ->
            entities.map { it.toDomain() }
        }

    fun getUpcomingEvents(limit: Int = 10): Flow<List<Event>> =
        getAllEvents().map { events ->
            val zoneId = ZoneId.systemDefault()
            val today = LocalDate.now(zoneId)
            val todayStartMillis = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
            events
                .mapNotNull { event ->
                    val occurrenceDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                    if (occurrenceDate.isBefore(today)) {
                        null
                    } else {
                        val rawMillis = EventDateUtils.nextOccurrenceMillis(
                            event = event,
                            nowMillis = todayStartMillis,
                            zoneId = zoneId
                        )
                        val sortMillis = if (occurrenceDate == today &&
                            EventDateUtils.toLocalDate(rawMillis, zoneId).isAfter(today)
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
        val zoneId = ZoneId.systemDefault()
        val targetDate = EventDateUtils.toLocalDate(date, zoneId)
        val candidates = eventDao.findByNormalizedTitle(title).map { it.toDomain() }
        return candidates.firstOrNull { existing ->
            val existingDate = EventDateUtils.toLocalDate(existing.date, zoneId)
            if (EventDateUtils.isAnnualRecurring(category) && EventDateUtils.isAnnualRecurring(existing.category)) {
                existingDate.month == targetDate.month && existingDate.dayOfMonth == targetDate.dayOfMonth
            } else {
                existingDate == targetDate
            }
        }
    }

    suspend fun findDuplicate(title: String, date: Long): Event? =
        eventDao.findDuplicate(title, date)?.toDomain()
}
