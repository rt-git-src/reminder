package com.github.rtgitsrc.reminder.data.db

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(
    entities = [ReminderEntity::class, SettingsEntity::class],
    version = 1,
    exportSchema = true,
)
@ConstructedBy(ReminderDatabaseConstructor::class)
abstract class ReminderDatabase : RoomDatabase() {
    abstract fun reminderDao(): ReminderDao
    abstract fun settingsDao(): SettingsDao
}

@Suppress("KotlinNoActualForExpect")
expect object ReminderDatabaseConstructor : RoomDatabaseConstructor<ReminderDatabase> {
    override fun initialize(): ReminderDatabase
}
