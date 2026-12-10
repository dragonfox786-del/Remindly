package com.eventstracker.ui.components

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.eventstracker.domain.model.Event
import com.eventstracker.widgets.CountdownWidgetPins
import kotlinx.coroutines.launch

/**
 * "Show on Countdown widget" for an event. Lets the user pick the widget's event from the app,
 * which is the only way on launchers that skip the widget's configure screen (ColorOS).
 * Hidden when the event is unsaved or no Countdown widget is on the home screen.
 */
@Composable
fun CountdownWidgetPinButton(event: Event, modifier: Modifier = Modifier) {
    if (event.id <= 0L) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var slots by remember(event.id) { mutableStateOf<List<CountdownWidgetPins.Slot>?>(null) }
    var reload by remember { mutableStateOf(0) }
    var choosing by remember { mutableStateOf(false) }

    LaunchedEffect(event.id, reload) {
        slots = runCatching { CountdownWidgetPins.slots(context) }.getOrDefault(emptyList())
    }
    val current = slots ?: return
    if (current.isEmpty()) return

    val title = event.displayTitle()
    val pinnedHere = current.filter { it.pinnedEventId == event.id }

    fun pinTo(targets: List<CountdownWidgetPins.Slot>, eventId: Long?, message: String) {
        scope.launch {
            val ok = runCatching { targets.forEach { CountdownWidgetPins.pin(context, it.glanceId, eventId) } }.isSuccess
            Toast.makeText(context, if (ok) message else "Couldn't update the widget", Toast.LENGTH_SHORT).show()
            reload++
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                when {
                    pinnedHere.isNotEmpty() ->
                        pinTo(pinnedHere, null, "Countdown widget is back to the next upcoming event")
                    current.size == 1 ->
                        pinTo(current, event.id, "Countdown widget now shows $title")
                    else -> choosing = true
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(imageVector = Icons.Default.Widgets, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (pinnedHere.isNotEmpty()) "On widget · Switch to automatic" else "Show on Countdown widget",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }

    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Which Countdown widget?") },
            text = {
                Column {
                    current.forEachIndexed { index, slot ->
                        val state = when (slot.pinnedEventId) {
                            null -> "automatic"
                            event.id -> "this event"
                            else -> "another event"
                        }
                        TextButton(
                            onClick = {
                                choosing = false
                                pinTo(listOf(slot), event.id, "Countdown widget ${index + 1} now shows $title")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Widget ${index + 1} (now: $state)", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { choosing = false }) { Text("Cancel") }
            }
        )
    }
}
