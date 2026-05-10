package com.eventstracker.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.TimeFilter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

data class HomeUiState(
    val events: List<Event> = emptyList(),
    val selectedFilter: TimeFilter = TimeFilter.TODAY,
    val isLoading: Boolean = true,
    val greeting: String = ""
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val eventRepository: EventRepository
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(TimeFilter.TODAY)
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        updateGreeting()
        observeEvents()
    }

    private fun updateGreeting() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 0..11 -> "Good Morning"
            in 12..17 -> "Good Afternoon"
            else -> "Good Evening"
        }
        _uiState.update { it.copy(greeting = greeting) }
    }

    private fun observeEvents() {
        viewModelScope.launch {
            _selectedFilter.collectLatest { filter ->
                val (startDate, endDate) = getDateRange(filter)
                eventRepository.getEventsByDateRange(startDate, endDate)
                    .collect { events ->
                        val sortedEvents = events.sortedWith(
                            compareBy<Event> { it.isFavorite }.reversed()
                                .thenBy { it.category == com.eventstracker.domain.model.EventCategory.BIRTHDAY }
                                .thenBy { it.date }
                        )
                        _uiState.update {
                            it.copy(
                                events = sortedEvents,
                                selectedFilter = filter,
                                isLoading = false
                            )
                        }
                    }
            }
        }
    }

    private fun getDateRange(filter: TimeFilter): Pair<Long, Long> {
        val calendar = Calendar.getInstance()
        val today = calendar.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = calendar.apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
        }.timeInMillis

        return when (filter) {
            TimeFilter.TODAY -> today to endOfDay
            TimeFilter.TOMORROW -> today + 86400000 to today + 86400000 + 86399000
            TimeFilter.FIFTEEN_DAYS -> today to today + (15 * 86400000L) - 1
            TimeFilter.SIXTY_DAYS -> today to today + (60 * 86400000L) - 1
        }
    }

    fun selectFilter(filter: TimeFilter) {
        _selectedFilter.value = filter
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            eventRepository.updateEvent(event.copy(isFavorite = !event.isFavorite))
        }
    }

    fun deleteEvent(event: Event) {
        viewModelScope.launch {
            eventRepository.deleteEvent(event)
        }
    }
}