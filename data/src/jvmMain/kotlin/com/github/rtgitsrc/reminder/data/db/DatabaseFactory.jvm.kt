package com.github.rtgitsrc.reminder.data.db

import androidx.room.RoomDatabase

actual fun platformDatabaseBuilder(): RoomDatabase.Builder<ReminderDatabase> {
    val dbFile = java.io.File(System.getProperty("java.io.tmpdir"), "reminder-test.db")
    dbFile.delete()
    return androidx.room.Room.databaseBuilder<ReminderDatabase>(name = dbFile.absolutePath)
}
