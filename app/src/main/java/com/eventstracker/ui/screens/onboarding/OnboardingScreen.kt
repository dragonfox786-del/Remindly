package com.eventstracker.ui.screens.onboarding

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.ui.components.rememberAnimationsEnabled
import com.eventstracker.ui.theme.AnniversaryPurple
import com.eventstracker.ui.theme.BirthdayOrange
import com.eventstracker.ui.theme.OtherBlue
import com.eventstracker.ui.theme.OtherGreen
import kotlinx.coroutines.launch

/**
 * 3-step onboarding flow for personalization, permissions, and initial contacts/calendar import.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnComplete by rememberUpdatedState(onComplete)
    val pagerState = rememberPagerState(pageCount = { 3 })
    val animationsEnabled = rememberAnimationsEnabled()

    var notificationDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var contactsDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var calendarDeniedOnce by rememberSaveable { mutableStateOf(false) }
    var pendingContactsImport by rememberSaveable { mutableStateOf(false) }
    var pendingCalendarImport by rememberSaveable { mutableStateOf(false) }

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

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            notificationDeniedOnce = true
        }
        viewModel.refreshPermissions()
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            contactsDeniedOnce = true
        }
        viewModel.refreshPermissions()
        if (granted && pendingContactsImport) {
            pendingContactsImport = false
            viewModel.importContacts()
        } else {
            pendingContactsImport = false
        }
    }

    val calendarPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            calendarDeniedOnce = true
        }
        viewModel.refreshPermissions()
        if (granted && pendingCalendarImport) {
            pendingCalendarImport = false
            viewModel.importCalendarEvents()
        } else {
            pendingCalendarImport = false
        }
    }

    fun requestPermission(
        permission: String?,
        deniedOnce: Boolean,
        launchRequest: (String) -> Unit
    ) {
        if (permission == null) {
            viewModel.refreshPermissions()
            return
        }
        val activity = context.findActivity()
        val permanentlyDenied = deniedOnce &&
            activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        if (permanentlyDenied) {
            context.startActivity(PermissionHelper.createAppSettingsIntent(context))
        } else {
            launchRequest(permission)
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Remindly",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                if (pagerState.currentPage < 2) {
                    TextButton(
                        onClick = {
                            viewModel.completeOnboarding { currentOnComplete() }
                        },
                        enabled = !uiState.isCompleting
                    ) {
                        Text("Skip")
                    }
                } else {
                    Spacer(modifier = Modifier.height(40.dp))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> WelcomePersonalizationStep(
                        userName = uiState.userName,
                        selectedTheme = uiState.theme,
                        onUserNameChanged = viewModel::updateUserName,
                        onThemeSelected = viewModel::updateTheme
                    )

                    1 -> PermissionsStep(
                        notificationGranted = uiState.notificationGranted,
                        contactsGranted = uiState.contactsGranted,
                        calendarGranted = uiState.calendarGranted,
                        exactAlarmGranted = uiState.exactAlarmGranted,
                        onRequestExactAlarms = {
                            context.startActivity(PermissionHelper.createExactAlarmSettingsIntent(context))
                        },
                        onRequestNotifications = {
                            requestPermission(
                                permission = PermissionHelper.notificationPermission,
                                deniedOnce = notificationDeniedOnce,
                                launchRequest = { notificationPermissionLauncher.launch(it) }
                            )
                        },
                        onRequestContacts = {
                            pendingContactsImport = false
                            requestPermission(
                                permission = PermissionHelper.contactsPermission,
                                deniedOnce = contactsDeniedOnce,
                                launchRequest = { contactsPermissionLauncher.launch(it) }
                            )
                        },
                        onRequestCalendar = {
                            pendingCalendarImport = false
                            requestPermission(
                                permission = PermissionHelper.calendarPermission,
                                deniedOnce = calendarDeniedOnce,
                                launchRequest = { calendarPermissionLauncher.launch(it) }
                            )
                        }
                    )

                    2 -> QuickImportStep(
                        contactsGranted = uiState.contactsGranted,
                        calendarGranted = uiState.calendarGranted,
                        isImportingContacts = uiState.isImportingContacts,
                        isImportingCalendar = uiState.isImportingCalendar,
                        contactsSummary = uiState.contactsImportSummary,
                        calendarSummary = uiState.calendarImportSummary,
                        onImportContacts = {
                            if (uiState.contactsGranted) {
                                viewModel.importContacts()
                            } else {
                                pendingContactsImport = true
                                requestPermission(
                                    permission = PermissionHelper.contactsPermission,
                                    deniedOnce = contactsDeniedOnce,
                                    launchRequest = { contactsPermissionLauncher.launch(it) }
                                )
                            }
                        },
                        onImportCalendar = {
                            if (uiState.calendarGranted) {
                                viewModel.importCalendarEvents()
                            } else {
                                pendingCalendarImport = true
                                requestPermission(
                                    permission = PermissionHelper.calendarPermission,
                                    deniedOnce = calendarDeniedOnce,
                                    launchRequest = { calendarPermissionLauncher.launch(it) }
                                )
                            }
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            PagerIndicatorDots(
                pageCount = 3,
                currentPage = pagerState.currentPage,
                animationsEnabled = animationsEnabled,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (pagerState.currentPage > 0) {
                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                val targetPage = pagerState.currentPage - 1
                                if (animationsEnabled) pagerState.animateScrollToPage(targetPage)
                                else pagerState.scrollToPage(targetPage)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Back")
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                if (pagerState.currentPage < 2) {
                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val targetPage = pagerState.currentPage + 1
                                if (animationsEnabled) pagerState.animateScrollToPage(targetPage)
                                else pagerState.scrollToPage(targetPage)
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text("Next")
                    }
                } else {
                    Button(
                        onClick = {
                            viewModel.completeOnboarding { currentOnComplete() }
                        },
                        enabled = !uiState.isCompleting && !uiState.isImporting,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        if (uiState.isCompleting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Get Started")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WelcomePersonalizationStep(
    userName: String,
    selectedTheme: String,
    onUserNameChanged: (String) -> Unit,
    onThemeSelected: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            modifier = Modifier.size(84.dp),
            shape = RoundedCornerShape(28.dp),
            color = BirthdayOrange.copy(alpha = 0.16f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = "🎂", fontSize = 40.sp)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Welcome to Remindly",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Keep every birthday, anniversary, and milestone close with warm reminders and live countdowns.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        OutlinedTextField(
            value = userName,
            onValueChange = onUserNameChanged,
            label = { Text("What should we call you?") },
            placeholder = { Text("Enter your name (optional)") },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Person, contentDescription = null)
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(24.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Appearance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pick a theme style you can change anytime in Settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            val themeOptions = listOf(
                "System" to Icons.Default.SettingsBrightness,
                "Light" to Icons.Default.LightMode,
                "Dark" to Icons.Default.DarkMode
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                themeOptions.forEach { (option, icon) ->
                    val isSelected = selectedTheme == option
                    FilterChip(
                        selected = isSelected,
                        onClick = { onThemeSelected(option) },
                        label = { Text(option) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.Check else icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionsStep(
    notificationGranted: Boolean,
    contactsGranted: Boolean,
    calendarGranted: Boolean,
    exactAlarmGranted: Boolean,
    onRequestExactAlarms: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestContacts: () -> Unit,
    onRequestCalendar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.size(72.dp),
            shape = RoundedCornerShape(24.dp),
            color = AnniversaryPurple.copy(alpha = 0.16f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = AnniversaryPurple,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Stay Prepared",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Grant only the permissions you want. Remindly keeps all your data private on your device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        PermissionActionCard(
            icon = Icons.Default.Notifications,
            accentColor = BirthdayOrange,
            title = "Notifications",
            description = "Receive timely event reminders and live favorite countdowns.",
            isGranted = notificationGranted,
            onAllowClick = onRequestNotifications
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionActionCard(
            icon = Icons.Default.Alarm,
            accentColor = BirthdayOrange,
            title = "Exact alarms",
            description = "Allow exact alarms so reminders arrive on time.",
            isGranted = exactAlarmGranted,
            onAllowClick = onRequestExactAlarms
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionActionCard(
            icon = Icons.Default.Contacts,
            accentColor = AnniversaryPurple,
            title = "Contacts",
            description = "Automatically detect birthdays and anniversaries from your address book.",
            isGranted = contactsGranted,
            onAllowClick = onRequestContacts
        )

        Spacer(modifier = Modifier.height(12.dp))

        PermissionActionCard(
            icon = Icons.Default.CalendarMonth,
            accentColor = OtherBlue,
            title = "Calendar",
            description = "Import upcoming celebrations and recurring dates from device calendars.",
            isGranted = calendarGranted,
            onAllowClick = onRequestCalendar
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun PermissionActionCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    description: String,
    isGranted: Boolean,
    onAllowClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isGranted) {
                OtherGreen.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            if (isGranted) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = OtherGreen.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = OtherGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Allowed",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = OtherGreen
                        )
                    }
                }
            } else {
                FilledTonalButton(onClick = onAllowClick) {
                    Text("Allow")
                }
            }
        }
    }
}

@Composable
private fun QuickImportStep(
    contactsGranted: Boolean,
    calendarGranted: Boolean,
    isImportingContacts: Boolean,
    isImportingCalendar: Boolean,
    contactsSummary: String?,
    calendarSummary: String?,
    onImportContacts: () -> Unit,
    onImportCalendar: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.size(72.dp),
            shape = RoundedCornerShape(24.dp),
            color = OtherBlue.copy(alpha = 0.16f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = "✨", fontSize = 34.sp)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Quick Import",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Start with events you already have saved, or skip straight to the app and add them anytime.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        QuickImportCard(
            icon = Icons.Default.Contacts,
            accentColor = BirthdayOrange,
            title = "Import Contacts Birthdays & Anniversaries",
            subtitle = "Scan your contacts for saved birthdays and anniversaries.",
            buttonLabel = if (contactsGranted) "Import" else "Allow & Import",
            isLoading = isImportingContacts,
            summary = contactsSummary,
            onClick = onImportContacts
        )

        Spacer(modifier = Modifier.height(14.dp))

        QuickImportCard(
            icon = Icons.Default.CalendarMonth,
            accentColor = OtherBlue,
            title = "Import Calendar Events",
            subtitle = "Pull upcoming events and recurring celebrations from your calendars.",
            buttonLabel = if (calendarGranted) "Import" else "Allow & Import",
            isLoading = isImportingCalendar,
            summary = calendarSummary,
            onClick = onImportCalendar
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun QuickImportCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    buttonLabel: String,
    isLoading: Boolean,
    summary: String?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp
                    )
                } else {
                    FilledTonalButton(onClick = onClick) {
                        Text(buttonLabel)
                    }
                }
            }

            if (!summary.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PagerIndicatorDots(
    pageCount: Int,
    currentPage: Int,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pageCount) { index ->
            val isActive = index == currentPage
            val width by animateDpAsState(
                targetValue = if (isActive) 24.dp else 8.dp,
                animationSpec = tween(if (animationsEnabled) 180 else 0),
                label = "onboardingDotWidth"
            )
            val color by animateColorAsState(
                targetValue = if (isActive) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                animationSpec = tween(if (animationsEnabled) 180 else 0),
                label = "onboardingDotColor"
            )
            Box(
                modifier = Modifier
                    .height(8.dp)
                    .width(width)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
