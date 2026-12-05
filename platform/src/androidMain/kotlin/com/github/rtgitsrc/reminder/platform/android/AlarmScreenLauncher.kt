package com.github.rtgitsrc.reminder.platform.android

import android.app.PendingIntent

/**
 * Implementation lives in :androidApp so that :platform never references
 * entry-point classes (SPEC §9.2).
 */
interface AlarmScreenLauncher {
    fun dismiss(reminderId: String, firingToken: String)
    fun fullScreenIntent(reminderId: String, revision: String, firingToken: String): PendingIntent
}

const val ACTION_SESSION_ENDED = "com.github.rtgitsrc.reminder.action.SESSION_ENDED"
const val EXTRA_FIRING_TOKEN = "firingToken"
const val EXTRA_REMINDER_ID = "reminderId"
const val EXTRA_REVISION = "revision"
const val EXTRA_EFFECTIVE_MILLIS = "effectiveMillis"
const val EXTRA_ACTION = "action"
const val EXTRA_SESSION_TOKEN = "sessionToken"

object ReminderActionNames {
    const val DONE = "done"
    const val SNOOZE_HOUR = "snooze_hour"
    const val TOMORROW = "tomorrow"
    const val REPEAT = "repeat"
}
