package com.github.rtgitsrc.reminder.platform

import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.platform.ios.IosBackupFileStore
import com.github.rtgitsrc.reminder.platform.ios.IosNavigationState
import com.github.rtgitsrc.reminder.platform.ios.IosPermissionChecker
import com.github.rtgitsrc.reminder.platform.ios.IosReminderScheduler
import com.github.rtgitsrc.reminder.platform.ios.IosUrgentAlarmBridge
import org.koin.core.module.Module
import org.koin.dsl.module

actual fun platformModule(): Module = module {
    single { IosNavigationState() }
    single { IosPermissionChecker(getOrNull<IosUrgentAlarmBridge>()) }
    single<PermissionChecker> { get<IosPermissionChecker>() }
    single<ReminderScheduler> {
        IosReminderScheduler(
            repository = get(),
            clock = get(),
            permissions = get(),
            bridge = getOrNull<IosUrgentAlarmBridge>(),
        )
    }
    single { IosBackupFileStore() }
    single<BackupFileStore> { get<IosBackupFileStore>() }
}
