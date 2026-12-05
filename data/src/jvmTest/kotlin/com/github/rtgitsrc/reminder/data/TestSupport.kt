package com.github.rtgitsrc.reminder.data

import androidx.room.Room
import com.github.rtgitsrc.reminder.data.db.ReminderDatabase
import com.github.rtgitsrc.reminder.data.db.buildDatabase
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

class TestIds : IdGenerator {
    private var n = 0
    override fun newId(): String = "gen-${n++}"
}

class FixedClock(private var instant: Instant) : ReminderClock {
    override fun now(): Instant = instant
    fun set(value: Instant) {
        instant = value
    }
}

class FixedZone(private var zone: TimeZone) : TimeZoneProvider {
    override fun currentTimeZone(): TimeZone = zone
    fun set(value: TimeZone) {
        zone = value
    }
}

fun newTestDb() = buildDatabase(Room.inMemoryDatabaseBuilder<ReminderDatabase>())
