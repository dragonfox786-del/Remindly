package com.eventstracker.domain.util

import java.util.Locale

/**
 * Title normalisation used for duplicate detection.
 *
 * Birthdays arrive from different sources with different titles for the same person:
 * Contacts gives "Jane Doe", the phone's Birthdays calendar gives "Jane Doe's birthday".
 * [birthdayPersonKey] reduces both to "jane doe" so they are recognised as one event.
 */
object TitleMatcher {

    private val WHITESPACE = Regex("\\s+")

    // Order matters: longer suffixes first.
    private val BIRTHDAY_SUFFIXES = listOf(
        "'s birthday", "’s birthday", "' birthday", "’ birthday",
        "'s bday", "’s bday",
        " birthday", " bday"
    )

    private val BIRTHDAY_PREFIXES = listOf("birthday of ", "birthday: ", "birthday - ", "bday: ")

    fun normalize(title: String): String =
        title.trim().replace(WHITESPACE, " ").lowercase(Locale.ROOT)

    fun birthdayPersonKey(title: String): String {
        var key = normalize(title)
        BIRTHDAY_PREFIXES.firstOrNull { key.startsWith(it) }?.let { key = key.removePrefix(it) }
        BIRTHDAY_SUFFIXES.firstOrNull { key.endsWith(it) }?.let { key = key.removeSuffix(it) }
        key = key.trim().trimEnd('-', ':', ',').trim()
        // Never reduce a title to nothing (e.g. an event literally called "Birthday").
        return key.ifEmpty { normalize(title) }
    }

    /** Notification-style title for a birthday: "<Name>'s birthday". */
    fun birthdayLabel(title: String): String = "${displayName(title)}'s birthday"

    /**
     * Person name for display: strips the same birthday prefix/suffix as [birthdayPersonKey]
     * (case-insensitively) but keeps the original casing of the remaining text.
     */
    fun displayName(title: String): String {
        var t = title.trim().replace(WHITESPACE, " ")
        BIRTHDAY_PREFIXES.firstOrNull { t.startsWith(it, ignoreCase = true) }
            ?.let { t = t.substring(it.length) }
        BIRTHDAY_SUFFIXES.firstOrNull { t.endsWith(it, ignoreCase = true) }
            ?.let { t = t.substring(0, t.length - it.length) }
        t = t.trim().trimEnd('-', ':', ',').trim()
        return t.ifEmpty { title.trim() }
    }
}
