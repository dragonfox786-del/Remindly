package com.eventstracker.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsDataStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val dataStore = context.dataStore

    companion object {
        val THEME = stringPreferencesKey("theme")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DEFAULT_REMINDER_HOURS = intPreferencesKey("default_reminder_hours")
    }

    val theme: Flow<String> = dataStore.data.map { it[THEME] ?: "System" }
    val notificationsEnabled: Flow<Boolean> = dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }
    val defaultReminderHours: Flow<Int> = dataStore.data.map { it[DEFAULT_REMINDER_HOURS] ?: 24 }

    suspend fun setTheme(theme: String) { dataStore.edit { it[THEME] = theme } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setDefaultReminderHours(hours: Int) { dataStore.edit { it[DEFAULT_REMINDER_HOURS] = hours } }
}
