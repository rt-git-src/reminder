package com.github.rtgitsrc.reminder.data.db

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

expect fun platformDatabaseBuilder(): RoomDatabase.Builder<ReminderDatabase>

internal fun buildDatabase(builder: RoomDatabase.Builder<ReminderDatabase>): ReminderDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
