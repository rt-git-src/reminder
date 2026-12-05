package com.github.rtgitsrc.reminder.app.android

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.github.rtgitsrc.reminder.ui.platform.PermissionUi

class AndroidPermissionUi(
    private val activity: Activity,
) : PermissionUi {

    override fun requestNotifications() {
        if (Build.VERSION.SDK_INT < 33) return
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
    }

    override fun requestExactAlarm() {
        if (Build.VERSION.SDK_INT < 31) return
        val manager = activity.getSystemService(AlarmManager::class.java) ?: return
        if (manager.canScheduleExactAlarms()) return
        runCatching {
            activity.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    "package:${activity.packageName}".toUri(),
                ),
            )
        }
    }

    override fun openAppSettings() {
        runCatching {
            activity.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    "package:${activity.packageName}".toUri(),
                ),
            )
        }
    }

    private companion object {
        const val REQUEST_NOTIFICATIONS = 4001
    }
}
