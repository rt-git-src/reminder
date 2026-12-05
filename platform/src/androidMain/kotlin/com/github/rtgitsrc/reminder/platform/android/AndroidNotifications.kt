package com.github.rtgitsrc.reminder.platform.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.platform.R

object AndroidNotifications {

    const val CHANNEL_NORMAL = "normal"
    const val CHANNEL_IMPORTANT = "important"
    const val CHANNEL_URGENT = "urgent"
    const val CHANNEL_URGENT_SILENT = "urgent_silent"

    const val NOTIFICATION_ID = 1000
    private const val REQUEST_CODE = 100

    fun tag(reminderId: String): String = "reminder:$reminderId"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_NORMAL,
                context.getString(R.string.channel_normal),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_normal_desc)
                setSound(defaultSound, null)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_IMPORTANT,
                context.getString(R.string.channel_important),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_important_desc)
                setSound(defaultSound, null)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_URGENT,
                context.getString(R.string.channel_urgent),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_urgent_desc)
                setSound(alarmSound, alarmAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 400, 500)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_URGENT_SILENT,
                context.getString(R.string.channel_urgent_silent),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.channel_urgent_silent_desc)
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private fun channelFor(level: Level, silent: Boolean): String = when {
        silent -> CHANNEL_URGENT_SILENT
        level == Level.URGENT -> CHANNEL_URGENT
        level == Level.IMPORTANT -> CHANNEL_IMPORTANT
        else -> CHANNEL_NORMAL
    }

    fun post(
        context: Context,
        reminder: Reminder,
        level: Level,
        silent: Boolean = false,
        firingToken: String? = null,
        fullScreenIntent: PendingIntent? = null,
        launcherShowIntent: PendingIntent? = null,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.areNotificationsEnabled().not()) return

        // Keep system surfaces generic even when the user enables lock-screen
        // previews. Details are available in the unlocked editor/urgent activity.
        val title = context.getString(R.string.notification_fallback_body)
        val body = context.getString(R.string.notification_unlock)

        val publicVersion = Notification.Builder(context, channelFor(level, silent))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(context.getString(R.string.notification_fallback_body))
            .setContentText(context.getString(R.string.notification_unlock))
            .setContentIntent(editorIntent(context, reminder))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (reminder.repeat == null) {
            publicVersion.addAction(action(context, reminder, ReminderActionNames.SNOOZE_HOUR,
                context.getString(R.string.action_snooze_hour)))
        }
        val builder = Notification.Builder(context, channelFor(level, silent))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(editorIntent(context, reminder))
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion.build())
            .setCategory(if (level == Level.URGENT && !silent) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setShowWhen(true)

        val repeating = reminder.repeat != null
        if (repeating) {
            builder.addAction(action(context, reminder, ReminderActionNames.REPEAT, context.getString(R.string.action_repeat)))
        } else {
            builder.addAction(action(context, reminder, ReminderActionNames.DONE, context.getString(R.string.action_done)))
            builder.addAction(action(context, reminder, ReminderActionNames.SNOOZE_HOUR, context.getString(R.string.action_snooze_hour)))
            builder.addAction(action(context, reminder, ReminderActionNames.TOMORROW, context.getString(R.string.action_tomorrow)))
        }

        if (level == Level.URGENT && !silent && firingToken != null) {
            builder.setOngoing(false)
            builder.setTimeoutAfter(5 * 60 * 1000L)
            builder.setFlag(Notification.FLAG_INSISTENT, true)
            builder.setDeleteIntent(dismissIntent(context, firingToken))
            if (fullScreenIntent != null) {
                builder.setFullScreenIntent(fullScreenIntent, true)
            }
        }

        manager.notify(tag(reminder.id), NOTIFICATION_ID, builder.build())
        NotificationMetaRegistry.record(context, reminder.id, reminder.revision, reminder.effectiveMillis())
    }

    fun cancel(context: Context, reminderId: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(tag(reminderId), NOTIFICATION_ID)
        NotificationMetaRegistry.clear(context, reminderId)
    }

    private fun editorIntent(context: Context, reminder: Reminder): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent()
        launch.data = Uri.parse("reminder://editor/${reminder.id}")
        launch.putExtra(EXTRA_REMINDER_ID, reminder.id)
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun action(context: Context, reminder: Reminder, action: String, label: String): Notification.Action {
        val intent = Intent(context, ReminderActionReceiver::class.java)
            .setData(Uri.parse("reminder://action/${reminder.id}/${reminder.revision}/$action"))
            .putExtra(EXTRA_REMINDER_ID, reminder.id)
            .putExtra(EXTRA_REVISION, reminder.revision)
            .putExtra(EXTRA_ACTION, action)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = if (action == ReminderActionNames.SNOOZE_HOUR) {
            PendingIntent.getBroadcast(context, 0, intent, flags)
        } else {
            intent.setClassName(context.packageName,
                "com.github.rtgitsrc.reminder.app.android.NotificationActionActivity")
            PendingIntent.getActivity(context, 0, intent, flags)
        }
        return Notification.Action.Builder(null, label, pi).build()
    }

    fun dismissIntent(context: Context, firingToken: String): PendingIntent {
        val intent = Intent(context, UrgentDismissReceiver::class.java)
            .setData(Uri.parse("reminder://dismiss/$firingToken"))
            .putExtra(EXTRA_SESSION_TOKEN, firingToken)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

}

private fun java.time.ZoneId.toKotlinTimeZone(): kotlinx.datetime.TimeZone =
    kotlinx.datetime.TimeZone.of(id)

private fun Reminder.effectiveMillis(): Long =
    (snoozedUntil ?: scheduledAt).toEpochMilliseconds()

/** Thin wrapper so the notification builder can record posted metadata. */
object NotificationMetaRegistry {
    fun record(context: Context, id: String, revision: String, effectiveMillis: Long) {
        NotificationMetaStore(context).record(id, revision, effectiveMillis)
    }

    fun clear(context: Context, id: String) {
        NotificationMetaStore(context).clear(id)
    }
}
