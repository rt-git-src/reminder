package com.github.rtgitsrc.reminder.domain.model

import kotlin.time.Instant

/** Clock abstraction so that tests fully control the notion of "now". */
interface ReminderClock {
    fun now(): Instant
}

interface TimeZoneProvider {
    fun currentTimeZone(): kotlinx.datetime.TimeZone
}

/** Unique id generator, injected so that tests are deterministic. */
fun interface IdGenerator {
    fun newId(): String
}
