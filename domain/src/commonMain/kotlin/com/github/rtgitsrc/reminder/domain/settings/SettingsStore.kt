package com.github.rtgitsrc.reminder.domain.settings

import com.github.rtgitsrc.reminder.domain.model.Level
import kotlinx.coroutines.flow.Flow

/** Stable identifiers for the curated theme colour presets (SPEC §11.3). */
enum class ThemeColour(val storageId: String) {
    LAVENDER("lavender"),
    SKY("sky"),
    MINT("mint"),
    PEACH("peach"),
    ROSE("rose"),
    SAND("sand"),
    ;

    companion object {
        fun fromStorageId(id: String?): ThemeColour =
            entries.firstOrNull { it.storageId == id } ?: LAVENDER
    }
}

interface SettingsStore {
    val defaultLevel: Flow<Level>
    val themeColour: Flow<ThemeColour>

    suspend fun setDefaultLevel(level: Level)
    suspend fun setThemeColour(colour: ThemeColour)
}
