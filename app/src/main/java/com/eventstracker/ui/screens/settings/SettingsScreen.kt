package com.eventstracker.ui.screens.settings

import com.eventstracker.security.AppLockSettingsSection
import com.eventstracker.security.rememberSensitiveAction
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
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
import com.eventstracker.ui.components.DockClearance
import com.eventstracker.ui.components.EditorialEyebrow
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.components.RemindlyMotion
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.components.PastelIconTile
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.ui.theme.EVENT_PRESET_COLORS
import com.eventstracker.ui.theme.pastelTileColor
import com.eventstracker.ui.theme.PastelBlush
import com.eventstracker.ui.theme.PastelInk
import com.eventstracker.ui.theme.PastelLavender
import com.eventstracker.ui.theme.PastelLime
import com.eventstracker.ui.theme.PastelMist
import com.eventstracker.ui.theme.PastelSky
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
        var restoreSettings by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { viewModel.dismissImportDialog() },
            title = { Text("Import Backup") },
            text = {
                Column {
                    Text("Load a backup JSON file to restore events and categories:")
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
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Checkbox) { restoreSettings = !restoreSettings },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = restoreSettings,
                            onCheckedChange = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Also restore app settings (theme, notifications, name)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.importLoadedFile(restoreSettings) },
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
            "Portable JSON export • Android cloud/device backup is off"
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(bottom = DockClearance)
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Spacer(modifier = Modifier.height(10.dp))
                PageHeader(
                    eyebrow = "Make it yours",
                    title = "Settings",
                    subtitle = "Profile, reminders, backup and permissions — all stored on this device."
                )
            }

            val quickTiles = listOf(
                QuickToggle(
                    icon = Icons.Default.Notifications,
                    title = "Notifications",
                    checked = uiState.notificationsEnabled,
                    onToggle = { requestNotificationsToggle(!uiState.notificationsEnabled) }
                ),
                QuickToggle(
                    icon = Icons.Default.Timer,
                    title = "Countdown Notifications",
                    checked = uiState.countdownNotificationsEnabled,
                    onToggle = {
                        viewModel.toggleCountdownNotifications(!uiState.countdownNotificationsEnabled)
                    }
                ),
                QuickToggle(
                    icon = Icons.Default.CalendarToday,
                    title = "Calendar Starts On Monday",
                    checked = uiState.calendarMondayFirst,
                    onToggle = { viewModel.toggleCalendarMondayFirst(!uiState.calendarMondayFirst) }
                ),
                QuickToggle(
                    icon = Icons.Default.Widgets,
                    title = "Widget Priority",
                    checked = uiState.widgetShowFavoritesFirst,
                    onToggle = {
                        viewModel.toggleWidgetFavoritesFirst(!uiState.widgetShowFavoritesFirst)
                    }
                ),
                QuickToggle(
                    icon = Icons.Default.Widgets,
                    title = "Widgets: Favorites Only",
                    checked = uiState.widgetFavoritesOnly,
                    onToggle = { viewModel.toggleWidgetFavoritesOnly(!uiState.widgetFavoritesOnly) }
                ),
                QuickToggle(
                    icon = Icons.Default.Sync,
                    title = "On-device Auto Backup",
                    checked = uiState.autoBackupEnabled,
                    onToggle = { viewModel.toggleAutoBackup(!uiState.autoBackupEnabled) }
                )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                quickTiles.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { tile ->
                            QuickToggleTile(
                                tile = tile,
                                accent = QuickTileAccents[quickTiles.indexOf(tile) % QuickTileAccents.size],
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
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
                            text = "Keep one private daily copy on this device. It is not uploaded or transferred; use Export Backup for a portable copy.",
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
                                modifier = Modifier.height(48.dp)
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
                    showChevron = true,
                    blob = true
                )
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    SettingsItem(
                        icon = Icons.Default.Palette,
                        title = "Material You colours",
                        subtitle = "Use colours from your wallpaper (Android 12+)",
                        onClick = { viewModel.setDynamicColor(!uiState.dynamicColor) },
                        trailing = {
                            Switch(
                                checked = uiState.dynamicColor,
                                onCheckedChange = { viewModel.setDynamicColor(it) }
                            )
                        }
                    )
                }
            }

            SettingsSection(title = "Custom Categories") {
                if (uiState.customCategories.isEmpty()) {
                    GroupSurface {
                        Text(
                            text = "No custom categories yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    uiState.customCategories.forEach { category ->
                        val accentColor = parseHexColor(
                            category.colorHex,
                            MaterialTheme.colorScheme.primary
                        )
                        val iconText = category.icon.ifBlank { EventCategory.OTHER.emoji }
                        GroupSurface {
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
                    showChevron = true,
                    blob = true
                )
                SettingsItem(
                    icon = Icons.Default.Download,
                    title = "Import Backup",
                    subtitle = "Restore a portable JSON backup • no automatic cloud restore",
                    onClick = { viewModel.showImportDialog() },
                    showChevron = true,
                    blob = true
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

            SettingsSection(title = "Danger zone", titleColor = MaterialTheme.colorScheme.error, danger = true) {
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
                    subtitle = "1.0.1",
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
    danger: Boolean = false,
    content: @Composable () -> Unit
) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    val cardShape = RoundedCornerShape(24.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp)
    ) {
        EditorialEyebrow(text = title, color = titleColor)
        Spacer(modifier = Modifier.height(10.dp))
        // Separate rounded surfaces create a calm, scannable settings rhythm.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun GroupSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f))
    ) {
        content()
    }
}

/** ON-state fills: the full pastel family, bright in both themes, always with dark ink. */
private val QuickTileAccents = listOf(PastelLavender, PastelLime, PastelSky, PastelBlush, PastelMist)

private class QuickToggle(
    val icon: ImageVector,
    val title: String,
    val checked: Boolean,
    val onToggle: () -> Unit
)

@Composable
private fun QuickToggleTile(
    tile: QuickToggle,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val haptics = com.eventstracker.ui.components.rememberHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val animationsEnabled = rememberAnimationsEnabled()
    val motionSpec = androidx.compose.animation.core.tween<Color>(
        durationMillis = if (animationsEnabled) RemindlyMotion.Micro else 0
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && animationsEnabled) 0.975f else 1f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (animationsEnabled) RemindlyMotion.Micro else 0
        ),
        label = "quickTileScale"
    )
    val isDarkTile = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val checkedContainer = if (isDarkTile) accent.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.surface) else accent
    val checkedContent = if (isDarkTile) MaterialTheme.colorScheme.onSurface else PastelInk
    val container by animateColorAsState(
        targetValue = if (tile.checked) checkedContainer else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = motionSpec,
        label = "quickTileContainer"
    )
    val content by animateColorAsState(
        targetValue = if (tile.checked) checkedContent else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motionSpec,
        label = "quickTileContent"
    )
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier = modifier
            .height(112.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                shape
            )
            .clip(shape)
            .background(container)
            .toggleable(
                value = tile.checked,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Switch,
                onValueChange = {
                    haptics.tick()
                    tile.onToggle()
                }
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(
            imageVector = tile.icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(26.dp)
        )
        Column {
            Text(
                text = tile.title,
                style = MaterialTheme.typography.titleSmall,
                color = content,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = if (tile.checked) "On" else "Off",
                style = MaterialTheme.typography.labelMedium,
                color = content.copy(alpha = 0.8f),
                maxLines = 1
            )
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
    showChevron: Boolean = false,
    blob: Boolean = false
) {
    // Pastel-organic icon tile: deterministic soft pastel per row title
    // (deepened tints in dark theme); destructive rows keep the error pair.
    val isDarkTileTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tileContainer = if (isDestructive) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        pastelTileColor(title.hashCode(), isDarkTileTheme)
    }
    val tileTint = if (isDestructive) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        null
    }
    val titleColor = if (isDestructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val blobColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
    val blobModifier = if (blob) {
        Modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                moveTo(w * 0.70f, 0f)
                cubicTo(w * 0.80f, h * 0.30f, w * 0.95f, h * 0.10f, w, h * 0.25f)
                lineTo(w, h * 0.80f)
                cubicTo(w * 0.90f, h * 0.95f, w * 0.80f, h * 0.70f, w * 0.72f, h * 0.60f)
                cubicTo(w * 0.62f, h * 0.45f, w * 0.62f, h * 0.15f, w * 0.70f, 0f)
                close()
            }
            onDrawBehind { drawPath(path = path, color = blobColor) }
        }
    } else {
        Modifier
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(blobModifier)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PastelIconTile(
                icon = icon,
                containerColor = tileContainer,
                contentColor = tileTint,
                size = 44.dp
            )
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
}
