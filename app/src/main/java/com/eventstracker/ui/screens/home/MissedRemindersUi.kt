@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.eventstracker.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventstracker.data.repository.MissedReminder
import com.eventstracker.domain.util.ReminderLogRules
import com.eventstracker.ui.components.SnoozeOptionsContent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Compact tappable card shown at the top of the Home list when reminders were missed. */
@Composable
fun MissedRemindersBanner(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (count == 1) "1 reminder needs attention" else "$count reminders need attention",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Review",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

/** Bottom sheet listing missed reminders with Done / Snooze / Dismiss actions and "Clear all". */
@Composable
fun MissedRemindersSheet(
    items: List<MissedReminder>,
    onDismissRequest: () -> Unit,
    onDone: (MissedReminder) -> Unit,
    onSnooze: (MissedReminder, Long) -> Unit,
    onDismissItem: (MissedReminder) -> Unit,
    onClearAll: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var snoozeTarget by remember { mutableStateOf<MissedReminder?>(null) }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a", Locale.getDefault()) }
    val zone = remember { ZoneId.systemDefault() }

    ModalBottomSheet(onDismissRequest = onDismissRequest, sheetState = sheetState) {
        val target = snoozeTarget
        if (target != null) {
            SnoozeOptionsContent(
                onPick = { trigger ->
                    onSnooze(target, trigger)
                    snoozeTarget = null
                },
                onCancel = { snoozeTarget = null },
                modifier = Modifier.navigationBarsPadding()
            )
        } else {
            Column(modifier = Modifier.navigationBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Needs attention",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearAll) { Text("Clear all") }
                }
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(items, key = { it.logId }) { item ->
                        val now = System.currentTimeMillis()
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                Text(
                                    text = "${item.event.effectiveIcon()} ${item.event.displayTitle()}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Instant.ofEpochMilli(item.occurrenceMillis).atZone(zone).format(dateFormatter) +
                                        " · " + ReminderLogRules.agoLabel(item.firedAt, now),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onDone(item) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) { Text("Done") }
                                    OutlinedButton(
                                        onClick = { snoozeTarget = item },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                                    ) { Text("Snooze") }
                                    TextButton(onClick = { onDismissItem(item) }) { Text("Dismiss") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
