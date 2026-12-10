package com.eventstracker.notifications

import android.net.Uri

/**
 * PendingIntent matching ignores extras (Intent.filterEquals), so every distinct notification
 * intent gets its own data Uri: remindly://event/{id}/{kind}/{action}.
 */
object NotificationIntents {
    const val KIND_REMINDER = "reminder"
    const val KIND_COUNTDOWN = "countdown"

    const val ACTION_OPEN = "open"
    const val ACTION_WISHES = "wishes"
    const val ACTION_SNOOZE = "snooze"
    const val ACTION_DISMISS = "dismiss"
    const val ACTION_SNOOZE_PICK = "snooze_pick"
    const val ACTION_SWIPE = "swipe"

    fun uri(eventId: Long, kind: String, action: String): Uri =
        Uri.parse("remindly://event/$eventId/$kind/$action")
}
