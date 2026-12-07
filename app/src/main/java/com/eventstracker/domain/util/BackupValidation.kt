package com.eventstracker.domain.util

import com.eventstracker.domain.model.ReminderType

/**
 * Pure validation helpers for restoring backups. Kept free of Android dependencies so they can be unit tested.
 */
object BackupValidation {

    /** 0001-01-01T00:00:00Z. Pre-1970 (negative) epoch values are valid; the date picker allows 1900+. */
    const val MIN_EVENT_MILLIS = -62_135_596_800_000L

    /** 9999-12-31T23:59:59.999Z */
    const val MAX_EVENT_MILLIS = 253_402_300_799_999L

    const val MAX_USER_NAME_LENGTH = 100

    val ALLOWED_THEMES = listOf("System", "Light", "Dark")

    fun isValidEventDate(date: Long): Boolean = date in MIN_EVENT_MILLIS..MAX_EVENT_MILLIS

    /** Returns the canonical theme name, or null if [raw] is not an allowed theme. */
    fun normalizeTheme(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        return ALLOWED_THEMES.firstOrNull { it.equals(trimmed, ignoreCase = true) }
    }

    /** Returns [hours] if it matches a supported reminder interval, otherwise null. */
    fun normalizeReminderHours(hours: Int): Int? =
        ReminderType.entries.firstOrNull { it.hours == hours }?.hours

    fun normalizeUserName(raw: String): String = raw.trim().take(MAX_USER_NAME_LENGTH)
}
