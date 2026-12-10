package com.eventstracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderLogDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ReminderLogEntity): Long

    @Query("SELECT * FROM reminder_log WHERE status = 'PENDING' ORDER BY firedAt DESC")
    fun observePending(): Flow<List<ReminderLogEntity>>

    @Query("UPDATE reminder_log SET status = :status WHERE id = :id")
    suspend fun markStatus(id: Long, status: String)

    /** Moves every PENDING entry of [eventId] to [status] (used by notification actions). */
    @Query("UPDATE reminder_log SET status = :status WHERE eventId = :eventId AND status = 'PENDING'")
    suspend fun markPendingForEvent(eventId: Long, status: String)

    @Query("UPDATE reminder_log SET status = :status WHERE status = 'PENDING'")
    suspend fun markAllPending(status: String)

    @Query("DELETE FROM reminder_log WHERE eventId = :eventId")
    suspend fun deleteForEvent(eventId: Long)

    @Query("DELETE FROM reminder_log WHERE firedAt < :cutoffMillis")
    suspend fun pruneOlderThan(cutoffMillis: Long)
}
