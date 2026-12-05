package com.github.rtgitsrc.reminder.data.settings

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.github.rtgitsrc.reminder.data.db.ReminderDatabase
import com.github.rtgitsrc.reminder.data.db.SettingsEntity
import com.github.rtgitsrc.reminder.data.db.parseLevel
import com.github.rtgitsrc.reminder.data.db.toStorage
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

class RoomSettingsStore(
    private val database: ReminderDatabase,
) : SettingsStore {

    private val dao = database.settingsDao()

    private val cachedLevel = MutableStateFlow<Level?>(null)

    override val defaultLevel: Flow<Level> = dao.observe()
        .map { it?.let { entity -> parseLevel(entity.defaultLevel) } ?: Level.NORMAL }
        .onEach { cachedLevel.value = it }

    override val themeColour: Flow<ThemeColour> = dao.observe()
        .map { ThemeColour.fromStorageId(it?.themeColourId) }

    override suspend fun setDefaultLevel(level: Level) {
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                val current = dao.get() ?: SettingsEntity()
                dao.upsert(current.copy(defaultLevel = level.toStorage()))
            }
        }
        cachedLevel.value = level
    }

    override suspend fun setThemeColour(colour: ThemeColour) {
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                val current = dao.get() ?: SettingsEntity()
                dao.upsert(current.copy(themeColourId = colour.storageId))
            }
        }
    }

    /** Non-suspending snapshot used by the lenient backup decoder. */
    fun currentOrDefault(): Level = cachedLevel.value ?: Level.NORMAL
}
