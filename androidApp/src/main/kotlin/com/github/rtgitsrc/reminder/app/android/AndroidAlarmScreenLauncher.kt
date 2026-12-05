package com.github.rtgitsrc.reminder.app.android

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.net.toUri
import com.github.rtgitsrc.reminder.platform.android.ACTION_SESSION_ENDED
import com.github.rtgitsrc.reminder.platform.android.AlarmScreenLauncher
import com.github.rtgitsrc.reminder.platform.android.EXTRA_FIRING_TOKEN
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REMINDER_ID
import com.github.rtgitsrc.reminder.platform.android.EXTRA_REVISION
import com.github.rtgitsrc.reminder.platform.android.EXTRA_SESSION_TOKEN

class AndroidAlarmScreenLauncher(
    private val context: Context,
) : AlarmScreenLauncher {


    override fun dismiss(reminderId: String, firingToken: String) {
        context.sendBroadcast(
            Intent(ACTION_SESSION_ENDED)
                .setPackage(context.packageName)
                .putExtra(EXTRA_SESSION_TOKEN, firingToken)
                .putExtra(EXTRA_REMINDER_ID, reminderId),
        )
    }

    override fun fullScreenIntent(
        reminderId: String,
        revision: String,
        firingToken: String,
    ): PendingIntent {
        val intent = alarmIntent(reminderId, revision, firingToken)
            .setData("reminder://alarmscreen/$reminderId/$firingToken".toUri())
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            if (Build.VERSION.SDK_INT >= 35) {
                ActivityOptions.makeBasic().apply {
                    setPendingIntentCreatorBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                }.toBundle()
            } else null,
        )
    }

    private fun alarmIntent(reminderId: String, revision: String, firingToken: String) =
        Intent(context, AlarmActivity::class.java)
            .putExtra(EXTRA_REMINDER_ID, reminderId)
            .putExtra(EXTRA_REVISION, revision)
            .putExtra(EXTRA_SESSION_TOKEN, firingToken)
            .putExtra(EXTRA_FIRING_TOKEN, firingToken)
}
