package com.github.rtgitsrc.reminder.data

import com.github.rtgitsrc.reminder.data.backup.KamlBackupCodec
import com.github.rtgitsrc.reminder.data.db.ReminderDatabase
import com.github.rtgitsrc.reminder.data.db.buildDatabase
import com.github.rtgitsrc.reminder.data.db.platformDatabaseBuilder
import com.github.rtgitsrc.reminder.data.repository.RoomReminderRepository
import com.github.rtgitsrc.reminder.data.settings.RoomSettingsStore
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import org.koin.core.module.Module
import org.koin.dsl.module

val dataModule: Module = module {
    single<ReminderDatabase> { buildDatabase(platformDatabaseBuilder()) }
    single<ReminderRepository> { RoomReminderRepository(get(), get<IdGenerator>()) }
    single<SettingsStore> { RoomSettingsStore(get()) }
    single<KamlBackupCodec> {
        KamlBackupCodec(
            defaultLevel = {
                get<SettingsStore>().let { settings ->
                    // Non-suspending read is acceptable: restore falls back to the stored default
                    // once settings have been observed; until then NORMAL.
                    (settings as RoomSettingsStore).currentOrDefault()
                }
            },
            currentZone = { get<TimeZoneProvider>().currentTimeZone() },
            now = { get<ReminderClock>().now() },
            ids = get<IdGenerator>(),
        )
    }
    single<com.github.rtgitsrc.reminder.domain.backup.BackupCodec> { get<KamlBackupCodec>() }
}
