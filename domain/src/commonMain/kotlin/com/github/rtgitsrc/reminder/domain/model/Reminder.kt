package com.github.rtgitsrc.reminder.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

data class Reminder(
    val id: String,
    val title: String,
    val notes: String,
    val scheduledAt: Instant,
    val timeZone: TimeZone,
    val snoozedUntil: Instant?,
    val level: Level,
    val repeat: RepeatRule?,
    val finished: Boolean,
    val finishedAt: Instant?,
    val updatedAt: Instant,
    val revision: String,
)

enum class Level { NORMAL, IMPORTANT, URGENT }

data class RepeatRule(
    val unit: RepeatUnit,
    val interval: Int = 1,
    val localTime: LocalTime,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val dayOfMonth: Int? = null,
    val monthDay: MonthDay? = null,
    val until: LocalDate? = null,
)

enum class RepeatUnit { HOURS, DAYS, WEEKS, MONTHS, YEARS }

data class MonthDay(val month: kotlinx.datetime.Month, val day: Int)

val Reminder.effectiveTime: Instant
    get() = snoozedUntil ?: scheduledAt

fun Reminder.isPending(now: Instant): Boolean = !finished && effectiveTime <= now

fun Reminder.isUpcoming(now: Instant): Boolean = !finished && effectiveTime > now

/** True when the reminder has an alert worth registering with the platform. */
fun Reminder.needsScheduling(now: Instant): Boolean = isUpcoming(now)

/**
 * Normalizes persisted instants to whole milliseconds and repeat wall times
 * to whole minutes (SPEC §5).
 */
fun Reminder.normalized(): Reminder = copy(
    scheduledAt = scheduledAt.normalizedToMillis(),
    snoozedUntil = snoozedUntil?.normalizedToMillis(),
    finishedAt = finishedAt?.normalizedToMillis(),
    updatedAt = updatedAt.normalizedToMillis(),
    repeat = repeat?.normalized(),
)

fun RepeatRule.normalized(): RepeatRule = copy(
    interval = interval.coerceAtLeast(1),
    localTime = LocalTime(localTime.hour, localTime.minute),
)

fun Instant.normalizedToMillis(): Instant = Instant.fromEpochMilliseconds(toEpochMilliseconds())
