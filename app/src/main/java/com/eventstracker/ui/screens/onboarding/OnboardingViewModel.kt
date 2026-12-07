package com.eventstracker.ui.screens.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.calendar.CalendarImporter
import com.eventstracker.data.contacts.ContactsImporter
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.ui.permissions.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val userName: String = "",
    val theme: String = "System",
    val notificationGranted: Boolean = false,
    val contactsGranted: Boolean = false,
    val calendarGranted: Boolean = false,
    val exactAlarmGranted: Boolean = true,
    val isImporting: Boolean = false,
    val isImportingContacts: Boolean = false,
    val isImportingCalendar: Boolean = false,
    val contactsImportSummary: String? = null,
    val calendarImportSummary: String? = null,
    val isCompleting: Boolean = false
)

/**
 * Manages onboarding personalization, runtime permission states, quick imports, and completion.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val contactsImporter: ContactsImporter,
    private val calendarImporter: CalendarImporter,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private var hasEditedUserName = false

    private val _uiState = MutableStateFlow(
        OnboardingUiState(
            notificationGranted = PermissionHelper.hasNotificationPermission(context),
            contactsGranted = PermissionHelper.hasContactsPermission(context),
            calendarGranted = PermissionHelper.hasCalendarPermission(context),
            exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
        )
    )
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsDataStore.theme.collect { persistedTheme ->
                _uiState.update { it.copy(theme = persistedTheme) }
            }
        }
        viewModelScope.launch {
            val savedName = settingsDataStore.userName.first()
            if (!hasEditedUserName && savedName.isNotBlank()) {
                _uiState.update { state ->
                    if (state.userName.isEmpty()) state.copy(userName = savedName) else state
                }
            }
        }
    }

    fun updateUserName(name: String) {
        hasEditedUserName = true
        _uiState.update { it.copy(userName = name) }
    }

    fun updateTheme(theme: String) {
        _uiState.update { it.copy(theme = theme) }
        viewModelScope.launch {
            settingsDataStore.setTheme(theme)
        }
    }

    fun refreshPermissions() {
        _uiState.update {
            it.copy(
                notificationGranted = PermissionHelper.hasNotificationPermission(context),
                contactsGranted = PermissionHelper.hasContactsPermission(context),
                calendarGranted = PermissionHelper.hasCalendarPermission(context),
                exactAlarmGranted = PermissionHelper.canScheduleExactAlarms(context)
            )
        }
    }

    fun importContacts() {
        if (_uiState.value.isImportingContacts) return
        refreshPermissions()
        if (!PermissionHelper.hasContactsPermission(context)) {
            _uiState.update {
                it.copy(contactsImportSummary = "Contacts permission is required to import.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isImportingContacts = true,
                isImporting = true,
                contactsImportSummary = null
            )
        }

        viewModelScope.launch {
            val summary = contactsImporter.importBirthdays().fold(
                onSuccess = { events ->
                    if (events.isEmpty()) {
                        "No new birthdays or anniversaries found to import."
                    } else {
                        "Imported ${events.size} event${if (events.size == 1) "" else "s"} from contacts."
                    }
                },
                onFailure = { error ->
                    "Import failed: ${error.message ?: "Unable to read contacts"}"
                }
            )
            _uiState.update { state ->
                state.copy(
                    isImportingContacts = false,
                    isImporting = state.isImportingCalendar,
                    contactsImportSummary = summary
                )
            }
        }
    }

    fun importCalendarEvents() {
        if (_uiState.value.isImportingCalendar) return
        refreshPermissions()
        if (!PermissionHelper.hasCalendarPermission(context)) {
            _uiState.update {
                it.copy(calendarImportSummary = "Calendar permission is required to import.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isImportingCalendar = true,
                isImporting = true,
                calendarImportSummary = null
            )
        }

        viewModelScope.launch {
            val summary = runCatching {
                val savedCalendarIds = settingsDataStore.selectedCalendarIds.first()
                    .mapNotNull { it.toLongOrNull() }
                    .toSet()
                val candidates = calendarImporter.scanCalendarEvents(
                    selectedCalendarIds = savedCalendarIds
                ).getOrThrow()
                val newCandidates = candidates.filter { !it.alreadyImported }
                when {
                    candidates.isEmpty() -> "No upcoming calendar events found in the next year."
                    newCandidates.isEmpty() -> "All ${candidates.size} calendar events are already imported."
                    else -> {
                        val imported = calendarImporter.importSelected(newCandidates).getOrThrow()
                        if (imported.isEmpty()) {
                            "All matching calendar events are already imported."
                        } else {
                            "Imported ${imported.size} event${if (imported.size == 1) "" else "s"} from calendar."
                        }
                    }
                }
            }.getOrElse { error ->
                "Import failed: ${error.message ?: "Unable to read calendar"}"
            }

            _uiState.update { state ->
                state.copy(
                    isImportingCalendar = false,
                    isImporting = state.isImportingContacts,
                    calendarImportSummary = summary
                )
            }
        }
    }

    private var completionStarted = false

    fun completeOnboarding(onCompleted: () -> Unit = {}) {
        if (completionStarted || _uiState.value.isCompleting) return
        completionStarted = true
        _uiState.update { it.copy(isCompleting = true) }
        viewModelScope.launch {
            try {
                val trimmedName = _uiState.value.userName.trim()
                if (trimmedName.isNotEmpty()) {
                    settingsDataStore.setUserName(trimmedName)
                }
                settingsDataStore.setHasCompletedOnboarding(true)
            } catch (e: Exception) {
                completionStarted = false
                _uiState.update { it.copy(isCompleting = false) }
                return@launch
            }
            // Keep isCompleting true so the UI stays locked; onCompleted fires exactly once.
            onCompleted()
        }
    }
}
