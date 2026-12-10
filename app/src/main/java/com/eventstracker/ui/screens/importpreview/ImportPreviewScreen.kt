package com.eventstracker.ui.screens.importpreview

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eventstracker.data.calendar.CalendarEventCandidate
import com.eventstracker.data.calendar.DeviceCalendar
import com.eventstracker.data.contacts.ContactCandidate
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.ui.components.AccentTile
import com.eventstracker.ui.components.CategoryColor
import com.eventstracker.ui.components.EditorialEyebrow
import com.eventstracker.ui.components.HeaderIconButton
import com.eventstracker.ui.permissions.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Selective import preview screen for contacts birthdays/anniversaries and device calendar events.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPreviewScreen(
    source: String,
    onNavigateBack: () -> Unit,
    viewModel: ImportPreviewViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnNavigateBack by rememberUpdatedState(onNavigateBack)
    var deniedOnce by rememberSaveable(source) { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()) }
    val dateTimeFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a", Locale.getDefault()) }

    LaunchedEffect(source) {
        viewModel.initialize(source)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            deniedOnce = true
        }
        viewModel.onPermissionResult(granted)
    }

    LaunchedEffect(uiState.snackbarMessage, uiState.importCompleted) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        val snackbarJob = launch {
            snackbarHostState.showSnackbar(message)
        }
        if (uiState.importCompleted) {
            delay(1100L)
            snackbarJob.cancel()
            viewModel.consumeSnackbarMessage()
            currentOnNavigateBack()
        } else {
            snackbarJob.join()
            viewModel.consumeSnackbarMessage()
        }
    }

    val totalCandidatesCount = when (uiState.source) {
        ImportSource.CONTACTS -> uiState.contactCandidates.size
        ImportSource.CALENDAR -> uiState.calendarCandidates.size
    }
    val hasNothingToImport = uiState.eligibleCount == 0

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (uiState.hasPermission && !uiState.isLoading && totalCandidatesCount > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.82f)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.importSelected() },
                            enabled = !hasNothingToImport &&
                                uiState.selectedCount > 0 &&
                                !uiState.isImporting &&
                                !uiState.isScanning &&
                                !uiState.importCompleted,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        ) {
                            if (uiState.isImporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Importing...")
                            } else {
                                Text(
                                    if (hasNothingToImport) {
                                        "Nothing new to import"
                                    } else if (uiState.source == ImportSource.CONTACTS &&
                                        uiState.contactCandidates.none { !it.alreadyImported && !it.isUpdate }
                                    ) {
                                        "Update Selected (${uiState.selectedCount})"
                                    } else {
                                        "Import Selected (${uiState.selectedCount})"
                                    }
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
                    onClick = onNavigateBack
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    EditorialEyebrow(text = "Bring your people in")
                    Text(
                        text = when (uiState.source) {
                            ImportSource.CONTACTS -> "Contacts"
                            ImportSource.CALENDAR -> "Calendar events"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AccentTile(
                    icon = if (uiState.source == ImportSource.CONTACTS) {
                        Icons.Default.Contacts
                    } else {
                        Icons.Default.CalendarMonth
                    },
                    accentColor = if (uiState.source == ImportSource.CONTACTS) {
                        CategoryColor(EventCategory.BIRTHDAY)
                    } else {
                        CategoryColor(EventCategory.OTHER)
                    },
                    size = 44.dp,
                    corner = 16.dp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
            when {
                !uiState.hasPermission -> {
                    val requiredPermission = when (uiState.source) {
                        ImportSource.CONTACTS -> PermissionHelper.contactsPermission
                        ImportSource.CALENDAR -> PermissionHelper.calendarPermission
                    }
                    val activity = context.findActivity()
                    val permanentlyDenied = deniedOnce &&
                        activity != null &&
                        !ActivityCompat.shouldShowRequestPermissionRationale(activity, requiredPermission)

                    PermissionRequiredCard(
                        source = uiState.source,
                        showOpenSettings = permanentlyDenied,
                        onGrantClick = {
                            if (permanentlyDenied) {
                                context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                            } else {
                                permissionLauncher.launch(requiredPermission)
                            }
                        },
                        onOpenSettingsClick = {
                            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                        }
                    )
                }

                uiState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (uiState.source == ImportSource.CONTACTS) {
                                "Scanning contacts..."
                            } else {
                                "Scanning calendar events..."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                uiState.errorMessage != null && totalCandidatesCount == 0 && uiState.availableCalendars.isEmpty() -> {
                    ErrorStateCard(
                        message = uiState.errorMessage ?: "Something went wrong",
                        onRetry = { viewModel.refresh() }
                    )
                }

                else -> {
                    ImportPreviewContent(
                        uiState = uiState,
                        dateFormatter = dateFormatter,
                        dateTimeFormatter = dateTimeFormatter,
                        onToggleCalendarFilter = viewModel::toggleCalendarFilter,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onShowOnlyNewChange = viewModel::setShowOnlyNew,
                        onCelebrationsOnlyChange = viewModel::setCelebrationsOnly,
                        onSelectAll = viewModel::selectAll,
                        onClearSelection = viewModel::clearSelection,
                        onToggleContact = viewModel::toggleContactSelection,
                        onToggleCalendarEvent = viewModel::toggleCalendarEventSelection,
                        onRetry = viewModel::refresh
                    )
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportPreviewContent(
    uiState: ImportPreviewUiState,
    dateFormatter: DateTimeFormatter,
    dateTimeFormatter: DateTimeFormatter,
    onToggleCalendarFilter: (Long) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onShowOnlyNewChange: (Boolean) -> Unit,
    onCelebrationsOnlyChange: (Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleContact: (ContactCandidate) -> Unit,
    onToggleCalendarEvent: (CalendarEventCandidate) -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        if (uiState.importCompleted && !uiState.snackbarMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = uiState.snackbarMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (uiState.source == ImportSource.CALENDAR && uiState.availableCalendars.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            EditorialEyebrow(text = "Device calendars")
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = uiState.availableCalendars,
                    key = { it.id }
                ) { calendar ->
                    CalendarFilterChip(
                        calendar = calendar,
                        selected = calendar.id in uiState.selectedCalendarIds,
                        onClick = { onToggleCalendarFilter(calendar.id) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    if (uiState.source == ImportSource.CONTACTS) {
                        "Search contacts..."
                    } else {
                        "Search calendar events..."
                    }
                )
            },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = null)
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))

        val nothingNew = uiState.eligibleCount == 0 && uiState.totalInScopeCount > 0

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.source == ImportSource.CALENDAR) {
                FilterChip(
                    selected = uiState.celebrationsOnly,
                    onClick = { onCelebrationsOnlyChange(!uiState.celebrationsOnly) },
                    label = { Text("Birthdays & anniversaries only") }
                )
            }
            FilterChip(
                selected = uiState.showOnlyNew,
                onClick = { onShowOnlyNewChange(!uiState.showOnlyNew) },
                label = { Text("Show only new") }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            )
        ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val itemWord = if (uiState.source == ImportSource.CONTACTS) "contacts" else "events"
            val summaryText = if (nothingNew) {
                "All ${uiState.totalInScopeCount} $itemWord are already in Remindly"
            } else {
                buildString {
                    append("${uiState.selectedCount} of ${uiState.eligibleCount} selected")
                    if (uiState.updateCount > 0) {
                        append(
                            if (uiState.source == ImportSource.CONTACTS) {
                                " • ${uiState.updateCount} will add missing contact details"
                            } else {
                                " • ${uiState.updateCount} will update imported events"
                            }
                        )
                    }
                    if (uiState.duplicateCount > 0) {
                        append(" • ${uiState.duplicateCount} already added")
                    }
                }
            }
            Text(
                text = summaryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            TextButton(
                onClick = onSelectAll,
                enabled = !nothingNew && uiState.canSelectAllVisible && !uiState.isScanning && !uiState.isImporting
            ) {
                Text("Select All")
            }

            TextButton(
                onClick = onClearSelection,
                enabled = !nothingNew && uiState.selectedCount > 0 && !uiState.isScanning && !uiState.isImporting
            ) {
                Text("Clear")
            }
        }
        }

        if (uiState.isScanning) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (uiState.errorMessage != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = uiState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRetry) {
                        Text("Retry")
                    }
                }
            }
        }

        when (uiState.source) {
            ImportSource.CONTACTS -> {
                val filtered = uiState.filteredContactCandidates
                if (filtered.isEmpty() && !uiState.isScanning) {
                    EmptyCandidatesState(
                        message = if (uiState.searchQuery.isNotBlank()) {
                            "No contacts match \"${uiState.searchQuery.trim()}\"."
                        } else if (uiState.totalInScopeCount > 0) {
                            "Nothing new to show. Turn off \"Show only new\" to see everything."
                        } else {
                            "No birthdays or anniversaries were found in your contacts."
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { contactCandidateKey(it) }
                        ) { candidate ->
                            ContactCandidateCard(
                                candidate = candidate,
                                isSelected = !candidate.alreadyImported &&
                                    contactCandidateKey(candidate) in uiState.selectedContactKeys,
                                formattedDate = EventDateUtils.toLocalDate(candidate.eventDateMillis)
                                    .format(dateFormatter),
                                onToggle = { onToggleContact(candidate) }
                            )
                        }
                    }
                }
            }

            ImportSource.CALENDAR -> {
                val filtered = uiState.filteredCalendarCandidates
                if (filtered.isEmpty() && !uiState.isScanning) {
                    EmptyCandidatesState(
                        message = if (uiState.searchQuery.isNotBlank()) {
                            "No calendar events match \"${uiState.searchQuery.trim()}\"."
                        } else if (uiState.totalInScopeCount > 0) {
                            "Nothing new to show. Turn off \"Show only new\" to see everything."
                        } else if (uiState.celebrationsOnly && uiState.calendarCandidates.isNotEmpty()) {
                            "No birthdays or anniversaries found. Turn off \"Birthdays & anniversaries only\" to see all events."
                        } else {
                            "No upcoming events were found in the selected calendars."
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filtered,
                            key = { it.calendarEventId }
                        ) { candidate ->
                            val formattedDate = if (candidate.isAllDay) {
                                "${EventDateUtils.toLocalDate(candidate.startMillis).format(dateFormatter)} • All day"
                            } else {
                                EventDateUtils.toLocalDateTime(candidate.startMillis)
                                    .format(dateTimeFormatter)
                            }
                            CalendarCandidateCard(
                                candidate = candidate,
                                isSelected = !candidate.alreadyImported &&
                                    candidate.calendarEventId in uiState.selectedCalendarEventIds,
                                formattedDate = formattedDate,
                                onToggle = { onToggleCalendarEvent(candidate) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarFilterChip(
    calendar: DeviceCalendar,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = calendar.displayName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(calendar.color))
            )
        },
        trailingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactCandidateCard(
    candidate: ContactCandidate,
    isSelected: Boolean,
    formattedDate: String,
    onToggle: () -> Unit
) {
    val accentColor = CategoryColor(candidate.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (candidate.alreadyImported) 0.65f else 1f)
            .toggleable(
                value = isSelected,
                enabled = !candidate.alreadyImported,
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                candidate.alreadyImported -> MaterialTheme.colorScheme.outlineVariant
                isSelected -> accentColor.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 1.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = null,
                enabled = !candidate.alreadyImported
            )

            Spacer(modifier = Modifier.width(6.dp))

            AccentTile(
                emoji = candidate.category.emoji,
                accentColor = accentColor,
                size = 44.dp,
                corner = 16.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (candidate.phoneNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = candidate.phoneNumber,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PreviewBadge(
                        label = candidate.category.displayName,
                        containerColor = accentColor.copy(alpha = 0.14f),
                        contentColor = accentColor
                    )
                    if (candidate.alreadyImported) {
                        PreviewBadge(
                            label = "Already imported",
                            icon = Icons.Default.CheckCircle,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else if (candidate.isUpdate) {
                        PreviewBadge(
                            label = if (candidate.phoneNumber.isNotBlank()) "Will add phone" else "Will add birth year",
                            icon = Icons.Default.Phone,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarCandidateCard(
    candidate: CalendarEventCandidate,
    isSelected: Boolean,
    formattedDate: String,
    onToggle: () -> Unit
) {
    val accentColor = CategoryColor(candidate.category)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (candidate.alreadyImported) 0.65f else 1f)
            .toggleable(
                value = isSelected,
                enabled = !candidate.alreadyImported,
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                candidate.alreadyImported -> MaterialTheme.colorScheme.outlineVariant
                isSelected -> accentColor.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 1.dp else 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = null,
                enabled = !candidate.alreadyImported
            )

            Spacer(modifier = Modifier.width(6.dp))

            AccentTile(
                emoji = candidate.category.emoji,
                accentColor = accentColor,
                size = 44.dp,
                corner = 16.dp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (candidate.calendarName.isNotBlank()) {
                        PreviewBadge(
                            label = candidate.calendarName,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    PreviewBadge(
                        label = candidate.category.displayName,
                        containerColor = accentColor.copy(alpha = 0.14f),
                        contentColor = accentColor
                    )
                    if (candidate.repeatRule != RepeatRule.NONE) {
                        PreviewBadge(
                            label = candidate.repeatRule.displayName,
                            icon = Icons.Default.Repeat,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (candidate.alreadyImported) {
                        PreviewBadge(
                            label = "Already imported",
                            icon = Icons.Default.CheckCircle,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewBadge(
    label: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PermissionRequiredCard(
    source: ImportSource,
    showOpenSettings: Boolean,
    onGrantClick: () -> Unit,
    onOpenSettingsClick: () -> Unit
) {
    val isContacts = source == ImportSource.CONTACTS
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isContacts) Icons.Default.Contacts else Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (isContacts) {
                        "Contacts Permission Required"
                    } else {
                        "Calendar Permission Required"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isContacts) {
                        "Allow Remindly to read your contacts so you can preview and choose which birthdays and anniversaries to import."
                    } else {
                        "Allow Remindly to read your device calendars so you can filter calendars and choose which events to import."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onGrantClick,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (showOpenSettings) "Open App Settings" else "Grant Permission")
                }

                if (showOpenSettings) {
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onOpenSettingsClick) {
                        Text("Manage Permissions")
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorStateCard(
    message: String,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Unable to Scan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun EmptyCandidatesState(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}


private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
