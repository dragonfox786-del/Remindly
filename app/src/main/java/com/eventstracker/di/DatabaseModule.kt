package com.eventstracker.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.eventstracker.data.local.CustomCategoryDao
import com.eventstracker.data.local.EventDao
import com.eventstracker.data.local.RemindlyDatabase
import com.eventstracker.data.local.ReminderLogDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.ZoneId
import com.eventstracker.domain.util.LegacyEventDateMigration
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

    /**
     * Event dates changed meaning from absolute instants to FLOATING local date-times (the wall clock
     * encoded as epoch millis at UTC). The old schema did not store the original timezone, so this
     * one-time migration uses the device timezone available at upgrade time as a best-effort assumption.
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val zone = ZoneId.systemDefault()
            val updates = mutableListOf<Pair<Long, Long>>()
            db.query("SELECT id, date FROM events").use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val date = cursor.getLong(1)
                    val floating = LegacyEventDateMigration.toFloatingMillis(date, zone)
                    updates.add(id to floating)
                }
            }
            updates.forEach { (id, floating) ->
                db.execSQL("UPDATE events SET date = ? WHERE id = ?", arrayOf<Any>(floating, id))
            }
        }
    }

    /** Adds the optional known birth year (used for "Turns N"). */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN birthYear INTEGER")
        }
    }

    /** Stable device-calendar identifiers; null for manual, contact and legacy events. */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN sourceCalendarId INTEGER")
            db.execSQL("ALTER TABLE events ADD COLUMN sourceCalendarEventId INTEGER")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_events_sourceCalendarId_sourceCalendarEventId " +
                    "ON events (sourceCalendarId, sourceCalendarEventId)"
            )
        }
    }

    /** Multiple reminders per event (CUSTOM offsets) and the reminder log behind the missed-reminders inbox. */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE events ADD COLUMN reminderOffsets TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `reminder_log` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`eventId` INTEGER NOT NULL, " +
                    "`occurrenceMillis` INTEGER NOT NULL, " +
                    "`firedAt` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL)"
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_log_eventId_occurrenceMillis` " +
                    "ON `reminder_log` (`eventId`, `occurrenceMillis`)"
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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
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

    @Provides
    @Singleton
    fun provideReminderLogDao(database: RemindlyDatabase): ReminderLogDao {
        return database.reminderLogDao()
    }
}
