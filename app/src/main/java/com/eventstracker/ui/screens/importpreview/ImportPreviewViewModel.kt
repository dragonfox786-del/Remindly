package com.eventstracker.ui.screens.importpreview

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.calendar.CalendarEventCandidate
import com.eventstracker.data.calendar.CalendarImporter
import com.eventstracker.data.calendar.DeviceCalendar
import com.eventstracker.data.contacts.ContactCandidate
import com.eventstracker.data.contacts.ContactsImporter
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.ui.permissions.PermissionHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ImportSource {
    CONTACTS,
    CALENDAR;

    companion object {
        fun fromRouteArg(source: String): ImportSource =
            if (source.trim().equals("calendar", ignoreCase = true)) CALENDAR else CONTACTS
    }
}

fun contactCandidateKey(candidate: ContactCandidate): String =
    "${candidate.contactId}:${candidate.category.name}:${candidate.eventDateMillis}"

data class ImportPreviewUiState(
    val source: ImportSource = ImportSource.CONTACTS,
    val hasPermission: Boolean = false,
    val isLoading: Boolean = true,
    val isScanning: Boolean = false,
    val isImporting: Boolean = false,
    val searchQuery: String = "",
    val contactCandidates: List<ContactCandidate> = emptyList(),
    val selectedContactKeys: Set<String> = emptySet(),
    val availableCalendars: List<DeviceCalendar> = emptyList(),
    val selectedCalendarIds: Set<Long> = emptySet(),
    val calendarCandidates: List<CalendarEventCandidate> = emptyList(),
    val selectedCalendarEventIds: Set<Long> = emptySet(),
    val celebrationsOnly: Boolean = true,
    val showOnlyNew: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val importCompleted: Boolean = false
) {
    /** Candidates in scope after the source-specific filters (celebrations only for calendar). */
    private val scopedCalendarCandidates: List<CalendarEventCandidate>
        get() = if (celebrationsOnly) calendarCandidates.filter { it.isCelebration } else calendarCandidates

    val filteredContactCandidates: List<ContactCandidate>
        get() {
            val query = searchQuery.trim()
            return contactCandidates.filter { candidate ->
                (!showOnlyNew || !candidate.alreadyImported) &&
                    (query.isEmpty() ||
                        candidate.name.contains(query, ignoreCase = true) ||
                        candidate.category.displayName.contains(query, ignoreCase = true) ||
                        candidate.phoneNumber.contains(query, ignoreCase = true))
            }
        }

    val filteredCalendarCandidates: List<CalendarEventCandidate>
        get() {
            val query = searchQuery.trim()
            return scopedCalendarCandidates.filter { candidate ->
                (!showOnlyNew || !candidate.alreadyImported) &&
                    (query.isEmpty() ||
                        candidate.title.contains(query, ignoreCase = true) ||
                        candidate.calendarName.contains(query, ignoreCase = true) ||
                        candidate.category.displayName.contains(query, ignoreCase = true) ||
                        candidate.notes.contains(query, ignoreCase = true))
            }
        }

    /** Calendar candidates the import button would act on (selected, new, and in scope). */
    val selectedCalendarCandidates: List<CalendarEventCandidate>
        get() = scopedCalendarCandidates.filter {
            !it.alreadyImported && it.calendarEventId in selectedCalendarEventIds
        }

    val selectedCount: Int
        get() = when (source) {
            ImportSource.CONTACTS -> contactCandidates.count {
                !it.alreadyImported && contactCandidateKey(it) in selectedContactKeys
            }
            ImportSource.CALENDAR -> selectedCalendarCandidates.size
        }

    val eligibleCount: Int
        get() = when (source) {
            ImportSource.CONTACTS -> contactCandidates.count { !it.alreadyImported }
            ImportSource.CALENDAR -> scopedCalendarCandidates.count { !it.alreadyImported }
        }

    val duplicateCount: Int
        get() = when (source) {
            ImportSource.CONTACTS -> contactCandidates.count { it.alreadyImported }
            ImportSource.CALENDAR -> scopedCalendarCandidates.count { it.alreadyImported }
        }

    /** Number of candidates in scope, regardless of search/new-only filtering. */
    val totalInScopeCount: Int
        get() = when (source) {
            ImportSource.CONTACTS -> contactCandidates.size
            ImportSource.CALENDAR -> scopedCalendarCandidates.size
        }

    /** Candidates that reconcile an existing event instead of inserting another copy. */
    val updateCount: Int
        get() = when (source) {
            ImportSource.CONTACTS -> contactCandidates.count { it.isUpdate }
            ImportSource.CALENDAR -> scopedCalendarCandidates.count {
                it.existingEventId != null && !it.alreadyImported
            }
        }

    val canSelectAllVisible: Boolean
        get() = when (source) {
            ImportSource.CONTACTS -> filteredContactCandidates.any {
                !it.alreadyImported && contactCandidateKey(it) !in selectedContactKeys
            }
            ImportSource.CALENDAR -> filteredCalendarCandidates.any {
                !it.alreadyImported && it.calendarEventId !in selectedCalendarEventIds
            }
        }
}

/**
 * Loads, filters, and selectively imports contacts or calendar event candidates with duplicate detection.
 */
@HiltViewModel
class ImportPreviewViewModel @Inject constructor(
    private val contactsImporter: ContactsImporter,
    private val calendarImporter: CalendarImporter,
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportPreviewUiState())
    val uiState: StateFlow<ImportPreviewUiState> = _uiState.asStateFlow()

    private var initializedSource: ImportSource? = null
    private var loadJob: Job? = null

    fun initialize(source: String) {
        val resolvedSource = ImportSource.fromRouteArg(source)
        val permissionGranted = hasPermissionFor(resolvedSource)

        if (initializedSource == resolvedSource) {
            val previouslyGranted = _uiState.value.hasPermission
            if (permissionGranted != previouslyGranted) {
                refreshPermissions()
            }
            return
        }

        initializedSource = resolvedSource
        loadJob?.cancel()
        _uiState.value = ImportPreviewUiState(
            source = resolvedSource,
            hasPermission = permissionGranted,
            isLoading = permissionGranted
        )

        if (permissionGranted) {
            loadCandidates(resolvedSource)
        }
    }

    fun refreshPermissions() {
        val source = _uiState.value.source
        val granted = hasPermissionFor(source)
        val wasGranted = _uiState.value.hasPermission

        if (granted && !wasGranted) {
            _uiState.update { it.copy(hasPermission = true, isLoading = true, errorMessage = null) }
            loadCandidates(source)
        } else if (!granted && wasGranted) {
            loadJob?.cancel()
            _uiState.update {
                it.copy(
                    hasPermission = false,
                    isLoading = false,
                    isScanning = false,
                    contactCandidates = emptyList(),
                    selectedContactKeys = emptySet(),
                    availableCalendars = emptyList(),
                    selectedCalendarIds = emptySet(),
                    calendarCandidates = emptyList(),
                    selectedCalendarEventIds = emptySet(),
                    errorMessage = null
                )
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        val actualGranted = granted || hasPermissionFor(_uiState.value.source)
        if (actualGranted) {
            _uiState.update { it.copy(hasPermission = true, isLoading = true, errorMessage = null) }
            loadCandidates(_uiState.value.source)
        } else {
            _uiState.update { it.copy(hasPermission = false, isLoading = false, isScanning = false) }
        }
    }

    fun refresh() {
        if (_uiState.value.isImporting) return
        val source = _uiState.value.source
        if (!hasPermissionFor(source)) {
            _uiState.update { it.copy(hasPermission = false, isLoading = false, isScanning = false) }
            return
        }
        _uiState.update { it.copy(hasPermission = true, errorMessage = null) }
        loadCandidates(source)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setShowOnlyNew(enabled: Boolean) {
        _uiState.update { it.copy(showOnlyNew = enabled) }
    }

    fun setCelebrationsOnly(enabled: Boolean) {
        _uiState.update { it.copy(celebrationsOnly = enabled) }
    }

    fun toggleContactSelection(candidate: ContactCandidate) {
        if (candidate.alreadyImported) return
        val key = contactCandidateKey(candidate)
        _uiState.update { state ->
            val updated = if (key in state.selectedContactKeys) {
                state.selectedContactKeys - key
            } else {
                state.selectedContactKeys + key
            }
            state.copy(selectedContactKeys = updated)
        }
    }

    fun toggleCalendarEventSelection(candidate: CalendarEventCandidate) {
        if (candidate.alreadyImported) return
        val id = candidate.calendarEventId
        _uiState.update { state ->
            val updated = if (id in state.selectedCalendarEventIds) {
                state.selectedCalendarEventIds - id
            } else {
                state.selectedCalendarEventIds + id
            }
            state.copy(selectedCalendarEventIds = updated)
        }
    }

    fun toggleCalendarFilter(calendarId: Long) {
        val state = _uiState.value
        if (state.source != ImportSource.CALENDAR || !state.hasPermission || state.isImporting) return

        val updatedIds = if (calendarId in state.selectedCalendarIds) {
            state.selectedCalendarIds - calendarId
        } else {
            state.selectedCalendarIds + calendarId
        }

        if (updatedIds.isEmpty()) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "At least one calendar must stay selected.",
                    importCompleted = false
                )
            }
            return
        }

        loadJob?.cancel()
        _uiState.update {
            it.copy(
                selectedCalendarIds = updatedIds,
                isScanning = true,
                errorMessage = null
            )
        }

        loadJob = viewModelScope.launch {
            runCatching {
                settingsDataStore.setSelectedCalendarIds(updatedIds.map { it.toString() }.toSet())
                calendarImporter.scanCalendarEvents(selectedCalendarIds = updatedIds).getOrThrow()
            }.fold(
                onSuccess = { candidates ->
                    _uiState.update { current ->
                        val previouslyKnown = current.calendarCandidates.map { it.calendarEventId }.toSet()
                        val preselected = candidates
                            .filter { !it.alreadyImported }
                            .filter {
                                it.calendarEventId in current.selectedCalendarEventIds ||
                                    (it.calendarEventId !in previouslyKnown && it.isCelebration)
                            }
                            .map { it.calendarEventId }
                            .toSet()
                        current.copy(
                            calendarCandidates = candidates,
                            selectedCalendarEventIds = preselected,
                            isLoading = false,
                            isScanning = false,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            isScanning = false,
                            errorMessage = error.message ?: "Failed to scan calendar events"
                        )
                    }
                }
            )
        }
    }

    fun selectAll() {
        _uiState.update { state ->
            when (state.source) {
                ImportSource.CONTACTS -> {
                    val visibleEligibleKeys = state.filteredContactCandidates
                        .filter { !it.alreadyImported }
                        .map { contactCandidateKey(it) }
                        .toSet()
                    state.copy(selectedContactKeys = state.selectedContactKeys + visibleEligibleKeys)
                }
                ImportSource.CALENDAR -> {
                    val visibleEligibleIds = state.filteredCalendarCandidates
                        .filter { !it.alreadyImported }
                        .map { it.calendarEventId }
                        .toSet()
                    state.copy(selectedCalendarEventIds = state.selectedCalendarEventIds + visibleEligibleIds)
                }
            }
        }
    }

    fun clearSelection() {
        _uiState.update { state ->
            when (state.source) {
                ImportSource.CONTACTS -> state.copy(selectedContactKeys = emptySet())
                ImportSource.CALENDAR -> state.copy(selectedCalendarEventIds = emptySet())
            }
        }
    }

    fun importSelected() {
        val state = _uiState.value
        if (state.isImporting || state.isScanning) return

        when (state.source) {
            ImportSource.CONTACTS -> importSelectedContacts(state)
            ImportSource.CALENDAR -> importSelectedCalendarEvents(state)
        }
    }

    fun consumeSnackbarMessage() {
        _uiState.update { it.copy(snackbarMessage = null, importCompleted = false) }
    }

    private fun importSelectedContacts(state: ImportPreviewUiState) {
        val selected = state.contactCandidates.filter {
            !it.alreadyImported && contactCandidateKey(it) in state.selectedContactKeys
        }
        if (selected.isEmpty()) return

        _uiState.update { it.copy(isImporting = true, errorMessage = null) }

        viewModelScope.launch {
            contactsImporter.importSelected(selected).fold(
                onSuccess = { importedEvents ->
                    val importedKeys = selected.map { contactCandidateKey(it) }.toSet()
                    val count = importedEvents.size
                    val updatedCount = selected.count { it.isUpdate }
                    _uiState.update { current ->
                        current.copy(
                            isImporting = false,
                            contactCandidates = current.contactCandidates.map { candidate ->
                                if (contactCandidateKey(candidate) in importedKeys) {
                                    candidate.copy(alreadyImported = true)
                                } else {
                                    candidate
                                }
                            },
                            selectedContactKeys = current.selectedContactKeys - importedKeys,
                            snackbarMessage = if (count > 0) {
                                if (updatedCount == count) {
                                    "Updated $count existing birthday${if (count == 1) "" else "s"}"
                                } else {
                                    "Imported $count event${if (count == 1) "" else "s"} from contacts"
                                }
                            } else {
                                "Selected events were already imported"
                            },
                            importCompleted = count > 0
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        current.copy(
                            isImporting = false,
                            snackbarMessage = "Import failed: ${error.message ?: "Unable to import contacts"}",
                            importCompleted = false
                        )
                    }
                }
            )
        }
    }

    private fun importSelectedCalendarEvents(state: ImportPreviewUiState) {
        val selected = state.selectedCalendarCandidates
        if (selected.isEmpty()) return

        _uiState.update { it.copy(isImporting = true, errorMessage = null) }

        viewModelScope.launch {
            calendarImporter.importSelected(selected).fold(
                onSuccess = { importedEvents ->
                    val importedIds = selected.map { it.calendarEventId }.toSet()
                    val count = importedEvents.size
                    _uiState.update { current ->
                        current.copy(
                            isImporting = false,
                            calendarCandidates = current.calendarCandidates.map { candidate ->
                                if (candidate.calendarEventId in importedIds) {
                                    candidate.copy(alreadyImported = true, existingEventId = null)
                                } else {
                                    candidate
                                }
                            },
                            selectedCalendarEventIds = current.selectedCalendarEventIds - importedIds,
                            snackbarMessage = if (count > 0) {
                                val updatedCount = selected.count { it.existingEventId != null }
                                val insertedCount = (count - updatedCount).coerceAtLeast(0)
                                when {
                                    updatedCount > 0 && insertedCount > 0 ->
                                        "Imported $insertedCount and updated $updatedCount calendar events"
                                    updatedCount > 0 -> "Updated $updatedCount imported calendar event${if (updatedCount == 1) "" else "s"}"
                                    else -> "Imported $insertedCount event${if (insertedCount == 1) "" else "s"} from calendar"
                                }
                            } else {
                                "Selected events were already imported"
                            },
                            importCompleted = count > 0
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { current ->
                        current.copy(
                            isImporting = false,
                            snackbarMessage = "Import failed: ${error.message ?: "Unable to import calendar events"}",
                            importCompleted = false
                        )
                    }
                }
            )
        }
    }

    private fun loadCandidates(source: ImportSource) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            when (source) {
                ImportSource.CONTACTS -> loadContacts()
                ImportSource.CALENDAR -> loadCalendar()
            }
        }
    }

    private suspend fun loadContacts() {
        _uiState.update {
            it.copy(
                isLoading = it.contactCandidates.isEmpty(),
                isScanning = true,
                errorMessage = null
            )
        }

        contactsImporter.scanContacts().fold(
            onSuccess = { candidates ->
                _uiState.update { current ->
                    val previouslyKnown = current.contactCandidates.map { contactCandidateKey(it) }.toSet()
                    val preselected = candidates
                        .filter { !it.alreadyImported }
                        .map { contactCandidateKey(it) }
                        .filter { it in current.selectedContactKeys || it !in previouslyKnown }
                        .toSet()
                    current.copy(
                        contactCandidates = candidates,
                        selectedContactKeys = preselected,
                        isLoading = false,
                        isScanning = false,
                        errorMessage = null
                    )
                }
            },
            onFailure = { error ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isScanning = false,
                        errorMessage = error.message ?: "Failed to scan contacts"
                    )
                }
            }
        )
    }

    private suspend fun loadCalendar() {
        _uiState.update {
            it.copy(
                isLoading = it.availableCalendars.isEmpty() && it.calendarCandidates.isEmpty(),
                isScanning = true,
                errorMessage = null
            )
        }

        val calendars = calendarImporter.getAvailableCalendars().getOrElse { error ->
            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    isScanning = false,
                    errorMessage = error.message ?: "Failed to load device calendars"
                )
            }
            return
        }

        val availableIds = calendars.map { it.id }.toSet()
        val savedIds = settingsDataStore.selectedCalendarIds.first()
            .mapNotNull { it.toLongOrNull() }
            .filter { it in availableIds }
            .toSet()
        val activeCalendarIds = if (savedIds.isEmpty()) availableIds else savedIds

        _uiState.update { current ->
            current.copy(
                availableCalendars = calendars,
                selectedCalendarIds = activeCalendarIds
            )
        }

        if (calendars.isEmpty()) {
            _uiState.update { current ->
                current.copy(
                    calendarCandidates = emptyList(),
                    selectedCalendarEventIds = emptySet(),
                    isLoading = false,
                    isScanning = false
                )
            }
            return
        }

        calendarImporter.scanCalendarEvents(selectedCalendarIds = activeCalendarIds).fold(
            onSuccess = { candidates ->
                _uiState.update { current ->
                    val previouslyKnown = current.calendarCandidates.map { it.calendarEventId }.toSet()
                    val preselected = candidates
                        .filter { !it.alreadyImported }
                        .filter {
                            it.calendarEventId in current.selectedCalendarEventIds ||
                                (it.calendarEventId !in previouslyKnown && it.isCelebration)
                        }
                        .map { it.calendarEventId }
                        .toSet()
                    current.copy(
                        calendarCandidates = candidates,
                        selectedCalendarEventIds = preselected,
                        isLoading = false,
                        isScanning = false,
                        errorMessage = null
                    )
                }
            },
            onFailure = { error ->
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        isScanning = false,
                        errorMessage = error.message ?: "Failed to scan calendar events"
                    )
                }
            }
        )
    }

    private fun hasPermissionFor(source: ImportSource): Boolean = when (source) {
        ImportSource.CONTACTS -> PermissionHelper.hasContactsPermission(context)
        ImportSource.CALENDAR -> PermissionHelper.hasCalendarPermission(context)
    }
}
