package com.github.rtgitsrc.reminder.domain.backup

import com.github.rtgitsrc.reminder.domain.model.Reminder

sealed interface BackupDecodeResult {
    data class Success(val reminders: List<Reminder>) : BackupDecodeResult

    /** The file is not valid YAML, or its root is not a supported shape. */
    data class Invalid(val detail: String? = null, val limitExceeded: Boolean = false) : BackupDecodeResult
}

class BackupLimitExceeded : IllegalArgumentException("Backup exceeds 10 MiB or 10,000 reminders")

object BackupLimits {
    const val MAX_BYTES = 10 * 1024 * 1024
    const val MAX_REMINDERS = 10_000

    fun checkBytes(size: Int) {
        if (size > MAX_BYTES) throw BackupLimitExceeded()
    }

    fun checkCount(size: Int) {
        if (size > MAX_REMINDERS) throw BackupLimitExceeded()
    }
}

interface BackupCodec {
    fun encode(reminders: List<Reminder>): String
    fun decode(text: String): BackupDecodeResult
}

/** Opaque file handle produced by the platform file picker. */
interface BackupFileStore {
    suspend fun write(handle: String, text: String)
    suspend fun read(handle: String): String
}
