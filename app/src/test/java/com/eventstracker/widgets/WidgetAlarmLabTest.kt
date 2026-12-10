package com.eventstracker.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetAlarmLabTest {

    @Test
    fun `auto uses alarm clock only at an event moment`() {
        assertEquals(WidgetAlarmLab.MODE_ALARM_CLOCK, WidgetAlarmLab.resolve(WidgetAlarmLab.MODE_AUTO, isMoment = true, canExact = true))
        assertEquals(WidgetAlarmLab.MODE_EXACT, WidgetAlarmLab.resolve(WidgetAlarmLab.MODE_AUTO, isMoment = false, canExact = true))
    }

    @Test
    fun `without exact permission everything is inexact`() {
        WidgetAlarmLab.MODES.forEach { mode ->
            assertEquals(WidgetAlarmLab.MODE_INEXACT, WidgetAlarmLab.resolve(mode, isMoment = true, canExact = false))
            assertEquals(WidgetAlarmLab.MODE_INEXACT, WidgetAlarmLab.resolve(mode, isMoment = false, canExact = false))
        }
    }

    @Test
    fun `explicit override wins and unknown falls back to auto`() {
        assertEquals(WidgetAlarmLab.MODE_EXACT, WidgetAlarmLab.resolve(WidgetAlarmLab.MODE_EXACT, isMoment = true, canExact = true))
        assertEquals(WidgetAlarmLab.MODE_ALARM_CLOCK, WidgetAlarmLab.resolve(WidgetAlarmLab.MODE_ALARM_CLOCK, isMoment = false, canExact = true))
        assertEquals(WidgetAlarmLab.MODE_ALARM_CLOCK, WidgetAlarmLab.resolve("bogus", isMoment = true, canExact = true))
        assertEquals(WidgetAlarmLab.MODE_EXACT, WidgetAlarmLab.resolve("bogus", isMoment = false, canExact = true))
    }
}
