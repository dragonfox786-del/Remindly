package com.eventstracker.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RemindlyDatabase {
        return Room.databaseBuilder(
            context,
            RemindlyDatabase::class.java,
            RemindlyDatabase.DATABASE_NAME
        )
            .addMigrations(MIGRATION_1_2)
            .build()
    }

    @Provides
    @Singleton
    fun provideEventDao(database: RemindlyDatabase): EventDao {
        return database.eventDao()
    }
}