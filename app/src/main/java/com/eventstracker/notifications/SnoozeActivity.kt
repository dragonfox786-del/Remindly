package com.eventstracker.notifications

import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.ui.components.SnoozeOptionsContent
import com.eventstracker.ui.components.formatSnoozeTime
import com.eventstracker.ui.theme.RemindlyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Translucent activity opened from the reminder notification's "Snooze" action. */
@AndroidEntryPoint
class SnoozeActivity : ComponentActivity() {

    @Inject lateinit var eventRepository: EventRepository
    @Inject lateinit var reminderScheduler: ReminderScheduler
    @Inject lateinit var reminderLogRepository: ReminderLogRepository

    private var eventId: Long = -1L
    private var occurrenceMillis: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        occurrenceMillis = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, -1L)
        if (eventId <= 0L) {
            finish()
            return
        }
        setContent {
            RemindlyTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { finish() }
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(12.dp)
                            // Swallow taps inside the card so they do not reach the scrim.
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            ),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        SnoozeOptionsContent(
                            onPick = { trigger -> snoozeUntil(trigger) },
                            onCancel = { finish() }
                        )
                    }
                }
            }
        }
    }

    private fun snoozeUntil(triggerMillis: Long) {
        val id = eventId
        val occurrence = occurrenceMillis
        lifecycleScope.launch {
            val event = eventRepository.getEventById(id)
            if (event != null) {
                reminderScheduler.scheduleSnoozeAt(event, triggerMillis, occurrence)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(ReminderScheduler.NOTIFICATION_TAG_REMINDER, id.toInt())
            runCatching { reminderLogRepository.markSnoozedForEvent(id) }
            Toast.makeText(
                applicationContext,
                "Snoozed until ${formatSnoozeTime(triggerMillis)}",
                Toast.LENGTH_SHORT
            ).show()
            finish()
        }
    }

    companion object {
        const val EXTRA_EVENT_ID = "snooze_event_id"
        const val EXTRA_OCCURRENCE_MILLIS = "snooze_occurrence_millis"
    }
}
