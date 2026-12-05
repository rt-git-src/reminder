package com.github.rtgitsrc.reminder.domain

import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.MergeResult
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.RejectReason
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.PlatformKind
import com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

class FakeReminderRepository(initial: List<Reminder> = emptyList()) : ReminderRepository {
    private val revisions = CountingIds("revision")
    private val store = MutableStateFlow(initial.associateBy { it.id })
    var history: MutableList<String> = mutableListOf()

    override fun observeAll(): Flow<List<Reminder>> =
        store.map { it.values.sortedBy { reminder -> reminder.scheduledAt } }

    override suspend fun get(id: String): Reminder? = store.value[id]

    override suspend fun getAll(): List<Reminder> = store.value.values.toList()

    override suspend fun insert(reminder: Reminder): Reminder {
        val persisted = reminder.copy(revision = revisions.newId())
        store.value = store.value + (reminder.id to persisted)
        history += "insert:${reminder.id}"
        return persisted
    }

    override suspend fun mutate(
        id: String,
        expectedRevision: String,
        transform: (Reminder) -> ReminderMutation,
    ): MutationResult {
        val current = store.value[id] ?: return MutationResult.Missing
        if (current.revision != expectedRevision) return MutationResult.Stale
        when (val mutation = transform(current)) {
            is ReminderMutation.Replace -> {
                val persisted = mutation.reminder.copy(revision = revisions.newId())
                store.value = store.value + (id to persisted)
                history += "replace:$id"
                return MutationResult.Applied(persisted)
            }

            ReminderMutation.Delete -> {
                store.value = store.value - id
                history += "delete:$id"
                return MutationResult.Applied(null)
            }

            is ReminderMutation.Reject -> return MutationResult.Rejected(mutation.reason)
        }
    }

    override suspend fun deleteFinished(): Int {
        val finished = store.value.values.filter { it.finished }
        store.value = store.value - finished.map { it.id }.toSet()
        return finished.size
    }

    override suspend fun merge(imported: List<Reminder>): MergeResult {
        var added = 0
        var updated = 0
        val next = store.value.toMutableMap()
        for (candidate in imported) {
            val existing = next[candidate.id]
            if (existing == null) {
                next[candidate.id] = candidate.copy(revision = revisions.newId())
                added++
            } else if (candidate.updatedAt > existing.updatedAt) {
                next[candidate.id] = candidate.copy(revision = revisions.newId())
                updated++
            }
        }
        store.value = next
        return MergeResult(added, updated)
    }

    fun snapshot(): List<Reminder> = store.value.values.toList()
}

class FakeScheduler(
    private val capabilities: AlertCapabilities = AlertCapabilities(PlatformKind.ANDROID),
) : ReminderScheduler {
    var failure: Exception? = null
    var reconcileCount = 0
        private set

    override suspend fun reconcile(): ReconciliationResult {
        reconcileCount++
        failure?.let { throw it }
        return ReconciliationResult.empty(capabilities)
    }
}

class MutableClock(var instant: Instant) : ReminderClock {
    override fun now(): Instant = instant
}

class MutableZone(var zone: TimeZone) : TimeZoneProvider {
    override fun currentTimeZone(): TimeZone = zone
}

class CountingIds(private val prefix: String = "id") : IdGenerator {
    private var counter = 0
    override fun newId(): String = "$prefix-${counter++}"
}

fun rejection(result: MutationResult): RejectReason? =
    (result as? MutationResult.Rejected)?.reason
