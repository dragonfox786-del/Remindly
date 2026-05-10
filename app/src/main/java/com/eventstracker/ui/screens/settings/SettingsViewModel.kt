package com.eventstracker.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.ui.permissions.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val defaultReminderHours: Int = 24,
    val notificationsEnabled: Boolean = true,
    val theme: String = "System",
    val isLoading: Boolean = true,
    val contactsPermissionGranted: Boolean = false,
    val calendarPermissionGranted: Boolean = false,
    val showClearConfirmDialog: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                settingsDataStore.theme,
                settingsDataStore.notificationsEnabled,
                settingsDataStore.defaultReminderHours
            ) { theme, notificationsEnabled, defaultReminderHours ->
                SettingsUiState(
                    theme = theme,
                    notificationsEnabled = notificationsEnabled,
                    defaultReminderHours = defaultReminderHours,
                    isLoading = false,
                    contactsPermissionGranted = PermissionHelper.hasContactsPermission(context),
                    calendarPermissionGranted = PermissionHelper.hasCalendarPermission(context)
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun updateDefaultReminder(hours: Int) {
        viewModelScope.launch {
            settingsDataStore.setDefaultReminderHours(hours)
        }
    }

    fun toggleNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setNotificationsEnabled(enabled)
        }
    }

    fun updateTheme(theme: String) {
        viewModelScope.launch {
            settingsDataStore.setTheme(theme)
        }
    }

    fun setContactsPermissionGranted(granted: Boolean) {
        _uiState.value = _uiState.value.copy(contactsPermissionGranted = granted)
    }

    fun setCalendarPermissionGranted(granted: Boolean) {
        _uiState.value = _uiState.value.copy(calendarPermissionGranted = granted)
    }

    fun showClearConfirmDialog() {
        _uiState.value = _uiState.value.copy(showClearConfirmDialog = true)
    }

    fun dismissClearConfirmDialog() {
        _uiState.value = _uiState.value.copy(showClearConfirmDialog = false)
    }

    fun clearAllEvents() {
        viewModelScope.launch {
            eventRepository.deleteAllEvents()
            _uiState.value = _uiState.value.copy(showClearConfirmDialog = false)
        }
    }
}
