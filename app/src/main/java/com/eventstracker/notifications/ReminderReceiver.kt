package com.eventstracker.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.eventstracker.MainActivity
import com.eventstracker.R
import com.eventstracker.RemindlyApp
import com.eventstracker.ui.theme.*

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

        showNotification(context, eventId, eventTitle, categoryColor)
    }

    private fun showNotification(
        context: Context,
        eventId: Long,
        title: String,
        color: androidx.compose.ui.graphics.Color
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
            .setSmallIcon(android.R.drawable.ic_dialog_info)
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

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // Re-schedule all reminders after device boot
            // This would be implemented with WorkManager to fetch events from DB
        }
    }
}