package com.eventstracker.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition

/**
 * Chooses which event a Countdown widget shows, from inside the app. Needed because some
 * launchers (ColorOS) skip the widget's configure screen and offer no "reconfigure".
 */
object CountdownWidgetPins {

    /** A Countdown widget on the home screen and the event pinned to it (null = automatic). */
    data class Slot(val glanceId: GlanceId, val appWidgetId: Int, val pinnedEventId: Long?)

    suspend fun slots(context: Context): List<Slot> {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)
        return manager.getGlanceIds(CountdownWidget::class.java).map { glanceId ->
            val pinned = getAppWidgetState(appContext, PreferencesGlanceStateDefinition, glanceId)[
                CountdownWidget.KEY_EVENT_ID
            ]
            Slot(glanceId, manager.getAppWidgetId(glanceId), pinned)
        }.sortedBy { it.appWidgetId }
    }

    /** Pins [eventId] to the widget, or makes it automatic again when [eventId] is null. */
    suspend fun pin(context: Context, glanceId: GlanceId, eventId: Long?) {
        val appContext = context.applicationContext
        updateAppWidgetState(appContext, glanceId) { prefs ->
            if (eventId == null) {
                prefs.remove(CountdownWidget.KEY_EVENT_ID)
            } else {
                prefs[CountdownWidget.KEY_EVENT_ID] = eventId
            }
        }
        CountdownWidget().update(appContext, glanceId)
    }
}
