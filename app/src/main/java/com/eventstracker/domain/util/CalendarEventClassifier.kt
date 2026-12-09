package com.eventstracker.domain.util

import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import java.util.Locale

/** Pure classifier for calendar-provider events; provider calendar metadata is significant. */
object CalendarEventClassifier {
    fun classify(
        title: String,
        rrule: String?,
        calendarName: String = ""
    ): Pair<EventCategory, RepeatRule> {
        val lowerTitle = title.lowercase(Locale.US)
        val lowerCalendar = calendarName.lowercase(Locale.US)
        val category = when {
            lowerTitle.contains("anniversar") || lowerCalendar.contains("anniversar") ->
                EventCategory.ANNIVERSARY
            lowerTitle.contains("birthday") || lowerCalendar.contains("birthday") ->
                EventCategory.BIRTHDAY
            else -> EventCategory.OTHER
        }
        val repeatRule = if (category == EventCategory.BIRTHDAY || category == EventCategory.ANNIVERSARY) {
            RepeatRule.YEARLY
        } else {
            RRuleMapper.map(rrule)
        }
        return category to repeatRule
    }
}
