package com.github.rtgitsrc.reminder.data

import com.github.rtgitsrc.reminder.data.repository.RoomReminderRepository
import com.github.rtgitsrc.reminder.domain.actions.NewReminder
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class RepositoryTest {

    @Test
    fun actionCreationReturnsRoomRevisionThatCanBeImmediatelyConsumed() = runTest {
        val [repo, db] = repository()
        try {
            val actions = com.github.rtgitsrc.reminder.domain.actions.ReminderActions(
                repo,
                object : com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler {
                    override suspend fun reconcile() = com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult.empty()
                },
                object : com.github.rtgitsrc.reminder.domain.model.ReminderClock {
                    override fun now() = Instant.parse("2026-12-01T00:00:00Z")
                },
                object : com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider {
                    override fun currentTimeZone() = zone
                },
                TestIds(),
            )
            val created = assertIs<com.github.rtgitsrc.reminder.domain.repository.MutationResult.Applied>(
                actions.create(
                    NewReminder(
                        title = "Test",
                        notes = "",
                        date = LocalDate(2026, 12, 10),
                        time = LocalTime(9, 0),
                        level = Level.NORMAL,
                        repeat = null,
                    )
                ),
            ).reminder!!
            assertEquals(created, repo.get(created.id))
            assertIs<com.github.rtgitsrc.reminder.domain.repository.MutationResult.Applied>(actions.done(created.id, created.revision))
            assertTrue(repo.get(created.id)!!.finished)
        } finally {
            db.close()
        }
    }

    @Test
    fun concurrentCallbacksConsumeTheRevisionOnlyOnce() = runTest {
        val [repo, db] = repository()
        try {
            repo.insert(reminder())
            val revision = repo.get("r1")!!.revision
            val results = (1..2).map {
                async(Dispatchers.Default) {
                    repo.mutate("r1", revision) { current ->
                        ReminderMutation.Replace(
                            current.copy(title = "Consumed"),
                        )
                    }
                }
            }.awaitAll()
            assertEquals(1, results.count { it is com.github.rtgitsrc.reminder.domain.repository.MutationResult.Applied })
            assertEquals(1, results.count { it is com.github.rtgitsrc.reminder.domain.repository.MutationResult.Stale })
        } finally {
            db.close()
        }
    }

    @Test
    fun mergeAndEditorShareTheSameTransactionalRevisionBoundary() = runTest {
        val [repo, db] = repository()
        try {
            repo.insert(reminder())
            repo.insert(reminder("device-only"))
            val loaded = repo.get("r1")!!
            repo.merge(listOf(loaded.copy(title = "Imported", updatedAt = Instant.parse("2026-12-30T10:00:00Z"))))
            val edit = repo.mutate("r1", loaded.revision) {
                ReminderMutation.Replace(it.copy(title = "Old editor"))
            }
            assertIs<com.github.rtgitsrc.reminder.domain.repository.MutationResult.Stale>(edit)
            assertEquals("Imported", repo.get("r1")!!.title)
            assertEquals("device-only", repo.get("device-only")!!.id)
            val tied = repo.get("r1")!!
            assertEquals(0, repo.merge(listOf(tied.copy(title = "Tied import"))).updated)
            assertEquals(tied.revision, repo.get("r1")!!.revision)
        } finally {
            db.close()
        }
    }

    private val zone = TimeZone.of("Europe/Berlin")

    private fun reminder(
        id: String = "r1",
        scheduledAt: Instant = Instant.parse("2026-12-10T09:00:00Z"),
        title: String = "Dentist",
        revision: String = "rev-1",
        finished: Boolean = false,
        updatedAt: Instant = Instant.parse("2026-12-01T10:00:00Z"),
        repeat: RepeatRule? = null,
    ) = Reminder(
        id = id,
        title = title,
        notes = "note",
        scheduledAt = scheduledAt,
        timeZone = zone,
        snoozedUntil = null,
        level = Level.IMPORTANT,
        repeat = repeat,
        finished = finished,
        finishedAt = if (finished) updatedAt else null,
        updatedAt = updatedAt,
        revision = revision,
    )

    private fun repository(): Pair<ReminderRepository, com.github.rtgitsrc.reminder.data.db.ReminderDatabase> {
        val db = newTestDb()
        return RoomReminderRepository(db, TestIds()) to db
    }

    @Test
    fun insertAndGetRoundTrip() = runTest {
        val [repo, db] = repository()
        val original = reminder(
            repeat = RepeatRule(
                unit = RepeatUnit.WEEKS,
                interval = 2,
                localTime = LocalTime(9, 0),
                weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                dayOfMonth = null,
                monthDay = null,
                until = LocalDate.parse("2027-01-31"),
            )
        )
        repo.insert(original)
        val loaded = repo.get("r1")
        assertEquals(original.copy(revision = loaded!!.revision), loaded)
        db.close()
    }

    @Test
    fun observeAllEmitsOnChange() = runTest {
        val [repo, db] = repository()
        val first = repo.observeAll().first()
        assertTrue(first.isEmpty())
        repo.insert(reminder())
        assertEquals(1, repo.observeAll().first().size)
        db.close()
    }

    @Test
    fun mutateChecksRevision() = runTest {
        val [repo, db] = repository()
        repo.insert(reminder())
        val stale = repo.mutate("r1", "wrong") { ReminderMutation.Replace(it.copy(title = "X")) }
        assertIs<com.github.rtgitsrc.reminder.domain.repository.MutationResult.Stale>(stale)
        val storedRevision = repo.get("r1")!!.revision
        val applied = repo.mutate("r1", storedRevision) { ReminderMutation.Replace(it.copy(title = "X")) }
        assertIs<com.github.rtgitsrc.reminder.domain.repository.MutationResult.Applied>(applied)
        assertEquals("X", repo.get("r1")!!.title)
        assertEquals("gen-1", repo.get("r1")!!.revision)
        db.close()
    }

    @Test
    fun deleteFinishedRemovesOnlyFinished() = runTest {
        val [repo, db] = repository()
        repo.insert(reminder("a", finished = true))
        repo.insert(reminder("b"))
        assertEquals(1, repo.deleteFinished())
        assertNull(repo.get("a"))
        assertEquals("b", repo.get("b")!!.id)
        db.close()
    }

    @Test
    fun mergeInsertsUpdatesAndKeepsDeviceCopies() = runTest {
        val [repo, db] = repository()
        val device = reminder("a", updatedAt = Instant.parse("2026-12-02T10:00:00Z"))
        repo.insert(device)

        val older = reminder("b", updatedAt = Instant.parse("2026-12-01T00:00:00Z"))
        val newer = reminder("a", title = "Imported newer", updatedAt = Instant.parse("2026-12-03T00:00:00Z"))
        val tie = reminder("a", title = "Tie loses", updatedAt = Instant.parse("2026-12-02T10:00:00Z"))

        val result = repo.merge(listOf(older, newer, tie))
        assertEquals(1, result.added)
        assertEquals(1, result.updated)
        assertEquals("Imported newer", repo.get("a")!!.title)
        assertEquals("b", repo.get("b")!!.id)
        db.close()
    }

    @Test
    fun mergeWithDuplicateImportedIdsKeepsNewest() = runTest {
        val [repo, db] = repository()
        val first = reminder("x", title = "first", updatedAt = Instant.parse("2026-12-01T00:00:00Z"))
        val second = reminder("x", title = "second", updatedAt = Instant.parse("2026-12-05T00:00:00Z"))
        val result = repo.merge(listOf(first, second))
        assertEquals(1, result.added)
        assertEquals("second", repo.get("x")!!.title)
        db.close()
    }

    @Test
    fun mergeRejectsNothingAndIgnoresOlderImports() = runTest {
        val [repo, db] = repository()
        repo.insert(reminder("a", updatedAt = Instant.parse("2026-12-09T00:00:00Z")))
        val result = repo.merge(listOf(reminder("a", title = "older", updatedAt = Instant.parse("2026-12-08T00:00:00Z"))))
        assertEquals(0, result.added)
        assertEquals(0, result.updated)
        assertEquals("Dentist", repo.get("a")!!.title)
        db.close()
    }

    @Test
    fun insertReplacesRevisionWithFreshToken() = runTest {
        val [repo, db] = repository()
        repo.insert(reminder(revision = "imported-rev"))
        val loaded = repo.get("r1")!!
        assertTrue(loaded.revision != "imported-rev")
        db.close()
    }

}
