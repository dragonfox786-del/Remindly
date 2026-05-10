package com.eventstracker.ui.screens.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.notifications.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddEditUiState(
    val title: String = "",
    val category: EventCategory = EventCategory.BIRTHDAY,
    val date: Long = System.currentTimeMillis(),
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
    private val reminderScheduler: ReminderScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddEditUiState())
    val uiState: StateFlow<AddEditUiState> = _uiState.asStateFlow()

    private var editingEventId: Long? = null

    fun loadEvent(eventId: Long?) {
        if (eventId == null) return

        editingEventId = eventId
        _uiState.update { it.copy(isLoading = true, isEditing = true) }

        viewModelScope.launch {
            val event = eventRepository.getEventById(eventId)
            if (event != null) {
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

        _uiState.update { it.copy(isSaving = true) }

        viewModelScope.launch {
            try {
                val event = Event(
                    id = editingEventId ?: 0,
                    title = state.title.trim(),
                    category = state.category,
                    date = state.date,
                    notes = state.notes.trim(),
                    isFavorite = state.isFavorite,
                    reminderType = state.reminderType,
                    source = if (editingEventId != null) "manual" else "manual"
                )

                val eventId = if (editingEventId != null) {
                    eventRepository.updateEvent(event)
                    editingEventId!!
                } else {
                    eventRepository.insertEvent(event)
                }

                val savedEvent = event.copy(id = eventId)
                reminderScheduler.scheduleReminder(savedEvent)
                reminderScheduler.scheduleRepeatingReminder(savedEvent)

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
                _uiState.update { it.copy(isSaved = true) }
            }
        }
    }
}