package com.eventstracker.ui.screens.add

import com.eventstracker.security.rememberSensitiveAction
import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.eventstracker.ui.permissions.PermissionHelper
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.ReminderSelection
import com.eventstracker.domain.util.ReminderTriggers
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.lerp
import com.eventstracker.ui.components.ParticleStyle
import com.eventstracker.ui.components.celebrate
import kotlinx.coroutines.delay
import com.eventstracker.ui.components.AccentTile
import com.eventstracker.ui.components.EventCard
import com.eventstracker.domain.model.Event
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.eventstracker.ui.components.EditorialEyebrow
import com.eventstracker.ui.components.BlobShape
import com.eventstracker.ui.components.rememberHaptics
import com.eventstracker.ui.components.HeaderIconButton
import com.eventstracker.ui.components.RemindlyMotion
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.components.rememberCategoryPalette
import com.eventstracker.ui.theme.EVENT_PRESET_COLORS
import com.eventstracker.ui.theme.EVENT_PRESET_ICONS
import com.eventstracker.ui.theme.FavoriteGold
import com.eventstracker.ui.theme.parseHexColor
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val REMINDER_PRESET_MINUTES = listOf(0, 1440, 2880, 10080, 20160, 43200)

private val NUDGE_OPTIONS = listOf(
    ReminderType.NONE,
    ReminderType.TWO_HOURS,
    ReminderType.THREE_HOURS,
    ReminderType.SIX_HOURS,
    ReminderType.TWELVE_HOURS
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditEventScreen(
    eventId: Long?,
    initialDateMillis: Long? = null,
    onNavigateBack: () -> Unit,
    viewModel: AddEditViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val animationsEnabled = rememberAnimationsEnabled()
    var deleting by remember { mutableStateOf(false) }

    val authorize = rememberSensitiveAction()
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (viewModel.hasUnsavedChanges()) showDiscardDialog = true else onNavigateBack()
    }
    BackHandler(enabled = !uiState.isSaving, onBack = requestBack)
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showCreateCategoryDialog by rememberSaveable { mutableStateOf(false) }

    val is24Hour = DateFormat.is24HourFormat(context)
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()) }
    val timeFormatter = remember(is24Hour) {
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", Locale.getDefault())
    }

    val pickContactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri -> if (uri != null) viewModel.applyPickedContact(uri) }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) pickContactLauncher.launch(null) }
    val onPickContact: () -> Unit = {
        if (PermissionHelper.hasContactsPermission(context)) {
            pickContactLauncher.launch(null)
        } else {
            contactsPermissionLauncher.launch(PermissionHelper.contactsPermission)
        }
    }

    LaunchedEffect(eventId, initialDateMillis) {
        viewModel.loadEvent(eventId, initialDateMillis)
    }

    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            if (deleting) {
                onNavigateBack()
            } else {
                // Let the save button finish morphing into a check before leaving.
                haptics.confirm()
                delay(450)
                onNavigateBack()
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("You have unsaved changes that will be lost.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onNavigateBack()
                    }
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing")
                }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Event") },
            text = { Text("Are you sure you want to delete this event?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        authorize("Delete event") {
                            haptics.reject()
                            deleting = true
                            viewModel.deleteEvent()
                            showDeleteDialog = false
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = EventDateUtils.localEventMillisToDatePickerUtcMillis(uiState.date)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtcMillis ->
                            viewModel.updateDate(
                                EventDateUtils.datePickerUtcMillisToLocalEventMillis(
                                    utcMillis = selectedUtcMillis,
                                    hour = uiState.hour,
                                    minute = uiState.minute
                                )
                            )
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.hour.coerceIn(0, 23),
            initialMinute = uiState.minute.coerceIn(0, 59),
            is24Hour = is24Hour
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateTime(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCreateCategoryDialog) {
        CreateCustomCategoryDialog(
            onDismiss = { showCreateCategoryDialog = false },
            onCreate = { name, icon, colorHex ->
                viewModel.createCustomCategory(name, icon, colorHex)
                showCreateCategoryDialog = false
            }
        )
    }

    Scaffold(
        modifier = Modifier.celebrate(
            active = uiState.isSaved && !deleting && !uiState.isEditing,
            style = ParticleStyle.Confetti,
            particleCount = 36,
            durationMillis = 1_800
        ),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    val saveDone = uiState.isSaved && !deleting
                    val morph by animateFloatAsState(
                        targetValue = if (saveDone) 1f else 0f,
                        animationSpec = tween(durationMillis = if (animationsEnabled) RemindlyMotion.Standard else 0),
                        label = "saveMorph"
                    )
                    val checkScale by animateFloatAsState(
                        targetValue = if (saveDone) 1f else 0f,
                        animationSpec = if (animationsEnabled) spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow) else tween(0),
                        label = "saveCheck"
                    )
                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Button(
                            onClick = {
                                if (!uiState.isSaving && !uiState.isSaved) {
                                    haptics.tick()
                                    viewModel.saveEvent()
                                }
                            },
                            enabled = !uiState.isSaving,
                            modifier = Modifier
                                .width(lerp(maxWidth, 56.dp, morph))
                                .height(56.dp),
                            shape = RoundedCornerShape(lerp(20.dp, 28.dp, morph)),
                            contentPadding = PaddingValues(horizontal = if (saveDone) 0.dp else 24.dp)
                        ) {
                            if (saveDone) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Saved",
                                    modifier = Modifier
                                        .size(28.dp)
                                        .graphicsLayer {
                                            scaleX = checkScale
                                            scaleY = checkScale
                                        }
                                )
                            } else if (uiState.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (uiState.isEditing) "Update Event" else "Save Event",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HeaderIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = requestBack
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EditorialEyebrow(
                        text = if (uiState.isEditing) "Update the details" else "Make a new memory"
                    )
                    Text(
                        text = if (uiState.isEditing) "Edit event" else "New event",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (uiState.isEditing) {
                    HeaderIconButton(
                        icon = Icons.Default.Delete,
                        contentDescription = "Delete",
                        onClick = { showDeleteDialog = true },
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                }
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val formattedDate = remember(uiState.date) {
                    EventDateUtils.toLocalDate(uiState.date).format(dateFormatter)
                }
                val formattedTime = remember(uiState.hour, uiState.minute, timeFormatter) {
                    LocalTime.of(
                        uiState.hour.coerceIn(0, 23),
                        uiState.minute.coerceIn(0, 59)
                    ).format(timeFormatter)
                }
                val defaultEmoji = uiState.category.emoji

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                if (uiState.error != null && uiState.title.isNotBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.error!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }

                EventPreviewCard(
                    title = uiState.title,
                    category = uiState.category,
                    date = uiState.date,
                    notes = uiState.notes,
                    isFavorite = uiState.isFavorite,
                    reminderType = ReminderSelection(uiState.reminderOffsets, uiState.nudge).toReminderType(),
                    reminderOffsets = ReminderSelection(uiState.reminderOffsets, uiState.nudge).toStoredOffsets(),
                    repeatRule = uiState.repeatRule,
                    icon = uiState.icon,
                    color = uiState.color,
                    customCategoryName = uiState.customCategoryName,
                    contactPhone = uiState.contactPhone,
                    birthYear = uiState.birthYear
                )

                FormSection(title = "The moment", icon = Icons.Default.AutoAwesome) {
                    OutlinedTextField(
                        value = uiState.title,
                        onValueChange = { viewModel.updateTitle(it) },
                        label = { Text("Event Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        isError = uiState.error != null && uiState.title.isBlank(),
                        supportingText = if (uiState.error != null && uiState.title.isBlank()) {
                            { Text(uiState.error!!) }
                        } else {
                            null
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    FilledTonalButton(
                        onClick = onPickContact,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Pick from contacts")
                    }
                }

                // Category & Custom Categories
                FormSection(title = "Category", icon = Icons.AutoMirrored.Filled.Label) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EventCategory.entries.forEach { category ->
                            // Deterministic pastel per category; selected chip
                            // is the soft pastel surface with its deep ink.
                            val palette = rememberCategoryPalette(category)
                            FilterChip(
                                selected = uiState.category == category && uiState.customCategoryName.isBlank(),
                                onClick = { haptics.tick(); viewModel.updateCategory(category) },
                                label = { Text("${category.emoji} ${category.displayName}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.soft,
                                    selectedLabelColor = palette.onSoft
                                )
                            )
                        }
                        uiState.customCategories.forEach { customCategory ->
                            val isSelected = uiState.customCategoryName.equals(
                                customCategory.name,
                                ignoreCase = true
                            )
                            val accent = parseHexColor(
                                customCategory.colorHex,
                                MaterialTheme.colorScheme.primary
                            )
                            val labelIcon = customCategory.icon.ifBlank { EventCategory.OTHER.emoji }
                            FilterChip(
                                selected = isSelected,
                                onClick = { haptics.tick(); viewModel.selectCustomCategory(customCategory) },
                                label = { Text("$labelIcon ${customCategory.name}") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.2f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                        if (uiState.customCategoryName.isNotBlank() &&
                            uiState.customCategories.none {
                                it.name.equals(uiState.customCategoryName, ignoreCase = true)
                            }
                        ) {
                            FilterChip(
                                selected = true,
                                onClick = { },
                                label = {
                                    Text("${uiState.icon.ifBlank { EventCategory.OTHER.emoji }} ${uiState.customCategoryName}")
                                }
                            )
                        }
                        AssistChip(
                            onClick = { haptics.tick(); showCreateCategoryDialog = true },
                            label = { Text("+ New Category") }
                        )
                    }

                    if (uiState.category == EventCategory.BIRTHDAY && uiState.customCategoryName.isBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setKnowBirthYear(!uiState.knowBirthYear) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = uiState.knowBirthYear,
                                onCheckedChange = { viewModel.setKnowBirthYear(it) }
                            )
                            Text(
                                text = if (uiState.birthYear != null) {
                                    "I know the birth year (${uiState.birthYear})"
                                } else {
                                    "I know the birth year"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Date & Time + Repeat
                FormSection(title = "When", icon = Icons.Default.Schedule) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.weight(1.3f),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "DATE",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            letterSpacing = 1.1.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.CalendarMonth,
                                        contentDescription = "Select Date",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = formattedDate,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = { showTimePicker = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "TIME",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            letterSpacing = 1.1.sp
                                        ),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = "Select Time",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = formattedTime,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "REPEATS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.1.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RepeatRule.entries.forEach { rule ->
                            FilterChip(
                                selected = uiState.repeatRule == rule,
                                onClick = { haptics.tick(); viewModel.updateRepeatRule(rule) },
                                label = { Text(rule.displayName) }
                            )
                        }
                    }
                }

                // Icon & Accent Color
                FormSection(title = "Style", icon = Icons.Default.Palette) {
                    Text(
                        text = "ICON",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.1.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = uiState.icon.isBlank(),
                            onClick = { haptics.tick(); viewModel.updateIcon("") },
                            label = { Text("$defaultEmoji Default") }
                        )
                        EVENT_PRESET_ICONS.forEach { emoji ->
                            val isSelected = uiState.icon == emoji
                            Surface(
                                shape = BlobShape(lobes = 8, amplitude = 0.06f),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = if (isSelected) {
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(BlobShape(lobes = 8, amplitude = 0.06f))
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { haptics.tick(); viewModel.updateIcon(emoji) }
                                    )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = emoji,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }
                    }

                // Color Swatch Picker
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = "ACCENT COLOR",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 1.1.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = uiState.color.isBlank(),
                            onClick = { haptics.tick(); viewModel.updateColor("") },
                            label = { Text("Default") }
                        )
                        EVENT_PRESET_COLORS.forEach { (hex, colorName) ->
                            val swatchColor = parseHexColor(hex, MaterialTheme.colorScheme.primary)
                            val isSelected = uiState.color.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(BlobShape(lobes = 8, amplitude = 0.07f))
                                    .background(swatchColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                width = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                shape = BlobShape(lobes = 8, amplitude = 0.07f)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .semantics { contentDescription = colorName }
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { haptics.tick(); viewModel.updateColor(hex) }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected $colorName",
                                        tint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Contact Phone & Notes
                FormSection(title = "Details", icon = Icons.Default.Phone) {
                    OutlinedTextField(
                        value = uiState.contactPhone,
                        onValueChange = { viewModel.updateContactPhone(it) },
                        label = { Text("Contact Phone (optional)") },
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = uiState.notes,
                        onValueChange = { viewModel.updateNotes(it) },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        maxLines = 5,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                }

                // Reminder Frequency + Favorite
                FormSection(title = "Reminders", icon = Icons.Default.Notifications) {
                    ReminderPicker(
                        selectedOffsets = uiState.reminderOffsets,
                        nudge = uiState.nudge,
                        onToggleOffset = { haptics.tick(); viewModel.toggleReminderOffset(it) },
                        onNudgeChange = { haptics.tick(); viewModel.setNudge(it) }
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    Spacer(modifier = Modifier.height(14.dp))

                // Favorite Countdown Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = uiState.isFavorite,
                            role = Role.Switch,
                            onValueChange = { haptics.tick(); viewModel.toggleFavorite() }
                        )
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = if (uiState.isFavorite) {
                                FavoriteGold.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = if (uiState.isFavorite) {
                                        FavoriteGold
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Favorite Countdown",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Pin live countdown notification & priority",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = uiState.isFavorite,
                        onCheckedChange = null
                    )
                }

                }
                }
            }
        }
    }
}

/**
 * Live, non-interactive preview of the event as it will appear in lists. Built from the current
 * form state and rendered with the real [EventCard]; a transparent overlay swallows all touches.
 */
@Composable
private fun EventPreviewCard(
    title: String,
    category: EventCategory,
    date: Long,
    notes: String,
    isFavorite: Boolean,
    reminderType: ReminderType,
    reminderOffsets: List<Int>,
    repeatRule: RepeatRule,
    icon: String,
    color: String,
    customCategoryName: String,
    contactPhone: String,
    birthYear: Int?
) {
    val previewEvent = remember(
        title, category, date, notes, isFavorite, reminderType, reminderOffsets, repeatRule,
        icon, color, customCategoryName, contactPhone, birthYear
    ) {
        Event(
            id = -1L,
            title = title.trim().ifBlank { "Event name" },
            category = category,
            date = date,
            notes = notes.trim(),
            isFavorite = isFavorite,
            reminderType = reminderType,
            reminderOffsetsMinutes = reminderOffsets,
            icon = icon.trim(),
            color = color.trim(),
            repeatRule = repeatRule,
            customCategoryName = customCategoryName.trim(),
            contactPhone = contactPhone.trim(),
            birthYear = birthYear.takeIf { category == EventCategory.BIRTHDAY && customCategoryName.isBlank() }
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "PREVIEW",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Box(modifier = Modifier.fillMaxWidth().clearAndSetSemantics { }) {
            EventCard(
                event = previewEvent,
                onClick = {},
                onFavoriteClick = {},
                onDeleteClick = null,
                onSendWishesClick = null
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderPicker(
    selectedOffsets: List<Int>,
    nudge: ReminderType,
    onToggleOffset: (Int) -> Unit,
    onNudgeChange: (ReminderType) -> Unit
) {
    var showCustomDialog by rememberSaveable { mutableStateOf(false) }
    val nudgeActive = nudge != ReminderType.NONE
    val chipOffsets = remember(selectedOffsets) {
        (REMINDER_PRESET_MINUTES + selectedOffsets.filter { it !in REMINDER_PRESET_MINUTES }.sortedDescending())
            .distinct()
    }

    Text(
        text = "REMIND ME",
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        chipOffsets.forEach { minutes ->
            FilterChip(
                selected = minutes in selectedOffsets,
                onClick = { onToggleOffset(minutes) },
                enabled = !nudgeActive,
                label = { Text(ReminderTriggers.offsetLabel(minutes)) }
            )
        }
        AssistChip(
            onClick = { showCustomDialog = true },
            enabled = !nudgeActive,
            label = { Text("Custom\u2026") }
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Text(
        text = when {
            nudgeActive -> "Hourly nudges are on, so the reminders above are paused."
            selectedOffsets.isEmpty() -> "No reminder"
            else -> "Pick up to ${ReminderSelection.MAX_OFFSETS} reminders."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = "HOURLY NUDGES ON THE LAST DAY",
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.1.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        NUDGE_OPTIONS.forEach { option ->
            FilterChip(
                selected = nudge == option,
                onClick = { onNudgeChange(option) },
                label = { Text(if (option == ReminderType.NONE) "Off" else "Every ${option.hours}h") }
            )
        }
    }

    if (showCustomDialog) {
        CustomReminderDialog(
            onDismiss = { showCustomDialog = false },
            onConfirm = { minutes ->
                showCustomDialog = false
                if (minutes !in selectedOffsets) onToggleOffset(minutes)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomReminderDialog(
    onDismiss: () -> Unit,
    onConfirm: (minutes: Int) -> Unit
) {
    var amountText by rememberSaveable { mutableStateOf("") }
    var unitMinutes by rememberSaveable { mutableStateOf(1440) }
    val units = listOf("Hours" to 60, "Days" to 1440, "Weeks" to 10080)
    val amount = amountText.toIntOrNull()
    val totalMinutes = amount?.let { it.toLong() * unitMinutes }
    val isValid = totalMinutes != null && totalMinutes in 1L..525_600L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom reminder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { value -> amountText = value.filter { it.isDigit() }.take(4) },
                    label = { Text("Amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    units.forEach { (label, minutes) ->
                        FilterChip(
                            selected = unitMinutes == minutes,
                            onClick = { unitMinutes = minutes },
                            label = { Text(label) }
                        )
                    }
                }
                Text(
                    text = "before the event",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = { onConfirm(totalMinutes!!.toInt()) }
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun FormSection(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.82f)
        ),
        shadowElevation = 0.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 17.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AccentTile(
                    icon = icon,
                    size = 36.dp,
                    corner = 12.dp
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = (-0.15).sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateCustomCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, icon: String, colorHex: String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var selectedIcon by rememberSaveable { mutableStateOf(EVENT_PRESET_ICONS.getOrElse(2) { "🎉" }) }
    var selectedColor by rememberSaveable { mutableStateOf(EVENT_PRESET_COLORS.first().first) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Custom Category") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EVENT_PRESET_ICONS.forEach { emoji ->
                        val isSelected = selectedIcon == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                            border = if (isSelected) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { selectedIcon = emoji }
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }

                Text(
                    text = "Color",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EVENT_PRESET_COLORS.forEach { (hex, colorName) ->
                        val swatchColor = parseHexColor(hex, MaterialTheme.colorScheme.primary)
                        val isSelected = selectedColor.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            shape = CircleShape
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .semantics { contentDescription = colorName }
                                .selectable(
                                    selected = isSelected,
                                    role = Role.RadioButton,
                                    onClick = { selectedColor = hex }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected $colorName",
                                    tint = if (swatchColor.luminance() > 0.5f) Color.Black else Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), selectedIcon, selectedColor) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
