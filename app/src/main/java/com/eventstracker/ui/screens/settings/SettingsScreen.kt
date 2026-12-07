package com.eventstracker.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eventstracker.ui.components.BottomNavigationBar
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.permissions.PermissionHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJson by remember { mutableStateOf("") }
    var notificationDeniedOnce by rememberSaveable { mutableStateOf(false) }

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

    LaunchedEffect(uiState.exportResult) {
        uiState.exportResult?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearExportResult()
        }
    }

    LaunchedEffect(uiState.importContactsResult) {
        uiState.importContactsResult?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearImportContactsResult()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            runCatching {
                context.contentResolver.openInputStream(it)?.use { inputStream ->
                    inputStream.bufferedReader().readText()
                }
            }.getOrNull()?.let { content ->
                importJson = content
                showImportDialog = true
            }
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.setContactsPermissionGranted(isGranted)
        if (isGranted) {
            viewModel.importFromContacts()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.refreshPermissions()
        if (!isGranted) {
            notificationDeniedOnce = true
        }
    }

    if (uiState.showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissClearConfirmDialog() },
            title = { Text("Clear All Events?") },
            text = { Text("This will permanently delete all events. This action cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.clearAllEvents() },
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

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = {
                importJson = ""
                showImportDialog = false
            },
            title = { Text("Import Events") },
            text = {
                Column {
                    Text("Load a backup JSON file to import events:")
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
                    if (importJson.isNotBlank()) {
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
                    onClick = {
                        viewModel.importEvents(importJson)
                        importJson = ""
                        showImportDialog = false
                    },
                    enabled = importJson.isNotBlank()
                ) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    importJson = ""
                    showImportDialog = false
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("⚙ Settings") }
            )
        },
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
        ) {
            SettingsSection(title = "Notifications") {
                SettingsItem(
                    icon = Icons.Default.Notifications,
                    title = "Notifications",
                    subtitle = if (uiState.notificationsEnabled) "Enabled" else "Disabled",
                    onClick = { viewModel.toggleNotifications(!uiState.notificationsEnabled) },
                    trailing = {
                        Switch(
                            checked = uiState.notificationsEnabled,
                            onCheckedChange = { viewModel.toggleNotifications(it) }
                        )
                    }
                )
                SettingsItem(
                    icon = Icons.Default.Alarm,
                    title = "Default Reminder",
                    subtitle = "${uiState.defaultReminderHours} hours before",
                    onClick = { showReminderDialog = true }
                )
            }

            SettingsSection(title = "Appearance") {
                SettingsItem(
                    icon = Icons.Default.Palette,
                    title = "Theme",
                    subtitle = uiState.theme,
                    onClick = { showThemeDialog = true }
                )
            }

            SettingsSection(title = "Data") {
                SettingsItem(
                    icon = Icons.Default.Upload,
                    title = "Export Backup",
                    subtitle = "Save events to JSON file",
                    onClick = { viewModel.exportEventsToFile() }
                )
                SettingsItem(
                    icon = Icons.Default.Download,
                    title = "Import Backup",
                    subtitle = "Import events from JSON file",
                    onClick = { showImportDialog = true }
                )
                SettingsItem(
                    icon = Icons.Default.Delete,
                    title = "Clear All Events",
                    subtitle = "Delete all events permanently",
                    onClick = { viewModel.showClearConfirmDialog() }
                )
            }

            SettingsSection(title = "Permissions") {
                SettingsItem(
                    icon = Icons.Default.Contacts,
                    title = "Import Contacts",
                    subtitle = if (uiState.contactsPermissionGranted) "Allowed" else "Import birthdays from contacts",
                    onClick = {
                        if (uiState.contactsPermissionGranted) {
                            viewModel.importFromContacts()
                        } else {
                            contactsPermissionLauncher.launch(PermissionHelper.contactsPermission)
                        }
                    },
                    trailing = {
                        if (uiState.isImportingContacts) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp
                            )
                        } else if (uiState.importContactsResult != null) {
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                )
                SettingsItem(
                    icon = Icons.Default.NotificationsActive,
                    title = "Notification Permission",
                    subtitle = if (uiState.notificationPermissionGranted) "Allowed" else "Allow posting reminder notifications",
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
                    subtitle = if (uiState.exactAlarmGranted) "Allowed" else "Allow exact timing for reminders",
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

@Composable
fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        content()
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
fun SettingsItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = trailing,
        modifier = Modifier.clickable(onClick = onClick)
    )
}
