package com.eventstracker.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.eventstracker.MainActivity
import com.eventstracker.R
import com.eventstracker.RemindlyApp
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.data.repository.ReminderLogRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.ui.theme.categoryColor as resolveCategoryColor
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.security.AppLockManager
import com.eventstracker.ui.permissions.PermissionHelper
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CountdownNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventRepository: EventRepository,
    private val settingsDataStore: SettingsDataStore,
    private val appLockManager: AppLockManager
) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val notificationManager: NotificationManager
        get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    suspend fun refreshCountdowns() {
        val notificationsEnabled = settingsDataStore.notificationsEnabled.first()
        val countdownEnabled = settingsDataStore.countdownNotificationsEnabled.first()
        val hasPermission = PermissionHelper.hasNotificationPermission(context)

        val allEvents = eventRepository.getAllEventsOnce()

        if (!notificationsEnabled || !countdownEnabled || !hasPermission) {
            cancelAllCountdownNotifications(allEvents)
            return
        }

        val now = System.currentTimeMillis()
        val zoneId = ZoneId.systemDefault()
        val today = LocalDate.now(zoneId)
        val activeNotificationIds = mutableSetOf<Int>()

        allEvents
            .asSequence()
            .filter { it.isFavorite }
            .forEach { event ->
                val targetOccurrenceMillis = resolveActiveCountdownOccurrenceMillis(
                    event = event,
                    nowMillis = now,
                    today = today,
                    zoneId = zoneId
                ) ?: return@forEach

                if (isOccurrenceDismissed(event.id, targetOccurrenceMillis)) {
                    return@forEach
                }
                if (isSnoozed(event.id, now)) {
                    return@forEach
                }

                val notificationId = notificationIdFor(event.id)
                activeNotificationIds.add(notificationId)
                postCountdownNotification(
                    event = event,
                    notificationId = notificationId,
                    targetOccurrenceMillis = targetOccurrenceMillis,
                    nowMillis = now,
                    zoneId = zoneId
                )
            }

        cancelStaleCountdownNotifications(activeNotificationIds, allEvents)
    }

    fun resolveTargetOccurrenceMillis(
        event: Event,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val today = EventDateUtils.instantToLocalDate(nowMillis, zoneId)
        return resolveActiveCountdownOccurrenceMillis(event, nowMillis, today, zoneId)
            ?: EventDateUtils.nextOccurrenceMillis(event, nowMillis, zoneId)
    }

    fun markOccurrenceDismissed(eventId: Long, occurrenceMillis: Long) {
        prefs.edit()
            .putLong(dismissedKey(eventId), occurrenceMillis)
            .apply()
    }

    fun isOccurrenceDismissed(eventId: Long, occurrenceMillis: Long): Boolean {
        val saved = prefs.getLong(dismissedKey(eventId), -1L)
        return saved > 0L && saved == occurrenceMillis
    }

    fun markSnoozed(eventId: Long, snoozeUntilMillis: Long) {
        prefs.edit()
            .putLong(snoozedKey(eventId), snoozeUntilMillis)
            .apply()
    }

    fun isSnoozed(eventId: Long, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val until = prefs.getLong(snoozedKey(eventId), -1L)
        return until > nowMillis
    }

    fun cancelCountdownForEvent(eventId: Long) {
        notificationManager.cancel(ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN, notificationIdFor(eventId))
    }

    private fun resolveActiveCountdownOccurrenceMillis(
        event: Event,
        nowMillis: Long,
        today: LocalDate,
        zoneId: ZoneId
    ): Long? {
        val nextDate = EventDateUtils.nextOccurrenceDate(event, today, zoneId)
        return if (nextDate == today) {
            val eventTime = EventDateUtils.toLocalDateTime(event.date).toLocalTime()
            EventDateUtils.occurrenceToInstantMillis(nextDate.atTime(eventTime), zoneId)
        } else {
            val nextMillis = EventDateUtils.nextOccurrenceMillis(event, nowMillis, zoneId)
            if (nextMillis > nowMillis && nextMillis <= nowMillis + TWENTY_FOUR_HOURS_MILLIS) {
                nextMillis
            } else {
                null
            }
        }
    }

    private fun postCountdownNotification(
        event: Event,
        notificationId: Int,
        targetOccurrenceMillis: Long,
        nowMillis: Long,
        zoneId: ZoneId
    ) {
        val categoryColor = resolveCategoryColor(event.category)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            data = NotificationIntents.uri(event.id, NotificationIntents.KIND_COUNTDOWN, NotificationIntents.ACTION_OPEN)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_EVENT_ID, event.id)
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            requestCodeFor(event.id, REQUEST_OFFSET_OPEN),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wishesIntent = Intent(context, MainActivity::class.java).apply {
            data = NotificationIntents.uri(event.id, NotificationIntents.KIND_COUNTDOWN, NotificationIntents.ACTION_WISHES)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_WISHES_EVENT_ID, event.id)
        }
        val wishesPendingIntent = PendingIntent.getActivity(
            context,
            requestCodeFor(event.id, REQUEST_OFFSET_WISHES),
            wishesIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_SNOOZE
            data = NotificationIntents.uri(event.id, NotificationIntents.KIND_COUNTDOWN, NotificationIntents.ACTION_SNOOZE)
            putExtra(NotificationActionReceiver.EXTRA_EVENT_ID, event.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(event.id, REQUEST_OFFSET_SNOOZE),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DISMISS
            data = NotificationIntents.uri(event.id, NotificationIntents.KIND_COUNTDOWN, NotificationIntents.ACTION_DISMISS)
            putExtra(NotificationActionReceiver.EXTRA_EVENT_ID, event.id)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN)
            putExtra(NotificationActionReceiver.EXTRA_OCCURRENCE_MILLIS, targetOccurrenceMillis)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeFor(event.id, REQUEST_OFFSET_DISMISS),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val countdownText = EventDateUtils.getDetailedCountdownText(event, nowMillis, zoneId)
        val lockEnabled = appLockManager.isEnabled
        val builder = NotificationCompat.Builder(context, RemindlyApp.COUNTDOWN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("${event.effectiveIcon()} ${event.notificationTitle()}")
            .setContentText("⏳ $countdownText")
            .setColor(categoryColor.toArgb())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openAppPendingIntent)
            .addAction(R.drawable.ic_notification, "Send Wishes", wishesPendingIntent)
            .addAction(R.drawable.ic_notification, "Snooze", snoozePendingIntent)
            .addAction(R.drawable.ic_notification, "Dismiss", dismissPendingIntent)
            .addAction(R.drawable.ic_notification, "Open App", openAppPendingIntent)
        if (lockEnabled) {
            // Hide event details on the lock screen while the app lock is on.
            val publicVersion = NotificationCompat.Builder(context, RemindlyApp.COUNTDOWN_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Remindly")
                .setContentText("Countdown running")
                .build()
            builder
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
        }
        val notification = builder.build()

        notificationManager.notify(ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN, notificationId, notification)
    }

    private fun cancelAllCountdownNotifications(events: List<Event>) {
        cancelStaleCountdownNotifications(emptySet(), events)
    }

    private fun cancelStaleCountdownNotifications(
        activeIds: Set<Int>,
        events: List<Event>
    ) {
        val manager = notificationManager
        // Only touch countdown notifications (tagged); reminder notifications use a different tag.
        runCatching {
            manager.activeNotifications
                ?.filter {
                    it.tag == ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN && it.id !in activeIds
                }
                ?.forEach { manager.cancel(it.tag, it.id) }
        }
        events.forEach { event ->
            val id = notificationIdFor(event.id)
            if (id !in activeIds) {
                manager.cancel(ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN, id)
            }
        }
    }

    private fun requestCodeFor(eventId: Long, offset: Int): Int =
        (eventId.hashCode() * 31) + offset

    companion object {
        const val EXTRA_OPEN_WISHES_EVENT_ID = "open_wishes_event_id"

        const val PREFS_NAME = "remindly_countdown_prefs"
        private const val TWENTY_FOUR_HOURS_MILLIS = 24 * 3_600_000L
        private const val REQUEST_OFFSET_OPEN = 200
        private const val REQUEST_OFFSET_WISHES = 201
        private const val REQUEST_OFFSET_SNOOZE = 202
        private const val REQUEST_OFFSET_DISMISS = 203

        fun dismissedKey(eventId: Long): String = "dismissed_occ_$eventId"
        fun snoozedKey(eventId: Long): String = "snoozed_until_$eventId"

        /** Notification id; combine with [ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN] to address it. */
        fun notificationIdFor(eventId: Long): Int = eventId.toInt()
    }
}

@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var eventRepository: EventRepository

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var countdownNotificationManager: CountdownNotificationManager

    @Inject
    lateinit var reminderLogRepository: ReminderLogRepository

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        if (eventId <= 0L) return

        val action = intent.action ?: return
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        val occurrenceMillisExtra = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, -1L)

        val notificationTag = intent.getStringExtra(EXTRA_NOTIFICATION_TAG)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (action == ACTION_SWIPE) {
            // The notification is already gone (user swiped it away); nothing to cancel.
        } else if (notificationId > 0 && notificationTag != null) {
            notificationManager.cancel(notificationTag, notificationId)
        } else {
            notificationManager.cancel(ReminderScheduler.NOTIFICATION_TAG_REMINDER, eventId.toInt())
            notificationManager.cancel(ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN, eventId.toInt())
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val event = eventRepository.getEventById(eventId)
                val isReminderNotification = notificationTag == ReminderScheduler.NOTIFICATION_TAG_REMINDER
                when (action) {
                    ACTION_SWIPE -> {
                        if (isReminderNotification) {
                            runCatching { reminderLogRepository.markDismissedForEvent(eventId) }
                        }
                    }
                    ACTION_SNOOZE -> {
                        if (event != null) {
                            reminderScheduler.scheduleSnooze(event)
                        }
                        if (isReminderNotification) {
                            runCatching { reminderLogRepository.markSnoozedForEvent(eventId) }
                        }
                        if (notificationTag == ReminderScheduler.NOTIFICATION_TAG_COUNTDOWN) {
                            countdownNotificationManager.markSnoozed(
                                eventId = eventId,
                                snoozeUntilMillis = System.currentTimeMillis() + DEFAULT_SNOOZE_MILLIS
                            )
                        }
                    }
                    ACTION_DISMISS -> {
                        if (isReminderNotification) {
                            runCatching { reminderLogRepository.markDismissedForEvent(eventId) }
                        }
                        val targetOccurrence = when {
                            occurrenceMillisExtra > 0L -> occurrenceMillisExtra
                            event != null -> countdownNotificationManager.resolveTargetOccurrenceMillis(event)
                            else -> -1L
                        }
                        if (targetOccurrence > 0L) {
                            countdownNotificationManager.markOccurrenceDismissed(eventId, targetOccurrence)
                        }
                        countdownNotificationManager.cancelCountdownForEvent(eventId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.eventstracker.ACTION_SNOOZE"
        const val ACTION_DISMISS = "com.eventstracker.ACTION_DISMISS"
        const val ACTION_SWIPE = "com.eventstracker.ACTION_SWIPE"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_NOTIFICATION_TAG = "notification_tag"
        const val EXTRA_OCCURRENCE_MILLIS = "occurrence_millis"

        private const val DEFAULT_SNOOZE_MILLIS = 3_600_000L
    }
}
