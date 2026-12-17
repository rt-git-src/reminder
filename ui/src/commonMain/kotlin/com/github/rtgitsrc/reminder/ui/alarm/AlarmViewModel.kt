package com.github.rtgitsrc.reminder.ui.alarm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AlarmUiState(
    val reminder: Reminder? = null,
    val zone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.UTC,
    val error: Boolean = false,
    val accepted: Boolean = false,
    val busy: Boolean = false,
)

class AlarmViewModel(
    private val reminderId: String,
    private val expectedRevision: String,
    private val repository: ReminderRepository,
    private val actions: ReminderActions,
    clock: ReminderClock,
    timeZones: TimeZoneProvider,
) : ViewModel() {

    private val _state = MutableStateFlow(AlarmUiState(zone = timeZones.currentTimeZone()))
    val state: StateFlow<AlarmUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val reminder = repository.get(reminderId)
                _state.value = _state.value.copy(reminder = reminder)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(error = true)
            }
        }
    }

    fun done(onAccepted: () -> Unit) = apply({ actions.done(reminderId, expectedRevision) }, onAccepted)

    fun inOneHour(onAccepted: () -> Unit) = apply({ actions.snoozeHour(reminderId, expectedRevision) }, onAccepted)

    fun tomorrow(onAccepted: () -> Unit) = apply({ actions.snoozeTomorrow(reminderId, expectedRevision) }, onAccepted)

    fun repeat(onAccepted: () -> Unit) = apply({ actions.repeatNow(reminderId, expectedRevision) }, onAccepted)

    private fun apply(
        action: suspend () -> MutationResult,
        onAccepted: () -> Unit,
    ) {
        if (_state.value.busy || _state.value.accepted) return
        _state.value = _state.value.copy(busy = true, error = false)
        viewModelScope.launch {
            try {
                when (action()) {
                    is MutationResult.Applied -> {
                        _state.value = _state.value.copy(accepted = true)
                        onAccepted()
                    }

                    else -> _state.value = _state.value.copy(error = true)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(error = true)
            } finally {
                _state.value = _state.value.copy(busy = false)
            }
        }
    }
}
