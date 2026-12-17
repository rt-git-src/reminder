package com.github.rtgitsrc.reminder.platform.android

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker

class AndroidPermissionChecker(
    private val context: Context,
) : PermissionChecker {

    override fun canPostNotifications(): Boolean =
        (context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() ?: false)
                && (Build.VERSION.SDK_INT < 33
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    override fun canScheduleExact(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    override fun canUseFullScreenAlarm(): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.canUseFullScreenIntent()
    }

    override fun canUseUrgentAlarm(): Boolean = canPostNotifications()
}
