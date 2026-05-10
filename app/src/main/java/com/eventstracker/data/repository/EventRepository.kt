package com.eventstracker.data.repository

import com.eventstracker.data.local.EventDao
import com.eventstracker.data.local.EventEntity
import com.eventstracker.domain.model.Event
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
        eventDao.getUpcomingEvents(System.currentTimeMillis(), limit).map { entities ->
            entities.map { it.toDomain() }
        }

    suspend fun getEventById(id: Long): Event? =
        eventDao.getEventById(id)?.toDomain()

    suspend fun insertEvent(event: Event): Long =
        eventDao.insertEvent(EventEntity.fromDomain(event))

    suspend fun updateEvent(event: Event) =
        eventDao.updateEvent(EventEntity.fromDomain(event))

    suspend fun deleteEvent(event: Event) =
        eventDao.deleteEvent(EventEntity.fromDomain(event))

    suspend fun deleteEventById(id: Long) =
        eventDao.deleteEventById(id)

    suspend fun deleteAllEvents() =
        eventDao.deleteAllEvents()

    suspend fun findDuplicate(title: String, date: Long): Event? =
        eventDao.findDuplicate(title, date)?.toDomain()
}