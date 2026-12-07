package com.eventstracker.ui.screens.favorites

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FavoritesUiState(
    val events: List<Event> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    init {
        observeFavorites()
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            eventRepository.getFavoriteEvents().collect { events ->
                _uiState.update {
                    it.copy(events = events, isLoading = false)
                }
            }
        }
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            eventRepository.updateEvent(event.copy(isFavorite = !event.isFavorite))
            EventWidget.updateAllWidgets(context)
        }
    }

    fun deleteEvent(event: Event) {
        viewModelScope.launch {
            reminderScheduler.cancelReminder(event.id)
            eventRepository.deleteEvent(event)
            EventWidget.updateAllWidgets(context)
        }
    }
}
