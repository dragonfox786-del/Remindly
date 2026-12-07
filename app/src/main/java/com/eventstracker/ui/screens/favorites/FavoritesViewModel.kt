package com.eventstracker.ui.screens.favorites

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class FavoritesUiState(
    val events: List<Event> = emptyList(),
    val suggestions: List<Event> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    init {
        observeFavorites()
        observeSuggestions()
    }

    /** Next upcoming events, offered for one-tap favoriting when there are no favorites yet. */
    private fun observeSuggestions() {
        viewModelScope.launch {
            eventRepository.getUpcomingEvents(limit = 5).collect { upcoming ->
                _uiState.update { it.copy(suggestions = upcoming.filter { event -> !event.isFavorite }) }
            }
        }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            eventRepository.getFavoriteEvents().collect { events ->
                val zoneId = ZoneId.systemDefault()
                val today = LocalDate.now(zoneId)
                val prioritized = events.sortedWith(
                    compareBy<Event> { EventDateUtils.nextOccurrenceDate(it, today, zoneId).isBefore(today) }
                        .thenBy { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                        .thenBy { it.date }
                        .thenBy { it.title.lowercase() }
                )
                _uiState.update {
                    it.copy(events = prioritized, isLoading = false)
                }
            }
        }
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            val latest = eventRepository.getEventById(event.id) ?: return@launch
            eventRepository.updateEvent(latest.copy(isFavorite = !latest.isFavorite))
            countdownNotificationManager.refreshCountdowns()
            EventWidget.updateAllWidgets(context)
        }
    }

    fun deleteEvent(event: Event) {
        viewModelScope.launch {
            reminderScheduler.cancelAllForEvent(event.id)
            countdownNotificationManager.cancelCountdownForEvent(event.id)
            eventRepository.deleteEvent(event)
            countdownNotificationManager.refreshCountdowns()
            EventWidget.updateAllWidgets(context)
        }
    }
}
