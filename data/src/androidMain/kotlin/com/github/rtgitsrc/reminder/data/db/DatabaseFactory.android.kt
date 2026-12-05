package com.github.rtgitsrc.reminder.data.db

import androidx.room.Room
import androidx.room.RoomDatabase
import org.koin.mp.KoinPlatform

actual fun platformDatabaseBuilder(): RoomDatabase.Builder<ReminderDatabase> {
    val context: android.content.Context = KoinPlatform.getKoin().get()
    val dbFile = context.getDatabasePath("reminder.db")
    return Room.databaseBuilder<ReminderDatabase>(
        context = context,
        name = dbFile.absolutePath,
    )
}
