package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class SuggestionAction {
    UPGRADE_REMINDER,
    ENABLE_COUNTDOWN,
    SEND_WISHES
}

data class SmartSuggestion(
    val eventId: Long,
    val title: String,
    val message: String,
    val actionType: SuggestionAction
)

/** All suggestions for one event, shown as a single compact card. */
data class SuggestionGroup(
    val eventId: Long,
    val eventTitle: String,
    val suggestions: List<SmartSuggestion>
)

object GreetingHelper {

    /** Groups suggestions by event (keeping order), at most [maxEvents] groups. */
    fun groupSuggestions(
        suggestions: List<SmartSuggestion>,
        events: List<Event>,
        maxEvents: Int = 2
    ): List<SuggestionGroup> {
        val titles = events.associate { it.id to it.displayTitle().trim().ifBlank { "this event" } }
        return suggestions
            .groupBy { it.eventId }
            .map { (id, list) ->
                SuggestionGroup(id, titles[id] ?: "this event", list.sortedBy { it.actionType.ordinal })
            }
            .take(maxEvents)
    }

    fun generateWishes(event: Event): List<String> {
        val name = event.displayTitle().trim().ifBlank { "Friend" }
        val customLabel = event.customCategoryName.trim()

        return when (event.category) {
            EventCategory.BIRTHDAY -> listOf(
                "Happy Birthday, $name! 🎉 Wishing you a day filled with joy, laughter, and everything you love most.",
                "Warmest birthday wishes to you, $name! 🎂 May the year ahead bring you health, happiness, and wonderful memories.",
                "Cheers to another amazing year, $name! 🥳 Hope your birthday is as bright and special as you are.",
                "Thinking of you on your birthday, $name! 💐 Wishing you endless smiles today and always."
            )

            EventCategory.ANNIVERSARY -> listOf(
                "Happy Anniversary! 💍 Wishing many more years of love, laughter, and cherished moments for $name.",
                "Congratulations on $name! ✨ May your bond continue to grow stronger and happier with every passing year.",
                "Celebrating $name today! 🥂 Here's to love, joy, and countless unforgettable memories ahead.",
                "Warmest anniversary wishes for $name! 💖 Wishing you both endless happiness together."
            )

            EventCategory.OTHER -> {
                if (customLabel.isNotBlank()) {
                    listOf(
                        "Thinking of you for $name ($customLabel)! 🎉 Wishing you a wonderful and memorable day ahead.",
                        "Best wishes on $name! ✨ Hope this $customLabel brings plenty of joy and great moments.",
                        "Celebrating $name with you today! 🌟 Wishing you happiness and everything bright for this $customLabel.",
                        "Sending warm wishes for $name! 💐 Hope your $customLabel is truly special."
                    )
                } else {
                    listOf(
                        "Thinking of you on $name! 🎉 Wishing you a wonderful and memorable day ahead.",
                        "Best wishes for $name today! ✨ Hope the day brings plenty of joy and smiles.",
                        "Celebrating $name! 🌟 Wishing you happiness and great moments today and always.",
                        "Sending warm thoughts for $name! 💐 Hope today is truly special."
                    )
                }
            }
        }
    }

    fun buildSmartSuggestions(
        events: List<Event>,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        limit: Int = 3
    ): List<SmartSuggestion> {
        data class Candidate(
            val daysUntil: Long,
            val priority: Int,
            val eventTitle: String,
            val suggestion: SmartSuggestion
        )

        val candidates = mutableListOf<Candidate>()

        for (event in events) {
            val nextDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
            val daysUntil = ChronoUnit.DAYS.between(today, nextDate)
            if (daysUntil < 0L) continue

            val eventLabel = event.displayTitle().trim().ifBlank { "this event" }

            if (daysUntil == 0L) {
                candidates.add(
                    Candidate(
                        daysUntil = daysUntil,
                        priority = 0,
                        eventTitle = eventLabel.lowercase(),
                        suggestion = SmartSuggestion(
                            eventId = event.id,
                            title = "Send wishes for $eventLabel",
                            message = "$eventLabel is happening today! Tap to send warm wishes.",
                            actionType = SuggestionAction.SEND_WISHES
                        )
                    )
                )
            }

            if (daysUntil in 0L..1L && !event.isFavorite) {
                val whenText = if (daysUntil == 0L) "today" else "tomorrow"
                candidates.add(
                    Candidate(
                        daysUntil = daysUntil,
                        priority = 1,
                        eventTitle = eventLabel.lowercase(),
                        suggestion = SmartSuggestion(
                            eventId = event.id,
                            title = "Pin $eventLabel countdown",
                            message = "Happening $whenText — mark as Favorite to keep the countdown front and center.",
                            actionType = SuggestionAction.ENABLE_COUNTDOWN
                        )
                    )
                )
            }

            if (daysUntil in 0L..3L && event.reminderType == ReminderType.DEFAULT) {
                val whenText = when (daysUntil) {
                    0L -> "today"
                    1L -> "tomorrow"
                    else -> "in $daysUntil days"
                }
                candidates.add(
                    Candidate(
                        daysUntil = daysUntil,
                        priority = 2,
                        eventTitle = eventLabel.lowercase(),
                        suggestion = SmartSuggestion(
                            eventId = event.id,
                            title = "Boost reminders for $eventLabel",
                            message = "Coming up $whenText — switch to Every 6h or Every 2h so you don't miss it.",
                            actionType = SuggestionAction.UPGRADE_REMINDER
                        )
                    )
                )
            }
        }

        return candidates
            .sortedWith(
                compareBy<Candidate> { it.daysUntil }
                    .thenBy { it.priority }
                    .thenBy { it.eventTitle }
            )
            .take(limit)
            .map { it.suggestion }
    }
}
