package com.eventstracker.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.eventstracker.MainActivity
import com.eventstracker.R
import com.eventstracker.RemindlyApp
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.domain.util.TitleMatcher
import com.eventstracker.security.AppLockManager
import com.eventstracker.ui.permissions.PermissionHelper
import com.eventstracker.ui.theme.categoryColor as resolveCategoryColor
import com.eventstracker.widgets.EventWidget
import com.eventstracker.widgets.WidgetRefresh
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ReminderReceiver : BroadcastReceiver() {

    @Inject
    lateinit var eventRepository: EventRepository

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    @Inject
    lateinit var stateStore: ReminderStateStore

    @Inject
    lateinit var reminderLogRepository: ReminderLogRepository

    @Inject
    lateinit var appLockManager: AppLockManager

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra(ReminderScheduler.EXTRA_EVENT_ID, -1L)
        if (eventId <= 0L) return

        val fallbackTitle = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_TITLE) ?: "Event"
        val fallbackCategoryName = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_CATEGORY) ?: "OTHER"
        val fallbackIcon = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ICON).orEmpty()
        val occurrenceMillis = intent.getLongExtra(ReminderScheduler.EXTRA_OCCURRENCE_MILLIS, -1L)
        val isDefault24h = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_DEFAULT_24H, false)
        val isSnooze = intent.getBooleanExtra(ReminderScheduler.EXTRA_IS_SNOOZE, false)

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val event = eventRepository.getEventById(eventId)
                if (isSnooze) {
                    stateStore.clearSnooze(eventId)
                } else {
                    // Record delivery before rescheduling so the scheduler does not re-arm this occurrence.
                    stateStore.markNotified(eventId, occurrenceMillis)
                }
                val category = event?.category ?: EventCategory.fromString(fallbackCategoryName)
                val title = event?.title ?: fallbackTitle
                val icon = event?.effectiveIcon()
                    ?: fallbackIcon.ifBlank { category.emoji }

                val categoryColor = runCatching {
                    val rawColor = event?.color?.trim().orEmpty()
                    if (rawColor.isNotEmpty()) Color(android.graphics.Color.parseColor(rawColor))
                    else null
                }.getOrNull() ?: resolveCategoryColor(category)

                if (settingsDataStore.notificationsEnabled.first() &&
                    PermissionHelper.hasNotificationPermission(context)
                ) {
                    val shownOccurrence = showNotification(
                        context = context,
                        eventId = eventId,
                        icon = icon,
                        title = title,
                        categoryColor = categoryColor,
                        event = event,
                        occurrenceMillis = occurrenceMillis,
                        isBirthday = category == EventCategory.BIRTHDAY
                    )
                    // Track delivery for the missed-reminders inbox (a re-fired snooze becomes PENDING again).
                    if (event != null) {
                        runCatching { reminderLogRepository.recordFired(eventId, shownOccurrence) }
                            .onFailure { android.util.Log.w("RemindlyLog", "recordFired failed", it) }
                    }
                }

                if (event != null && !isSnooze) {
                    reminderScheduler.scheduleReminder(
                        event = event,
                        fromDefault24hTrigger = isDefault24h,
                        triggeredOccurrenceMillis = occurrenceMillis
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotification(
        context: Context,
        eventId: Long,
        icon: String,
        title: String,
        categoryColor: Color,
        event: Event?,
        occurrenceMillis: Long,
        isBirthday: Boolean
    ): Long {
        val notificationId = eventId.toInt()
        val nowMillis = System.currentTimeMillis()
        val resolvedOccurrenceMillis = when {
            occurrenceMillis > 0L -> occurrenceMillis
            event != null -> EventDateUtils.nextOccurrenceMillis(event, nowMillis)
            else -> -1L
        }

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            data = NotificationIntents.uri(eventId, NotificationIntents.KIND_REMINDER, NotificationIntents.ACTION_OPEN)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_EVENT_ID, eventId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            eventId.toInt(),
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wishesIntent = Intent(context, MainActivity::class.java).apply {
            data = NotificationIntents.uri(eventId, NotificationIntents.KIND_REMINDER, NotificationIntents.ACTION_WISHES)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(CountdownNotificationManager.EXTRA_OPEN_WISHES_EVENT_ID, eventId)
        }
        val wishesPendingIntent = PendingIntent.getActivity(
            context,
            (eventId.hashCode() * 31) + REQUEST_OFFSET_WISHES,
            wishesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, SnoozeActivity::class.java).apply {
            data = NotificationIntents.uri(eventId, NotificationIntents.KIND_REMINDER, NotificationIntents.ACTION_SNOOZE_PICK)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(SnoozeActivity.EXTRA_EVENT_ID, eventId)
            putExtra(SnoozeActivity.EXTRA_OCCURRENCE_MILLIS, resolvedOccurrenceMillis)
        }
        val snoozePendingIntent = PendingIntent.getActivity(
            context,
            (eventId.hashCode() * 31) + REQUEST_OFFSET_SNOOZE,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val swipeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SWIPE
            data = NotificationIntents.uri(eventId, NotificationIntents.KIND_REMINDER, NotificationIntents.ACTION_SWIPE)
            putExtra(NotificationActionReceiver.EXTRA_EVENT_ID, eventId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, ReminderScheduler.NOTIFICATION_TAG_REMINDER)
        }
        val swipePendingIntent = PendingIntent.getBroadcast(
            context,
            (eventId.hashCode() * 31) + REQUEST_OFFSET_SWIPE,
            swipeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS
            data = NotificationIntents.uri(eventId, NotificationIntents.KIND_REMINDER, NotificationIntents.ACTION_DISMISS)
            putExtra(NotificationActionReceiver.EXTRA_EVENT_ID, eventId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, ReminderScheduler.NOTIFICATION_TAG_REMINDER)
            if (resolvedOccurrenceMillis > 0L) {
                putExtra(NotificationActionReceiver.EXTRA_OCCURRENCE_MILLIS, resolvedOccurrenceMillis)
            }
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            (eventId.hashCode() * 31) + REQUEST_OFFSET_DISMISS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = formatReminderContentText(event, resolvedOccurrenceMillis, nowMillis)
        val expandedText = buildString {
            append(contentText)
            if (event != null && event.reminderType.isInterval) {
                append("\n🔔 Reminder repeats every ${event.reminderType.hours}h")
            }
            if (!event?.notes.isNullOrBlank()) {
                append("\n")
                append(event!!.notes.trim())
            }
        }

        val builder = NotificationCompat.Builder(context, RemindlyApp.REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("$icon ${if (isBirthday) TitleMatcher.birthdayLabel(title) else title}")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setColor(categoryColor.toArgb())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(swipePendingIntent)
            .addAction(R.drawable.ic_notification, "Send Wishes", wishesPendingIntent)
            .addAction(R.drawable.ic_notification, "Snooze", snoozePendingIntent)
            .addAction(R.drawable.ic_notification, "Dismiss", dismissPendingIntent)
            .setAutoCancel(true)
        if (appLockManager.isEnabled) {
            // Hide event details on the lock screen while the app lock is on.
            val publicVersion = NotificationCompat.Builder(context, RemindlyApp.REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Remindly")
                .setContentText("You have an upcoming reminder")
                .build()
            builder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        }
        val notification = builder.build()

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(ReminderScheduler.NOTIFICATION_TAG_REMINDER, notificationId, notification)
        return resolvedOccurrenceMillis
    }

    private fun formatReminderContentText(
        event: Event?,
        occurrenceMillis: Long,
        nowMillis: Long
    ): String {
        if (occurrenceMillis <= 0L) {
            return event?.let { EventDateUtils.getDetailedCountdownText(it, nowMillis) }
                ?: "Event is coming up!"
        }
        val remainingMillis = occurrenceMillis - nowMillis
        return when {
            remainingMillis <= 60_000L -> "Today!"
            remainingMillis < 3_600_000L -> {
                val minutes = maxOf(1L, (remainingMillis + 30_000L) / 60_000L)
                "Starts in ${minutes}m"
            }
            remainingMillis <= 24 * 3_600_000L + 60_000L -> {
                val totalMinutes = (remainingMillis + 30_000L) / 60_000L
                val hours = totalMinutes / 60L
                val minutes = totalMinutes % 60L
                if (minutes == 0L) {
                    "Starts in ${hours}h"
                } else {
                    "Starts in ${hours}h ${minutes}m"
                }
            }
            event != null -> EventDateUtils.getDetailedCountdownText(event, nowMillis)
            else -> "Event is coming up!"
        }
    }

    companion object {
        private const val REQUEST_OFFSET_WISHES = 101
        private const val REQUEST_OFFSET_SNOOZE = 102
        private const val REQUEST_OFFSET_DISMISS = 103
        private const val REQUEST_OFFSET_SWIPE = 104
    }
}

@HiltWorker
class RescheduleRemindersWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: androidx.work.WorkerParameters,
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler,
    private val countdownNotificationManager: CountdownNotificationManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val events = eventRepository.getAllEventsOnce()
            reminderScheduler.rescheduleAll(events)
            countdownNotificationManager.refreshCountdowns()
            EventWidget.updateAllWidgets(context)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "reschedule_reminders"

        fun enqueue(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.KEEP) {
            val workRequest = OneTimeWorkRequestBuilder<RescheduleRemindersWorker>()
                .setInputData(workDataOf())
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, policy, workRequest)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                // REPLACE so the broadcast isn't dropped while an older run is still queued.
                RescheduleRemindersWorker.enqueue(context, ExistingWorkPolicy.REPLACE)
                // Re-arm the midnight refresh chain so its delay uses the new clock/zone
                // (single chain: cancel the alternate slot first). Skipped on DATE_CHANGED,
                // which fires at midnight while the chain itself is running.
                if (intent.action != Intent.ACTION_DATE_CHANGED) {
                    WorkManager.getInstance(context).cancelUniqueWork(RemindlyWorkers.MIDNIGHT_WORK_B)
                    RemindlyWorkers.enqueueMidnightRefresh(
                        context,
                        RemindlyWorkers.MIDNIGHT_WORK_A,
                        ExistingWorkPolicy.REPLACE
                    )
                }
                // Re-arm the widget alarm (lost on reboot) and redraw after time/zone changes.
                val pending = goAsync()
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.Default).launch {
                    try {
                        WidgetRefresh.refreshAllWidgets(appContext)
                    } catch (_: Exception) {
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
