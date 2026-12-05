package com.github.rtgitsrc.reminder.platform

import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.platform.android.AlarmScreenLauncher
import com.github.rtgitsrc.reminder.platform.android.AndroidBackupFileStore
import com.github.rtgitsrc.reminder.platform.android.AndroidNotifications
import com.github.rtgitsrc.reminder.platform.android.AndroidPermissionChecker
import com.github.rtgitsrc.reminder.platform.android.AndroidReminderScheduler
import com.github.rtgitsrc.reminder.platform.android.NotificationMetaStore
import com.github.rtgitsrc.reminder.platform.android.UrgentAlarmController
import com.github.rtgitsrc.reminder.platform.android.UrgentSessionManager
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single<PermissionChecker> { AndroidPermissionChecker(androidContext()) }
    single { UrgentSessionManager(androidContext()) }
    single { NotificationMetaStore(androidContext()) }
    single {
        UrgentAlarmController(
            context = androidContext(),
            repository = get(),
            sessions = get(),
            launcher = get<AlarmScreenLauncher>(),
        )
    }
    single<ReminderScheduler> {
        AndroidReminderScheduler(
            context = androidContext(),
            repository = get(),
            clock = get(),
            timeZones = get(),
            permissions = get(),
            sessions = get(),
            notifications = get(),
            urgent = get(),
        )
    }
    single<BackupFileStore> { AndroidBackupFileStore(androidContext()) }
}

fun ensureAndroidNotificationChannels(context: android.content.Context) {
    AndroidNotifications.ensureChannels(context)
}
