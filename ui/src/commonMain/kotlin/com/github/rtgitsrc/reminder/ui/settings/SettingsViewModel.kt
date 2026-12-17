package com.github.rtgitsrc.reminder.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.backup.BackupCodec
import com.github.rtgitsrc.reminder.domain.backup.BackupDecodeResult
import com.github.rtgitsrc.reminder.domain.backup.BackupFileStore
import com.github.rtgitsrc.reminder.domain.backup.BackupLimitExceeded
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour
import com.github.rtgitsrc.reminder.ui.platform.AppInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

sealed interface SettingsEvent {
    data class Restored(val added: Int, val updated: Int, val schedulingFailed: Boolean = false) : SettingsEvent
    data object BackupFailed : SettingsEvent
    data object RestoreFailed : SettingsEvent
    data object LimitExceeded : SettingsEvent
}

data class SettingsUiState(
    val defaultLevel: Level = Level.NORMAL,
    val themeColour: ThemeColour = ThemeColour.LAVENDER,
    val version: String = "",
    val busy: Boolean = false,
    val event: SettingsEvent? = null,
)

class SettingsViewModel(
    private val repository: ReminderRepository,
    private val actions: ReminderActions,
    private val codec: BackupCodec,
    private val fileStore: BackupFileStore,
    private val settings: SettingsStore,
    private val clock: ReminderClock,
    private val timeZones: TimeZoneProvider,
    appInfo: AppInfo,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState(version = appInfo.version))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            settings.defaultLevel.collect { level ->
                _state.value = _state.value.copy(defaultLevel = level)
            }
        }
        viewModelScope.launch {
            settings.themeColour.collect { colour ->
                _state.value = _state.value.copy(themeColour = colour)
            }
        }
    }

    fun setDefaultLevel(level: Level) {
        viewModelScope.launch { settings.setDefaultLevel(level) }
    }

    fun setThemeColour(colour: ThemeColour) {
        viewModelScope.launch { settings.setThemeColour(colour) }
    }

    fun suggestedBackupFileName(): String {
        val now = clock.now().toLocalDateTime(timeZones.currentTimeZone())
        fun pad(value: Int) = value.toString().padStart(2, '0')
        return "reminder-backup-${now.year}-${pad(now.month.number)}-${pad(now.day)}-${pad(now.hour)}-${pad(now.minute)}-${pad(now.second)}.yaml"
    }

    fun backup(handle: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            try {
                val reminders = repository.getAll()
                val text = withContext(worker) { codec.encode(reminders) }
                fileStore.write(handle, text)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: BackupLimitExceeded) {
                _state.value = _state.value.copy(event = SettingsEvent.LimitExceeded)
            } catch (_: Exception) {
                _state.value = _state.value.copy(event = SettingsEvent.BackupFailed)
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun restore(handle: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        viewModelScope.launch {
            try {
                val text = fileStore.read(handle)
                when (val decoded = withContext(worker) { codec.decode(text) }) {
                    is BackupDecodeResult.Invalid -> {
                        _state.value = _state.value.copy(
                            event = when {
                                decoded.limitExceeded -> SettingsEvent.LimitExceeded
                                else -> SettingsEvent.RestoreFailed
                            }
                        )
                    }

                    is BackupDecodeResult.Success -> {
                        val result = actions.restore(decoded.reminders)
                        _state.value = _state.value.copy(
                            event = SettingsEvent.Restored(result.added, result.updated, actions.schedulingFailed.value),
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: BackupLimitExceeded) {
                _state.value = _state.value.copy(event = SettingsEvent.LimitExceeded)
            } catch (_: Exception) {
                _state.value = _state.value.copy(event = SettingsEvent.RestoreFailed)
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }

    fun consumeEvent() {
        _state.value = _state.value.copy(event = null)
    }
}
