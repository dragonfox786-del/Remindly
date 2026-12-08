package com.eventstracker.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class LegacyEventDateMigrationTest {
    @Test
    fun conversionPreservesWallClockWhenOriginalZoneIsKnown() {
        val zone = ZoneId.of("Asia/Kolkata")
        val local = LocalDateTime.of(2024, 4, 8, 9, 30)
        val legacyInstant = local.atZone(zone).toInstant().toEpochMilli()
        val expectedFloating = local.toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(expectedFloating, LegacyEventDateMigration.toFloatingMillis(legacyInstant, zone))
    }

    @Test
    fun legacyConversionDependsOnAssumedZoneBecauseOldSchemaDidNotStoreIt() {
        val legacyInstant = LocalDateTime.of(2024, 4, 8, 9, 30)
            .atZone(ZoneId.of("Asia/Kolkata"))
            .toInstant()
            .toEpochMilli()
        val kolkata = LegacyEventDateMigration.toFloatingMillis(legacyInstant, ZoneId.of("Asia/Kolkata"))
        val utc = LegacyEventDateMigration.toFloatingMillis(legacyInstant, ZoneOffset.UTC)
        assertNotEquals(kolkata, utc)
    }
}
