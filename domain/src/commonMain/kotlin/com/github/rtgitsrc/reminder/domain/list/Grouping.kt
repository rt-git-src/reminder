package com.github.rtgitsrc.reminder.domain.list

import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.domain.model.isPending
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

sealed interface GroupLabel {
    data object Pending : GroupLabel
    data object Today : GroupLabel
    data object Tomorrow : GroupLabel
    data class Weekday(val day: DayOfWeek) : GroupLabel
    data class Date(val date: LocalDate, val showYear: Boolean) : GroupLabel
    data object Finished : GroupLabel
}

data class ReminderGroup(
    val label: GroupLabel,
    val reminders: List<Reminder>,
)

private val timeThenTitleThenId = compareBy<Reminder>(
    { it.effectiveTime },
    { it.title },
    { it.id },
)

fun groupReminders(
    reminders: List<Reminder>,
    now: Instant,
    zone: TimeZone,
): List<ReminderGroup> {
    val pending = reminders.filter { it.isPending(now) }.sortedBy { it.effectiveTime }
    val upcoming = reminders
        .filter { !it.finished && it.effectiveTime > now }
        .sortedWith(timeThenTitleThenId)
    val finished = reminders
        .filter { it.finished }
        .sortedWith(
            compareByDescending<Reminder> { it.finishedAt ?: Instant.DISTANT_PAST }
                .thenByDescending { it.updatedAt }
                .thenBy { it.id },
        )

    val today = now.toLocalDateTime(zone).date
    val groups = mutableListOf<ReminderGroup>()

    if (pending.isNotEmpty()) groups += ReminderGroup(GroupLabel.Pending, pending)

    val byLabel = LinkedHashMap<GroupLabel, MutableList<Reminder>>()
    for (reminder in upcoming) {
        val date = reminder.effectiveTime.toLocalDateTime(zone).date
        val label = labelFor(date, today)
        byLabel.getOrPut(label) { mutableListOf() }.add(reminder)
    }
    byLabel.forEach { (label, items) ->
        groups += ReminderGroup(label, items)
    }

    if (finished.isNotEmpty()) groups += ReminderGroup(GroupLabel.Finished, finished)
    return groups
}

private fun labelFor(date: LocalDate, today: LocalDate): GroupLabel {
    val distance = today.daysUntil(date)
    return when {
        distance <= 0 -> GroupLabel.Today
        distance == 1 -> GroupLabel.Tomorrow
        distance in 2..6 -> GroupLabel.Weekday(date.dayOfWeek)
        else -> GroupLabel.Date(date, showYear = date.year != today.year)
    }
}

/**
 * The next moment after [now] at which list grouping can change without a
 * repository update: the next upcoming effective time or the next local
 * midnight, whichever comes first.
 */
fun nextListBoundary(reminders: List<Reminder>, now: Instant, zone: TimeZone): Instant {
    val nextUpcoming = reminders
        .filter { !it.finished && it.effectiveTime > now }
        .minOfOrNull { it.effectiveTime }
    val today = now.toLocalDateTime(zone).date
    val nextMidnight = today.plus(DatePeriod(days = 1)).toInstant(zone)
    return minOfNotNull(nextUpcoming, nextMidnight)
}

private fun minOfNotNull(a: Instant?, b: Instant): Instant = if (a == null) b else minOf(a, b)

private fun LocalDate.toInstant(zone: TimeZone): Instant = atStartOfDayIn(zone)
