package com.eventstracker.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class BackupValidationTest {

    @Test
    fun negativeDatesAreValid() {
        val millis1900 = LocalDate.of(1900, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        assertTrue(millis1900 < 0L)
        assertTrue(BackupValidation.isValidEventDate(millis1900))
        assertTrue(BackupValidation.isValidEventDate(-1L))
        assertTrue(BackupValidation.isValidEventDate(0L))
    }

    @Test
    fun absurdDatesAreRejected() {
        assertFalse(BackupValidation.isValidEventDate(Long.MIN_VALUE))
        assertFalse(BackupValidation.isValidEventDate(Long.MAX_VALUE))
        assertFalse(BackupValidation.isValidEventDate(BackupValidation.MAX_EVENT_MILLIS + 1))
    }

    @Test
    fun themeIsNormalizedOrRejected() {
        assertEquals("Dark", BackupValidation.normalizeTheme(" dark "))
        assertEquals("System", BackupValidation.normalizeTheme("SYSTEM"))
        assertNull(BackupValidation.normalizeTheme("Neon"))
        assertNull(BackupValidation.normalizeTheme(""))
        assertNull(BackupValidation.normalizeTheme(null))
    }

    @Test
    fun reminderHoursMustMatchSupportedIntervals() {
        listOf(2, 3, 6, 12, 24).forEach { assertEquals(it, BackupValidation.normalizeReminderHours(it)) }
        assertNull(BackupValidation.normalizeReminderHours(5))
        assertNull(BackupValidation.normalizeReminderHours(-1))
        assertNull(BackupValidation.normalizeReminderHours(0))
    }

    @Test
    fun userNameIsTrimmedAndCapped() {
        assertEquals("Ann", BackupValidation.normalizeUserName("  Ann "))
        assertEquals(BackupValidation.MAX_USER_NAME_LENGTH, BackupValidation.normalizeUserName("x".repeat(500)).length)
    }
}
