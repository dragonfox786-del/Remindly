package com.eventstracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.ui.navigation.RemindlyNavHost
import com.eventstracker.ui.theme.RemindlyTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var pendingOpenEventId by mutableStateOf<Long?>(null)
    private var pendingWishesEventId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            pendingOpenEventId = extractOpenEventId(intent)
            pendingWishesEventId = extractOpenWishesEventId(intent)
        }
        setContent {
            RemindlyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RemindlyNavHost(
                        initialEventId = pendingOpenEventId,
                        initialWishesEventId = pendingWishesEventId,
                        onInitialEventConsumed = { pendingOpenEventId = null },
                        onInitialWishesConsumed = { pendingWishesEventId = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractOpenEventId(intent)?.let { eventId ->
            pendingOpenEventId = eventId
        }
        extractOpenWishesEventId(intent)?.let { eventId ->
            pendingWishesEventId = eventId
        }
    }

    private fun extractOpenEventId(intent: Intent?): Long? {
        val eventId = intent?.getLongExtra(EXTRA_OPEN_EVENT_ID, -1L) ?: -1L
        return eventId.takeIf { it > 0L }
    }

    private fun extractOpenWishesEventId(intent: Intent?): Long? {
        val eventId = intent?.getLongExtra(
            CountdownNotificationManager.EXTRA_OPEN_WISHES_EVENT_ID,
            -1L
        ) ?: -1L
        return eventId.takeIf { it > 0L }
    }

    companion object {
        const val EXTRA_OPEN_EVENT_ID = "open_event_id"
    }
}
