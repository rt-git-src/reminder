package com.github.rtgitsrc.reminder.app.android

import android.app.Application
import com.github.rtgitsrc.reminder.app.appModules
import com.github.rtgitsrc.reminder.platform.android.AlarmScreenLauncher
import com.github.rtgitsrc.reminder.platform.ensureAndroidNotificationChannels
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level
import org.koin.dsl.module

class ReminderApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger(Level.ERROR)
            androidContext(this@ReminderApplication)
            modules(
                appModules() + module {
                    single<AlarmScreenLauncher> { AndroidAlarmScreenLauncher(androidContext()) }
                },
            )
        }
        ensureAndroidNotificationChannels(this)
    }
}
