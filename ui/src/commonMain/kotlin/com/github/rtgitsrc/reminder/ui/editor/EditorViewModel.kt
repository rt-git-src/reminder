package com.github.rtgitsrc.reminder.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.reminder.domain.actions.NewReminder
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.actions.ReminderEdit
import com.github.rtgitsrc.reminder.domain.actions.firstOccurrence
import com.github.rtgitsrc.reminder.domain.actions.untilCoversFirstOccurrence
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.RepeatRule
import com.github.rtgitsrc.reminder.domain.model.RepeatUnit
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.RejectReason
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import com.github.rtgitsrc.reminder.domain.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val title: String = "",
    val notes: String = "",
    val date: LocalDate = LocalDate(1970, 1, 1),
    val time: LocalTime = LocalTime(0, 0),
    val level: Level = Level.NORMAL,
    val repeat: RepeatRule? = null,
    val initialDate: LocalDate = LocalDate(1970, 1, 1),
    val initialTime: LocalTime = LocalTime(0, 0),
    val initialRepeat: RepeatRule? = null,
    val showRepeatPicker: Boolean = false,
    val draftUnit: RepeatUnit? = null,
    val draftInterval: Int = 1,
    val draftWeekdays: Set<DayOfWeek> = emptySet(),
    val draftUntil: LocalDate? = null,
    val titleError: Boolean = false,
    val untilError: Boolean = false,
    val firstDate: LocalDate = LocalDate(1970, 1, 1),
    val weekdayAdjusted: Boolean = false,
    val pastTime: Boolean = false,
    val capabilities: AlertCapabilities? = null,
    val warning: SchedulingResult? = null,
    val seriesEndedMessage: Boolean = false,
    val saveFailed: Boolean = false,
    val stale: Boolean = false,
    val missing: Boolean = false,
    val saving: Boolean = false,
    val revision: String? = null,
    val deleted: Boolean = false,
    val saved: Boolean = false,
) {
    val dateTimeChanged: Boolean
        get() = date != initialDate || time != initialTime

    val repeatTypeChanged: Boolean
        get() = repeat?.unit != initialRepeat?.unit

    val repeatSettingsChanged: Boolean
        get() {
            val current = repeat ?: return initialRepeat != null
            val initial = initialRepeat ?: return true
            return current.interval != initial.interval ||
                current.weekdays != initial.weekdays ||
                current.until != initial.until
        }
}

class EditorViewModel(
    private val reminderId: String,
    private val repository: ReminderRepository,
    actions: ReminderActions,
    private val clock: ReminderClock,
    private val timeZones: TimeZoneProvider,
    settings: SettingsStore,
) : ViewModel() {

    private val actions = actions

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private var reminder: Reminder? = null
    private var zone: TimeZone = timeZones.currentTimeZone()
    private var exactAlarmRequested = false
    private var urgentAlarmRequested = false

    val isNew: Boolean get() = reminder == null && reminderId.isBlank()

    init {
        viewModelScope.launch {
            val nowZone = timeZones.currentTimeZone()
            zone = nowZone
            if (reminderId.isNotBlank()) {
                val loaded = try {
                    repository.get(reminderId)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    _state.value = _state.value.copy(loading = false, isNew = false, saveFailed = true)
                    return@launch
                }
                if (loaded == null) {
                    _state.value = _state.value.copy(loading = false, isNew = false, missing = true)
                    return@launch
                }
                reminder = loaded
                val local = loaded.scheduledAt.toLocalDateTime(nowZone)
                _state.value = EditorUiState(
                    loading = false,
                    isNew = false,
                    title = loaded.title,
                    notes = loaded.notes,
                    date = local.date,
                    time = LocalTime(local.time.hour, local.time.minute),
                    level = loaded.level,
                    repeat = loaded.repeat,
                    initialDate = local.date,
                    initialTime = LocalTime(local.time.hour, local.time.minute),
                    initialRepeat = loaded.repeat,
                    revision = loaded.revision,
                )
            } else {
                val level = settings.defaultLevel.first()
                val now = clock.now().toLocalDateTime(nowZone)
                val nextHour = now.hour + 1
                val date = if (nextHour >= 24) now.date.plus(DatePeriod(days = 1)) else now.date
                val time = LocalTime(nextHour % 24, 0)
                _state.value = EditorUiState(
                    loading = false,
                    isNew = true,
                    level = level,
                    date = date,
                    time = time,
                    initialDate = date,
                    initialTime = time,
                )
            }
            recompute()
            launch {
                actions.reconciliation.collect { reconciliation ->
                    val current = _state.value
                    _state.value = current.copy(
                        capabilities = reconciliation?.capabilities,
                        warning = reconciliation?.outcomeFor(reminderId)
                            ?.takeIf { it.revision == current.revision }?.result,
                    )
                }
            }
        }
    }

    fun setTitle(value: String) {
        _state.value = _state.value.copy(title = value, titleError = false)
    }

    fun setNotes(value: String) {
        _state.value = _state.value.copy(notes = value)
    }

    fun setDate(value: LocalDate) {
        _state.value = _state.value.copy(date = value)
        recompute()
    }

    fun setTime(value: LocalTime) {
        _state.value = _state.value.copy(time = value)
        recompute()
    }

    fun setLevel(value: Level) {
        _state.value = _state.value.copy(level = value)
        recompute()
    }

    /** Returns true when the caller should ask for exact-alarm permission. */
    fun levelNeedsExactPermission(value: Level): Boolean {
        if (value == Level.NORMAL) return false
        if (value == Level.URGENT) {
            if (urgentAlarmRequested) return false
            urgentAlarmRequested = true
            return true
        }
        if (exactAlarmRequested) return false
        exactAlarmRequested = true
        return true
    }

    private fun recompute() {
        val current = _state.value
        val stored = reminder
        val preservesSchedule = stored != null && !current.dateTimeChanged && !current.repeatTypeChanged
        val scheduleZone = if (preservesSchedule) stored!!.timeZone else timeZones.currentTimeZone()
        val storedLocal = stored?.scheduledAt?.toLocalDateTime(scheduleZone)
        val date = if (preservesSchedule) storedLocal!!.date else current.date
        val time = if (preservesSchedule) stored?.repeat?.localTime ?: storedLocal!!.time else current.time
        val first = firstOccurrence(date, time, current.repeat, scheduleZone)
        val untilError = !untilCoversFirstOccurrence(current.repeat, first.date)
        val past = first.instant <= clock.now()
        _state.value = current.copy(
            firstDate = first.date,
            weekdayAdjusted = first.weekdayAdjusted,
            untilError = untilError,
            pastTime = past,
        )
    }

    fun openRepeatPicker() {
        val current = _state.value
        val rule = current.repeat
        _state.value = current.copy(
            showRepeatPicker = true,
            draftUnit = rule?.unit,
            draftInterval = rule?.interval ?: 1,
            draftWeekdays = rule?.weekdays?.ifEmpty { setOf(current.date.dayOfWeek) }
                ?: setOf(current.date.dayOfWeek),
            draftUntil = rule?.until,
        )
    }

    fun cancelRepeatPicker() {
        _state.value = _state.value.copy(showRepeatPicker = false)
    }

    fun confirmRepeatPicker() {
        val current = _state.value
        val unit = current.draftUnit
        val rule = if (unit == null) {
            null
        } else {
            RepeatRule(
                unit = unit,
                interval = current.draftInterval.coerceIn(1, 999),
                localTime = current.time,
                weekdays = if (unit == RepeatUnit.WEEKS) current.draftWeekdays else emptySet(),
                dayOfMonth = null,
                monthDay = null,
                until = current.draftUntil,
            )
        }
        _state.value = current.copy(repeat = rule, showRepeatPicker = false)
        recompute()
    }

    fun setPickerUnit(unit: RepeatUnit?) {
        val current = _state.value
        val weekdays = if (unit == RepeatUnit.WEEKS && current.draftWeekdays.isEmpty()) {
            setOf(current.date.dayOfWeek)
        } else {
            current.draftWeekdays
        }
        _state.value = current.copy(draftUnit = unit, draftWeekdays = weekdays)
    }

    fun setPickerInterval(value: Int) {
        _state.value = _state.value.copy(draftInterval = value.coerceIn(1, 999))
    }

    fun togglePickerWeekday(day: DayOfWeek) {
        val current = _state.value
        val weekdays = if (day in current.draftWeekdays) {
            current.draftWeekdays - day
        } else {
            current.draftWeekdays + day
        }
        if (weekdays.isNotEmpty()) {
            _state.value = current.copy(draftWeekdays = weekdays)
        }
    }

    fun setPickerUntil(value: LocalDate?) {
        _state.value = _state.value.copy(draftUntil = value)
    }

    fun save(onSaved: () -> Unit) {
        val current = _state.value
        if (current.loading || current.saving || current.saved || current.stale || current.missing) return
        if (current.title.trim().isEmpty()) {
            _state.value = current.copy(titleError = true)
            return
        }
        if (current.untilError) return
        _state.value = current.copy(saving = true, saveFailed = false, seriesEndedMessage = false)
        viewModelScope.launch {
            try {
                val result = if (reminderId.isBlank()) {
                    actions.create(
                        NewReminder(
                            title = current.title,
                            notes = current.notes,
                            date = current.date,
                            time = current.time,
                            level = current.level,
                            repeat = current.repeat,
                        ),
                    )
                } else {
                    val revision = current.revision
                    if (revision == null) {
                        _state.value = _state.value.copy(saveFailed = true)
                        return@launch
                    }
                    actions.save(
                        reminderId,
                        revision,
                        ReminderEdit(
                            title = current.title,
                            notes = current.notes,
                            date = current.date,
                            time = current.time,
                            level = current.level,
                            repeat = current.repeat,
                            dateOrTimeChanged = current.dateTimeChanged,
                            repeatTypeChanged = current.repeatTypeChanged,
                            repeatSettingsChanged = current.repeatSettingsChanged,
                            dateChanged = current.date != current.initialDate,
                        ),
                    )
                }
                when (result) {
                    is MutationResult.Applied -> {
                        _state.value = _state.value.copy(saved = true)
                        reminder = result.reminder
                        onSaved()
                    }
                    else -> showFailure(result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(saveFailed = true)
            } finally {
                _state.value = _state.value.copy(saving = false)
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        if (_state.value.saving || _state.value.stale || _state.value.missing) return
        val revision = _state.value.revision ?: return
        _state.value = _state.value.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            try {
                when (val result = actions.delete(reminderId, revision)) {
                    is MutationResult.Applied -> {
                        _state.value = _state.value.copy(deleted = true)
                        onDeleted()
                    }
                    else -> showFailure(result)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(saveFailed = true)
            } finally {
                _state.value = _state.value.copy(saving = false)
            }
        }
    }

    private fun showFailure(result: MutationResult) {
        _state.value = when (result) {
            MutationResult.Stale -> _state.value.copy(stale = true)
            MutationResult.Missing -> _state.value.copy(missing = true)
            is MutationResult.Rejected -> when (result.reason) {
                RejectReason.TITLE_REQUIRED -> _state.value.copy(titleError = true)
                RejectReason.INVALID_UNTIL -> _state.value.copy(untilError = true)
                RejectReason.SERIES_ENDED -> _state.value.copy(seriesEndedMessage = true)
                else -> _state.value.copy(saveFailed = true)
            }
            is MutationResult.Applied -> _state.value
        }
    }

    /** Reload is explicit: a conflict never silently discards the user's draft. */
    fun reload() {
        if (_state.value.saving) return
        _state.value = _state.value.copy(saving = true)
        viewModelScope.launch {
            try {
                val loaded = repository.get(reminderId)
                if (loaded == null) {
                    _state.value = _state.value.copy(stale = false, missing = true)
                } else {
                    reminder = loaded
                    val local = loaded.scheduledAt.toLocalDateTime(timeZones.currentTimeZone())
                    val time = LocalTime(local.hour, local.minute)
                    _state.value = EditorUiState(
                        loading = false, isNew = false, title = loaded.title, notes = loaded.notes,
                        date = local.date, time = time, initialDate = local.date, initialTime = time,
                        level = loaded.level, repeat = loaded.repeat, initialRepeat = loaded.repeat,
                        revision = loaded.revision,
                    )
                    recompute()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.value = _state.value.copy(saveFailed = true)
            } finally {
                _state.value = _state.value.copy(saving = false)
            }
        }
    }
}
