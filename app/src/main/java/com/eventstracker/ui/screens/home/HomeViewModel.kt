package com.eventstracker.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

data class HomeUiState(
    val events: List<Event> = emptyList(),
    val selectedFilter: TimeFilter = TimeFilter.TODAY,
    val isLoading: Boolean = true,
    val greeting: String = ""
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(TimeFilter.TODAY)
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        updateGreeting()
        observeEvents()
    }

    fun updateGreeting() {
        val hour = LocalTime.now().hour
        val greeting = when (hour) {
            in 0..11 -> "Good Morning"
            in 12..17 -> "Good Afternoon"
            else -> "Good Evening"
        }
        _uiState.update { it.copy(greeting = greeting) }
    }

    private fun observeEvents() {
        viewModelScope.launch {
            combine(
                eventRepository.getAllEvents(),
                _selectedFilter
            ) { events, filter ->
                val zoneId = ZoneId.systemDefault()
                val today = LocalDate.now(zoneId)
                val (startMillis, endMillis) = EventDateUtils.getFilterRangeMillis(filter, today, zoneId)
                val startDate = EventDateUtils.toLocalDate(startMillis, zoneId)
                val endDate = EventDateUtils.toLocalDate(endMillis, zoneId)

                val filteredEvents = events.filter { event ->
                    if (EventDateUtils.isAnnualRecurring(event.category)) {
                        val occurrence = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                        !occurrence.isBefore(startDate) && !occurrence.isAfter(endDate)
                    } else {
                        event.date in startMillis..endMillis
                    }
                }

                val sortedEvents = filteredEvents.sortedWith(
                    compareByDescending<Event> { it.isFavorite }
                        .thenByDescending { it.category == EventCategory.BIRTHDAY }
                        .thenBy { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                        .thenBy { it.date }
                        .thenBy { it.title.lowercase() }
                )

                filter to sortedEvents
            }.collect { (filter, sortedEvents) ->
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

    fun selectFilter(filter: TimeFilter) {
        _selectedFilter.value = filter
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
