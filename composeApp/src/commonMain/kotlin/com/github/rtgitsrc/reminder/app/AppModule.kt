package com.github.rtgitsrc.reminder.app

import com.github.rtgitsrc.reminder.data.dataModule
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.platform.platformModule
import com.github.rtgitsrc.reminder.ui.di.uiModule
import com.github.rtgitsrc.reminder.ui.platform.AppInfo
import kotlinx.datetime.TimeZone
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.ExperimentalTime
import kotlin.time.Clock as TimeClock

@OptIn(ExperimentalTime::class, kotlin.uuid.ExperimentalUuidApi::class)
private object PlatformClock : ReminderClock {
    override fun now(): kotlin.time.Instant = TimeClock.System.now()
}

private object SystemTimeZoneProvider : TimeZoneProvider {
    override fun currentTimeZone(): TimeZone = TimeZone.currentSystemDefault()
}

private object UuidGenerator : IdGenerator {
    override fun newId(): String = kotlin.uuid.Uuid.random().toString()
}

private object CurrentAppInfo : AppInfo {
    override val version: String = APP_VERSION
}

val appModule: Module = module {
    single<ReminderClock> { PlatformClock }
    single<TimeZoneProvider> { SystemTimeZoneProvider }
    single<IdGenerator> { UuidGenerator }
    single<AppInfo> { CurrentAppInfo }
    single { RefreshBus() }
    single {
        ReminderActions(
            repository = get(),
            scheduler = get<ReminderScheduler>(),
            clock = get(),
            timeZones = get(),
            ids = get(),
        )
    }
}

/** Modules every platform starts with. */
fun appModules(): List<Module> = listOf(
    dataModule,
    platformModule(),
    uiModule,
    appModule,
)

/** Idempotent-friendly entry point for non-Android platforms. */
fun initKoin(): Koin = startKoin {
    modules(appModules())
}.koin
