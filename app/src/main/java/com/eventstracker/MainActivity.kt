package com.eventstracker

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.notifications.CountdownNotificationManager
import com.eventstracker.notifications.NotificationIntents
import com.eventstracker.security.AppLockController
import com.eventstracker.security.AppLockHost
import com.eventstracker.security.AppLockManager
import com.eventstracker.security.LocalAppLock
import com.eventstracker.ui.navigation.RemindlyNavHost
import com.eventstracker.ui.theme.RemindlyTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
// FragmentActivity (a ComponentActivity) is required by androidx.biometric's BiometricPrompt.
class MainActivity : FragmentActivity() {

    @Inject lateinit var appLockManager: AppLockManager
    @Inject lateinit var reminderLogRepository: ReminderLogRepository
    private lateinit var appLock: AppLockController

    private var pendingOpenEventId by mutableStateOf<Long?>(null)
    private var pendingWishesEventId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appLock = AppLockController(this, appLockManager)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                appLockManager.config.collect { config ->
                    // Keep event details out of the Recents thumbnail while the lock is on.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        setRecentsScreenshotEnabled(!config.enabled)
                    }
                }
            }
        }
        if (savedInstanceState == null) {
            pendingOpenEventId = extractOpenEventId(intent)
            pendingWishesEventId = extractOpenWishesEventId(intent)
            markReminderDoneIfOpenedFromNotification(intent)
        }
        setContent {
            RemindlyTheme {
                CompositionLocalProvider(LocalAppLock provides appLock) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppLockHost(appLock) {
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
        }
    }

    override fun onStart() {
        super.onStart()
        appLockManager.onAppForegrounded()
    }

    override fun onResume() {
        super.onResume()
        appLock.autoPromptUnlock()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) appLockManager.onAppBackgrounded()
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
        markReminderDoneIfOpenedFromNotification(intent)
    }

    /** Tapping a reminder notification (remindly://event/{id}/reminder/open) marks its log entry DONE. */
    private fun markReminderDoneIfOpenedFromNotification(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "remindly") return
        val segments = uri.pathSegments
        if (segments.getOrNull(1) != NotificationIntents.KIND_REMINDER ||
            segments.getOrNull(2) != NotificationIntents.ACTION_OPEN
        ) return
        val eventId = segments.getOrNull(0)?.toLongOrNull() ?: return
        lifecycleScope.launch { runCatching { reminderLogRepository.markDoneForEvent(eventId) } }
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
