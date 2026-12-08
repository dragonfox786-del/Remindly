package com.eventstracker.domain.util

import com.eventstracker.domain.model.EventCategory
import java.util.Locale

/** Stable in-memory duplicate key shared by Contacts, Calendar and JSON restore. */
object EventDuplicateKey {
    fun create(title: String, category: EventCategory, dateMillis: Long): String {
        val titleKey = if (category == EventCategory.BIRTHDAY) {
            TitleMatcher.birthdayPersonKey(title)
        } else {
            title.trim().lowercase(Locale.US)
        }
        val date = EventDateUtils.toLocalDate(dateMillis)
        val dateKey = if (EventDateUtils.isAnnualRecurring(category)) {
            "%02d-%02d".format(Locale.US, date.monthValue, date.dayOfMonth)
        } else {
            date.toString()
        }
        return "${category.name}|$titleKey|$dateKey"
    }
}
