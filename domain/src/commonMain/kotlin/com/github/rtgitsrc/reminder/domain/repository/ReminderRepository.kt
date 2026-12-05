package com.github.rtgitsrc.reminder.domain.repository

import com.github.rtgitsrc.reminder.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

data class MergeResult(val added: Int, val updated: Int)

sealed interface MutationResult {
    data class Applied(val reminder: Reminder?) : MutationResult
    data object Stale : MutationResult
    data object Missing : MutationResult
    data class Rejected(val reason: RejectReason) : MutationResult
}

enum class RejectReason {
    NOT_A_ONE_OFF,
    NOT_REPEATING,
    INVALID_UNTIL,
    TITLE_REQUIRED,
    SERIES_ENDED,
    NOTHING_TO_DO,
}

/** Result of a conditional write body: replace, delete or reject. */
sealed interface ReminderMutation {
    data class Replace(val reminder: Reminder) : ReminderMutation
    data object Delete : ReminderMutation
    data class Reject(val reason: RejectReason) : ReminderMutation
}

interface ReminderRepository {
    fun observeAll(): Flow<List<Reminder>>

    suspend fun get(id: String): Reminder?

    suspend fun getAll(): List<Reminder>

    /** Generates a fresh revision and returns the state actually persisted. */
    suspend fun insert(reminder: Reminder): Reminder

    /**
     * Atomically checks [expectedRevision] on the stored record and applies
     * [transform]. The transform must be pure domain logic; no platform
     * scheduling happens inside the transaction.
     */
    suspend fun mutate(
        id: String,
        expectedRevision: String,
        transform: (Reminder) -> ReminderMutation,
    ): MutationResult

    suspend fun deleteFinished(): Int

    /** Compares [imported] records with the stored ones inside one transaction. */
    suspend fun merge(imported: List<Reminder>): MergeResult
}
