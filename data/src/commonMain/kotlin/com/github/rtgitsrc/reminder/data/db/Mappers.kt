package com.github.rtgitsrc.reminder.data.db

import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.model.normalized
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlin.time.Instant

fun Reminder.toEntity(): ReminderEntity = ReminderEntity(
    id = id,
    title = title,
    notes = notes,
    scheduledAtMillis = scheduledAt.toEpochMilliseconds(),
    timeZoneId = timeZone.id,
    snoozedUntilMillis = snoozedUntil?.toEpochMilliseconds(),
    level = level.toStorage(),
    repeatUnit = repeat?.unit?.name,
    repeatInterval = repeat?.interval,
    repeatLocalTimeMinutes = repeat?.localTime?.let { it.hour * 60 + it.minute },
    repeatWeekdaysMask = repeat?.weekdays?.takeIf { it.isNotEmpty() }?.toMask(),
    repeatDayOfMonth = repeat?.dayOfMonth,
    repeatMonth = repeat?.monthDay?.month?.number,
    repeatDay = repeat?.monthDay?.day,
    repeatUntilEpochDay = repeat?.until?.toEpochDays(),
    finished = finished,
    finishedAtMillis = finishedAt?.toEpochMilliseconds(),
    updatedAtMillis = updatedAt.toEpochMilliseconds(),
    revision = revision,
)

fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = id,
    title = title,
    notes = notes,
    scheduledAt = Instant.fromEpochMilliseconds(scheduledAtMillis),
    timeZone = runCatching { TimeZone.of(timeZoneId) }.getOrDefault(TimeZone.UTC),
    snoozedUntil = snoozedUntilMillis?.let { Instant.fromEpochMilliseconds(it) },
    level = parseLevel(level),
    repeat = toRepeatRule(),
    finished = finished,
    finishedAt = finishedAtMillis?.let { Instant.fromEpochMilliseconds(it) },
    updatedAt = Instant.fromEpochMilliseconds(updatedAtMillis),
    revision = revision,
).normalized()

private fun ReminderEntity.toRepeatRule(): RepeatRule? {
    val unit = repeatUnit?.let { runCatching { RepeatUnit.valueOf(it) }.getOrNull() } ?: return null
    val minutes = repeatLocalTimeMinutes ?: return null
    return RepeatRule(
        unit = unit,
        interval = (repeatInterval ?: 1).coerceIn(1, 999),
        localTime = LocalTime(minutes / 60, minutes % 60),
        weekdays = repeatWeekdaysMask?.toWeekdays() ?: emptySet(),
        dayOfMonth = repeatDayOfMonth,
        monthDay = run {
            val month = repeatMonth ?: return@run null
            val day = repeatDay ?: return@run null
            if (month in 1..12 && day in 1..31) MonthDay(Month(month), day) else null
        },
        until = repeatUntilEpochDay?.let { LocalDate.fromEpochDays(it) },
    )
}

fun Level.toStorage(): String = name.lowercase()

fun parseLevel(value: String?): Level = when (value?.lowercase()) {
    "important" -> Level.IMPORTANT
    "urgent" -> Level.URGENT
    else -> Level.NORMAL
}

fun Set<DayOfWeek>.toMask(): Int =
    fold(0) { mask, day -> mask or (1 shl (day.isoDayNumber - 1)) }

fun Int.toWeekdays(): Set<DayOfWeek> =
    DayOfWeek.entries.filter { this and (1 shl (it.isoDayNumber - 1)) != 0 }.toSet()
