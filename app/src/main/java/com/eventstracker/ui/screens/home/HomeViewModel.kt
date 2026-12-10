package com.eventstracker.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.data.repository.MissedReminder
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.TimeFilter
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.GreetingHelper
import com.eventstracker.ui.util.TimeOfDay
import com.eventstracker.domain.util.SmartSuggestion
import com.eventstracker.domain.util.SuggestionGroup
import com.eventstracker.domain.util.SuggestionAction
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.ui.util.todayFlow
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

data class HomeUiState(
    val events: List<Event> = emptyList(),
    val selectedFilter: TimeFilter = DEFAULT_HOME_FILTER,
    val isLoading: Boolean = true,
    val greeting: String = "",
    val userName: String = "",
    val searchQuery: String = "",
    val favoriteHighlights: List<Event> = emptyList(),
    val suggestionGroups: List<SuggestionGroup> = emptyList(),
    val wishesTargetEvent: Event? = null,
    val pendingDeleteEvent: Event? = null
)

private data class HomeFilterInputs(
    val filter: TimeFilter,
    val searchQuery: String,
    val dismissedSuggestionEvents: Set<Long>,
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
    val suggestionGroups: List<SuggestionGroup>
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    private val settingsDataStore: SettingsDataStore,
    private val reminderLogRepository: ReminderLogRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    /** Delivered reminders nobody acted on (see ReminderLogRules.isMissed), newest first. */
    val missedReminders: StateFlow<List<MissedReminder>> = reminderLogRepository.observeMissed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun markMissedDone(item: MissedReminder) {
        viewModelScope.launch { reminderLogRepository.markDone(item.logId) }
    }

    fun dismissMissed(item: MissedReminder) {
        viewModelScope.launch { reminderLogRepository.markDismissed(item.logId) }
    }

    fun clearAllMissed() {
        viewModelScope.launch { reminderLogRepository.dismissAll() }
    }

    fun snoozeMissed(item: MissedReminder, triggerMillis: Long) {
        viewModelScope.launch {
            reminderScheduler.scheduleSnoozeAt(item.event, triggerMillis, item.occurrenceMillis)
            reminderLogRepository.markSnoozed(item.logId)
        }
    }

    private val _selectedFilter = MutableStateFlow(DEFAULT_HOME_FILTER)
    private val _searchQuery = MutableStateFlow("")
    private val _dismissedSuggestions = MutableStateFlow<Set<Long>>(emptySet())
    private val _refreshTrigger = MutableStateFlow(0)

    private val _uiState = MutableStateFlow(HomeUiState(greeting = formatGreeting("")))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        // Restore the last chosen filter before the first emission is shown.
        viewModelScope.launch {
            val saved = settingsDataStore.homeTimeFilter.first()
            _selectedFilter.value = parseHomeFilter(saved)
            observeEvents()
        }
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
                    dismissedSuggestionEvents = dismissedSuggestions,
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
                val (startMillis, endMillis) = EventDateUtils.getFilterRangeFloatingMillis(inputs.filter, today, zoneId)
                val startDate = EventDateUtils.toLocalDate(startMillis)
                val endDate = EventDateUtils.toLocalDate(endMillis)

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
                        val occurrence = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
                        event.isFavorite && !occurrence.isBefore(startDate) && !occurrence.isAfter(endDate)
                    }
                    .sortedWith(
                        compareBy<Event> { EventDateUtils.nextOccurrenceDate(it, today, zoneId) }
                            .thenBy { it.date }
                            .thenBy { it.title.lowercase() }
                    )
                    .take(6)

                val suggestionGroups = GreetingHelper.groupSuggestions(
                    GreetingHelper.buildSmartSuggestions(allEvents, today, zoneId, limit = Int.MAX_VALUE)
                        .filterNot { it.eventId in inputs.dismissedSuggestionEvents },
                    allEvents
                )

                HomeComputedState(
                    events = sortedEvents,
                    selectedFilter = inputs.filter,
                    greeting = formatGreeting(userName),
                    userName = userName,
                    searchQuery = inputs.searchQuery,
                    favoriteHighlights = favoriteHighlights,
                    suggestionGroups = suggestionGroups
                )
            }.flowOn(Dispatchers.Default).collect { computed ->
                _uiState.update { current ->
                    current.copy(
                        events = computed.events,
                        selectedFilter = computed.selectedFilter,
                        isLoading = false,
                        greeting = computed.greeting,
                        userName = computed.userName,
                        searchQuery = computed.searchQuery,
                        favoriteHighlights = computed.favoriteHighlights,
                        suggestionGroups = computed.suggestionGroups
                    )
                }
            }
        }
    }

    fun selectFilter(filter: TimeFilter) {
        _selectedFilter.value = filter
        viewModelScope.launch { settingsDataStore.setHomeTimeFilter(filter.name) }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun dismissSuggestionGroup(group: SuggestionGroup) {
        _dismissedSuggestions.update { it + group.eventId }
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
        val base = TimeOfDay.fromHour(hour).greeting
        val trimmedName = userName.trim()
        return if (trimmedName.isNotEmpty()) "$base, $trimmedName" else base
    }
}

internal val DEFAULT_HOME_FILTER = TimeFilter.FIFTEEN_DAYS

internal fun parseHomeFilter(saved: String?): TimeFilter =
    TimeFilter.entries.firstOrNull { it.name == saved } ?: DEFAULT_HOME_FILTER

/** "Asha", "Asha & Ravi", "Asha, Ravi + 3 more" */
internal fun joinNames(titles: List<String>): String = when (titles.size) {
    0 -> ""
    1 -> titles[0]
    2 -> "${titles[0]} & ${titles[1]}"
    else -> "${titles[0]}, ${titles[1]} + ${titles.size - 2} more"
}

/**
 * Richer header line for the selected filter. Names who is coming up instead of only counting:
 * "🎉 Today · Asha & Ravi", "Tomorrow · Asha", "15 moments · next: Asha in 3 days",
 * with a calm line when the window is empty. [events] are expected sorted by next occurrence;
 * [nextCountdown] is the countdown text for events.first() (e.g. "In 3 days").
 */
internal fun homeHeaderSubtitle(
    filter: TimeFilter,
    events: List<Event>,
    nextCountdown: String?
): String {
    val names = events.map { it.title.trim() }.filter { it.isNotEmpty() }
    val count = events.size
    val noun = if (count == 1) "moment" else "moments"
    return when (filter) {
        TimeFilter.TODAY ->
            if (count == 0) "A calm day — nothing planned today"
            else "🎉 Today · ${joinNames(names)}"
        TimeFilter.TOMORROW ->
            if (count == 0) "Nothing tomorrow — enjoy the quiet"
            else "Tomorrow · ${joinNames(names)}"
        TimeFilter.FIFTEEN_DAYS, TimeFilter.SIXTY_DAYS -> {
            val window = if (filter == TimeFilter.FIFTEEN_DAYS) "15" else "60"
            val first = names.firstOrNull()
            when {
                count == 0 -> "Nothing in the next $window days"
                first != null && !nextCountdown.isNullOrBlank() ->
                    "$count $noun in $window days · next: $first ${nextCountdown.trimEnd('!').replaceFirstChar { it.lowercase() }}"
                else -> "$count $noun in the next $window days"
            }
        }
    }
}

/** Subtitle matching the selected filter, e.g. "5 events in the next 15 days". */
internal fun homeSubtitle(filter: TimeFilter, count: Int): String {
    val noun = if (count == 1) "event" else "events"
    val amount = if (count == 0) "No" else count.toString()
    return when (filter) {
        TimeFilter.TODAY -> "$amount $noun today"
        TimeFilter.TOMORROW -> "$amount $noun tomorrow"
        TimeFilter.FIFTEEN_DAYS -> "$amount $noun in the next 15 days"
        TimeFilter.SIXTY_DAYS -> "$amount $noun in the next 60 days"
    }
}
