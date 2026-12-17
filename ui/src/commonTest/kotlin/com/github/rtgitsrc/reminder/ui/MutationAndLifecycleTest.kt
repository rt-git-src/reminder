package com.github.rtgitsrc.reminder.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.backup.BackupCodec
import com.github.rtgitsrc.reminder.domain.backup.BackupDecodeResult
import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.MergeResult
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import com.github.rtgitsrc.reminder.ui.editor.EditorViewModel
import com.github.rtgitsrc.reminder.ui.list.ListViewModel
import com.github.rtgitsrc.reminder.ui.platform.AppInfo
import com.github.rtgitsrc.reminder.ui.settings.SettingsEvent
import com.github.rtgitsrc.reminder.ui.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MutationAndLifecycleTest {
    private val dispatcher = StandardTestDispatcher()
    private val models = ViewModelStore()
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val clock = object : ReminderClock {
        override fun now() = now
    }
    private val zones = object : TimeZoneProvider {
        override fun currentTimeZone() = TimeZone.UTC
    }
    private val original = Reminder(
        id = "r",
        title = "Original",
        notes = "",
        scheduledAt = now,
        timeZone = TimeZone.UTC,
        snoozedUntil = null,
        level = Level.NORMAL,
        repeat = null,
        finished = false,
        finishedAt = null,
        updatedAt = now,
        revision = "old",
    )
    private val repo = TestRepository(original)
    private var nextId = 0
    private var schedulerFails = false
    private val actions = ReminderActions(repo, object : ReminderScheduler {
        override suspend fun reconcile(): ReconciliationResult {
            if (schedulerFails) error("scheduler failed")
            return ReconciliationResult.empty()
        }
    }, clock, zones, IdGenerator { "generated-${nextId++}" })
    private val settings = object : SettingsStore {
        override val defaultLevel = flowOf(Level.NORMAL)
        override val themeColour = flowOf(ThemeColour.LAVENDER)
        override suspend fun setDefaultLevel(level: Level) = Unit
        override suspend fun setThemeColour(colour: ThemeColour) = Unit
    }

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun cleanup() {
        models.clear(); Dispatchers.resetMain()
    }

    private fun <T : ViewModel> keep(model: T): T = model.also { models.put("model-${nextId++}", it) }
    private fun editor(id: String = "r") = keep(EditorViewModel(id, repo, actions, clock, zones, settings))

    @Test
    fun staleDeletePreservesDraftUntilExplicitReload() = runTest {
        val vm = editor()
        runCurrent()
        vm.setTitle("Unsaved draft")
        repo.records.value = listOf(original.copy(title = "Changed elsewhere", revision = "new"))
        var closed = false
        vm.delete { closed = true }
        runCurrent()
        assertFalse(closed)
        assertFalse(vm.state.value.deleted)
        assertTrue(vm.state.value.stale)
        assertEquals("Unsaved draft", vm.state.value.title)
        vm.reload()
        runCurrent()
        assertFalse(vm.state.value.stale)
        assertEquals("Changed elsewhere", vm.state.value.title)
        assertEquals("new", vm.state.value.revision)
    }

    @Test
    fun failedStorageClearsSavingAndDoesNotCloseEditor() = runTest {
        val vm = editor()
        runCurrent()
        repo.failWrites = true
        var closed = false
        vm.save { closed = true }
        runCurrent()
        assertFalse(closed)
        assertFalse(vm.state.value.saving)
        assertTrue(vm.state.value.saveFailed)
    }

    @Test
    fun rapidNewSavesCommitOnlyOnceEvenWhenSchedulingFails() = runTest {
        val vm = editor("")
        runCurrent()
        vm.setTitle("New")
        schedulerFails = true
        var callbacks = 0
        vm.save { callbacks++ }
        vm.save { callbacks++ }
        runCurrent()
        assertEquals(1, callbacks)
        assertEquals(2, repo.records.value.size)
        assertFalse(vm.state.value.saving)
        assertTrue(vm.state.value.saved)
        assertTrue(actions.schedulingFailed.value)
    }

    @Test
    fun listOwnsOnlyOneSubscriptionAndStopsAfterUnsubscribe() = runTest {
        val vm = keep(ListViewModel(repo, actions, clock, zones, RefreshBus(), dispatcher))
        runCurrent()
        assertEquals(0, repo.subscribers)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect() }
        runCurrent()
        assertEquals(1, repo.subscribers)
        actions.reconcileNow()
        runCurrent()
        assertEquals(1, repo.subscribers)
        collector.cancel()
        advanceTimeBy(5_001.milliseconds)
        runCurrent()
        assertEquals(0, repo.subscribers)
    }

    private fun backupModel(files: BackupFileStore): SettingsViewModel = keep(
        SettingsViewModel(
            repo, actions,
            object : BackupCodec {
                override fun encode(reminders: List<Reminder>) = "backup"
                override fun decode(text: String) = BackupDecodeResult.Success(listOf(original.copy(title = "Imported")))
            },
            files, settings, clock, zones,
            object : AppInfo {
                override val version = "test"
            },
            dispatcher,
        )
    )

    @Test
    fun restoreReportsCommittedMergeDespiteSchedulerFailure() = runTest {
        schedulerFails = true
        val vm = backupModel(object : BackupFileStore {
            override suspend fun read(handle: String) = "backup"
            override suspend fun write(handle: String, text: String) = Unit
        })
        vm.restore("input")
        runCurrent()
        assertIs<SettingsEvent.Restored>(vm.state.value.event)
        assertEquals("Imported", repo.records.value.single().title)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun backupCancellationIsNotPresentedAsFailureAndClearsBusy() = runTest {
        var writes = 0
        val vm = backupModel(object : BackupFileStore {
            override suspend fun read(handle: String): String = error("unused")
            override suspend fun write(handle: String, text: String) {
                writes++; awaitCancellation()
            }
        })
        vm.backup("output")
        vm.backup("output")
        runCurrent()
        assertEquals(1, writes)
        models.clear()
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.event)
    }

    private class TestRepository(initial: Reminder) : ReminderRepository {
        val records = MutableStateFlow(listOf(initial))
        var subscribers = 0
        var failWrites = false
        private var revision = 0
        override fun observeAll(): Flow<List<Reminder>> = flow {
            subscribers++
            try {
                emitAll(records)
            } finally {
                subscribers--
            }
        }

        override suspend fun get(id: String) = records.value.find { it.id == id }
        override suspend fun getAll() = records.value
        override suspend fun insert(reminder: Reminder): Reminder {
            check(!failWrites)
            return reminder.copy(revision = "revision-${revision++}").also { records.value += it }
        }

        override suspend fun mutate(id: String, expectedRevision: String, transform: (Reminder) -> ReminderMutation): MutationResult {
            check(!failWrites)
            val current = get(id) ?: return MutationResult.Missing
            if (current.revision != expectedRevision) return MutationResult.Stale
            return when (val mutation = transform(current)) {
                is ReminderMutation.Replace -> {
                    val updated = mutation.reminder.copy(revision = "revision-${revision++}")
                    records.value = records.value.filterNot { it.id == id } + updated
                    MutationResult.Applied(updated)
                }

                ReminderMutation.Delete -> {
                    records.value = records.value.filterNot { it.id == id }
                    MutationResult.Applied(null)
                }

                is ReminderMutation.Reject -> MutationResult.Rejected(mutation.reason)
            }
        }

        override suspend fun deleteFinished() = 0
        override suspend fun merge(imported: List<Reminder>): MergeResult {
            records.value = imported.map { it.copy(revision = "revision-${revision++}") }
            return MergeResult(0, imported.size)
        }
    }
}
