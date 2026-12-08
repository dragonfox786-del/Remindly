package com.eventstracker.di

import android.database.Cursor
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.eventstracker.data.local.RemindlyDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        RemindlyDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migration5To6PreservesExistingEventsAndAddsNullableCalendarSourceIds() {
        val databaseName = "migration-5-6-test"
        helper.createDatabase(databaseName, 5).apply {
            execSQL(
                """
                INSERT INTO events (
                    id, title, category, date, notes, isFavorite, reminderType, icon, color,
                    source, createdAt, repeatRule, customCategoryName, contactPhone, birthYear
                ) VALUES (
                    41, 'Maya', 'BIRTHDAY', 1744104600000, '', 1, 'DEFAULT', '', '',
                    'manual', 1740000000000, 'YEARLY', '', '', 1995
                )
                """.trimIndent()
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            databaseName,
            6,
            true,
            DatabaseModule.MIGRATION_5_6
        )
        migrated.query(
            "SELECT id, title, sourceCalendarId, sourceCalendarEventId, birthYear FROM events WHERE id = 41"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(41L, cursor.getLong(0))
            assertEquals("Maya", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertTrue(cursor.isNull(3))
            assertEquals(1995, cursor.getInt(4))
            assertFalse(cursor.moveToNext())
        }

        migrated.query("PRAGMA index_list('events')").use { cursor ->
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(cursor.getColumnIndexOrThrow("name")) ==
                    "index_events_sourceCalendarId_sourceCalendarEventId"
                ) {
                    found = cursor.getInt(cursor.getColumnIndexOrThrow("unique")) == 1
                }
            }
            assertTrue("Calendar source IDs must have a unique composite index", found)
        }
        migrated.close()
    }
}
