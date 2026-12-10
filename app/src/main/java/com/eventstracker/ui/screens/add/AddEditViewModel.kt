package com.eventstracker.ui.screens.add

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import androidx.lifecycle.SavedStateHandle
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
import com.eventstracker.domain.util.ReminderSelection
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class AddEditUiState(
    val title: String = "",
    val category: EventCategory = EventCategory.BIRTHDAY,
    val date: Long = EventDateUtils.toLocalEventMillis(LocalDate.now()),
    val notes: String = "",
    val isFavorite: Boolean = false,
    /** Minutes-before offsets chosen with the chips (0 = at event time), largest first. */
    val reminderOffsets: List<Int> = listOf(1440),
    /** Hourly nudges on the last day: NONE or an interval type. When set it overrides [reminderOffsets]. */
    val nudge: ReminderType = ReminderType.NONE,
    val repeatRule: RepeatRule = RepeatRule.YEARLY,
    val icon: String = "",
    val color: String = "",
    val customCategoryName: String = "",
    val contactPhone: String = "",
    /** Birth year to persist (BIRTHDAY only); from a picked contact, an edited event, or the checkbox. */
    val birthYear: Int? = null,
    val knowBirthYear: Boolean = false,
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
    @ApplicationContext private val context: Context,
    private val savedStateHandle: SavedStateHandle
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
        // Persist the in-progress form so it survives rotation / process death. Only after the initial
        // state (and any restored draft) is in place, so defaults never overwrite a saved draft.
        viewModelScope.launch {
            _uiState.collect { state -> if (baseline != null) saveDraft(state) }
        }
    }

    private fun saveDraft(s: AddEditUiState) {
        savedStateHandle[DRAFT_EVENT_ID] = editingEventId ?: 0L
        savedStateHandle[DRAFT_TITLE] = s.title
        savedStateHandle[DRAFT_CATEGORY] = s.category.name
        savedStateHandle[DRAFT_DATE] = s.date
        savedStateHandle[DRAFT_NOTES] = s.notes
        savedStateHandle[DRAFT_FAVORITE] = s.isFavorite
        savedStateHandle[DRAFT_OFFSETS] = s.reminderOffsets.toIntArray()
        savedStateHandle[DRAFT_NUDGE] = s.nudge.name
        savedStateHandle[DRAFT_REPEAT] = s.repeatRule.name
        savedStateHandle[DRAFT_ICON] = s.icon
        savedStateHandle[DRAFT_COLOR] = s.color
        savedStateHandle[DRAFT_CUSTOM_CATEGORY] = s.customCategoryName
        savedStateHandle[DRAFT_PHONE] = s.contactPhone
        savedStateHandle[DRAFT_BIRTH_YEAR] = s.birthYear
        savedStateHandle[DRAFT_KNOW_BIRTH_YEAR] = s.knowBirthYear
        savedStateHandle[DRAFT_HOUR] = s.hour
        savedStateHandle[DRAFT_MINUTE] = s.minute
        savedStateHandle[DRAFT_REPEAT_TOUCHED] = repeatRuleTouched
    }

    /** Overlays a draft saved by [saveDraft] (same event / new-event slot) on top of the loaded state. */
    private fun restoreDraft(state: AddEditUiState): AddEditUiState {
        val draftEventId = savedStateHandle.get<Long>(DRAFT_EVENT_ID) ?: return state
        if (draftEventId != (editingEventId ?: 0L)) return state
        val title = savedStateHandle.get<String>(DRAFT_TITLE) ?: return state
        repeatRuleTouched = savedStateHandle.get<Boolean>(DRAFT_REPEAT_TOUCHED) ?: repeatRuleTouched
        return state.copy(
            title = title,
            category = runCatching { EventCategory.valueOf(savedStateHandle.get<String>(DRAFT_CATEGORY).orEmpty()) }
                .getOrDefault(state.category),
            date = savedStateHandle.get<Long>(DRAFT_DATE) ?: state.date,
            notes = savedStateHandle.get<String>(DRAFT_NOTES) ?: state.notes,
            isFavorite = savedStateHandle.get<Boolean>(DRAFT_FAVORITE) ?: state.isFavorite,
            reminderOffsets = savedStateHandle.get<IntArray>(DRAFT_OFFSETS)?.toList() ?: state.reminderOffsets,
            nudge = runCatching { ReminderType.valueOf(savedStateHandle.get<String>(DRAFT_NUDGE).orEmpty()) }
                .getOrDefault(state.nudge),
            repeatRule = runCatching { RepeatRule.valueOf(savedStateHandle.get<String>(DRAFT_REPEAT).orEmpty()) }
                .getOrDefault(state.repeatRule),
            icon = savedStateHandle.get<String>(DRAFT_ICON) ?: state.icon,
            color = savedStateHandle.get<String>(DRAFT_COLOR) ?: state.color,
            customCategoryName = savedStateHandle.get<String>(DRAFT_CUSTOM_CATEGORY) ?: state.customCategoryName,
            contactPhone = savedStateHandle.get<String>(DRAFT_PHONE) ?: state.contactPhone,
            birthYear = savedStateHandle.get<Int>(DRAFT_BIRTH_YEAR),
            knowBirthYear = savedStateHandle.get<Boolean>(DRAFT_KNOW_BIRTH_YEAR) ?: state.knowBirthYear,
            hour = savedStateHandle.get<Int>(DRAFT_HOUR) ?: state.hour,
            minute = savedStateHandle.get<Int>(DRAFT_MINUTE) ?: state.minute
        )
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
                val localTime = EventDateUtils.toLocalDateTime(initialDate).toLocalTime()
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
                val selection = ReminderSelection.from(ReminderType.fromHours(defaultHours), emptyList())
                _uiState.update {
                    it.copy(
                        reminderOffsets = selection.offsetsMinutes,
                        nudge = selection.nudge,
                        isEditing = false,
                        isLoading = false
                    )
                }
                baseline = _uiState.value
                // Restore an in-progress draft (after rotation / process death); baseline stays the pristine state.
                val restored = restoreDraft(_uiState.value)
                if (restored != _uiState.value) _uiState.value = restored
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
                val localTime = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
                val selection = ReminderSelection.fromEvent(event)
                _uiState.update {
                    it.copy(
                        title = event.title,
                        category = event.category,
                        date = event.date,
                        notes = event.notes,
                        isFavorite = event.isFavorite,
                        reminderOffsets = selection.offsetsMinutes,
                        nudge = selection.nudge,
                        repeatRule = event.repeatRule,
                        icon = event.icon,
                        color = event.color,
                        customCategoryName = event.customCategoryName,
                        contactPhone = event.contactPhone,
                        birthYear = event.birthYear,
                        knowBirthYear = event.birthYear != null,
                        hour = localTime.hour,
                        minute = localTime.minute,
                        isLoading = false
                    )
                }
                baseline = _uiState.value
                val restored = restoreDraft(_uiState.value)
                if (restored != _uiState.value) _uiState.value = restored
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
            s.reminderOffsets != base.reminderOffsets || s.nudge != base.nudge || s.repeatRule != base.repeatRule ||
            s.icon != base.icon || s.color != base.color ||
            s.customCategoryName != base.customCategoryName ||
            s.contactPhone != base.contactPhone || s.birthYear != base.birthYear ||
            s.knowBirthYear != base.knowBirthYear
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
            state.copy(
                date = updatedMillis,
                birthYear = if (state.knowBirthYear) pastYearOrNull(localDate.year) else state.birthYear,
                error = null
            )
        }
    }

    /** "I know the birth year" checkbox: uses the picked date's year when it lies in the past. */
    fun setKnowBirthYear(know: Boolean) {
        _uiState.update { state ->
            val year = EventDateUtils.toLocalDate(state.date).year
            state.copy(
                knowBirthYear = know,
                birthYear = if (know) pastYearOrNull(year) else null
            )
        }
    }

    private fun pastYearOrNull(year: Int): Int? = year.takeIf { it < LocalDate.now().year }

    /** Fills name / phone / birthday from a contact chosen with the system contact picker. */
    fun applyPickedContact(contactUri: Uri) {
        viewModelScope.launch {
            val picked = withContext(Dispatchers.IO) {
                runCatching { readContact(contactUri) }.getOrNull()
            } ?: return@launch
            _uiState.update { state ->
                var next = state.copy(error = null)
                if (picked.name.isNotBlank()) next = next.copy(title = picked.name)
                if (picked.phone.isNotBlank()) next = next.copy(contactPhone = picked.phone)
                val birthday = picked.birthday
                if (birthday != null) {
                    val knownYear = birthday.year
                    val exactDate = if (knownYear != null) {
                        runCatching { LocalDate.of(knownYear, birthday.month, birthday.day) }.getOrNull()
                    } else {
                        null
                    }
                    val date = exactDate
                        ?: EventDateUtils.toLocalDate(EventDateUtils.birthdayBaseMillis(birthday))
                    val millis = EventDateUtils.toLocalEventMillis(date, state.hour, state.minute)
                    next = next.copy(
                        category = EventCategory.BIRTHDAY,
                        customCategoryName = "",
                        date = millis,
                        repeatRule = if (!state.isEditing && !repeatRuleTouched) RepeatRule.YEARLY else state.repeatRule,
                        birthYear = knownYear?.takeIf { exactDate != null && it < LocalDate.now().year },
                        knowBirthYear = knownYear != null && exactDate != null && knownYear < LocalDate.now().year
                    )
                }
                next
            }
        }
    }

    private data class PickedContact(
        val name: String,
        val phone: String,
        val birthday: EventDateUtils.ParsedContactDate?
    )

    private fun readContact(contactUri: Uri): PickedContact? {
        val resolver = context.contentResolver
        var contactId: String? = null
        var name = ""
        resolver.query(
            contactUri,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                contactId = cursor.getString(0)
                name = cursor.getString(1).orEmpty()
            }
        }
        val id = contactId ?: return null

        var phone = ""
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(id),
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) phone = cursor.getString(0).orEmpty().trim()
        }

        var birthday: EventDateUtils.ParsedContactDate? = null
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Event.START_DATE),
            "${ContactsContract.Data.CONTACT_ID} = ? AND ${ContactsContract.Data.MIMETYPE} = ? AND " +
                "${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(
                id,
                ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()
            ),
            null
        )?.use { cursor ->
            while (birthday == null && cursor.moveToNext()) {
                birthday = EventDateUtils.parseContactBirthday(cursor.getString(0).orEmpty())
            }
        }
        return PickedContact(name, phone, birthday)
    }

    fun updateNotes(notes: String) {
        _uiState.update { it.copy(notes = notes) }
    }

    fun toggleFavorite() {
        _uiState.update { it.copy(isFavorite = !it.isFavorite) }
    }

    /** Selects/deselects a "minutes before" reminder offset (max [ReminderSelection.MAX_OFFSETS]). */
    fun toggleReminderOffset(minutes: Int) {
        _uiState.update { state ->
            val current = state.reminderOffsets
            when {
                minutes in current -> state.copy(reminderOffsets = current - minutes, error = null)
                current.size >= ReminderSelection.MAX_OFFSETS ->
                    state.copy(error = "You can add up to ${ReminderSelection.MAX_OFFSETS} reminders")
                else -> state.copy(
                    reminderOffsets = (current + minutes).distinct().sortedDescending(),
                    error = null
                )
            }
        }
    }

    fun setNudge(type: ReminderType) {
        _uiState.update { it.copy(nudge = if (type.isInterval) type else ReminderType.NONE) }
    }

    fun saveEvent() {
        val state = _uiState.value
        if (state.isSaving) return
        val selection = ReminderSelection(state.reminderOffsets, state.nudge)

        if (state.title.isBlank()) {
            _uiState.update { it.copy(error = "Event name is required") }
            return
        }

        if (editingEventId != null && loadedEvent == null) {
            _uiState.update { it.copy(error = "Event not found") }
            return
        }

        if (state.repeatRule == RepeatRule.NONE &&
            // state.date is floating; compare against the current wall-clock time encoded the same way.
            state.date < EventDateUtils.instantToFloatingMillis(System.currentTimeMillis()) &&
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
                        reminderType = selection.toReminderType(),
                        reminderOffsetsMinutes = selection.toStoredOffsets(),
                        icon = state.icon.trim(),
                        color = state.color.trim(),
                        repeatRule = state.repeatRule,
                        customCategoryName = state.customCategoryName.trim(),
                        contactPhone = state.contactPhone.trim(),
                        birthYear = resolvedBirthYear(state)
                    )
                } else {
                    Event(
                        title = state.title.trim(),
                        category = state.category,
                        date = state.date,
                        notes = state.notes.trim(),
                        isFavorite = state.isFavorite,
                        reminderType = selection.toReminderType(),
                        reminderOffsetsMinutes = selection.toStoredOffsets(),
                        icon = state.icon.trim(),
                        color = state.color.trim(),
                        source = "manual",
                        repeatRule = state.repeatRule,
                        customCategoryName = state.customCategoryName.trim(),
                        contactPhone = state.contactPhone.trim(),
                        birthYear = resolvedBirthYear(state)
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

    private fun resolvedBirthYear(state: AddEditUiState): Int? =
        state.birthYear.takeIf { state.category == EventCategory.BIRTHDAY && state.customCategoryName.isBlank() }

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

    private companion object {
        const val DRAFT_EVENT_ID = "draft_event_id"
        const val DRAFT_TITLE = "draft_title"
        const val DRAFT_CATEGORY = "draft_category"
        const val DRAFT_DATE = "draft_date"
        const val DRAFT_NOTES = "draft_notes"
        const val DRAFT_FAVORITE = "draft_favorite"
        const val DRAFT_OFFSETS = "draft_offsets"
        const val DRAFT_NUDGE = "draft_nudge"
        const val DRAFT_REPEAT = "draft_repeat"
        const val DRAFT_ICON = "draft_icon"
        const val DRAFT_COLOR = "draft_color"
        const val DRAFT_CUSTOM_CATEGORY = "draft_custom_category"
        const val DRAFT_PHONE = "draft_phone"
        const val DRAFT_BIRTH_YEAR = "draft_birth_year"
        const val DRAFT_KNOW_BIRTH_YEAR = "draft_know_birth_year"
        const val DRAFT_HOUR = "draft_hour"
        const val DRAFT_MINUTE = "draft_minute"
        const val DRAFT_REPEAT_TOUCHED = "draft_repeat_touched"
    }
}
