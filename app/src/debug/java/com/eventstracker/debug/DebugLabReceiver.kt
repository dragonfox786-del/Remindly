package com.eventstracker.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.eventstracker.data.repository.EventRepository
import com.eventstracker.domain.model.Event
import com.eventstracker.domain.model.EventCategory
import com.eventstracker.domain.model.ReminderType
import com.eventstracker.domain.model.RepeatRule
import com.eventstracker.domain.util.EventDateUtils
import com.eventstracker.notifications.ReminderScheduler
import com.eventstracker.widgets.EventWidget
import com.eventstracker.widgets.StackTuning
import com.eventstracker.widgets.StackWidgetProvider
import com.eventstracker.widgets.WidgetAlarmLab
import com.eventstracker.widgets.WidgetRefreshScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * Debug-build-only adb hooks for testing widget timing on a real phone without rebuilding:
 *
 *   P=com.eventstracker/com.eventstracker.debug.DebugLabReceiver
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.ADD_EVENT --ei min 3 [--es title LabTest]
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.SET_MODE --es mode auto|alarmclock|exact|exact_wakeup
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.STATUS
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.DELETE_TEST
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.CLEAR_LOG
 *
 *   adb shell am broadcast -n $P -a com.eventstracker.debug.SET_STACK \
 *       [--ez reset true] [--ef fits 12] [--ei flipMs 2200] [--ei padH 8] [--ei padV 12] [--ef emojiSp 28]
 *     (Stack widget card tuning without a rebuild; redraws the stack widgets.)
 *
 * Lateness log: adb shell run-as com.eventstracker cat shared_prefs/widget_alarm_lab.xml
 * or: adb logcat -s WidgetAlarmLab
 */
@AndroidEntryPoint
class DebugLabReceiver : BroadcastReceiver() {

    @Inject
    lateinit var eventRepository: EventRepository

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val result = try {
                handle(appContext, intent)
            } catch (e: Exception) {
                "error: ${e.javaClass.simpleName}: ${e.message}"
            }
            pending.resultData = result
            pending.finish()
        }
    }

    private suspend fun handle(context: Context, intent: Intent): String = when (intent.action) {
        ACTION_ADD_EVENT -> {
            val minutes = intent.getIntExtra("min", 3).coerceAtLeast(1)
            val title = intent.getStringExtra("title")?.takeIf { it.isNotBlank() } ?: TEST_PREFIX
            // Whole minute, like events made in the UI.
            val at = LocalDateTime.now().withSecond(0).withNano(0).plusMinutes(minutes.toLong())
            val event = Event(
                title = title,
                category = EventCategory.OTHER,
                date = EventDateUtils.fromLocalDateTime(at),
                repeatRule = RepeatRule.NONE,
                reminderType = ReminderType.CUSTOM,
                reminderOffsetsMinutes = listOf(0)
            )
            val id = eventRepository.insertEvent(event)
            reminderScheduler.scheduleReminder(event.copy(id = id))
            EventWidget.updateAllWidgets(context)
            "added id=$id title=$title at=$at mode=${WidgetAlarmLab.mode(context)}"
        }
        ACTION_DELETE_TEST -> {
            val tests = eventRepository.getAllEventsOnce().filter {
                it.title.startsWith(TEST_PREFIX) || it.title == "LiveTest"
            }
            tests.forEach {
                reminderScheduler.cancelAllForEvent(it.id)
                eventRepository.deleteEventById(it.id)
            }
            EventWidget.updateAllWidgets(context)
            "deleted ${tests.size}: ${tests.joinToString { it.title }}"
        }
        ACTION_SET_MODE -> {
            val mode = intent.getStringExtra("mode")
            if (mode !in WidgetAlarmLab.MODES) {
                "unknown mode '$mode'; use one of ${WidgetAlarmLab.MODES}"
            } else {
                WidgetAlarmLab.setMode(context, mode!!)
                WidgetRefreshScheduler.rearm(context)
                "mode=$mode (alarm re-armed)"
            }
        }
        ACTION_SET_STACK -> {
            fun float(key: String) = if (intent.hasExtra(key)) intent.getFloatExtra(key, 0f) else null
            fun int(key: String) = if (intent.hasExtra(key)) intent.getIntExtra(key, 0) else null
            val values = StackTuning.set(
                context,
                reset = intent.getBooleanExtra("reset", false),
                fits = float("fits"),
                flipMs = int("flipMs"),
                padH = int("padH"),
                padV = int("padV"),
                emojiSp = float("emojiSp")
            )
            StackWidgetProvider.refreshAll(context)
            "stack=$values"
        }
        ACTION_CLEAR_LOG -> {
            WidgetAlarmLab.clearLog(context)
            "log cleared"
        }
        else -> "mode=${WidgetAlarmLab.mode(context)}"
    }

    companion object {
        const val ACTION_ADD_EVENT = "com.eventstracker.debug.ADD_EVENT"
        const val ACTION_DELETE_TEST = "com.eventstracker.debug.DELETE_TEST"
        const val ACTION_SET_MODE = "com.eventstracker.debug.SET_MODE"
        const val ACTION_CLEAR_LOG = "com.eventstracker.debug.CLEAR_LOG"
        const val ACTION_SET_STACK = "com.eventstracker.debug.SET_STACK"
        const val TEST_PREFIX = "LabTest"
    }
}
