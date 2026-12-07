package com.eventstracker.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {

    @Query("SELECT * FROM events ORDER BY date ASC")
    fun getAllEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY date ASC")
    suspend fun getAllEventsOnce(): List<EventEntity>

    @Query("SELECT * FROM events WHERE isFavorite = 1 ORDER BY date ASC")
    fun getFavoriteEvents(): Flow<List<EventEntity>>

    /** [startDate]/[endDate] must be FLOATING-encoded bounds (EventDateUtils.fromLocalDate), not real instants. */
    @Query("SELECT * FROM events WHERE date >= :startDate AND date <= :endDate ORDER BY date ASC")
    fun getEventsByDateRange(startDate: Long, endDate: Long): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE id = :id")
    suspend fun getEventById(id: Long): EventEntity?

    /** [today] must be a FLOATING-encoded bound (local midnight encoded at UTC), not a real instant. */
    @Query("SELECT * FROM events WHERE date >= :today ORDER BY date ASC LIMIT :limit")
    fun getUpcomingEvents(today: Long, limit: Int = 10): Flow<List<EventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: EventEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<EventEntity>): List<Long>

    @Transaction
    suspend fun insertEventsInTransaction(events: List<EventEntity>): List<Long> =
        insertEvents(events)

    @Update
    suspend fun updateEvent(event: EventEntity)

    @Delete
    suspend fun deleteEvent(event: EventEntity)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteEventById(id: Long)

    @Query("DELETE FROM events")
    suspend fun deleteAllEvents()

    @Query("SELECT * FROM events WHERE title = :title AND date = :date LIMIT 1")
    suspend fun findDuplicate(title: String, date: Long): EventEntity?

    @Query("SELECT * FROM events WHERE LOWER(TRIM(title)) = LOWER(TRIM(:title))")
    suspend fun findByNormalizedTitle(title: String): List<EventEntity>
}