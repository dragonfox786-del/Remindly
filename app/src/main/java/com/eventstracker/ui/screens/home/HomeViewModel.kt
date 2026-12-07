package com.eventstracker.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.GreetingHelper
import com.eventstracker.domain.util.SmartSuggestion
import com.eventstracker.domain.util.SuggestionAction
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.util.todayFlow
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
    val greeting: String = "",
    val userName: String = "",
    val searchQuery: String = "",
    val favoriteHighlights: List<Event> = emptyList(),
    val smartSuggestions: List<SmartSuggestion> = emptyList(),
    val wishesTargetEvent: Event? = null,
    val pendingDeleteEvent: Event? = null
)

private data class HomeFilterInputs(
    val filter: TimeFilter,
    val searchQuery: String,
    val dismissedSuggestions: Set<Pair<Long, SuggestionAction>>,
    val refreshTick: Int,
    val today: LocalDate
)

private data class HomeComputedState(
    val events: List<Event>,
    val selectedFilter: TimeFilter,
    val greeting: String,
    val userName: String,
    val searchQuery: String,
    val favoriteHighlights: List<Event>,
    val smartSuggestions: List<SmartSuggestion>
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow(TimeFilter.TODAY)
    private val _searchQuery = MutableStateFlow("")
    private val _dismissedSuggestions = MutableStateFlow<Set<Pair<Long, SuggestionAction>>>(emptySet())
    private val _refreshTrigger = MutableStateFlow(0)

    private val _uiState = MutableStateFlow(HomeUiState(greeting = formatGreeting("")))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        observeEvents()
    }

    fun updateGreeting() {
        _uiState.update { it.copy(greeting = formatGreeting(it.userName)) }
        _refreshTrigger.update { it + 1 }
    }

    private fun observeEvents() {
        viewModelScope.launch {
            val inputsFlow = combine(
                _selectedFilter,
                _searchQuery,
                _dismissedSuggestions,
                _refreshTrigger,
                todayFlow()
            ) { filter, searchQuery, dismissedSuggestions, refreshTick, today ->
                HomeFilterInputs(
                    filter = filter,
                    searchQuery = searchQuery,
                    dismissedSuggestions = dismissedSuggestions,
                    refreshTick = refreshTick,
                    today = today
                )
            }

            combine(
                eventRepository.getAllEvents(),
                settingsDataStore.userName,
                inputsFlow
            ) { allEvents, userName, inputs ->
                val zoneId = ZoneId.systemDefault()
                val today = inputs.today
                val (startMillis, endMillis) = EventDateUtils.getFilterRangeMillis(inputs.filter, today, zoneId)
                val startDate = EventDateUtils.toLocalDate(startMillis, zoneId)
                val endDate = EventDateUtils.toLocalDate(endMillis, zoneId)

                val timelineEvents = allEvents.filter { event ->
                    if (EventDateUtils.isRecurring(event)) {
                        val occurrence = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                        !occurrence.isBefore(startDate) && !occurrence.isAfter(endDate)
                    } else {
                        event.date in startMillis..endMillis
                    }
                }

                val trimmedQuery = inputs.searchQuery.trim()
                val searchedEvents = if (trimmedQuery.isEmpty()) {
                    timelineEvents
                } else {
                    timelineEvents.filter { event ->
                        event.title.contains(trimmedQuery, ignoreCase = true) ||
                            event.notes.contains(trimmedQuery, ignoreCase = true) ||
                            event.effectiveCategoryLabel().contains(trimmedQuery, ignoreCase = true)
                    }
                }

                val sortedEvents = searchedEvents.sortedWith(
                    // PRD 4.4: date ascending, then favorites, then birthdays.
                    compareBy<Event> { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                        .thenByDescending { it.isFavorite }
                        .thenByDescending { it.category == EventCategory.BIRTHDAY }
                        .thenBy { it.date }
                        .thenBy { it.title.lowercase() }
                )

                val favoriteHighlights = allEvents
                    .filter { event ->
                        event.isFavorite && !EventDateUtils.nextOccurrenceDate(event, today, zoneId).isBefore(today)
                    }
                    .sortedWith(
                        compareBy<Event> { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                            .thenBy { it.date }
                            .thenBy { it.title.lowercase() }
                    )
                    .take(6)

                val smartSuggestions = GreetingHelper.buildSmartSuggestions(allEvents, today, zoneId)
                    .filterNot { (it.eventId to it.actionType) in inputs.dismissedSuggestions }

                HomeComputedState(
                    events = sortedEvents,
                    selectedFilter = inputs.filter,
                    greeting = formatGreeting(userName),
                    userName = userName,
                    searchQuery = inputs.searchQuery,
                    favoriteHighlights = favoriteHighlights,
                    smartSuggestions = smartSuggestions
                )
            }.collect { computed ->
                _uiState.update { current ->
                    current.copy(
                        events = computed.events,
                        selectedFilter = computed.selectedFilter,
                        isLoading = false,
                        greeting = computed.greeting,
                        userName = computed.userName,
                        searchQuery = computed.searchQuery,
                        favoriteHighlights = computed.favoriteHighlights,
                        smartSuggestions = computed.smartSuggestions
                    )
                }
            }
        }
    }

    fun selectFilter(filter: TimeFilter) {
        _selectedFilter.value = filter
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissSuggestion(suggestion: SmartSuggestion) {
        _dismissedSuggestions.update { it + (suggestion.eventId to suggestion.actionType) }
    }

    fun applySuggestion(suggestion: SmartSuggestion) {
        viewModelScope.launch {
            val event = eventRepository.getEventById(suggestion.eventId) ?: return@launch
            when (suggestion.actionType) {
                SuggestionAction.UPGRADE_REMINDER -> {
                    val updated = event.copy(reminderType = ReminderType.SIX_HOURS)
                    eventRepository.updateEvent(updated)
                    reminderScheduler.scheduleReminder(updated)
                }

                SuggestionAction.ENABLE_COUNTDOWN -> {
                    val updated = event.copy(isFavorite = true)
                    eventRepository.updateEvent(updated)
                    countdownNotificationManager.refreshCountdowns()
                    EventWidget.updateAllWidgets(context)
                }

                SuggestionAction.SEND_WISHES -> {
                    _uiState.update { it.copy(wishesTargetEvent = event) }
                }
            }
        }
    }

    fun openWishes(event: Event) {
        _uiState.update { it.copy(wishesTargetEvent = event) }
    }

    fun openWishesForEventId(eventId: Long) {
        if (eventId <= 0L) return
        viewModelScope.launch {
            val event = eventRepository.getEventById(eventId) ?: return@launch
            _uiState.update { it.copy(wishesTargetEvent = event) }
        }
    }

    fun dismissWishes() {
        _uiState.update { it.copy(wishesTargetEvent = null) }
    }

    fun requestDeleteEvent(event: Event) {
        _uiState.update { it.copy(pendingDeleteEvent = event) }
    }

    fun dismissDeleteEvent() {
        _uiState.update { it.copy(pendingDeleteEvent = null) }
    }

    fun confirmDeleteEvent() {
        val target = _uiState.value.pendingDeleteEvent ?: return
        _uiState.update { it.copy(pendingDeleteEvent = null) }
        deleteEvent(target)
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
            _uiState.update { current ->
                current.copy(
                    wishesTargetEvent = current.wishesTargetEvent?.takeUnless { it.id == event.id },
                    pendingDeleteEvent = current.pendingDeleteEvent?.takeUnless { it.id == event.id }
                )
            }
        }
    }

    private fun formatGreeting(userName: String, hour: Int = LocalTime.now().hour): String {
        val base = when (hour) {
            in 0..11 -> "☀ Good Morning"
            in 12..17 -> "🌤 Good Afternoon"
            else -> "🌙 Good Evening"
        }
        val trimmedName = userName.trim()
        return if (trimmedName.isNotEmpty()) "$base, $trimmedName" else base
    }
}
