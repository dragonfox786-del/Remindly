package com.eventstracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [EventEntity::class, CustomCategoryEntity::class],
    version = 3,
    exportSchema = true
)
@TypeConverters(EventConverters::class)
abstract class RemindlyDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun customCategoryDao(): CustomCategoryDao

    companion object {
        const val DATABASE_NAME = "remindly_db"
    }
}