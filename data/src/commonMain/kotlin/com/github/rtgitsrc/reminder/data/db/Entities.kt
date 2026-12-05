package com.github.rtgitsrc.reminder.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reminders",
    indices = [Index(value = ["finished", "scheduledAtMillis"])],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val title: String,
    val notes: String,
    val scheduledAtMillis: Long,
    val timeZoneId: String,
    val snoozedUntilMillis: Long?,
    val level: String,
    val repeatUnit: String?,
    val repeatInterval: Int?,
    val repeatLocalTimeMinutes: Int?,
    val repeatWeekdaysMask: Int?,
    val repeatDayOfMonth: Int?,
    val repeatMonth: Int?,
    val repeatDay: Int?,
    val repeatUntilEpochDay: Long?,
    val finished: Boolean,
    val finishedAtMillis: Long?,
    val updatedAtMillis: Long,
    val revision: String,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 0,
    val defaultLevel: String = "normal",
    val themeColourId: String = "lavender",
)
