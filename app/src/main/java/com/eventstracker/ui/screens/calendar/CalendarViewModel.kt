package com.eventstracker.ui.screens.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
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

    init {
        loadEventsForMonth()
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

    private fun loadEventsForMonth() {
        viewModelScope.launch {
            val month = _uiState.value.selectedMonth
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
                val eventsByDay = events.groupBy { event ->
                    Calendar.getInstance().apply { timeInMillis = event.date }
                        .get(Calendar.DAY_OF_MONTH)
                }
                _uiState.update { it.copy(events = eventsByDay, isLoading = false) }
            }
        }
    }

    private fun loadEventsForSelectedDate(dateMillis: Long) {
        viewModelScope.launch {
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
                _uiState.update { it.copy(selectedDateEvents = events) }
            }
        }
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            eventRepository.updateEvent(event.copy(isFavorite = !event.isFavorite))
        }
    }
}