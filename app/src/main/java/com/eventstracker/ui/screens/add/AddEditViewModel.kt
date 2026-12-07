package com.eventstracker.ui.screens.add

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class AddEditUiState(
    val title: String = "",
    val category: EventCategory = EventCategory.BIRTHDAY,
    val date: Long = EventDateUtils.toLocalEventMillis(LocalDate.now()),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: ReminderType = ReminderType.DEFAULT,
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: String? = null,
    val isLoading: Boolean = false
)

@HiltViewModel
class AddEditViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddEditUiState())
    val uiState: StateFlow<AddEditUiState> = _uiState.asStateFlow()

    private var editingEventId: Long? = null
    private var loadedEvent: Event? = null
    private var isInitialized: Boolean = false

    fun loadEvent(eventId: Long?) {
        if (eventId == null || eventId <= 0L) {
            if (isInitialized) return
            isInitialized = true
            viewModelScope.launch {
                val defaultHours = settingsDataStore.defaultReminderHours.first()
                _uiState.update {
                    it.copy(
                        reminderType = ReminderType.fromHours(defaultHours),
                        isEditing = false,
                        isLoading = false
                    )
                }
            }
            return
        }

        if (isInitialized && editingEventId == eventId) return
        isInitialized = true
        editingEventId = eventId
        _uiState.update { it.copy(isLoading = true, isEditing = true, error = null) }

        viewModelScope.launch {
            val event = eventRepository.getEventById(eventId)
            if (event != null) {
                loadedEvent = event
                _uiState.update {
                    it.copy(
                        title = event.title,
                        category = event.category,
                        date = event.date,
                        notes = event.notes,
                        isFavorite = event.isFavorite,
                        reminderType = event.reminderType,
                        isLoading = false
                    )
                }
            } else {
                _uiState.update { it.copy(isLoading = false, error = "Event not found") }
            }
        }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title, error = null) }
    }

    fun updateCategory(category: EventCategory) {
        _uiState.update { it.copy(category = category) }
    }

    fun updateDate(date: Long) {
        _uiState.update { it.copy(date = date) }
    }

    fun updateNotes(notes: String) {
        _uiState.update { it.copy(notes = notes) }
    }

    fun toggleFavorite() {
        _uiState.update { it.copy(isFavorite = !it.isFavorite) }
    }

    fun updateReminderType(reminderType: ReminderType) {
        _uiState.update { it.copy(reminderType = reminderType) }
    }

    fun saveEvent() {
        val state = _uiState.value

        if (state.title.isBlank()) {
            _uiState.update { it.copy(error = "Event name is required") }
            return
        }

        if (editingEventId != null && loadedEvent == null) {
            _uiState.update { it.copy(error = "Event not found") }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null) }

        viewModelScope.launch {
            try {
                val existing = loadedEvent
                val event = if (existing != null) {
                    existing.copy(
                        title = state.title.trim(),
                        category = state.category,
                        date = state.date,
                        notes = state.notes.trim(),
                        isFavorite = state.isFavorite,
                        reminderType = state.reminderType
                    )
                } else {
                    Event(
                        title = state.title.trim(),
                        category = state.category,
                        date = state.date,
                        notes = state.notes.trim(),
                        isFavorite = state.isFavorite,
                        reminderType = state.reminderType,
                        source = "manual"
                    )
                }

                val savedId = if (existing != null) {
                    eventRepository.updateEvent(event)
                    existing.id
                } else {
                    eventRepository.insertEvent(event)
                }

                val savedEvent = event.copy(id = savedId)
                reminderScheduler.scheduleReminder(savedEvent)
                EventWidget.updateAllWidgets(context)

                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, error = "Failed to save event") }
            }
        }
    }

    fun deleteEvent() {
        editingEventId?.let { id ->
            viewModelScope.launch {
                reminderScheduler.cancelReminder(id)
                eventRepository.deleteEventById(id)
                EventWidget.updateAllWidgets(context)
                _uiState.update { it.copy(isSaved = true) }
            }
        }
    }
}
