package com.eventstracker.data.local

import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Test

class EventEntityMappingTest {

    @Test
    fun parseOffsets_ignoresUnparsableAndNegativeParts() {
        assertEquals(listOf(1440, 0, 10080), EventEntity.parseOffsets("1440, 0,abc,,-5,10080"))
        assertEquals(emptyList<Int>(), EventEntity.parseOffsets(""))
    }

    @Test
    fun customOffsetsRoundTripThroughEntity() {
        val event = Event(
            id = 5,
            title = "Trip",
            category = EventCategory.OTHER,
            date = 1_000L,
            reminderType = ReminderType.CUSTOM,
            reminderOffsetsMinutes = listOf(10080, 1440, 0)
        )
        val entity = EventEntity.fromDomain(event)
        assertEquals("10080,1440,0", entity.reminderOffsets)
        assertEquals("CUSTOM", entity.reminderType)
        val back = entity.toDomain()
        assertEquals(ReminderType.CUSTOM, back.reminderType)
        assertEquals(listOf(10080, 1440, 0), back.reminderOffsetsMinutes)
    }

    @Test
    fun legacyEntityWithoutOffsetsMapsToEmptyList() {
        val entity = EventEntity(title = "Old", category = "OTHER", date = 1L)
        assertEquals(emptyList<Int>(), entity.toDomain().reminderOffsetsMinutes)
    }
}
