package com.github.rtgitsrc.reminder.platform.android

import android.content.Context
import android.net.Uri
import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.backup.BackupLimits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class AndroidBackupFileStore(
    private val context: Context,
) : BackupFileStore {

    override suspend fun write(handle: String, text: String) = withContext(Dispatchers.IO) {
        BackupLimits.checkBytes(text.toByteArray(Charsets.UTF_8).size)
        val uri = Uri.parse(handle)
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: error("Could not open output stream")
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
    }

    override suspend fun read(handle: String): String = withContext(Dispatchers.IO) {
        val uri = Uri.parse(handle)
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Could not open input stream")
        stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer, 0, minOf(buffer.size, BackupLimits.MAX_BYTES - output.size() + 1))
                if (count < 0) break
                BackupLimits.checkBytes(output.size() + count)
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        }
    }
}
