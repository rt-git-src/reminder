package com.github.rtgitsrc.reminder.platform.android

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.effectiveTime

object AndroidAlarms {

    private const val URGENT_TIMEOUT_MILLIS = 5 * 60 * 1000L

    fun firePendingIntent(
        context: Context,
        reminder: Reminder,
    ): PendingIntent {
        val prefs = context.getSharedPreferences("alarm_registrations", Context.MODE_PRIVATE)
        prefs.edit().putBoolean(reminder.id, true).apply()
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setData(Uri.parse("reminder://alarm/${reminder.id}"))
            .putExtra(EXTRA_REMINDER_ID, reminder.id)
            .putExtra(EXTRA_REVISION, reminder.revision)
            .putExtra(EXTRA_EFFECTIVE_MILLIS, reminder.effectiveTime.toEpochMilliseconds())
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun cancelFire(context: Context, reminderId: String) {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setData(Uri.parse("reminder://alarm/$reminderId"))
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pending != null) {
            context.getSystemService(AlarmManager::class.java)?.cancel(pending)
            pending.cancel()
        }
        context.getSharedPreferences("alarm_registrations", Context.MODE_PRIVATE)
            .edit().remove(reminderId).apply()
    }

    fun registeredIds(context: Context): Set<String> =
        context.getSharedPreferences("alarm_registrations", Context.MODE_PRIVATE).all.keys.toSet()

    fun showIntent(context: Context): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: Intent()
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            1,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun scheduleTimeout(context: Context, token: String) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(context, UrgentTimeoutReceiver::class.java)
            .setData(Uri.parse("reminder://timeout/$token"))
            .putExtra(EXTRA_SESSION_TOKEN, token)
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = SystemClock.elapsedRealtime() + URGENT_TIMEOUT_MILLIS
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
        } catch (security: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pending)
        }
    }

    fun cancelTimeout(context: Context, token: String) {
        val intent = Intent(context, UrgentTimeoutReceiver::class.java)
            .setData(Uri.parse("reminder://timeout/$token"))
        val pending = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        pending?.cancel()
    }

    fun scheduleAt(context: Context, triggerAtMillis: Long, pending: PendingIntent) {
        val manager = context.getSystemService(AlarmManager::class.java)
            ?: throw IllegalStateException("AlarmManager unavailable")
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
    }

}
