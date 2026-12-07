package com.eventstracker.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.backup.BackupManager
import com.eventstracker.data.contacts.ContactsImporter
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val defaultReminderHours: Int = 24,
    val notificationsEnabled: Boolean = true,
    val theme: String = "System",
    val isLoading: Boolean = true,
    val contactsPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val exactAlarmGranted: Boolean = false,
    val showClearConfirmDialog: Boolean = false,
    val isImportingContacts: Boolean = false,
    val importContactsResult: String? = null,
    val exportResult: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val backupManager: BackupManager,
    private val contactsImporter: ContactsImporter,
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    private data class TransientSettingsState(
        val contactsPermissionGranted: Boolean,
        val notificationPermissionGranted: Boolean,
        val exactAlarmGranted: Boolean,
        val showClearConfirmDialog: Boolean = false,
        val isImportingContacts: Boolean = false,
        val importContactsResult: String? = null,
        val exportResult: String? = null
    )

    private val _transientState = MutableStateFlow(
        TransientSettingsState(
            contactsPermissionGranted = PermissionHelper.hasContactsPermission(context),
            notificationPermissionGranted = PermissionHelper.hasNotificationPermission(context),
            exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
        )
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsDataStore.theme,
        settingsDataStore.notificationsEnabled,
        settingsDataStore.defaultReminderHours,
        _transientState
    ) { theme, notificationsEnabled, defaultReminderHours, transient ->
        SettingsUiState(
            theme = theme,
            notificationsEnabled = notificationsEnabled,
            defaultReminderHours = defaultReminderHours,
            isLoading = false,
            contactsPermissionGranted = transient.contactsPermissionGranted,
            notificationPermissionGranted = transient.notificationPermissionGranted,
            exactAlarmGranted = transient.exactAlarmGranted,
            showClearConfirmDialog = transient.showClearConfirmDialog,
            isImportingContacts = transient.isImportingContacts,
            importContactsResult = transient.importContactsResult,
            exportResult = transient.exportResult
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        _transientState.update {
            it.copy(
                contactsPermissionGranted = PermissionHelper.hasContactsPermission(context),
                notificationPermissionGranted = PermissionHelper.hasNotificationPermission(context),
                exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
            )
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
            val events = eventRepository.getAllEventsOnce()
            if (enabled) {
                reminderScheduler.rescheduleAll(events)
            } else {
                reminderScheduler.cancelAll(events)
            }
        }
    }

    fun updateTheme(theme: String) {
        viewModelScope.launch {
            settingsDataStore.setTheme(theme)
        }
    }

    fun setContactsPermissionGranted(granted: Boolean) {
        _transientState.update { it.copy(contactsPermissionGranted = granted) }
    }

    fun showClearConfirmDialog() {
        _transientState.update { it.copy(showClearConfirmDialog = true) }
    }

    fun dismissClearConfirmDialog() {
        _transientState.update { it.copy(showClearConfirmDialog = false) }
    }

    fun clearAllEvents() {
        viewModelScope.launch {
            val events = eventRepository.getAllEventsOnce()
            reminderScheduler.cancelAll(events)
            eventRepository.deleteAllEvents()
            EventWidget.updateAllWidgets(context)
            _transientState.update { it.copy(showClearConfirmDialog = false) }
        }
    }

    fun exportEventsToFile() {
        viewModelScope.launch {
            val result = backupManager.exportEventsToFile()
            result.fold(
                onSuccess = { pathMessage ->
                    _transientState.update { it.copy(exportResult = pathMessage) }
                },
                onFailure = { error ->
                    _transientState.update {
                        it.copy(exportResult = "Export failed: ${error.message}")
                    }
                }
            )
        }
    }

    fun importEvents(json: String) {
        viewModelScope.launch {
            val result = backupManager.importEventsFromJson(json)
            result.fold(
                onSuccess = { count ->
                    _transientState.update {
                        it.copy(exportResult = "Imported $count events")
                    }
                },
                onFailure = { error ->
                    _transientState.update {
                        it.copy(exportResult = "Import failed: ${error.message}")
                    }
                }
            )
        }
    }

    fun importFromContacts() {
        _transientState.update { it.copy(isImportingContacts = true) }
        viewModelScope.launch {
            val result = contactsImporter.importBirthdays()
            result.fold(
                onSuccess = { events ->
                    _transientState.update {
                        it.copy(
                            isImportingContacts = false,
                            importContactsResult = "Imported ${events.size} birthdays"
                        )
                    }
                },
                onFailure = { error ->
                    _transientState.update {
                        it.copy(
                            isImportingContacts = false,
                            importContactsResult = "Import failed: ${error.message}"
                        )
                    }
                }
            )
        }
    }

    fun clearImportContactsResult() {
        _transientState.update { it.copy(importContactsResult = null) }
    }

    fun clearExportResult() {
        _transientState.update { it.copy(exportResult = null) }
    }
}
