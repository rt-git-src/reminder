package com.github.rtgitsrc.reminder.domain.actions

import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.MonthDay
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.model.normalized
import com.github.rtgitsrc.reminder.domain.model.normalizedToMillis
import com.github.rtgitsrc.reminder.domain.repeat.adjustedFirstDate
import com.github.rtgitsrc.reminder.domain.repeat.nextOccurrence
import com.github.rtgitsrc.reminder.domain.repeat.resolveLocal
import com.github.rtgitsrc.reminder.domain.repository.MergeResult
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.RejectReason
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * All user-visible business rules live here (SPEC §7). Every mutation is a
 * conditional transactional write in the repository followed by platform
 * reconciliation.
 */
class ReminderActions(
    private val repository: ReminderRepository,
    private val scheduler: ReminderScheduler,
    private val clock: ReminderClock,
    private val timeZones: TimeZoneProvider,
    private val ids: IdGenerator,
) {
    private val _reconciliation = MutableStateFlow<ReconciliationResult?>(null)
    val reconciliation: StateFlow<ReconciliationResult?> = _reconciliation.asStateFlow()

    private val _schedulingFailed = MutableStateFlow(false)
    val schedulingFailed: StateFlow<Boolean> = _schedulingFailed.asStateFlow()

    /** A failed scheduling pass never changes the outcome of a committed write. */
    suspend fun reconcileNow(): ReconciliationResult? {
        return try {
            val result = scheduler.reconcile()
            _reconciliation.value = result
            _schedulingFailed.value = result.outcomes.any {
                when (val outcome = it.result) {
                    is SchedulingResult.Unscheduled -> outcome.reason == DowngradeReason.SCHEDULING_FAILED
                    is SchedulingResult.Fallback -> outcome.reason == DowngradeReason.SCHEDULING_FAILED
                    is SchedulingResult.Scheduled -> false
                }
            }
            result
        } catch (cancelled: CancellationException) {
            _schedulingFailed.value = true
            throw cancelled
        } catch (_: Exception) {
            _reconciliation.value = null
            _schedulingFailed.value = true
            null
        }
    }

    suspend fun create(new: NewReminder): MutationResult {
        val title = new.title.trim()
        if (title.isEmpty()) return MutationResult.Rejected(RejectReason.TITLE_REQUIRED)
        val zone = timeZones.currentTimeZone()
        val now = clock.now().normalizedToMillis()
        val repeat = new.repeat?.let {
            repeatRuleForCreation(it, new.date, new.time).normalized()
        }
        val first = firstOccurrence(new.date, new.time, repeat, zone)
        if (!untilCoversFirstOccurrence(repeat, first.date)) {
            return MutationResult.Rejected(RejectReason.INVALID_UNTIL)
        }
        val reminder = Reminder(
            id = ids.newId(),
            title = title,
            notes = new.notes,
            scheduledAt = first.instant,
            timeZone = zone,
            snoozedUntil = null,
            level = new.level,
            repeat = repeat,
            finished = false,
            finishedAt = null,
            updatedAt = now,
            revision = "", // The repository assigns the persisted revision.
        )
        val persisted = repository.insert(reminder)
        reconcileNow()
        return MutationResult.Applied(persisted)
    }

    suspend fun save(
        id: String,
        expectedRevision: String,
        edit: ReminderEdit,
    ): MutationResult {
        val zone = timeZones.currentTimeZone()
        val now = clock.now().normalizedToMillis()
        val result = repository.mutate(id, expectedRevision) { current ->
            buildEdited(current, edit, zone, now)
        }
        if (result is MutationResult.Applied) reconcileNow()
        return result
    }

    private fun buildEdited(
        current: Reminder,
        edit: ReminderEdit,
        deviceZone: TimeZone,
        now: Instant,
    ): ReminderMutation {
        val title = edit.title.trim()
        if (title.isEmpty()) return ReminderMutation.Reject(RejectReason.TITLE_REQUIRED)

        val rebuild = edit.rebuildsFirstOccurrence ||
            (current.repeat == null && edit.repeat != null) ||
            (current.repeat != null && edit.repeat == null)
        val schedulingChanged = rebuild || edit.repeatSettingsChanged

        val oldRule = current.repeat
        val newRule: RepeatRule? = when {
            edit.repeat == null -> null
            rebuild -> {
                val base = edit.repeat.copy(
                    interval = edit.repeat.interval.coerceIn(1, 999),
                    localTime = kotlinx.datetime.LocalTime(edit.time.hour, edit.time.minute),
                    weekdays = if (edit.repeat.unit == RepeatUnit.WEEKS) {
                        edit.repeat.weekdays.ifEmpty { setOf(edit.date.dayOfWeek) }
                    } else {
                        emptySet()
                    },
                    dayOfMonth = if (edit.repeat.unit == RepeatUnit.MONTHS) {
                        if (edit.dateChanged || edit.repeatTypeChanged) edit.date.day
                        else oldRule?.dayOfMonth ?: edit.date.day
                    } else null,
                    monthDay = if (edit.repeat.unit == RepeatUnit.YEARS) {
                        if (edit.dateChanged || edit.repeatTypeChanged) MonthDay(edit.date.month, edit.date.day)
                        else oldRule?.monthDay ?: MonthDay(edit.date.month, edit.date.day)
                    } else {
                        null
                    },
                )
                base.normalized()
            }

            oldRule == null -> null
            else -> oldRule.copy(
                interval = edit.repeat.interval.coerceIn(1, 999),
                weekdays = if (oldRule.unit == RepeatUnit.WEEKS) {
                    edit.repeat.weekdays.ifEmpty { setOf(edit.date.dayOfWeek) }
                } else {
                    oldRule.weekdays
                },
                until = edit.repeat.until,
            ).normalized()
        }

        val zone: TimeZone
        var scheduledAt: Instant
        if (rebuild) {
            zone = deviceZone
            val firstDate = if (newRule?.unit == RepeatUnit.WEEKS) {
                adjustedFirstDate(edit.date, newRule.weekdays)
            } else {
                edit.date
            }
            scheduledAt = resolveLocal(firstDate, edit.time, deviceZone)
        } else {
            zone = current.timeZone
            scheduledAt = current.scheduledAt
            if (newRule?.unit == RepeatUnit.WEEKS && edit.repeatSettingsChanged) {
                val storedDate = current.scheduledAt.toLocalDateTime(current.timeZone).date
                if (storedDate.dayOfWeek !in newRule.weekdays) {
                    val adjusted = adjustedFirstDate(storedDate, newRule.weekdays)
                    scheduledAt = resolveLocal(
                        adjusted,
                        newRule.localTime,
                        current.timeZone,
                    )
                }
            }
        }

        if (!untilCoversFirstOccurrence(newRule, scheduledAt.toLocalDateTime(zone).date)) {
            return ReminderMutation.Reject(RejectReason.INVALID_UNTIL)
        }

        val snooze = if (!schedulingChanged && newRule == null) current.snoozedUntil else null

        val updated = current.copy(
            title = title,
            notes = edit.notes,
            scheduledAt = scheduledAt,
            timeZone = zone,
            snoozedUntil = snooze,
            level = edit.level,
            repeat = newRule,
            finished = false,
            finishedAt = null,
            updatedAt = now,
        ).normalized()
        return ReminderMutation.Replace(updated)
    }

    suspend fun done(id: String, expectedRevision: String): MutationResult =
        update(id, expectedRevision) { current ->
            if (current.finished) {
                ReminderMutation.Reject(RejectReason.NOTHING_TO_DO)
            } else if (current.repeat != null) {
                ReminderMutation.Reject(RejectReason.NOT_A_ONE_OFF)
            } else {
                ReminderMutation.Replace(finish(current))
            }
        }

    /** One-off only: snooze one hour from now. */
    suspend fun snoozeHour(id: String, expectedRevision: String): MutationResult =
        update(id, expectedRevision) { current ->
            if (current.repeat != null || current.finished) {
                ReminderMutation.Reject(RejectReason.NOT_A_ONE_OFF)
            } else {
                val now = clock.now().normalizedToMillis()
                ReminderMutation.Replace(
                    current.copy(
                        snoozedUntil = (now + 1.hours).normalizedToMillis(),
                        updatedAt = now,
                    ),
                )
            }
        }

    /** One-off only: snooze to tomorrow at the reminder's wall time. */
    suspend fun snoozeTomorrow(id: String, expectedRevision: String): MutationResult =
        update(id, expectedRevision) { current ->
            if (current.repeat != null || current.finished) {
                ReminderMutation.Reject(RejectReason.NOT_A_ONE_OFF)
            } else {
                val now = clock.now().normalizedToMillis()
                val zone = current.timeZone
                val localScheduled = current.scheduledAt.toLocalDateTime(zone)
                var target = localScheduled.date
                    .plus(DatePeriod(days = 1))
                    .atTime(localScheduled.time)
                    .toInstant(zone)
                if (target <= now) {
                    val tomorrow = now.toLocalDateTime(zone).date.plus(DatePeriod(days = 1))
                    target = tomorrow.atTime(localScheduled.time).toInstant(zone)
                }
                ReminderMutation.Replace(
                    current.copy(
                        snoozedUntil = target.normalizedToMillis(),
                        updatedAt = now,
                    ),
                )
            }
        }

    /** Repeating only: advance to the next future occurrence, or finish. */
    suspend fun repeatNow(id: String, expectedRevision: String): MutationResult =
        update(id, expectedRevision) { current ->
            if (current.finished) return@update ReminderMutation.Reject(RejectReason.NOTHING_TO_DO)
            val rule = current.repeat
                ?: return@update ReminderMutation.Reject(RejectReason.NOT_REPEATING)
            val now = clock.now().normalizedToMillis()
            val next = nextOccurrence(rule, current.timeZone, current.scheduledAt, now)
            if (next == null) {
                ReminderMutation.Replace(finish(current, now))
            } else {
                ReminderMutation.Replace(
                    current.copy(
                        scheduledAt = next.normalizedToMillis(),
                        snoozedUntil = null,
                        updatedAt = now,
                    ),
                )
            }
        }

    suspend fun setChecked(
        id: String,
        expectedRevision: String,
        checked: Boolean,
    ): MutationResult = update(id, expectedRevision) { current ->
        if (checked) {
            if (current.finished) ReminderMutation.Reject(RejectReason.NOTHING_TO_DO)
            else ReminderMutation.Replace(finish(current))
        } else {
            reopen(current)
        }
    }

    private fun reopen(current: Reminder): ReminderMutation {
        if (!current.finished) return ReminderMutation.Reject(RejectReason.NOTHING_TO_DO)
        val now = clock.now().normalizedToMillis()
        val rule = current.repeat
        if (rule == null) {
            return ReminderMutation.Replace(
                current.copy(
                    finished = false,
                    finishedAt = null,
                    updatedAt = now,
                ),
            )
        }
        val storedDate = current.scheduledAt.toLocalDateTime(current.timeZone).date
        val stillValid = current.scheduledAt > now &&
            (rule.until == null || storedDate <= rule.until)
        val next = if (stillValid) {
            current.scheduledAt
        } else {
            nextOccurrence(rule, current.timeZone, current.scheduledAt, now)
                ?: return ReminderMutation.Reject(RejectReason.SERIES_ENDED)
        }
        return ReminderMutation.Replace(
            current.copy(
                scheduledAt = next.normalizedToMillis(),
                finished = false,
                finishedAt = null,
                updatedAt = now,
            ),
        )
    }

    private fun finish(current: Reminder, now: Instant = clock.now().normalizedToMillis()): Reminder =
        current.copy(
            finished = true,
            finishedAt = now,
            snoozedUntil = null,
            updatedAt = now,
        )

    suspend fun delete(id: String, expectedRevision: String): MutationResult {
        val result = repository.mutate(id, expectedRevision) { ReminderMutation.Delete }
        if (result is MutationResult.Applied) reconcileNow()
        return result
    }

    suspend fun deleteFinished(): Int {
        val deleted = repository.deleteFinished()
        if (deleted > 0) reconcileNow()
        return deleted
    }

    suspend fun restore(reminders: List<Reminder>): MergeResult {
        val result = repository.merge(reminders)
        reconcileNow()
        return result
    }

    private suspend fun update(
        id: String,
        expectedRevision: String,
        transform: (Reminder) -> ReminderMutation,
    ): MutationResult {
        val result = repository.mutate(id, expectedRevision, transform)
        if (result is MutationResult.Applied) reconcileNow()
        return result
    }

    companion object {
        /** Editor preview used for the weekly hint and inline validation. */
        fun preview(
            date: LocalDate,
            time: kotlinx.datetime.LocalTime,
            repeat: RepeatRule?,
            zone: TimeZone,
        ): FirstOccurrence = firstOccurrence(date, time, repeat, zone)

        fun isUntilValid(repeat: RepeatRule?, firstDate: LocalDate): Boolean =
            untilCoversFirstOccurrence(repeat, firstDate)
    }
}
