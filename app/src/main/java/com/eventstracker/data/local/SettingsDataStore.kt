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
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DEFAULT_REMINDER_HOURS = intPreferencesKey("default_reminder_hours")
        val USER_NAME = stringPreferencesKey("user_name")
        val HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("has_completed_onboarding")
        val COUNTDOWN_NOTIFICATIONS_ENABLED = booleanPreferencesKey("countdown_notifications_enabled")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val LAST_BACKUP_TIMESTAMP = longPreferencesKey("last_backup_timestamp")
        val WIDGET_SHOW_FAVORITES_FIRST = booleanPreferencesKey("widget_show_favorites_first")
        val WIDGET_FAVORITES_ONLY = booleanPreferencesKey("widget_favorites_only")
        val CALENDAR_MONDAY_FIRST = booleanPreferencesKey("calendar_monday_first")
        val SELECTED_CALENDAR_IDS = stringSetPreferencesKey("selected_calendar_ids")
        val HOME_TIME_FILTER = stringPreferencesKey("home_time_filter")
        val AUTO_BACKUP_PROMPT_DISMISSED = booleanPreferencesKey("auto_backup_prompt_dismissed")
    }

    val theme: Flow<String> = dataStore.data.map { it[THEME] ?: "System" }
    val dynamicColor: Flow<Boolean> = dataStore.data.map { it[DYNAMIC_COLOR] ?: false }
    val notificationsEnabled: Flow<Boolean> = dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }
    val defaultReminderHours: Flow<Int> = dataStore.data.map { it[DEFAULT_REMINDER_HOURS] ?: 24 }
    val userName: Flow<String> = dataStore.data.map { it[USER_NAME] ?: "" }
    val hasCompletedOnboarding: Flow<Boolean> = dataStore.data.map { it[HAS_COMPLETED_ONBOARDING] ?: false }
    val countdownNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[COUNTDOWN_NOTIFICATIONS_ENABLED] ?: true }
    val autoBackupEnabled: Flow<Boolean> = dataStore.data.map { it[AUTO_BACKUP_ENABLED] ?: false }
    val lastBackupTimestamp: Flow<Long> = dataStore.data.map { it[LAST_BACKUP_TIMESTAMP] ?: 0L }
    val widgetShowFavoritesFirst: Flow<Boolean> = dataStore.data.map { it[WIDGET_SHOW_FAVORITES_FIRST] ?: true }
    /** Event list, Stack and automatic Countdown widgets show only favourite events. */
    val widgetFavoritesOnly: Flow<Boolean> = dataStore.data.map { it[WIDGET_FAVORITES_ONLY] ?: false }
    val calendarMondayFirst: Flow<Boolean> = dataStore.data.map { it[CALENDAR_MONDAY_FIRST] ?: true }
    val selectedCalendarIds: Flow<Set<String>> = dataStore.data.map { it[SELECTED_CALENDAR_IDS] ?: emptySet() }
    /** Name of the last Home TimeFilter the user picked; null = never picked (use the default). */
    val homeTimeFilter: Flow<String?> = dataStore.data.map { it[HOME_TIME_FILTER] }
    val autoBackupPromptDismissed: Flow<Boolean> = dataStore.data.map { it[AUTO_BACKUP_PROMPT_DISMISSED] ?: false }

    suspend fun setTheme(theme: String) { dataStore.edit { it[THEME] = theme } }
    suspend fun setDynamicColor(enabled: Boolean) { dataStore.edit { it[DYNAMIC_COLOR] = enabled } }
    suspend fun setNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setDefaultReminderHours(hours: Int) { dataStore.edit { it[DEFAULT_REMINDER_HOURS] = hours } }
    suspend fun setUserName(name: String) { dataStore.edit { it[USER_NAME] = name } }
    suspend fun setHasCompletedOnboarding(completed: Boolean) { dataStore.edit { it[HAS_COMPLETED_ONBOARDING] = completed } }
    suspend fun setCountdownNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[COUNTDOWN_NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setAutoBackupEnabled(enabled: Boolean) { dataStore.edit { it[AUTO_BACKUP_ENABLED] = enabled } }
    suspend fun setLastBackupTimestamp(timestamp: Long) { dataStore.edit { it[LAST_BACKUP_TIMESTAMP] = timestamp } }
    suspend fun setWidgetShowFavoritesFirst(favoritesFirst: Boolean) { dataStore.edit { it[WIDGET_SHOW_FAVORITES_FIRST] = favoritesFirst } }
    suspend fun setWidgetFavoritesOnly(favoritesOnly: Boolean) { dataStore.edit { it[WIDGET_FAVORITES_ONLY] = favoritesOnly } }
    suspend fun setCalendarMondayFirst(mondayFirst: Boolean) { dataStore.edit { it[CALENDAR_MONDAY_FIRST] = mondayFirst } }
    suspend fun setSelectedCalendarIds(ids: Set<String>) { dataStore.edit { it[SELECTED_CALENDAR_IDS] = ids } }
    suspend fun setHomeTimeFilter(filter: String) { dataStore.edit { it[HOME_TIME_FILTER] = filter } }
    suspend fun setAutoBackupPromptDismissed(dismissed: Boolean) { dataStore.edit { it[AUTO_BACKUP_PROMPT_DISMISSED] = dismissed } }
}
