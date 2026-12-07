package com.eventstracker.ui.screens.settings

import com.eventstracker.security.AppLockSettingsSection
import com.eventstracker.security.rememberSensitiveAction
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.ui.components.AccentTile
import com.eventstracker.ui.components.BottomNavigationBar
import com.eventstracker.ui.components.EditorialEyebrow
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.ui.theme.EVENT_PRESET_COLORS
import com.eventstracker.ui.theme.EVENT_PRESET_ICONS
import com.eventstracker.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToImportPreview: (String) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val authorize = rememberSensitiveAction()

    var showThemeDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showUserNameDialog by remember { mutableStateOf(false) }
    var showAddCategoryDialog by remember { mutableStateOf(false) }
    var pendingEnableNotifications by rememberSaveable { mutableStateOf(false) }
    var notificationDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var contactsDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var calendarDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var pendingImportSource by rememberSaveable { mutableStateOf<String?>(null) }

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

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.loadImportFile(it) }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.setContactsPermissionGranted(isGranted)
        val pendingSource = pendingImportSource
        pendingImportSource = null
        if (isGranted) {
            contactsDeniedOnce = false
            if (pendingSource == "contacts") {
                onNavigateToImportPreview("contacts")
            }
        } else {
            contactsDeniedOnce = true
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Contacts permission is required to read contact birthdays",
                    actionLabel = "Settings"
                )
                if (result == SnackbarResult.ActionPerformed) {
                    context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                }
            }
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.setCalendarPermissionGranted(isGranted)
        val pendingSource = pendingImportSource
        pendingImportSource = null
        if (isGranted) {
            calendarDeniedOnce = false
            if (pendingSource == "calendar") {
                onNavigateToImportPreview("calendar")
            }
        } else {
            calendarDeniedOnce = true
            coroutineScope.launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Calendar permission is required to read calendar events",
                    actionLabel = "Settings"
                )
                if (result == SnackbarResult.ActionPerformed) {
                    context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                }
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.refreshPermissions()
        val shouldEnable = pendingEnableNotifications
        pendingEnableNotifications = false
        if (isGranted) {
            notificationDeniedOnce = false
            if (shouldEnable) viewModel.toggleNotifications(true)
        } else {
            notificationDeniedOnce = true
            if (shouldEnable) {
                coroutineScope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "Notification permission is required to enable reminders",
                        actionLabel = "Settings"
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                    }
                }
            }
        }
    }

    fun requestNotificationsToggle(enable: Boolean) {
        val permission = PermissionHelper.notificationPermission
        if (!enable || permission == null || PermissionHelper.hasNotificationPermission(context)) {
            viewModel.toggleNotifications(enable)
        } else if (notificationDeniedOnce) {
            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
        } else {
            pendingEnableNotifications = true
            notificationPermissionLauncher.launch(permission)
        }
    }

    if (uiState.showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissClearConfirmDialog() },
            title = { Text("Clear All Events?") },
            text = { Text("This will permanently delete all events. This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { authorize("Clear all events") { viewModel.clearAllEvents() } },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissClearConfirmDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showUserNameDialog) {
        var draftName by remember(uiState.userName) { mutableStateOf(uiState.userName) }
        AlertDialog(
            onDismissRequest = { showUserNameDialog = false },
            title = { Text("Your Name") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateUserName(draftName)
                        showUserNameDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUserNameDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddCategoryDialog) {
        AddCustomCategoryDialog(
            onDismiss = { showAddCategoryDialog = false },
            onAdd = { name, icon, colorHex ->
                viewModel.addCustomCategory(name, icon, colorHex)
                showAddCategoryDialog = false
            }
        )
    }

    if (uiState.showImportDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissImportDialog() },
            title = { Text("Import Backup") },
            text = {
                Column {
                    Text("Load a backup JSON file to restore events, categories & settings:")
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            filePickerLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Select JSON File")
                    }
                    if (uiState.importFileLoaded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "File loaded - ready to import",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.importLoadedFile() },
                    enabled = uiState.importFileLoaded
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissImportDialog() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Select Theme") },
            text = {
                Column {
                    listOf("System", "Light", "Dark").forEach { theme ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateTheme(theme)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.theme == theme,
                                onClick = {
                                    viewModel.updateTheme(theme)
                                    showThemeDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(theme)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showReminderDialog) {
        AlertDialog(
            onDismissRequest = { showReminderDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Default Reminder") },
            text = {
                Column {
                    listOf(24, 12, 6, 3, 2).forEach { hours ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.updateDefaultReminder(hours)
                                    showReminderDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.defaultReminderHours == hours,
                                onClick = {
                                    viewModel.updateDefaultReminder(hours)
                                    showReminderDialog = false
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (hours == 1) "1 hour before"
                                else "$hours hours before"
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReminderDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    val exportSubtitle = remember(uiState.lastBackupTimestamp) {
        if (uiState.lastBackupTimestamp > 0L) {
            val formatted = Instant.ofEpochMilli(uiState.lastBackupTimestamp)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.getDefault()))
            "Last backup: $formatted"
        } else {
            "Save events, categories & settings to JSON"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Settings.route,
                onNavigateToHome = onNavigateToHome,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToCalendar = onNavigateToCalendar,
                onNavigateToSettings = { }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 18.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(modifier = Modifier.height(10.dp))
                PageHeader(
                    eyebrow = "Make it yours",
                    title = "Settings",
                    subtitle = "Profile, reminders, backup and permissions — all stored on this device."
                )
            }

            if (!uiState.isLoading &&
                !uiState.autoBackupEnabled &&
                uiState.eventCount > 0 &&
                !uiState.autoBackupPromptDismissed
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.14f)
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Turn on daily auto-backup?",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Keep a daily local copy of your events so you never lose them.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { viewModel.dismissAutoBackupPrompt() }) {
                                Text(
                                    "Not now",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Button(
                                onClick = { viewModel.enableAutoBackupFromPrompt() },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.height(42.dp)
                            ) {
                                Text("Turn on")
                            }
                        }
                    }
                }
            }

            SettingsSection(title = "Profile") {
                SettingsItem(
                    icon = Icons.Default.Person,
                    title = "Name",
                    subtitle = uiState.userName.ifBlank { "Set your name" },
                    onClick = { showUserNameDialog = true },
                    showChevron = true
                )
            }

            SettingsSection(title = "Notifications") {
                SettingsItem(
                    icon = Icons.Default.Notifications,
                    title = "Notifications",
                    subtitle = if (uiState.notificationsEnabled) "Enabled" else "Disabled",
                    onClick = { requestNotificationsToggle(!uiState.notificationsEnabled) },
                    trailing = {
                        Switch(
                            checked = uiState.notificationsEnabled,
                            onCheckedChange = { requestNotificationsToggle(it) }
                        )
                    }
                )
                SettingsItem(
                    icon = Icons.Default.Timer,
                    title = "Countdown Notifications",
                    subtitle = "Live countdowns for favorite events",
                    onClick = {
                        viewModel.toggleCountdownNotifications(!uiState.countdownNotificationsEnabled)
                    },
                    trailing = {
                        Switch(
                            checked = uiState.countdownNotificationsEnabled,
                            onCheckedChange = { viewModel.toggleCountdownNotifications(it) }
                        )
                    }
                )
                SettingsItem(
                    icon = Icons.Default.Alarm,
                    title = "Default Reminder",
                    subtitle = "${uiState.defaultReminderHours} hours before",
                    onClick = { showReminderDialog = true },
                    showChevron = true
                )
            }

            SettingsSection(title = "Appearance & Display") {
                SettingsItem(
                    icon = Icons.Default.Palette,
                    title = "Theme",
                    subtitle = uiState.theme,
                    onClick = { showThemeDialog = true },
                    showChevron = true
                )
                SettingsItem(
                    icon = Icons.Default.CalendarToday,
                    title = "Calendar Starts On",
                    subtitle = if (uiState.calendarMondayFirst) "Monday" else "Sunday",
                    onClick = { viewModel.toggleCalendarMondayFirst(!uiState.calendarMondayFirst) },
                    trailing = {
                        Switch(
                            checked = uiState.calendarMondayFirst,
                            onCheckedChange = { viewModel.toggleCalendarMondayFirst(it) }
                        )
                    }
                )
                SettingsItem(
                    icon = Icons.Default.Widgets,
                    title = "Widget Priority",
                    subtitle = if (uiState.widgetShowFavoritesFirst) "Favorites first" else "Chronological",
                    onClick = {
                        viewModel.toggleWidgetFavoritesFirst(!uiState.widgetShowFavoritesFirst)
                    },
                    trailing = {
                        Switch(
                            checked = uiState.widgetShowFavoritesFirst,
                            onCheckedChange = { viewModel.toggleWidgetFavoritesFirst(it) }
                        )
                    }
                )
            }

            SettingsSection(title = "Custom Categories") {
                if (uiState.customCategories.isEmpty()) {
                    Text(
                        text = "No custom categories yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                } else {
                    uiState.customCategories.forEach { category ->
                        val accentColor = parseHexColor(
                            category.colorHex,
                            MaterialTheme.colorScheme.primary
                        )
                        val iconText = category.icon.ifBlank { EventCategory.OTHER.emoji }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AccentTile(
                                emoji = iconText,
                                accentColor = accentColor,
                                size = 44.dp,
                                corner = 16.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Custom category",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = {
                                    authorize("Delete \"${category.name}\"") {
                                        viewModel.deleteCustomCategory(category.id)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete ${category.name}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                SettingsItem(
                    icon = Icons.Default.AddCircleOutline,
                    title = "Add Custom Category",
                    subtitle = "Create a category with icon & color",
                    onClick = { showAddCategoryDialog = true }
                )
            }

            SettingsSection(title = "Import & Sync") {
                SettingsItem(
                    icon = Icons.Default.Contacts,
                    title = "Import from Contacts",
                    subtitle = if (uiState.contactsPermissionGranted) {
                        "Preview & import contact birthdays"
                    } else {
                        "Allow contacts access to import birthdays"
                    },
                    onClick = {
                        if (uiState.contactsPermissionGranted) {
                            onNavigateToImportPreview("contacts")
                        } else {
                            pendingImportSource = "contacts"
                            contactsPermissionLauncher.launch(PermissionHelper.contactsPermission)
                        }
                    },
                    trailing = {
                        if (uiState.isImportingContacts) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        }
                    }
                )
                SettingsItem(
                    icon = Icons.Default.CalendarMonth,
                    title = "Import from Calendar",
                    subtitle = if (uiState.calendarPermissionGranted) {
                        "Preview & import device calendar events"
                    } else {
                        "Allow calendar access to import events"
                    },
                    onClick = {
                        if (uiState.calendarPermissionGranted) {
                            onNavigateToImportPreview("calendar")
                        } else {
                            pendingImportSource = "calendar"
                            calendarPermissionLauncher.launch(PermissionHelper.calendarPermission)
                        }
                    }
                )
            }

            SettingsSection(title = "Backup & Data") {
                SettingsItem(
                    icon = Icons.Default.Upload,
                    title = "Export Backup",
                    subtitle = exportSubtitle,
                    onClick = { viewModel.exportEventsToFile() },
                    showChevron = true
                )
                SettingsItem(
                    icon = Icons.Default.Download,
                    title = "Import Backup",
                    subtitle = "Restore events, categories & settings from JSON",
                    onClick = { viewModel.showImportDialog() },
                    showChevron = true
                )
                SettingsItem(
                    icon = Icons.Default.Sync,
                    title = "Auto Backup",
                    subtitle = "Daily automatic local backup",
                    onClick = { viewModel.toggleAutoBackup(!uiState.autoBackupEnabled) },
                    trailing = {
                        Switch(
                            checked = uiState.autoBackupEnabled,
                            onCheckedChange = { viewModel.toggleAutoBackup(it) }
                        )
                    }
                )
            }

            SettingsSection(title = "Permissions") {
                SettingsItem(
                    icon = Icons.Default.Contacts,
                    title = "Contacts",
                    subtitle = if (uiState.contactsPermissionGranted) {
                        "Allowed"
                    } else {
                        "Read birthdays from contacts"
                    },
                    onClick = {
                        if (!uiState.contactsPermissionGranted && !contactsDeniedOnce) {
                            pendingImportSource = null
                            contactsPermissionLauncher.launch(PermissionHelper.contactsPermission)
                        } else {
                            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                        }
                    },
                    trailing = {
                        if (!uiState.contactsPermissionGranted) {
                            Text(
                                text = "Tap to allow",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                SettingsItem(
                    icon = Icons.Default.CalendarMonth,
                    title = "Calendar",
                    subtitle = if (uiState.calendarPermissionGranted) {
                        "Allowed"
                    } else {
                        "Read events from device calendars"
                    },
                    onClick = {
                        if (!uiState.calendarPermissionGranted && !calendarDeniedOnce) {
                            pendingImportSource = null
                            calendarPermissionLauncher.launch(PermissionHelper.calendarPermission)
                        } else {
                            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                        }
                    },
                    trailing = {
                        if (!uiState.calendarPermissionGranted) {
                            Text(
                                text = "Tap to allow",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                SettingsItem(
                    icon = Icons.Default.NotificationsActive,
                    title = "Notification Permission",
                    subtitle = if (uiState.notificationPermissionGranted) {
                        "Allowed"
                    } else {
                        "Allow posting reminder notifications"
                    },
                    onClick = {
                        val permission = PermissionHelper.notificationPermission
                        if (!uiState.notificationPermissionGranted &&
                            permission != null &&
                            !notificationDeniedOnce
                        ) {
                            notificationPermissionLauncher.launch(permission)
                        } else {
                            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
                        }
                    },
                    trailing = {
                        if (!uiState.notificationPermissionGranted) {
                            Text(
                                text = "Tap to allow",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                SettingsItem(
                    icon = Icons.Default.AlarmOn,
                    title = "Exact Alarms",
                    subtitle = if (uiState.exactAlarmGranted) {
                        "Allowed"
                    } else {
                        "Allow exact timing for reminders"
                    },
                    onClick = {
                        context.startActivity(PermissionHelper.createExactAlarmSettingsIntent(context))
                    },
                    trailing = {
                        if (!uiState.exactAlarmGranted) {
                            Text(
                                text = "Tap to allow",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
            }

            AppLockSettingsSection(
                onMessage = { message -> coroutineScope.launch { snackbarHostState.showSnackbar(message) } }
            )

            SettingsSection(title = "Danger zone", titleColor = MaterialTheme.colorScheme.error) {
                SettingsItem(
                    icon = Icons.Default.Delete,
                    title = "Clear All Events",
                    subtitle = "Delete all events permanently",
                    onClick = { viewModel.showClearConfirmDialog() },
                    isDestructive = true,
                    showChevron = true
                )
            }

            SettingsSection(title = "About") {
                SettingsItem(
                    icon = Icons.Default.Info,
                    title = "Version",
                    subtitle = "1.0.0",
                    onClick = { }
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomCategoryDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, icon: String, colorHex: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var selectedIcon by remember { mutableStateOf(EVENT_PRESET_ICONS.getOrElse(2) { "🎉" }) }
    var selectedColor by remember { mutableStateOf(EVENT_PRESET_COLORS.first().first) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Category") },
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { selectedIcon = emoji }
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
                                .size(34.dp)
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
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected $colorName",
                                    tint = Color.White,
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
                onClick = { onAdd(name.trim(), selectedIcon, selectedColor) },
                enabled = name.isNotBlank()
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SettingsSection(
    title: String,
    titleColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp)
    ) {
        EditorialEyebrow(text = title, color = titleColor)
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            ),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                content()
            }
        }
    }
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null,
    isDestructive: Boolean = false,
    showChevron: Boolean = false
) {
    val tileContainer = if (isDestructive) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val tileTint = if (isDestructive) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val titleColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = RoundedCornerShape(16.dp),
            color = tileContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tileTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            trailing()
        } else if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
