package com.github.rtgitsrc.reminder.domain.repeat

import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

private const val MAX_ITERATIONS = 100_000

/**
 * First occurrence of the series strictly after [after], starting from the
 * occurrence [current]. Returns null when that occurrence falls after
 * `rule.until` (inclusive comparison on the local date in [zone]).
 */
fun nextOccurrence(
    rule: RepeatRule,
    zone: TimeZone,
    current: Instant,
    after: Instant,
): Instant? = when (rule.unit) {
    RepeatUnit.HOURS -> nextHourly(rule, zone, current, after)
    RepeatUnit.DAYS -> nextDaily(rule, zone, current, after)
    RepeatUnit.WEEKS -> nextWeekly(rule, zone, current, after)
    RepeatUnit.MONTHS -> nextMonthly(rule, zone, current, after)
    RepeatUnit.YEARS -> nextYearly(rule, zone, current, after)
}

private fun RepeatRule.isAfterUntil(date: LocalDate): Boolean = until != null && date > until

private fun RepeatRule.hourStep(): Duration = interval.coerceAtLeast(1).hours

private fun nextHourly(rule: RepeatRule, zone: TimeZone, current: Instant, after: Instant): Instant? {
    val step = rule.hourStep()
    // Arithmetic, not a loop: gaps can be years.
    val elapsed = after - current
    val rawSteps = if (elapsed.isNegative()) 0L else elapsed.inWholeMilliseconds / step.inWholeMilliseconds
    var k = maxOf(1L, rawSteps)
    var candidate = current + step * k.toDouble()
    while (candidate <= after) {
        k += 1
        candidate = current + step * k.toDouble()
    }
    val date = candidate.toLocalDateTime(zone).date
    return if (rule.isAfterUntil(date)) null else candidate
}

private fun nextDaily(rule: RepeatRule, zone: TimeZone, current: Instant, after: Instant): Instant? {
    val step = rule.interval.coerceAtLeast(1)
    val startDate = current.toLocalDateTime(zone).date
    val afterDate = after.toLocalDateTime(zone).date
    val dayDistance = startDate.daysUntil(afterDate)
    var k = maxOf(0, dayDistance / step)
    var guard = 0
    while (guard++ < MAX_ITERATIONS) {
        val date = startDate.plus(DatePeriod(days = k * step))
        if (rule.isAfterUntil(date)) return null
        val candidate = date.atTime(rule.localTime).toInstant(zone)
        if (candidate >= current && candidate > after) return candidate
        k += 1
    }
    return null
}

private fun nextWeekly(rule: RepeatRule, zone: TimeZone, current: Instant, after: Instant): Instant? {
    val step = rule.interval.coerceAtLeast(1)
    val weekdays = if (rule.weekdays.isEmpty()) {
        setOf(current.toLocalDateTime(zone).date.dayOfWeek)
    } else {
        rule.weekdays.sortedBy { it.isoDayNumber }
    }
    val startDate = current.toLocalDateTime(zone).date
    val startWeek = weekStart(startDate)
    var week = maxOf(0, startWeek.daysUntil(after.toLocalDateTime(zone).date) / (step * 7))
    var guard = 0
    while (guard++ < MAX_ITERATIONS) {
        val weekStartDate = startWeek.plus(DatePeriod(days = week * step * 7))
        if (rule.isAfterUntil(weekStartDate)) return null
        for (weekday in weekdays) {
            val date = weekStartDate.plus(DatePeriod(days = weekday.isoDayNumber - 1))
            if (rule.isAfterUntil(date)) continue
            val candidate = date.atTime(rule.localTime).toInstant(zone)
            if (candidate >= current && candidate > after) return candidate
        }
        week += 1
    }
    return null
}

private fun nextMonthly(rule: RepeatRule, zone: TimeZone, current: Instant, after: Instant): Instant? {
    val step = rule.interval.coerceAtLeast(1)
    val currentDate = current.toLocalDateTime(zone).date
    val anchor = rule.dayOfMonth ?: currentDate.dayOfMonth
    var monthIndex = 0
    var guard = 0
    while (guard++ < MAX_ITERATIONS) {
        val monthStart = LocalDate(currentDate.year, currentDate.month, 1)
            .plus(DatePeriod(months = monthIndex * step))
        val date = clampedDate(monthStart.year, monthStart.month, anchor)
        if (rule.isAfterUntil(date)) return null
        val candidate = date.atTime(rule.localTime).toInstant(zone)
        if (candidate >= current && candidate > after) return candidate
        monthIndex += 1
    }
    return null
}

private fun nextYearly(rule: RepeatRule, zone: TimeZone, current: Instant, after: Instant): Instant? {
    val step = rule.interval.coerceAtLeast(1)
    val currentDate = current.toLocalDateTime(zone).date
    val anchor = rule.monthDay ?: MonthDay(currentDate.month, currentDate.dayOfMonth)
    var yearIndex = 0
    var guard = 0
    while (guard++ < MAX_ITERATIONS) {
        val year = currentDate.year + yearIndex * step
        val date = clampedDate(year, anchor.month, anchor.day)
        if (rule.isAfterUntil(date)) return null
        val candidate = date.atTime(rule.localTime).toInstant(zone)
        if (candidate >= current && candidate > after) return candidate
        yearIndex += 1
    }
    return null
}

internal fun clampedDate(year: Int, month: kotlinx.datetime.Month, day: Int): LocalDate {
    val firstOfMonth = LocalDate(year, month, 1)
    val lastOfMonth = firstOfMonth.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
    return LocalDate(year, month, minOf(day, lastOfMonth.dayOfMonth))
}

fun weekStart(date: LocalDate): LocalDate = date.minus(DatePeriod(days = date.dayOfWeek.isoDayNumber - 1))

/**
 * Applies the weekly first-occurrence adjustment from SPEC §6: a chosen date
 * whose weekday is not selected moves forward to the first selected weekday
 * on or after it, keeping the same wall time.
 */
fun adjustedFirstDate(date: LocalDate, weekdays: Set<DayOfWeek>): LocalDate {
    if (weekdays.isEmpty() || date.dayOfWeek in weekdays) return date
    for (offset in 1..7) {
        val candidate = date.plus(DatePeriod(days = offset))
        if (candidate.dayOfWeek in weekdays) return candidate
    }
    return date
}

/** Resolves a wall time in [zone], returning the earlier instant on DST overlaps. */
fun resolveLocal(date: LocalDate, time: LocalTime, zone: TimeZone): Instant =
    LocalDateTime(date, time).toInstant(zone)
