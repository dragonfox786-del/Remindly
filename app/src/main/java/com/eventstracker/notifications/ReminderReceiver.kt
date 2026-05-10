package com.eventstracker.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.ui.theme.AnniversaryPurple
import com.eventstracker.ui.theme.BirthdayOrange
import com.eventstracker.ui.theme.OtherBlue
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra("event_id", -1)
        val eventTitle = intent.getStringExtra("event_title") ?: "Event"
        val eventCategory = intent.getStringExtra("event_category") ?: "OTHER"

        val categoryColor = when (eventCategory) {
            "BIRTHDAY" -> BirthdayOrange
            "ANNIVERSARY" -> AnniversaryPurple
            else -> OtherBlue
        }

        showNotification(context, eventId, eventTitle)
    }

    private fun showNotification(
        context: Context,
        eventId: Long,
        title: String
    ) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            eventId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, RemindlyApp.REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("🎉 $title")
            .setContentText("Event is coming up!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(eventId.toInt(), notification)
    }
}

@HiltWorker
class RescheduleRemindersWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: androidx.work.WorkerParameters,
    private val eventRepository: EventRepository,
    private val reminderScheduler: ReminderScheduler
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val events = eventRepository.getAllEvents().first()
            events.forEach { event ->
                reminderScheduler.scheduleReminder(event)
                reminderScheduler.scheduleRepeatingReminder(event)
            }
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "reschedule_reminders"

        fun enqueue(context: Context) {
            val workRequest = OneTimeWorkRequestBuilder<RescheduleRemindersWorker>()
                .setInputData(workDataOf())
                .build()

            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, workRequest)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            RescheduleRemindersWorker.enqueue(context)
        }
    }
}