package com.github.rtgitsrc.reminder.domain

import com.github.rtgitsrc.reminder.domain.actions.NewReminder
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.actions.ReminderEdit
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.RejectReason
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ReminderActionsTest {

    @Test
    fun schedulingFailureDoesNotTurnCommittedWritesIntoFailures() = runTest {
        scheduler.failure = IllegalStateException("scheduler unavailable")
        val [id, revision] = create()
        assertEquals(revision, repository.get(id)!!.revision)
        assertTrue(actions.schedulingFailed.value)
        val newer = repository.get(id)!!.copy(title = "Restored", updatedAt = now + kotlin.time.Duration.parse("1h"))
        assertEquals(1, actions.restore(listOf(newer)).updated)
        assertEquals("Restored", repository.get(id)!!.title)
        scheduler.failure = null
        actions.reconcileNow()
        assertTrue(!actions.schedulingFailed.value)
        assertEquals(1, repository.snapshot().size, "retry must not repeat the write")
    }

    @Test
    fun schedulingCancellationIsPropagatedAndMarksRecoveryNeeded() = runTest {
        scheduler.failure = kotlinx.coroutines.CancellationException("expired")
        kotlin.test.assertFailsWith<kotlinx.coroutines.CancellationException> { create() }
        assertEquals(1, repository.snapshot().size)
        assertTrue(actions.schedulingFailed.value)
    }

    @Test
    fun timeOnlyEditOfClampedFebruaryRetainsDay31Anchor() = runTest {
        val [id, revision] = create(
            date = LocalDate.parse("2026-01-31"),
            repeat = RepeatRule(RepeatUnit.MONTHS, localTime = LocalTime(9, 0))
        )
        clock.instant = at("2026-02-01T10:00")
        actions.repeatNow(id, revision)
        val february = repository.get(id)!!
        val edit = ReminderEdit(
            february.title, february.notes, LocalDate.parse("2026-02-28"),
            LocalTime(10, 0), february.level, february.repeat,
            dateOrTimeChanged = true, repeatTypeChanged = false, repeatSettingsChanged = false,
            dateChanged = false
        )
        val result = actions.save(id, february.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(31, saved.repeat!!.dayOfMonth)
        assertEquals(LocalTime(10, 0), saved.repeat.localTime)
        assertEquals(at("2026-02-28T10:00"), saved.scheduledAt)
    }

    @Test
    fun savingFinishedRepeatingReminderKeepsSavedPastOccurrence() = runTest {
        val [id, revision] = create(
            date = LocalDate.parse("2026-12-01"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0))
        )
        actions.setChecked(id, revision, true)
        val finished = repository.get(id)!!
        val edit = ReminderEdit(
            title = finished.title,
            notes = finished.notes,
            date = LocalDate.parse("2026-12-01"),
            time = LocalTime(9, 0),
            level = finished.level,
            repeat = finished.repeat,
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        assertIs<MutationResult.Applied>(actions.save(id, finished.revision, edit))
        val reopened = repository.get(id)!!
        assertEquals(at("2026-12-01T09:00"), reopened.scheduledAt)
        assertTrue(!reopened.finished)
        assertNull(reopened.finishedAt)
    }

    @Test
    fun titleOnlyEditPreservesSnoozeAndStoredZoneWhileTravelling() = runTest {
        val [id, revision] = create()
        actions.snoozeHour(id, revision)
        val snoozed = repository.get(id)!!
        zones.zone = TimeZone.of("America/New_York")
        val edit = ReminderEdit(
            title = "Renamed",
            notes = "New note",
            date = LocalDate.parse("2026-12-10"),
            time = LocalTime(3, 0),
            level = snoozed.level,
            repeat = null,
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        assertIs<MutationResult.Applied>(actions.save(id, snoozed.revision, edit))
        val saved = repository.get(id)!!
        assertEquals(snoozed.snoozedUntil, saved.snoozedUntil)
        assertEquals(snoozed.scheduledAt, saved.scheduledAt)
        assertEquals(snoozed.timeZone, saved.timeZone)
    }

    private val zone = TimeZone.of("Europe/Berlin")
    private val now = at("2026-12-03T12:00")

    private val repository = FakeReminderRepository()
    private val scheduler = FakeScheduler()
    private val clock = MutableClock(now)
    private val zones = MutableZone(zone)
    private val actions = ReminderActions(repository, scheduler, clock, zones, CountingIds())

    private fun at(dateTime: String): Instant = LocalDateTime.parse(dateTime).toInstant(zone)

    private suspend fun create(
        title: String = "Test",
        date: LocalDate = LocalDate.parse("2026-12-10"),
        time: LocalTime = LocalTime(9, 0),
        repeat: RepeatRule? = null,
        level: com.github.rtgitsrc.reminder.domain.model.Level =
            com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
    ): Pair<String, String> {
        val result = actions.create(NewReminder(title, "", date, time, level, repeat))
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        return reminder.id to reminder.revision
    }

    @Test
    fun doneFinishesOneOff() = runTest {
        val [id, rev] = create()
        val result = actions.done(id, rev)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertTrue(reminder.finished)
        assertEquals(now, reminder.finishedAt)
        assertNull(reminder.snoozedUntil)
    }

    @Test
    fun doneRejectsRepeating() = runTest {
        val [id, rev] = create(
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        assertEquals(
            RejectReason.NOT_A_ONE_OFF,
            rejection(actions.done(id, rev)),
        )
    }

    @Test
    fun snoozeHourSetsSnoozedUntil() = runTest {
        val [id, rev] = create()
        val result = actions.snoozeHour(id, rev)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 3_600_000), reminder.snoozedUntil)
        assertEquals(at("2026-12-10T09:00"), reminder.scheduledAt)
    }

    @Test
    fun snoozeTomorrowUsesScheduledWallTime() = runTest {
        val [id, rev] = create(date = LocalDate.parse("2026-12-10"), time = LocalTime(9, 0))
        val result = actions.snoozeTomorrow(id, rev)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-11T09:00"), reminder.snoozedUntil)
    }

    @Test
    fun snoozeTomorrowFallsBackToNowPlusOneDayWhenPast() = runTest {
        val [id, rev] = create(date = LocalDate.parse("2026-12-01"), time = LocalTime(9, 0))
        val result = actions.snoozeTomorrow(id, rev)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-04T09:00"), reminder.snoozedUntil)
    }

    @Test
    fun snoozeRejectedForRepeating() = runTest {
        val [id, rev] = create(
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        assertNotNull(rejection(actions.snoozeHour(id, rev)))
        assertNotNull(rejection(actions.snoozeTomorrow(id, rev)))
    }

    @Test
    fun repeatAdvancesToNextOccurrence() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        clock.instant = at("2026-12-11T10:00")
        val result = actions.repeatNow(id, repository.get(id)!!.revision)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-12T09:00"), reminder.scheduledAt)
        assertNull(reminder.snoozedUntil)
    }

    @Test
    fun repeatSkipsManyMissedCycles() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        clock.instant = at("2027-06-01T10:00")
        val result = actions.repeatNow(id, repository.get(id)!!.revision)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2027-06-02T09:00"), reminder.scheduledAt)
    }

    @Test
    fun repeatPastUntilFinishesSeries() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0), until = LocalDate.parse("2026-12-12")),
        )
        clock.instant = at("2026-12-13T10:00")
        val result = actions.repeatNow(id, repository.get(id)!!.revision)
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertTrue(reminder.finished)
        assertEquals(at("2026-12-13T10:00"), reminder.finishedAt)
    }

    @Test
    fun checkFinishesAndUncheckReopensOneOff() = runTest {
        val [id, rev] = create()
        actions.setChecked(id, rev, checked = true)
        val checked = repository.get(id)!!
        assertTrue(checked.finished)

        val result = actions.setChecked(id, checked.revision, checked = false)
        val reopened = assertIs<MutationResult.Applied>(result).reminder!!
        assertTrue(!reopened.finished)
        assertNull(reopened.finishedAt)
        // Past times become Pending without an alert.
        assertEquals(at("2026-12-10T09:00"), reopened.scheduledAt)
    }

    @Test
    fun uncheckRepeatingRetainsFutureOccurrence() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        actions.setChecked(id, rev, checked = true)
        val checked = repository.get(id)!!
        val result = actions.setChecked(id, checked.revision, checked = false)
        val reopened = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-10T09:00"), reopened.scheduledAt)
    }

    @Test
    fun uncheckRepeatingAdvancesPastOccurrence() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        actions.setChecked(id, rev, checked = true)
        clock.instant = at("2026-12-11T12:00")
        val checked = repository.get(id)!!
        val result = actions.setChecked(id, checked.revision, checked = false)
        val reopened = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-12T09:00"), reopened.scheduledAt)
    }

    @Test
    fun uncheckExhaustedSeriesStaysFinished() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0), until = LocalDate.parse("2026-12-11")),
        )
        actions.setChecked(id, rev, checked = true)
        clock.instant = at("2026-12-12T12:00")
        val checked = repository.get(id)!!
        val result = actions.setChecked(id, checked.revision, checked = false)
        assertEquals(
            RejectReason.SERIES_ENDED,
            rejection(result),
        )
        val unchanged = repository.get(id)!!
        assertTrue(unchanged.finished)
        assertEquals(checked.updatedAt, unchanged.updatedAt)
    }

    @Test
    fun staleRevisionIsRejected() = runTest {
        val [id, _] = create()
        val result = actions.done(id, "wrong-revision")
        assertIs<MutationResult.Stale>(result)
    }

    @Test
    fun missingReminderReportsMissing() = runTest {
        val result = actions.done("nope", "rev")
        assertIs<MutationResult.Missing>(result)
    }

    @Test
    fun deleteRemovesReminder() = runTest {
        val [id, rev] = create()
        val result = actions.delete(id, rev)
        assertIs<MutationResult.Applied>(result)
        assertNull(repository.get(id))
    }

    @Test
    fun duplicateRepeatDoesNotSkipCycles() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        clock.instant = at("2026-12-11T10:00")
        val first = actions.repeatNow(id, rev)
        val reminder = assertIs<MutationResult.Applied>(first).reminder!!
        assertEquals(at("2026-12-12T09:00"), reminder.scheduledAt)

        // A duplicate callback carrying the consumed revision must be stale.
        assertIs<MutationResult.Stale>(actions.repeatNow(id, rev))
    }

    @Test
    fun creatingWithUntilBeforeFirstOccurrenceIsRejected() = runTest {
        val result = actions.create(
            NewReminder(
                "Too late",
                "",
                LocalDate.parse("2026-12-10"),
                LocalTime(9, 0),
                com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
                RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0), until = LocalDate.parse("2026-12-05")),
            ),
        )
        assertEquals(
            RejectReason.INVALID_UNTIL,
            rejection(result),
        )
    }

    @Test
    fun weeklyAdjustmentMovesFirstDateForward() = runTest {
        // 2026-12-10 is a Thursday; the rule wants Mon and Fri.
        val result = actions.create(
            NewReminder(
                "Weekdays",
                "",
                LocalDate.parse("2026-12-10"),
                LocalTime(9, 0),
                com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
                RepeatRule(
                    RepeatUnit.WEEKS,
                    localTime = LocalTime(9, 0),
                    weekdays = setOf(kotlinx.datetime.DayOfWeek.MONDAY, kotlinx.datetime.DayOfWeek.FRIDAY),
                ),
            ),
        )
        val reminder = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(at("2026-12-11T09:00"), reminder.scheduledAt)
    }

    @Test
    fun weeklyAdjustmentBeyondUntilIsRejected() = runTest {
        val result = actions.create(
            NewReminder(
                "Clash",
                "",
                LocalDate.parse("2026-12-10"),
                LocalTime(9, 0),
                com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
                RepeatRule(
                    RepeatUnit.WEEKS,
                    localTime = LocalTime(9, 0),
                    weekdays = setOf(kotlinx.datetime.DayOfWeek.MONDAY),
                    until = LocalDate.parse("2026-12-11"),
                ),
            ),
        )
        assertEquals(
            RejectReason.INVALID_UNTIL,
            rejection(result),
        )
    }

    @Test
    fun emptyTitleIsRejected() = runTest {
        val result = actions.create(
            NewReminder(
                "   ",
                "",
                LocalDate.parse("2026-12-10"),
                LocalTime(9, 0),
                com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
                null
            )
        )
        assertEquals(
            RejectReason.TITLE_REQUIRED,
            rejection(result),
        )
    }

    @Test
    fun savingFinishedReopensAtSavedTime() = runTest {
        val [id, rev] = create()
        actions.setChecked(id, rev, checked = true)
        val edit = ReminderEdit(
            title = "Test",
            notes = "",
            date = LocalDate.parse("2026-12-10"),
            time = LocalTime(9, 0),
            level = com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
            repeat = null,
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        val result = actions.save(id, repository.get(id)!!.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertTrue(!saved.finished)
        assertNull(saved.finishedAt)
        assertEquals(at("2026-12-10T09:00"), saved.scheduledAt)
    }

    @Test
    fun titleAndLevelEditsPreserveAnchorsAndZone() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-01-31"),
            repeat = RepeatRule(RepeatUnit.MONTHS, localTime = LocalTime(9, 0)),
        )
        val stored = repository.get(id)!!
        // The occurrence was clamped to Jan 31; simulate travel and a level edit.
        zones.zone = TimeZone.of("America/New_York")
        clock.instant = at("2026-02-28T09:00")
        val edit = ReminderEdit(
            title = "Renamed",
            notes = "note",
            date = LocalDate.parse("2026-02-28"),
            time = LocalTime(9, 0),
            level = com.github.rtgitsrc.reminder.domain.model.Level.IMPORTANT,
            repeat = stored.repeat!!,
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        val result = actions.save(id, stored.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(stored.scheduledAt, saved.scheduledAt)
        assertEquals(zone, saved.timeZone)
        assertEquals(31, saved.repeat!!.dayOfMonth)
        assertEquals(com.github.rtgitsrc.reminder.domain.model.Level.IMPORTANT, saved.level)
    }

    @Test
    fun day31MonthlyAnchorSurvivesClampedOccurrenceEdit() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-01-31"),
            repeat = RepeatRule(RepeatUnit.MONTHS, localTime = LocalTime(9, 0)),
        )
        // Advance the series into February (clamped to 28) via Repeat.
        clock.instant = at("2026-02-01T09:00")
        actions.repeatNow(id, repository.get(id)!!.revision)
        val clamped = repository.get(id)!!
        assertEquals(28, clamped.scheduledAt.toLocalDateTime(zone).date.day)

        // Save a non-scheduling edit: anchor must remain 31.
        val edit = ReminderEdit(
            title = "Dentist",
            notes = clamped.notes,
            date = clamped.scheduledAt.toLocalDateTime(zone).date,
            time = clamped.scheduledAt.toLocalDateTime(zone).time,
            level = clamped.level,
            repeat = clamped.repeat!!,
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        val result = actions.save(id, clamped.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(31, saved.repeat!!.dayOfMonth)
    }

    @Test
    fun editingDateRebuildsFirstOccurrenceInDeviceZone() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        val stored = repository.get(id)!!
        zones.zone = TimeZone.of("America/New_York")
        val edit = ReminderEdit(
            title = stored.title,
            notes = "",
            date = LocalDate.parse("2026-12-20"),
            time = LocalTime(9, 0),
            level = stored.level,
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
            dateOrTimeChanged = true,
            repeatTypeChanged = false,
            repeatSettingsChanged = false,
        )
        val result = actions.save(id, stored.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(TimeZone.of("America/New_York"), saved.timeZone)
        assertEquals(
            LocalDateTime.parse("2026-12-20T09:00").toInstant(TimeZone.of("America/New_York")),
            saved.scheduledAt,
        )
        assertNull(saved.snoozedUntil)
    }

    @Test
    fun intervalOnlyEditPreservesZoneAndWallTime() = runTest {
        val [id, rev] = create(
            date = LocalDate.parse("2026-12-10"),
            repeat = RepeatRule(RepeatUnit.DAYS, interval = 2, localTime = LocalTime(9, 0)),
        )
        val stored = repository.get(id)!!
        zones.zone = TimeZone.of("America/New_York")
        val edit = ReminderEdit(
            title = stored.title,
            notes = "",
            date = LocalDate.parse("2026-12-10"),
            time = LocalTime(9, 0),
            level = stored.level,
            repeat = RepeatRule(RepeatUnit.DAYS, interval = 5, localTime = LocalTime(9, 0)),
            dateOrTimeChanged = false,
            repeatTypeChanged = false,
            repeatSettingsChanged = true,
        )
        val result = actions.save(id, stored.revision, edit)
        val saved = assertIs<MutationResult.Applied>(result).reminder!!
        assertEquals(zone, saved.timeZone)
        assertEquals(stored.scheduledAt, saved.scheduledAt)
        assertEquals(5, saved.repeat!!.interval)
    }

    @Test
    fun postponeRepeatingIsRejectedEverywhere() = runTest {
        val [id, rev] = create(
            repeat = RepeatRule(RepeatUnit.DAYS, localTime = LocalTime(9, 0)),
        )
        assertNotNull(rejection(actions.snoozeHour(id, rev)))
        assertNotNull(rejection(actions.snoozeTomorrow(id, rev)))
    }

    @Test
    fun restoreMergesByUpdatedAt() = runTest {
        val [id, _] = create()
        val stored = repository.get(id)!!
        val older = stored.copy(updatedAt = Instant.fromEpochMilliseconds(stored.updatedAt.toEpochMilliseconds() - 1000))
        val merge = actions.restore(listOf(older))
        assertEquals(0, merge.added)
        assertEquals(0, merge.updated)

        val newer = stored.copy(
            title = "From backup",
            updatedAt = Instant.fromEpochMilliseconds(stored.updatedAt.toEpochMilliseconds() + 1000),
        )
        val merge2 = actions.restore(listOf(newer))
        assertEquals(0, merge2.added)
        assertEquals(1, merge2.updated)
        assertEquals("From backup", repository.get(id)!!.title)
    }

    @Test
    fun reconcileHappensAfterMutations() = runTest {
        val before = scheduler.reconcileCount
        val [id, rev] = create()
        actions.done(id, rev)
        assertTrue(scheduler.reconcileCount >= before + 2)
    }

    @Test
    fun deleteFinishedRemovesAllFinished() = runTest {
        val [id, rev] = create()
        actions.setChecked(id, rev, checked = true)
        assertEquals(1, actions.deleteFinished())
        assertNull(repository.get(id))
    }

    private fun Instant.plus(duration: kotlin.time.Duration): Instant =
        Instant.fromEpochMilliseconds(toEpochMilliseconds() + duration.inWholeMilliseconds)

    private fun LocalDateTime.plusDays(days: Int): LocalDateTime =
        this.date.plus(DatePeriod(days = days)).atTime(this.time)

    companion object {
        private fun LocalDateTime.atTimeIgnored() = this
    }
}
