package com.eventstracker.data.local

import androidx.room.TypeConverter
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule

class EventConverters {

    @TypeConverter
    fun fromEventCategory(category: EventCategory): String = category.name

    @TypeConverter
    fun toEventCategory(value: String): EventCategory = EventCategory.fromString(value)

    @TypeConverter
    fun fromReminderType(reminderType: ReminderType): String = reminderType.name

    @TypeConverter
    fun toReminderType(value: String): ReminderType = ReminderType.fromString(value)

    @TypeConverter
    fun fromRepeatRule(repeatRule: RepeatRule): String = repeatRule.name

    @TypeConverter
    fun toRepeatRule(value: String): RepeatRule = RepeatRule.fromString(value)
}
