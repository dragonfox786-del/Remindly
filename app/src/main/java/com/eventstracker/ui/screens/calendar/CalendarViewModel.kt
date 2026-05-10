package com.eventstracker.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

data class CalendarUiState(
    val selectedMonth: Calendar = Calendar.getInstance(),
    val events: Map<Int, List<Event>> = emptyMap(),
    val selectedDateEvents: List<Event> = emptyList(),
    val selectedDay: Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH),
    val isLoading: Boolean = true
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventRepository: EventRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CalendarUiState())
    val uiState: StateFlow<CalendarUiState> = _uiState.asStateFlow()

    private var allEventsCache: List<Event> = emptyList()

    init {
        loadEventsForMonth()
        loadAllEventsForCache()
    }

    fun selectDate(year: Int, month: Int, day: Int) {
        val calendar = Calendar.getInstance().apply {
            set(year, month, day)
        }
        _uiState.update { it.copy(selectedDay = day) }
        loadEventsForSelectedDate(calendar.timeInMillis)
    }

    fun changeMonth(delta: Int) {
        val newMonth = Calendar.getInstance().apply {
            timeInMillis = _uiState.value.selectedMonth.timeInMillis
            add(Calendar.MONTH, delta)
        }
        _uiState.update { it.copy(selectedMonth = newMonth, selectedDay = 1) }
        loadEventsForMonth()
    }

    private fun loadAllEventsForCache() {
        viewModelScope.launch {
            eventRepository.getAllEvents().collect { events ->
                allEventsCache = events
            }
        }
    }

    private fun loadEventsForMonth() {
        viewModelScope.launch {
            val month = _uiState.value.selectedMonth
            val monthNum = month.get(Calendar.MONTH)
            val year = month.get(Calendar.YEAR)
            val daysInMonth = month.getActualMaximum(Calendar.DAY_OF_MONTH)

            val recurringEventsForMonth = allEventsCache.filter { event ->
                val eventCal = Calendar.getInstance().apply { timeInMillis = event.date }
                val eventDayOfMonth = eventCal.get(Calendar.DAY_OF_MONTH)
                val eventMonth = eventCal.get(Calendar.MONTH)
                val eventYear = eventCal.get(Calendar.YEAR)
                event.category != EventCategory.OTHER &&
                eventMonth == monthNum &&
                eventDayOfMonth <= daysInMonth &&
                (eventYear > year || eventYear == year)
            }

            val startOfMonth = Calendar.getInstance().apply {
                timeInMillis = month.timeInMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }.timeInMillis

            val endOfMonth = Calendar.getInstance().apply {
                timeInMillis = month.timeInMillis
                set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
            }.timeInMillis

            eventRepository.getEventsByDateRange(startOfMonth, endOfMonth).collect { events ->
                val combinedEvents = (events + recurringEventsForMonth).groupBy { event ->
                    Calendar.getInstance().apply { timeInMillis = event.date }
                        .get(Calendar.DAY_OF_MONTH)
                }
                _uiState.update { it.copy(events = combinedEvents, isLoading = false) }
            }
        }
    }

    private fun loadEventsForSelectedDate(dateMillis: Long) {
        viewModelScope.launch {
            val calendar = Calendar.getInstance().apply { timeInMillis = dateMillis }
            val selectedDayOfMonth = calendar.get(Calendar.DAY_OF_MONTH)
            val selectedMonthNum = calendar.get(Calendar.MONTH)

            val startOfDay = Calendar.getInstance().apply {
                timeInMillis = dateMillis
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
            }.timeInMillis

            val endOfDay = Calendar.getInstance().apply {
                timeInMillis = dateMillis
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 59)
                set(Calendar.SECOND, 59)
            }.timeInMillis

            eventRepository.getEventsByDateRange(startOfDay, endOfDay).collect { events ->
                if (events.isNotEmpty()) {
                    _uiState.update { it.copy(selectedDateEvents = events) }
                } else {
                    val recurringEvents = allEventsCache.filter { event ->
                        val eventCal = Calendar.getInstance().apply { timeInMillis = event.date }
                        val eventDayOfMonth = eventCal.get(Calendar.DAY_OF_MONTH)
                        val eventMonth = eventCal.get(Calendar.MONTH)
                        event.category != EventCategory.OTHER &&
                        eventDayOfMonth == selectedDayOfMonth &&
                        eventMonth == selectedMonthNum
                    }
                    _uiState.update { it.copy(selectedDateEvents = recurringEvents) }
                }
            }
        }
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            eventRepository.updateEvent(event.copy(isFavorite = !event.isFavorite))
        }
    }
}
