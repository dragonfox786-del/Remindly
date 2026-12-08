package com.eventstracker.ui.screens.calendar

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class CalendarUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val eventsByDay: Map<Int, List<Event>> = emptyMap(),
    val selectedDateEvents: List<Event> = emptyList(),
    val mondayFirst: Boolean = true,
    val isLoading: Boolean = true
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val settingsDataStore: SettingsDataStore,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(YearMonth.now())
    private val _selectedDate = MutableStateFlow(LocalDate.now())

    val uiState: StateFlow<CalendarUiState> = combine(
        eventRepository.getAllEvents(),
        _selectedMonth,
        _selectedDate,
        settingsDataStore.calendarMondayFirst
    ) { allEvents, month, selectedDate, mondayFirst ->
        val daysInMonth = month.lengthOfMonth()
        val comparator = compareByDescending<Event> { it.isFavorite }
            .thenByDescending { it.category == EventCategory.BIRTHDAY }
            .thenBy { it.date }
            .thenBy { it.title.lowercase() }

        // Build the month index once, then reuse it for the selected-day list. This keeps
        // recurrence expansion and sorting off the UI thread and avoids filtering/sorting twice.
        val mutableEventsByDay = mutableMapOf<Int, MutableList<Event>>()
        for (event in allEvents) {
            for (day in 1..daysInMonth) {
                val date = month.atDay(day)
                if (EventDateUtils.occursOnDate(event, date)) {
                    mutableEventsByDay.getOrPut(day) { mutableListOf() }.add(event)
                }
            }
        }
        val eventsByDay = mutableEventsByDay.mapValues { (_, events) -> events.sortedWith(comparator) }
        val selectedDateEvents = eventsByDay[selectedDate.dayOfMonth].orEmpty()

        CalendarUiState(
            selectedMonth = month,
            selectedDate = selectedDate,
            eventsByDay = eventsByDay,
            selectedDateEvents = selectedDateEvents,
            mondayFirst = mondayFirst,
            isLoading = false
        )
    }.flowOn(Dispatchers.Default).stateIn(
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
