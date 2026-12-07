package com.eventstracker.ui.screens.calendar

import com.eventstracker.security.rememberSensitiveAction
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.ui.components.BottomNavigationBar
import com.eventstracker.ui.components.EmptyState
import com.eventstracker.ui.components.EventCard
import com.eventstracker.ui.components.staggeredAppear
import com.eventstracker.ui.components.HeaderIconButton
import com.eventstracker.ui.components.PageHeader
import com.eventstracker.ui.components.WishGeneratorDialog
import com.eventstracker.ui.navigation.Screen
import com.eventstracker.ui.theme.resolveEventAccentColor
import com.eventstracker.ui.util.rememberToday
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarScreen(
    onNavigateToHome: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToEditEvent: (Long) -> Unit,
    onNavigateToAddEventWithDate: (Long) -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    val agendaFormatter = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()) }
    val dayDescriptionFormatter = remember { DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()) }
    val today by rememberToday()
    val authorize = rememberSensitiveAction()
    var eventToDelete by remember { mutableStateOf<Event?>(null) }
    var wishesTargetEvent by remember { mutableStateOf<Event?>(null) }

    val monthEventCount = uiState.eventsByDay.values.sumOf { it.size }
    val addForSelectedDate: () -> Unit = {
        onNavigateToAddEventWithDate(
            EventDateUtils.toLocalEventMillis(uiState.selectedDate)
        )
    }

    eventToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { eventToDelete = null },
            title = { Text("Delete Event") },
            text = { Text("Are you sure you want to delete \"${target.displayTitle()}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        authorize("Delete event") {
                            viewModel.deleteEvent(target)
                            eventToDelete = null
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { eventToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    wishesTargetEvent?.let { target ->
        WishGeneratorDialog(
            event = target,
            onDismiss = { wishesTargetEvent = null }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            BottomNavigationBar(
                currentRoute = Screen.Calendar.route,
                onNavigateToHome = onNavigateToHome,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToCalendar = { },
                onNavigateToSettings = onNavigateToSettings
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            PageHeader(
                eyebrow = "Your schedule",
                title = "Calendar",
                subtitle = if (uiState.isLoading) {
                    null
                } else if (monthEventCount == 0) {
                    "No moments this month"
                } else {
                    "$monthEventCount moment${if (monthEventCount > 1) "s" else ""} this month"
                },
                trailing = {
                    if (uiState.selectedDate != today || uiState.selectedMonth != YearMonth.from(today)) {
                        FilledTonalButton(
                            onClick = { viewModel.selectDate(today) },
                            modifier = Modifier.height(42.dp),
                            shape = RoundedCornerShape(percent = 50),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Text("Today", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Polished month surface: custom month navigation, weekday row, rounded-square days.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeaderIconButton(
                            icon = Icons.Default.ChevronLeft,
                            contentDescription = "Previous Month",
                            onClick = { viewModel.changeMonth(-1) },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = uiState.selectedMonth.format(monthFormatter),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = if (monthEventCount == 0) {
                                    "No moments"
                                } else {
                                    "$monthEventCount moment${if (monthEventCount > 1) "s" else ""}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        HeaderIconButton(
                            icon = Icons.Default.ChevronRight,
                            contentDescription = "Next Month",
                            onClick = { viewModel.changeMonth(1) },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val weekdayHeaders = remember(uiState.mondayFirst) {
                        if (uiState.mondayFirst) {
                            listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        } else {
                            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        weekdayHeaders.forEach { day ->
                            Text(
                                text = day.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val daysInMonth = uiState.selectedMonth.lengthOfMonth()
                    val firstDayOffset = remember(uiState.selectedMonth, uiState.mondayFirst) {
                        val dayOfWeekValue = uiState.selectedMonth.atDay(1).dayOfWeek.value
                        if (uiState.mondayFirst) dayOfWeekValue - 1 else dayOfWeekValue % 7
                    }

                    val calendarDays = (1..daysInMonth).toList()
                    val paddedDays = List(firstDayOffset) { 0 } + calendarDays
                    val rowCount = (paddedDays.size + 6) / 7
                    val gridHeight = (rowCount * 46 + (rowCount - 1).coerceAtLeast(0) * 4).dp

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(gridHeight),
                        userScrollEnabled = false,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(paddedDays) { day ->
                            if (day == 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                )
                            } else {
                                val dayDate = uiState.selectedMonth.atDay(day)
                                val dayEvents = uiState.eventsByDay[day].orEmpty()
                                val dotColors = dayEvents.map { resolveEventAccentColor(it) }.take(3)
                                val isSelected = dayDate == uiState.selectedDate
                                val isToday = dayDate == today

                                val cellBackground = when {
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                                val dayNumberColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary
                                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val dayDescription = if (dayEvents.isEmpty()) {
                                    "${dayDate.format(dayDescriptionFormatter)}, no events"
                                } else {
                                    "${dayDate.format(dayDescriptionFormatter)}, ${dayEvents.size} event${if (dayEvents.size > 1) "s" else ""}"
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(cellBackground)
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(
                                                        width = 1.5.dp,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        shape = RoundedCornerShape(16.dp)
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .clickable { viewModel.selectDate(dayDate) }
                                            .semantics { contentDescription = dayDescription },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = day.toString(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = dayNumberColor,
                                                maxLines = 1
                                            )
                                            if (dotColors.isNotEmpty()) {
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    dotColors.forEach { dotColor ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(
                                                                    if (isSelected) {
                                                                        MaterialTheme.colorScheme.onPrimary
                                                                    } else {
                                                                        dotColor
                                                                    }
                                                                )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (dayEvents.size > 3) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiary),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (dayEvents.size > 9) "9+" else dayEvents.size.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, lineHeight = 10.sp),
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onTertiary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Selected-day agenda heading + add action.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.selectedDate.format(agendaFormatter),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            uiState.selectedDateEvents.isEmpty() -> "Nothing scheduled"
                            uiState.selectedDateEvents.size == 1 -> "1 moment on this day"
                            else -> "${uiState.selectedDateEvents.size} moments on this day"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalButton(
                    onClick = addForSelectedDate,
                    modifier = Modifier.height(42.dp),
                    shape = RoundedCornerShape(percent = 50),
                    contentPadding = PaddingValues(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (uiState.selectedDateEvents.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.CalendarMonth,
                        title = "Nothing on this day",
                        body = "This day is clear. Add a moment for ${uiState.selectedDate.format(dayDescriptionFormatter)} whenever you're ready.",
                        actionLabel = "Add moment",
                        onActionClick = addForSelectedDate
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    itemsIndexed(uiState.selectedDateEvents, key = { _, item -> item.id }) { index, event ->
                        EventCard(
                            modifier = Modifier.staggeredAppear(index),
                            event = event,
                            onClick = { onNavigateToEditEvent(event.id) },
                            onFavoriteClick = { viewModel.toggleFavorite(event) },
                            onDeleteClick = { eventToDelete = event },
                            onSendWishesClick = { wishesTargetEvent = event }
                        )
                    }
                }
            }
        }
    }
}
