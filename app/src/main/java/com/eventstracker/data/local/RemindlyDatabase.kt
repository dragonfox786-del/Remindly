package com.eventstracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [EventEntity::class, CustomCategoryEntity::class, ReminderLogEntity::class],
    version = 7,
    exportSchema = true
)
@TypeConverters(EventConverters::class)
abstract class RemindlyDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun customCategoryDao(): CustomCategoryDao
    abstract fun reminderLogDao(): ReminderLogDao

    companion object {
        const val DATABASE_NAME = "remindly_db"
    }
}