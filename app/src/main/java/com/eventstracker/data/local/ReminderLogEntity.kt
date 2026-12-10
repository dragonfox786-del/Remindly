package com.eventstracker.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One delivered reminder notification for an (event, occurrence) pair and what the user did with it. */
@Entity(
    tableName = "reminder_log",
    indices = [Index(value = ["eventId", "occurrenceMillis"], unique = true)]
)
data class ReminderLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val eventId: Long,
    /** Real-instant millis of the event occurrence the reminder was for. */
    val occurrenceMillis: Long,
    /** When the notification was shown. */
    val firedAt: Long,
    /** One of [ReminderLogStatus]. */
    val status: String
)

object ReminderLogStatus {
    const val PENDING = "PENDING"
    const val DONE = "DONE"
    const val DISMISSED = "DISMISSED"
    const val SNOOZED = "SNOOZED"
}
