package com.eventstracker.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.backup.BackupManager
import com.eventstracker.data.calendar.CalendarImporter
import com.eventstracker.data.contacts.ContactsImporter
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.CustomCategory
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class SettingsUiState(
    val defaultReminderHours: Int = 24,
    val notificationsEnabled: Boolean = true,
    val theme: String = "System",
    val dynamicColor: Boolean = false,
    val isLoading: Boolean = true,
    val contactsPermissionGranted: Boolean = false,
    val notificationPermissionGranted: Boolean = false,
    val exactAlarmGranted: Boolean = false,
    val showClearConfirmDialog: Boolean = false,
    val isImportingContacts: Boolean = false,
    val showImportDialog: Boolean = false,
    val importFileLoaded: Boolean = false,
    val userName: String = "",
    val countdownNotificationsEnabled: Boolean = true,
    val autoBackupEnabled: Boolean = false,
    val autoBackupPromptDismissed: Boolean = true,
    val eventCount: Int = 0,
    val lastBackupTimestamp: Long = 0L,
    val widgetShowFavoritesFirst: Boolean = true,
    val widgetFavoritesOnly: Boolean = false,
    val calendarMondayFirst: Boolean = true,
    val calendarPermissionGranted: Boolean = false,
    val customCategories: List<CustomCategory> = emptyList()
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val backupManager: BackupManager,
    private val contactsImporter: ContactsImporter,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    private val calendarImporter: CalendarImporter
) : ViewModel() {

    private data class DisplayPrefs(
        val userName: String,
        val theme: String,
        val dynamicColor: Boolean,
        val widgetShowFavoritesFirst: Boolean,
        val calendarMondayFirst: Boolean,
        val widgetFavoritesOnly: Boolean
    )

    private data class TransientSettingsState(
        val contactsPermissionGranted: Boolean,
        val calendarPermissionGranted: Boolean,
        val notificationPermissionGranted: Boolean,
        val exactAlarmGranted: Boolean,
        val showClearConfirmDialog: Boolean = false,
        val isImportingContacts: Boolean = false,
        val showImportDialog: Boolean = false,
        val importFileLoaded: Boolean = false
    )

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** One-shot snackbar messages; queued so concurrent results never cancel each other. */
    val messages = _messages.receiveAsFlow()

    // Loaded backup JSON is kept here (survives rotation) but out of the UI state/saved state.
    private var pendingImportJson: String? = null

    private val _transientState = MutableStateFlow(
        TransientSettingsState(
            contactsPermissionGranted = PermissionHelper.hasContactsPermission(context),
            calendarPermissionGranted = PermissionHelper.hasCalendarPermission(context),
            notificationPermissionGranted = PermissionHelper.hasNotificationPermission(context),
            exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
        )
    )

    private val notificationPrefsFlow = combine(
        settingsDataStore.notificationsEnabled,
        settingsDataStore.countdownNotificationsEnabled,
        settingsDataStore.defaultReminderHours
    ) { notificationsEnabled, countdownNotificationsEnabled, defaultReminderHours ->
        Triple(notificationsEnabled, countdownNotificationsEnabled, defaultReminderHours)
    }

    private val displayPrefsFlow = combine(
        settingsDataStore.userName,
        settingsDataStore.theme,
        settingsDataStore.widgetShowFavoritesFirst,
        settingsDataStore.calendarMondayFirst,
        combine(settingsDataStore.widgetFavoritesOnly, settingsDataStore.dynamicColor) { favoritesOnly, dynamic ->
            favoritesOnly to dynamic
        }
    ) { userName, theme, widgetShowFavoritesFirst, calendarMondayFirst, widgetAndDynamic ->
        val (widgetFavoritesOnly, dynamicColor) = widgetAndDynamic
        DisplayPrefs(
            userName = userName,
            theme = theme,
            dynamicColor = dynamicColor,
            widgetShowFavoritesFirst = widgetShowFavoritesFirst,
            calendarMondayFirst = calendarMondayFirst,
            widgetFavoritesOnly = widgetFavoritesOnly
        )
    }

    private data class BackupPrefs(
        val autoBackupEnabled: Boolean,
        val lastBackupTimestamp: Long,
        val promptDismissed: Boolean,
        val eventCount: Int
    )

    private val backupPrefsFlow = combine(
        settingsDataStore.autoBackupEnabled,
        settingsDataStore.lastBackupTimestamp,
        settingsDataStore.autoBackupPromptDismissed,
        eventRepository.getAllEvents()
    ) { autoBackupEnabled, lastBackupTimestamp, promptDismissed, events ->
        BackupPrefs(autoBackupEnabled, lastBackupTimestamp, promptDismissed, events.size)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        notificationPrefsFlow,
        displayPrefsFlow,
        backupPrefsFlow,
        eventRepository.getCustomCategories(),
        _transientState
    ) { notificationPrefs, displayPrefs, backupPrefs, customCategories, transient ->
        SettingsUiState(
            defaultReminderHours = notificationPrefs.third,
            notificationsEnabled = notificationPrefs.first,
            theme = displayPrefs.theme,
            dynamicColor = displayPrefs.dynamicColor,
            isLoading = false,
            contactsPermissionGranted = transient.contactsPermissionGranted,
            notificationPermissionGranted = transient.notificationPermissionGranted,
            exactAlarmGranted = transient.exactAlarmGranted,
            showClearConfirmDialog = transient.showClearConfirmDialog,
            isImportingContacts = transient.isImportingContacts,
            showImportDialog = transient.showImportDialog,
            importFileLoaded = transient.importFileLoaded,
            userName = displayPrefs.userName,
            countdownNotificationsEnabled = notificationPrefs.second,
            autoBackupEnabled = backupPrefs.autoBackupEnabled,
            autoBackupPromptDismissed = backupPrefs.promptDismissed,
            eventCount = backupPrefs.eventCount,
            lastBackupTimestamp = backupPrefs.lastBackupTimestamp,
            widgetShowFavoritesFirst = displayPrefs.widgetShowFavoritesFirst,
            widgetFavoritesOnly = displayPrefs.widgetFavoritesOnly,
            calendarMondayFirst = displayPrefs.calendarMondayFirst,
            calendarPermissionGranted = transient.calendarPermissionGranted,
            customCategories = customCategories
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        val wasExactGranted = _transientState.value.exactAlarmGranted
        val nowExactGranted = PermissionHelper.canScheduleExactAlarms(context)
        if (!wasExactGranted && nowExactGranted) {
            // Stopgap: reschedule here so existing reminders become exact.
            viewModelScope.launch {
                reminderScheduler.rescheduleAllEvents()
            }
        }
        _transientState.update {
            it.copy(
                contactsPermissionGranted = PermissionHelper.hasContactsPermission(context),
                calendarPermissionGranted = PermissionHelper.hasCalendarPermission(context),
                notificationPermissionGranted = PermissionHelper.hasNotificationPermission(context),
                exactAlarmGranted = nowExactGranted
            )
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch {
            settingsDataStore.setUserName(name.trim())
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
            countdownNotificationManager.refreshCountdowns()
        }
    }

    fun toggleCountdownNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setCountdownNotificationsEnabled(enabled)
            countdownNotificationManager.refreshCountdowns()
        }
    }

    fun updateTheme(theme: String) {
        viewModelScope.launch {
            settingsDataStore.setTheme(theme)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setDynamicColor(enabled)
        }
    }

    fun toggleAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoBackupEnabled(enabled)
        }
    }

    fun dismissAutoBackupPrompt() {
        viewModelScope.launch {
            settingsDataStore.setAutoBackupPromptDismissed(true)
        }
    }

    fun enableAutoBackupFromPrompt() {
        viewModelScope.launch {
            settingsDataStore.setAutoBackupEnabled(true)
            settingsDataStore.setAutoBackupPromptDismissed(true)
        }
    }

    fun toggleWidgetFavoritesFirst(favoritesFirst: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setWidgetShowFavoritesFirst(favoritesFirst)
            EventWidget.updateAllWidgets(context)
        }
    }

    fun toggleWidgetFavoritesOnly(favoritesOnly: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setWidgetFavoritesOnly(favoritesOnly)
            EventWidget.updateAllWidgets(context)
        }
    }

    fun toggleCalendarMondayFirst(mondayFirst: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setCalendarMondayFirst(mondayFirst)
        }
    }

    fun addCustomCategory(name: String, icon: String, colorHex: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        val resolvedIcon = icon.trim().ifBlank { EventCategory.OTHER.emoji }
        val resolvedColor = colorHex.trim()
        viewModelScope.launch {
            eventRepository.insertCustomCategory(
                CustomCategory(
                    name = trimmedName,
                    icon = resolvedIcon,
                    colorHex = resolvedColor
                )
            )
        }
    }

    fun deleteCustomCategory(id: Long) {
        viewModelScope.launch {
            eventRepository.deleteCustomCategory(id)
        }
    }

    fun setContactsPermissionGranted(granted: Boolean) {
        _transientState.update { it.copy(contactsPermissionGranted = granted) }
    }

    fun setCalendarPermissionGranted(granted: Boolean) {
        _transientState.update { it.copy(calendarPermissionGranted = granted) }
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
            countdownNotificationManager.refreshCountdowns()
            EventWidget.updateAllWidgets(context)
            _transientState.update { it.copy(showClearConfirmDialog = false) }
        }
    }

    fun exportEventsToFile() {
        viewModelScope.launch {
            val result = backupManager.exportEventsToFile()
            result.fold(
                onSuccess = { pathMessage -> _messages.send(pathMessage) },
                onFailure = { error -> _messages.send("Export failed: ${error.message}") }
            )
        }
    }

    fun showImportDialog() {
        _transientState.update { it.copy(showImportDialog = true) }
    }

    fun dismissImportDialog() {
        pendingImportJson = null
        _transientState.update { it.copy(showImportDialog = false, importFileLoaded = false) }
    }

    fun loadImportFile(uri: Uri) {
        viewModelScope.launch {
            val content = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                        ?: error("Could not open file")
                }
            }
            content.fold(
                onSuccess = { text ->
                    pendingImportJson = text
                    _transientState.update { it.copy(importFileLoaded = text.isNotBlank()) }
                    if (text.isBlank()) _messages.send("Selected file is empty")
                },
                onFailure = { error ->
                    pendingImportJson = null
                    _transientState.update { it.copy(importFileLoaded = false) }
                    _messages.send("Could not read file: ${error.message ?: "unknown error"}")
                }
            )
        }
    }

    fun importLoadedFile(restoreSettings: Boolean = false) {
        val json = pendingImportJson?.takeIf { it.isNotBlank() } ?: return
        dismissImportDialog()
        viewModelScope.launch {
            val result = backupManager.importEventsFromJsonDetailed(json, restoreSettings)
            result.fold(
                onSuccess = { summary ->
                    countdownNotificationManager.refreshCountdowns()
                    val summaryText = buildString {
                        append("Imported ${summary.imported} events")
                        if (summary.duplicates > 0) append(" • ${summary.duplicates} duplicates")
                        if (summary.skipped > 0) append(" • ${summary.skipped} invalid entries skipped")
                        summary.warning?.let { append(" • $it") }
                    }
                    _messages.send(summaryText)
                },
                onFailure = { error -> _messages.send("Import failed: ${error.message}") }
            )
        }
    }

    fun importFromContacts() {
        _transientState.update { it.copy(isImportingContacts = true) }
        viewModelScope.launch {
            val result = contactsImporter.importBirthdays()
            result.fold(
                onSuccess = { events ->
                    _transientState.update { it.copy(isImportingContacts = false) }
                    _messages.send("Imported ${events.size} birthdays")
                },
                onFailure = { error ->
                    _transientState.update { it.copy(isImportingContacts = false) }
                    _messages.send("Import failed: ${error.message}")
                }
            )
        }
    }
}
