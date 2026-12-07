package com.eventstracker.ui.screens.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

data class CalendarUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val eventsByDay: Map<Int, List<Event>> = emptyMap(),
    val selectedDateEvents: List<Event> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    private val _selectedDate = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<CalendarUiState> = combine(
        eventRepository.getAllEvents(),
        _selectedMonth,
        _selectedDate
    ) { allEvents, month, selectedDate ->
        val zoneId = ZoneId.systemDefault()
        val daysInMonth = month.lengthOfMonth()
        val eventsByDay = buildMap {
            for (day in 1..daysInMonth) {
                val date = month.atDay(day)
                val dayEvents = allEvents.filter { event ->
                    EventDateUtils.occursOnDate(event, date, zoneId)
                }
                if (dayEvents.isNotEmpty()) {
                    put(day, dayEvents)
                }
            }
        }
        val selectedDateEvents = allEvents.filter { event ->
            EventDateUtils.occursOnDate(event, selectedDate, zoneId)
        }

        CalendarUiState(
            selectedMonth = month,
            selectedDate = selectedDate,
            eventsByDay = eventsByDay,
            selectedDateEvents = selectedDateEvents,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState()
    )

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        val monthOfDate = YearMonth.from(date)
        if (_selectedMonth.value != monthOfDate) {
            _selectedMonth.value = monthOfDate
        }
    }

    fun changeMonth(delta: Long) {
        val newMonth = _selectedMonth.value.plusMonths(delta)
        _selectedMonth.value = newMonth
        val today = LocalDate.now()
        _selectedDate.value = if (YearMonth.from(today) == newMonth) {
            today
        } else {
            newMonth.atDay(1)
        }
    }

    fun toggleFavorite(event: Event) {
        viewModelScope.launch {
            eventRepository.updateEvent(event.copy(isFavorite = !event.isFavorite))
            EventWidget.updateAllWidgets(context)
        }
    }
}
