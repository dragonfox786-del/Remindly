package com.eventstracker.ui.util

import androidx.compose.ui.graphics.Color
import com.eventstracker.ui.theme.PastelLavender
import com.eventstracker.ui.theme.PastelSky

/** Coarse part of the day, used for the Home greeting and the hero background tint. */
enum class TimeOfDay(val greeting: String) {
    Morning("Good morning ☀️"),
    Afternoon("Good afternoon 🌤️"),
    Evening("Good evening 🌙"),
    Night("Late night ✨");

    companion object {
        fun fromHour(hour: Int): TimeOfDay = when (hour) {
            in 5..11 -> Morning
            in 12..16 -> Afternoon
            in 17..21 -> Evening
            else -> Night
        }
    }
}

/** Subtle tint for [timeOfDay]: peach, sky, lavender, deep indigo; deepened for dark theme. */
fun timeOfDayTint(timeOfDay: TimeOfDay, darkTheme: Boolean): Color =
    if (darkTheme) {
        when (timeOfDay) {
            TimeOfDay.Morning -> Color(0xFF5E3A33)
            TimeOfDay.Afternoon -> Color(0xFF24425E)
            TimeOfDay.Evening -> Color(0xFF34397A)
            TimeOfDay.Night -> Color(0xFF1E2250)
        }
    } else {
        when (timeOfDay) {
            TimeOfDay.Morning -> Color(0xFFFFD9C7)
            TimeOfDay.Afternoon -> PastelSky
            TimeOfDay.Evening -> PastelLavender
            TimeOfDay.Night -> Color(0xFFB8BBF2)
        }
    }
