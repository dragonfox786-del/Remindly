package com.eventstracker.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.eventstracker.data.local.CustomCategoryDao
import com.eventstracker.data.local.EventDao
import com.eventstracker.data.local.RemindlyDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_date` ON `events` (`date`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_isFavorite` ON `events` (`isFavorite`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_events_title_date` ON `events` (`title`, `date`)")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN repeatRule TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("UPDATE events SET repeatRule = 'YEARLY' WHERE category IN ('BIRTHDAY', 'ANNIVERSARY')")
            db.execSQL("ALTER TABLE events ADD COLUMN customCategoryName TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE events ADD COLUMN contactPhone TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS custom_categories (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "name TEXT NOT NULL, " +
                    "icon TEXT NOT NULL, " +
                    "colorHex TEXT NOT NULL)"
            )
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RemindlyDatabase {
        return Room.databaseBuilder(
            context,
            RemindlyDatabase::class.java,
            RemindlyDatabase.DATABASE_NAME
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
    }

    @Provides
    @Singleton
    fun provideEventDao(database: RemindlyDatabase): EventDao {
        return database.eventDao()
    }

    @Provides
    @Singleton
    fun provideCustomCategoryDao(database: RemindlyDatabase): CustomCategoryDao {
        return database.customCategoryDao()
    }
}