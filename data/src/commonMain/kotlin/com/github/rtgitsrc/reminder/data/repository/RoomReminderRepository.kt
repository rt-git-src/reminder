package com.github.rtgitsrc.reminder.data.repository

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.github.rtgitsrc.reminder.data.db.ReminderDatabase
import com.github.rtgitsrc.reminder.data.db.ReminderEntity
import com.github.rtgitsrc.reminder.data.db.toDomain
import com.github.rtgitsrc.reminder.data.db.toEntity
import com.github.rtgitsrc.reminder.domain.model.IdGenerator
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.normalized
import com.github.rtgitsrc.reminder.domain.repository.MergeResult
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.ReminderMutation
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

class RoomReminderRepository(
    private val database: ReminderDatabase,
    private val ids: IdGenerator,
) : ReminderRepository {

    private val dao = database.reminderDao()

    override fun observeAll(): Flow<List<Reminder>> =
        dao.observeAll().map { entities -> entities.map(ReminderEntity::toDomain) }

    override suspend fun get(id: String): Reminder? = dao.get(id)?.toDomain()

    override suspend fun getAll(): List<Reminder> = dao.getAll().map(ReminderEntity::toDomain)

    override suspend fun insert(reminder: Reminder): Reminder {
        val persisted = freshRevision(reminder)
        dao.insert(persisted.toEntity())
        return persisted
    }

    override suspend fun mutate(
        id: String,
        expectedRevision: String,
        transform: (Reminder) -> ReminderMutation,
    ): MutationResult = database.useWriterConnection { transactor ->
        transactor.immediateTransaction {
            val entity: ReminderEntity = dao.get(id)
                ?: return@immediateTransaction MutationResult.Missing
            if (entity.revision != expectedRevision) {
                return@immediateTransaction MutationResult.Stale
            }
            when (val mutation = transform(entity.toDomain())) {
                is ReminderMutation.Replace -> {
                    val updated = freshRevision(mutation.reminder)
                    dao.update(updated.toEntity())
                    MutationResult.Applied(updated)
                }

                ReminderMutation.Delete -> {
                    dao.delete(id)
                    MutationResult.Applied(null)
                }

                is ReminderMutation.Reject -> MutationResult.Rejected(mutation.reason)
            }
        }
    }

    override suspend fun deleteFinished(): Int = database.useWriterConnection { transactor ->
        transactor.immediateTransaction { dao.deleteFinished() }
    }

    override suspend fun merge(imported: List<Reminder>): MergeResult =
        database.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                var added = 0
                var updated = 0
                for (candidate in dedupe(imported)) {
                    val existing = dao.get(candidate.id)
                    when {
                        existing == null -> {
                            dao.insert(freshRevision(candidate).toEntity())
                            added++
                        }

                        candidate.updatedAt > existing.updatedAt() -> {
                            dao.update(freshRevision(candidate).toEntity())
                            updated++
                        }
                    }
                }
                MergeResult(added, updated)
            }
        }

    private fun freshRevision(reminder: Reminder): Reminder =
        reminder.normalized().copy(revision = ids.newId())

    private fun dedupe(imported: List<Reminder>): List<Reminder> {
        val byId = LinkedHashMap<String, Reminder>()
        for (candidate in imported) {
            val existing = byId[candidate.id]
            when {
                existing == null -> byId[candidate.id] = candidate
                candidate.updatedAt > existing.updatedAt -> byId[candidate.id] = candidate
            }
        }
        return byId.values.toList()
    }
}

private fun ReminderEntity.updatedAt(): Instant = Instant.fromEpochMilliseconds(updatedAtMillis)
