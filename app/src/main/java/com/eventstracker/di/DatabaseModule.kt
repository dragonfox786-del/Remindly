package com.eventstracker.di

import android.content.Context
import androidx.room.Room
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

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): RemindlyDatabase {
        return Room.databaseBuilder(
            context,
            RemindlyDatabase::class.java,
            RemindlyDatabase.DATABASE_NAME
        ).build()
    }

    @Provides
    @Singleton
    fun provideEventDao(database: RemindlyDatabase): EventDao {
        return database.eventDao()
    }
}