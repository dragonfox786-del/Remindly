package com.eventstracker.data.repository

import com.eventstracker.data.local.ReminderLogDao
import com.eventstracker.data.local.ReminderLogEntity
import com.eventstracker.data.local.ReminderLogStatus
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.ReminderLogRules
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/** A delivered reminder that was never acted on, joined with its event. */
data class MissedReminder(
    val logId: Long,
    val event: Event,
    val occurrenceMillis: Long,
    val firedAt: Long
)

@Singleton
class ReminderLogRepository @Inject constructor(
    private val dao: ReminderLogDao,
    private val eventRepository: EventRepository
) {

    /** Records (or re-arms) a PENDING entry when a reminder notification is shown. */
    suspend fun recordFired(eventId: Long, occurrenceMillis: Long, firedAt: Long = System.currentTimeMillis()) {
        if (eventId <= 0L || occurrenceMillis <= 0L) return
        dao.insert(
            ReminderLogEntity(
                eventId = eventId,
                occurrenceMillis = occurrenceMillis,
                firedAt = firedAt,
                status = ReminderLogStatus.PENDING
            )
        )
        dao.pruneOlderThan(firedAt - ReminderLogRules.RETENTION_MILLIS)
    }

    suspend fun markDone(logId: Long) = dao.markStatus(logId, ReminderLogStatus.DONE)
    suspend fun markDismissed(logId: Long) = dao.markStatus(logId, ReminderLogStatus.DISMISSED)
    suspend fun markSnoozed(logId: Long) = dao.markStatus(logId, ReminderLogStatus.SNOOZED)

    suspend fun markDoneForEvent(eventId: Long) = dao.markPendingForEvent(eventId, ReminderLogStatus.DONE)
    suspend fun markDismissedForEvent(eventId: Long) = dao.markPendingForEvent(eventId, ReminderLogStatus.DISMISSED)
    suspend fun markSnoozedForEvent(eventId: Long) = dao.markPendingForEvent(eventId, ReminderLogStatus.SNOOZED)

    suspend fun dismissAll() = dao.markAllPending(ReminderLogStatus.DISMISSED)

    suspend fun deleteForEvent(eventId: Long) = dao.deleteForEvent(eventId)

    /** Missed reminders (see [ReminderLogRules.isMissed]) whose event still exists; re-evaluated every minute. */
    fun observeMissed(): Flow<List<MissedReminder>> {
        val ticker = flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(60_000L)
            }
        }
        return combine(dao.observePending(), eventRepository.getAllEvents(), ticker) { pending, events, now ->
            val byId = events.associateBy { it.id }
            android.util.Log.d("RemindlyLog", "observeMissed pending=${pending.map { "${it.eventId}/${it.occurrenceMillis}/${it.firedAt}" }} events=${events.size} now=$now")
            pending.mapNotNull { row ->
                val event = byId[row.eventId] ?: return@mapNotNull null
                if (!ReminderLogRules.isMissed(row.firedAt, row.occurrenceMillis, now)) return@mapNotNull null
                MissedReminder(row.id, event, row.occurrenceMillis, row.firedAt)
            }
        }
    }
}
