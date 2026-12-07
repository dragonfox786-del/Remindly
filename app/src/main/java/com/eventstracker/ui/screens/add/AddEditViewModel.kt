package com.eventstracker.ui.screens.add

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.CustomCategory
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class AddEditUiState(
    val title: String = "",
    val category: EventCategory = EventCategory.BIRTHDAY,
    val date: Long = EventDateUtils.toLocalEventMillis(LocalDate.now()),
    val notes: String = "",
    val isFavorite: Boolean = false,
    val reminderType: ReminderType = ReminderType.DEFAULT,
    val repeatRule: RepeatRule = RepeatRule.YEARLY,
    val icon: String = "",
    val color: String = "",
    val customCategoryName: String = "",
    val contactPhone: String = "",
    val customCategories: List<CustomCategory> = emptyList(),
    val hour: Int = 9,
    val minute: Int = 0,
    val isEditing: Boolean = false,
    val isSaving: Boolean = false,
    val isSaved: Boolean = false,
    val error: String? = null,
    val isLoading: Boolean = false
)

@HiltViewModel
class AddEditViewModel @Inject constructor(
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager,
    private val settingsDataStore: SettingsDataStore,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddEditUiState())
    val uiState: StateFlow<AddEditUiState> = _uiState.asStateFlow()

    private var editingEventId: Long? = null
    private var loadedEvent: Event? = null
    private var isInitialized: Boolean = false
    private var repeatRuleTouched: Boolean = false
    private var categoriesJob: Job? = null
    private var baseline: AddEditUiState? = null

    init {
        observeCustomCategories()
    }

    private fun observeCustomCategories() {
        if (categoriesJob != null) return
        categoriesJob = viewModelScope.launch {
            eventRepository.getCustomCategories().collect { categories ->
                _uiState.update { it.copy(customCategories = categories) }
            }
        }
    }

    fun loadEvent(eventId: Long?, initialDateMillis: Long? = null) {
        observeCustomCategories()

        if (eventId == null || eventId <= 0L) {
            if (isInitialized) return
            isInitialized = true
            repeatRuleTouched = false

            val initialDate = initialDateMillis?.takeIf { it > 0L }
            if (initialDate != null) {
                val localTime = Instant.ofEpochMilli(initialDate)
                    .atZone(ZoneId.systemDefault())
                    .toLocalTime()
                _uiState.update {
                    it.copy(
                        date = initialDate,
                        hour = localTime.hour,
                        minute = localTime.minute
                    )
                }
            }

            viewModelScope.launch {
                val defaultHours = settingsDataStore.defaultReminderHours.first()
                _uiState.update {
                    it.copy(
                        reminderType = ReminderType.fromHours(defaultHours),
                        isEditing = false,
                        isLoading = false
                    )
                }
                baseline = _uiState.value
            }
            return
        }

        if (isInitialized && editingEventId == eventId) return
        isInitialized = true
        editingEventId = eventId
        _uiState.update { it.copy(isLoading = true, isEditing = true, error = null) }

        viewModelScope.launch {
            val event = eventRepository.getEventById(eventId)
            if (event != null) {
                loadedEvent = event
                repeatRuleTouched = true
                val localTime = Instant.ofEpochMilli(event.date)
                    .atZone(ZoneId.systemDefault())
                    .toLocalTime()
                _uiState.update {
                    it.copy(
                        title = event.title,
                        category = event.category,
                        date = event.date,
                        notes = event.notes,
                        isFavorite = event.isFavorite,
                        reminderType = event.reminderType,
                        repeatRule = event.repeatRule,
                        icon = event.icon,
                        color = event.color,
                        customCategoryName = event.customCategoryName,
                        contactPhone = event.contactPhone,
                        hour = localTime.hour,
                        minute = localTime.minute,
                        isLoading = false
                    )
                }
                baseline = _uiState.value
            } else {
                _uiState.update { it.copy(isLoading = false, error = "Event not found") }
            }
        }
    }

    fun hasUnsavedChanges(): Boolean {
        val base = baseline ?: return false
        val s = _uiState.value
        return s.title != base.title || s.category != base.category || s.date != base.date ||
            s.notes != base.notes || s.isFavorite != base.isFavorite ||
            s.reminderType != base.reminderType || s.repeatRule != base.repeatRule ||
            s.icon != base.icon || s.color != base.color ||
            s.customCategoryName != base.customCategoryName ||
            s.contactPhone != base.contactPhone
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(title = title, error = null) }
    }

    fun updateCategory(category: EventCategory) {
        _uiState.update { state ->
            val nextRepeatRule = if (!state.isEditing && !repeatRuleTouched) {
                RepeatRule.defaultFor(category)
            } else {
                state.repeatRule
            }
            // Only clear icon/color that came from a previously selected custom category.
            val previousCustom = state.customCategories.firstOrNull {
                state.customCategoryName.isNotBlank() &&
                    it.name.equals(state.customCategoryName, ignoreCase = true)
            }
            val nextIcon = if (previousCustom != null && state.icon == previousCustom.icon) "" else state.icon
            val nextColor = if (previousCustom != null && state.color.equals(previousCustom.colorHex, ignoreCase = true)) "" else state.color
            state.copy(
                category = category,
                customCategoryName = "",
                icon = nextIcon,
                color = nextColor,
                repeatRule = nextRepeatRule
            )
        }
    }

    fun selectCustomCategory(customCategory: CustomCategory) {
        _uiState.update { state ->
            val nextRepeatRule = if (!state.isEditing && !repeatRuleTouched) {
                RepeatRule.defaultFor(EventCategory.OTHER)
            } else {
                state.repeatRule
            }
            state.copy(
                category = EventCategory.OTHER,
                customCategoryName = customCategory.name,
                icon = customCategory.icon,
                color = customCategory.colorHex,
                repeatRule = nextRepeatRule
            )
        }
    }

    fun createCustomCategory(name: String, icon: String, colorHex: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        val resolvedIcon = icon.trim().ifBlank { EventCategory.OTHER.emoji }
        val resolvedColor = colorHex.trim()
        viewModelScope.launch {
            val existingNames = eventRepository.getCustomCategoriesOnce()
            if (existingNames.any { it.name.trim().equals(trimmedName, ignoreCase = true) }) {
                _uiState.update { it.copy(error = "A category named \"$trimmedName\" already exists") }
                return@launch
            }
            val category = CustomCategory(
                name = trimmedName,
                icon = resolvedIcon,
                colorHex = resolvedColor
            )
            val insertedId = eventRepository.insertCustomCategory(category)
            selectCustomCategory(category.copy(id = insertedId))
        }
    }

    fun updateRepeatRule(repeatRule: RepeatRule) {
        repeatRuleTouched = true
        _uiState.update { it.copy(repeatRule = repeatRule) }
    }

    fun updateIcon(icon: String) {
        _uiState.update { it.copy(icon = icon) }
    }

    fun updateColor(color: String) {
        _uiState.update { it.copy(color = color) }
    }

    fun updateContactPhone(contactPhone: String) {
        _uiState.update { it.copy(contactPhone = contactPhone) }
    }

    fun updateTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        _uiState.update { state ->
            val localDate = EventDateUtils.toLocalDate(state.date)
            val updatedMillis = EventDateUtils.toLocalEventMillis(localDate, safeHour, safeMinute)
            state.copy(
                hour = safeHour,
                minute = safeMinute,
                date = updatedMillis,
                error = null
            )
        }
    }

    fun updateDate(dateMillis: Long) {
        _uiState.update { state ->
            val localDate = EventDateUtils.toLocalDate(dateMillis)
            val updatedMillis = EventDateUtils.toLocalEventMillis(localDate, state.hour, state.minute)
            state.copy(date = updatedMillis, error = null)
        }
    }

    fun updateNotes(notes: String) {
        _uiState.update { it.copy(notes = notes) }
    }

    fun toggleFavorite() {
        _uiState.update { it.copy(isFavorite = !it.isFavorite) }
    }

    fun updateReminderType(reminderType: ReminderType) {
        _uiState.update { it.copy(reminderType = reminderType) }
    }

    fun saveEvent() {
        val state = _uiState.value
        if (state.isSaving) return

        if (state.title.isBlank()) {
            _uiState.update { it.copy(error = "Event name is required") }
            return
        }

        if (editingEventId != null && loadedEvent == null) {
            _uiState.update { it.copy(error = "Event not found") }
            return
        }

        if (state.repeatRule == RepeatRule.NONE &&
            state.date < System.currentTimeMillis() &&
            state.date != loadedEvent?.date
        ) {
            _uiState.update { it.copy(error = "This one-time event is in the past") }
            return
        }

        _uiState.update { it.copy(isSaving = true, error = null) }

        viewModelScope.launch {
            try {
                val existing = loadedEvent
                val event = if (existing != null) {
                    existing.copy(
                        title = state.title.trim(),
                        category = state.category,
                        date = state.date,
                        notes = state.notes.trim(),
                        isFavorite = state.isFavorite,
                        reminderType = state.reminderType,
                        icon = state.icon.trim(),
                        color = state.color.trim(),
                        repeatRule = state.repeatRule,
                        customCategoryName = state.customCategoryName.trim(),
                        contactPhone = state.contactPhone.trim()
                    )
                } else {
                    Event(
                        title = state.title.trim(),
                        category = state.category,
                        date = state.date,
                        notes = state.notes.trim(),
                        isFavorite = state.isFavorite,
                        reminderType = state.reminderType,
                        icon = state.icon.trim(),
                        color = state.color.trim(),
                        source = "manual",
                        repeatRule = state.repeatRule,
                        customCategoryName = state.customCategoryName.trim(),
                        contactPhone = state.contactPhone.trim()
                    )
                }

                val savedId = if (existing != null) {
                    eventRepository.updateEvent(event)
                    existing.id
                } else {
                    eventRepository.insertEvent(event)
                }

                val savedEvent = event.copy(id = savedId)
                reminderScheduler.scheduleReminder(savedEvent)
                countdownNotificationManager.refreshCountdowns()
                EventWidget.updateAllWidgets(context)

                _uiState.update { it.copy(isSaving = false, isSaved = true) }
            } catch (_: Exception) {
                _uiState.update { it.copy(isSaving = false, error = "Failed to save event") }
            }
        }
    }

    fun deleteEvent() {
        editingEventId?.let { id ->
            viewModelScope.launch {
                try {
                    reminderScheduler.cancelAllForEvent(id)
                    countdownNotificationManager.cancelCountdownForEvent(id)
                    eventRepository.deleteEventById(id)
                    countdownNotificationManager.refreshCountdowns()
                    EventWidget.updateAllWidgets(context)
                    _uiState.update { it.copy(isSaved = true) }
                } catch (_: Exception) {
                    _uiState.update { it.copy(error = "Failed to delete event") }
                }
            }
        }
    }
}
