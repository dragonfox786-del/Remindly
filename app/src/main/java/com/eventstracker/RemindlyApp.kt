package com.eventstracker

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.eventstracker.notifications.RemindlyWorkers
import com.eventstracker.notifications.RescheduleRemindersWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RemindlyApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        RemindlyWorkers.scheduleAll(this)
        // Re-arm alarms on every app start (idempotent) in case the system dropped them.
        RescheduleRemindersWorker.enqueue(this)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val reminderChannel = NotificationChannel(
                REMINDER_CHANNEL_ID,
                "Event Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifications for upcoming events"
                enableVibration(true)
            }

            val countdownChannel = NotificationChannel(
                COUNTDOWN_CHANNEL_ID,
                "Countdown Notifications",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing countdown for favorite events"
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(reminderChannel)
            notificationManager.createNotificationChannel(countdownChannel)
        }
    }

    companion object {
        const val REMINDER_CHANNEL_ID = "reminder_channel"
        const val COUNTDOWN_CHANNEL_ID = "countdown_channel"
    }
}
