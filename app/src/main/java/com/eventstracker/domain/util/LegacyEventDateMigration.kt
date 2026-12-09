package com.eventstracker.domain.util

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Converts legacy absolute timestamps to Remindly's floating wall-clock representation.
 *
 * The original schema did not record the event's creation timezone. The device's current zone is
 * therefore the only available best-effort interpretation during the one-time v3 -> v4 migration.
 * This limitation is kept explicit rather than silently claiming historical zone certainty.
 */
object LegacyEventDateMigration {
    fun toFloatingMillis(legacyEpochMillis: Long, assumedOriginalZone: ZoneId): Long =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(legacyEpochMillis), assumedOriginalZone)
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli()
}
