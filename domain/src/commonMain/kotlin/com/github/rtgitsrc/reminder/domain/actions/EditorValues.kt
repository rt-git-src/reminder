package com.github.rtgitsrc.reminder.domain.actions

import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.repeat.adjustedFirstDate
import com.github.rtgitsrc.reminder.domain.repeat.resolveLocal
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

data class NewReminder(
    val title: String,
    val notes: String,
    val date: LocalDate,
    val time: LocalTime,
    val level: Level,
    val repeat: RepeatRule?,
)

/**
 * Values coming from the editor. The two change flags describe what the user
 * actually touched; the editor displays times in the device's current zone,
 * so the flags (not a raw value comparison) decide whether the schedule is
 * rebuilt. This keeps travelling users from silently rewriting the stored
 * zone or recurrence anchors.
 */
data class ReminderEdit(
    val title: String,
    val notes: String,
    val date: LocalDate,
    val time: LocalTime,
    val level: Level,
    val repeat: RepeatRule?,
    val dateOrTimeChanged: Boolean,
    val repeatTypeChanged: Boolean,
    val repeatSettingsChanged: Boolean,
    val dateChanged: Boolean = dateOrTimeChanged,
) {
    val rebuildsFirstOccurrence: Boolean get() = dateOrTimeChanged || repeatTypeChanged
    val changesScheduling: Boolean
        get() = rebuildsFirstOccurrence || repeatSettingsChanged
}

data class FirstOccurrence(
    val date: LocalDate,
    val instant: Instant,
    val weekdayAdjusted: Boolean,
)

/** Applies the weekly adjustment and resolves the first occurrence. */
fun firstOccurrence(
    date: LocalDate,
    time: LocalTime,
    repeat: RepeatRule?,
    zone: TimeZone,
): FirstOccurrence {
    val rule = repeat?.normalizedFor(date)
    val adjusted = if (rule?.unit == RepeatUnit.WEEKS) {
        adjustedFirstDate(date, rule.weekdays)
    } else {
        date
    }
    return FirstOccurrence(
        date = adjusted,
        instant = resolveLocal(adjusted, time, zone),
        weekdayAdjusted = adjusted != date,
    )
}

private fun RepeatRule.normalizedFor(date: LocalDate): RepeatRule = when (unit) {
    RepeatUnit.WEEKS -> copy(weekdays = weekdays.ifEmpty { setOf(date.dayOfWeek) })
    RepeatUnit.MONTHS -> copy(dayOfMonth = date.dayOfMonth)
    RepeatUnit.YEARS -> copy(monthDay = MonthDay(date.month, date.dayOfMonth))
    else -> this
}

/** The repeat rule a brand new series receives for the chosen date/time. */
fun repeatRuleForCreation(
    repeat: RepeatRule,
    date: LocalDate,
    time: LocalTime,
): RepeatRule = repeat.copy(
    interval = repeat.interval.coerceIn(1, 999),
    localTime = LocalTime(time.hour, time.minute),
    weekdays = if (repeat.unit == RepeatUnit.WEEKS) {
        repeat.weekdays.ifEmpty { setOf(date.dayOfWeek) }
    } else {
        emptySet()
    },
    dayOfMonth = if (repeat.unit == RepeatUnit.MONTHS) date.dayOfMonth else null,
    monthDay = if (repeat.unit == RepeatUnit.YEARS) MonthDay(date.month, date.dayOfMonth) else null,
)

/** True when `until` is on or after the (weekly-adjusted) first occurrence date. */
fun untilCoversFirstOccurrence(repeat: RepeatRule?, firstDate: LocalDate): Boolean =
    repeat?.until?.let { it >= firstDate } ?: true

fun LocalDate.weekdaySet(): Set<DayOfWeek> = setOf(dayOfWeek)

internal fun RepeatRule.appliesOn(date: LocalDate, zone: TimeZone): Boolean {
    if (until != null && date > until) return false
    return true
}

internal fun Instant.localDateIn(zone: TimeZone): LocalDate = toLocalDateTime(zone).date
