package com.eventstracker.domain.util

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.ReminderType

/**
 * UI-level reminder choice: a set of "minutes before" offsets, or an hourly "nudge" interval type
 * (which overrides the offsets). Pure mapping to/from the stored [ReminderType] + offsets.
 */
data class ReminderSelection(
    val offsetsMinutes: List<Int> = listOf(1440),
    /** NONE or one of the interval types (TWO_HOURS..TWELVE_HOURS). */
    val nudge: ReminderType = ReminderType.NONE
) {
    /** The ReminderType to persist. */
    fun toReminderType(): ReminderType = when {
        nudge.isInterval -> nudge
        offsetsMinutes.isEmpty() -> ReminderType.NONE
        else -> ReminderType.CUSTOM
    }

    /** The offsets to persist (empty unless CUSTOM). */
    fun toStoredOffsets(): List<Int> =
        if (toReminderType() == ReminderType.CUSTOM) offsetsMinutes.distinct().sortedDescending() else emptyList()

    companion object {
        const val MAX_OFFSETS = 6

        fun fromEvent(event: Event): ReminderSelection = from(event.reminderType, event.reminderOffsetsMinutes)

        fun from(type: ReminderType, storedOffsets: List<Int>): ReminderSelection = when {
            type.isInterval -> ReminderSelection(offsetsMinutes = listOf(1440), nudge = type)
            type == ReminderType.CUSTOM -> ReminderSelection(storedOffsets.distinct().sortedDescending(), ReminderType.NONE)
            type == ReminderType.NONE -> ReminderSelection(emptyList(), ReminderType.NONE)
            else -> ReminderSelection(
                type.offsetsMillis.map { (it / 60_000L).toInt() }.distinct().sortedDescending(),
                ReminderType.NONE
            )
        }
    }
}
