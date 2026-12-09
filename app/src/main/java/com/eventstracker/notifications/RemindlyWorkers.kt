package com.eventstracker.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.eventstracker.data.backup.BackupManager
import com.eventstracker.data.local.SettingsDataStore
import com.eventstracker.widgets.EventWidget
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

@HiltWorker
class WidgetRefreshWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            EventWidget.updateAllWidgets(context)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

@HiltWorker
class CountdownRefreshWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val countdownNotificationManager: CountdownNotificationManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            countdownNotificationManager.refreshCountdowns()
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/**
 * Refreshes widgets and countdown notifications right after local midnight, then schedules itself for the
 * following midnight (alternating between two unique work names so it never replaces itself while running).
 */
@HiltWorker
class MidnightRefreshWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val countdownNotificationManager: CountdownNotificationManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val current = inputData.getString(RemindlyWorkers.KEY_SLOT) ?: RemindlyWorkers.MIDNIGHT_WORK_A
        val next = if (current == RemindlyWorkers.MIDNIGHT_WORK_A) {
            RemindlyWorkers.MIDNIGHT_WORK_B
        } else {
            RemindlyWorkers.MIDNIGHT_WORK_A
        }
        return try {
            EventWidget.updateAllWidgets(context)
            countdownNotificationManager.refreshCountdowns()
            RemindlyWorkers.enqueueMidnightRefresh(context, next, ExistingWorkPolicy.REPLACE)
            Result.success()
        } catch (_: Exception) {
            RemindlyWorkers.enqueueMidnightRefresh(context, next, ExistingWorkPolicy.REPLACE)
            Result.success()
        }
    }
}

@HiltWorker
class BackupSyncWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted workerParams: WorkerParameters,
    private val settingsDataStore: SettingsDataStore,
    private val backupManager: BackupManager
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            if (settingsDataStore.autoBackupEnabled.first()) {
                backupManager.exportAutoBackup().getOrThrow()
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object RemindlyWorkers {

    private const val WIDGET_REFRESH_WORK_NAME = "remindly_widget_refresh"
    private const val COUNTDOWN_REFRESH_WORK_NAME = "remindly_countdown_refresh"
    private const val BACKUP_SYNC_WORK_NAME = "remindly_backup_sync"
    private const val IMMEDIATE_WIDGET_REFRESH_WORK_NAME = "remindly_immediate_widget_refresh"
    private const val IMMEDIATE_COUNTDOWN_REFRESH_WORK_NAME = "remindly_immediate_countdown_refresh"

    internal const val KEY_SLOT = "slot"
    internal const val MIDNIGHT_WORK_A = "remindly_midnight_refresh_a"
    internal const val MIDNIGHT_WORK_B = "remindly_midnight_refresh_b"

    fun millisUntilNextMidnight(now: ZonedDateTime = ZonedDateTime.now()): Long {
        val next = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        return Duration.between(now, next).toMillis() + 5_000L
    }

    internal fun enqueueMidnightRefresh(context: Context, slot: String, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<MidnightRefreshWorker>()
            .setInitialDelay(millisUntilNextMidnight(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_SLOT to slot))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(slot, policy, request)
    }

    fun scheduleAll(context: Context) {
        val workManager = WorkManager.getInstance(context)

        // Date-change refresh. KEEP leaves an already queued job in place; the worker re-arms itself.
        enqueueMidnightRefresh(context, MIDNIGHT_WORK_A, ExistingWorkPolicy.KEEP)

        // Detailed countdown text includes hours/minutes, so refresh widgets at the
        // shortest WorkManager periodic interval. This is best-effort and may be
        // deferred by Android battery optimizations.
        val widgetRefreshRequest = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
            15, TimeUnit.MINUTES
        ).build()
        workManager.enqueueUniquePeriodicWork(
            WIDGET_REFRESH_WORK_NAME,
            // UPDATE is important for existing installs: KEEP would preserve the old 6-hour schedule.
            ExistingPeriodicWorkPolicy.UPDATE,
            widgetRefreshRequest
        )

        val countdownRefreshRequest = PeriodicWorkRequestBuilder<CountdownRefreshWorker>(
            15, TimeUnit.MINUTES
        ).build()
        workManager.enqueueUniquePeriodicWork(
            COUNTDOWN_REFRESH_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            countdownRefreshRequest
        )

        val backupSyncRequest = PeriodicWorkRequestBuilder<BackupSyncWorker>(
            24, TimeUnit.HOURS
        ).setConstraints(
            Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
        ).build()
        workManager.enqueueUniquePeriodicWork(
            BACKUP_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            backupSyncRequest
        )
    }

    fun triggerWidgetAndCountdownRefresh(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.enqueueUniqueWork(
            IMMEDIATE_WIDGET_REFRESH_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetRefreshWorker>().build()
        )
        workManager.enqueueUniqueWork(
            IMMEDIATE_COUNTDOWN_REFRESH_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<CountdownRefreshWorker>().build()
        )
    }
}
