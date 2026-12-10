package com.eventstracker.domain.util

/** Pure rules for the missed-reminders inbox. */
object ReminderLogRules {
    const val MISSED_AFTER_MILLIS = 2 * 3_600_000L
    const val OCCURRENCE_GRACE_MILLIS = 5 * 60_000L
    const val RETENTION_MILLIS = 60L * 24 * 3_600_000L

    /**
     * A still-PENDING reminder counts as missed once it was shown more than 2 hours ago, or its event
     * occurrence has passed (with a short grace so an "at event time" reminder is not instantly missed).
     */
    fun isMissed(firedAt: Long, occurrenceMillis: Long, nowMillis: Long): Boolean =
        nowMillis - firedAt > MISSED_AFTER_MILLIS ||
            (occurrenceMillis > 0L && occurrenceMillis + OCCURRENCE_GRACE_MILLIS < nowMillis)

    /** "reminded 3h ago" style text. */
    fun agoLabel(firedAt: Long, nowMillis: Long): String {
        val minutes = ((nowMillis - firedAt).coerceAtLeast(0L)) / 60_000L
        return when {
            minutes < 1L -> "reminded just now"
            minutes < 60L -> "reminded ${minutes}m ago"
            minutes < 24 * 60L -> "reminded ${minutes / 60}h ago"
            else -> "reminded ${minutes / (24 * 60)}d ago"
        }
    }
}
