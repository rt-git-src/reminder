package com.github.rtgitsrc.reminder.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.list.ReminderGroup
import com.github.rtgitsrc.reminder.domain.list.groupReminders
import com.github.rtgitsrc.reminder.domain.list.nextListBoundary
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.RejectReason
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

data class ListUiState(
    val groups: List<ReminderGroup> = emptyList(),
    val allEmpty: Boolean = true,
    val pendingCount: Int = 0,
    val today: LocalDate? = null,
    val warnings: Map<String, SchedulingResult> = emptyMap(),
    val notificationsOff: Boolean = false,
    val notificationWindowExhausted: Boolean = false,
    val capabilities: AlertCapabilities? = null,
    val timeZone: TimeZone = TimeZone.UTC,
    val now: Instant = Instant.fromEpochMilliseconds(0),
    val schedulingFailed: Boolean = false,
    val mutationError: ListMutationError? = null,
)

enum class ListMutationError { STALE, MISSING, SERIES_ENDED, REJECTED, FAILED }

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ListViewModel(
    repository: ReminderRepository,
    private val actions: ReminderActions,
    private val clock: ReminderClock,
    private val timeZones: TimeZoneProvider,
    refreshBus: RefreshBus,
    worker: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val refresh = MutableStateFlow(0L)
    private val mutationError = MutableStateFlow<ListMutationError?>(null)
    private var retryingScheduling = false

    private val grouped = combine(
        repository.observeAll(), refresh, refreshBus.events.onStart { emit(Unit) },
    ) { reminders, _, _ -> reminders }.flatMapLatest { reminders ->
        flow {
            while (true) {
                val base = build(reminders, null)
                emit(reminders to base)
                val boundary = nextListBoundary(reminders, base.now, base.timeZone)
                delay((boundary - clock.now()).inWholeMilliseconds.coerceAtLeast(1L).milliseconds)
            }
        }
    }.flowOn(worker)

    val state: StateFlow<ListUiState> = combine(
        grouped, actions.reconciliation, actions.schedulingFailed, mutationError,
    ) { [reminders, base], reconciliation, failed, error ->
        build(reminders, reconciliation, base).copy(schedulingFailed = failed, mutationError = error)
    }.flowOn(worker).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = build(emptyList(), null),
    )

    /** App resume: recompute the visible state. Capabilities are handled by the platform. */
    fun onForeground() {
        refresh.value++
    }

    fun setChecked(reminder: Reminder, checked: Boolean) {
        mutate {
            actions.setChecked(reminder.id, reminder.revision, checked)
        }
    }

    fun repeatNow(reminder: Reminder) {
        mutate {
            actions.repeatNow(reminder.id, reminder.revision)
        }
    }

    fun delete(reminder: Reminder) {
        mutate {
            actions.delete(reminder.id, reminder.revision)
        }
    }

    fun deleteAllFinished() {
        viewModelScope.launch {
            try {
                actions.deleteFinished()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutationError.value = ListMutationError.FAILED
            }
        }
    }

    fun dismissError() {
        mutationError.value = null
    }

    fun retryScheduling() {
        if (retryingScheduling) return
        retryingScheduling = true
        viewModelScope.launch {
            try {
                actions.reconcileNow()
            } finally {
                retryingScheduling = false
            }
        }
    }

    private fun mutate(block: suspend () -> MutationResult) {
        viewModelScope.launch {
            try {
                mutationError.value = when (val result = block()) {
                    is MutationResult.Applied -> null
                    MutationResult.Stale -> ListMutationError.STALE
                    MutationResult.Missing -> ListMutationError.MISSING
                    is MutationResult.Rejected -> if (result.reason == RejectReason.SERIES_ENDED) {
                        ListMutationError.SERIES_ENDED
                    } else ListMutationError.REJECTED
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutationError.value = ListMutationError.FAILED
            }
        }
    }

    fun refreshNow() {
        refresh.value++
    }

    private fun build(
        reminders: List<Reminder>,
        reconciliation: com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult?,
        base: ListUiState? = null,
    ): ListUiState {
        val now = base?.now ?: clock.now()
        val zone = base?.timeZone ?: timeZones.currentTimeZone()
        val groups = base?.groups ?: groupReminders(reminders, now, zone)
        val pending = groups.firstOrNull { it.label is com.github.rtgitsrc.reminder.domain.list.GroupLabel.Pending }
        val capabilities = reconciliation?.capabilities
        val revisions = reminders.associate { it.id to it.revision }
        val outcomes = reconciliation?.outcomes.orEmpty().filter { revisions[it.reminderId] == it.revision }
        val warnings = buildMap {
            for (@Suppress("UnusedVariable") (reminderId, revision, result) in outcomes) {
                if (result.isWarning) put(reminderId, result)
            }
            if (capabilities != null) {
                for (@Suppress("UnusedVariable") (id, title, notes, scheduledAt, timeZone, snoozedUntil, level) in reminders.filterNot { it.finished }) {
                    val reason = com.github.rtgitsrc.reminder.domain.schedule.capabilityDowngradeReason(
                        level, capabilities,
                    )
                    if (reason != null && id !in this) {
                        put(
                            id, SchedulingResult.Fallback(
                                com.github.rtgitsrc.reminder.domain.schedule.capabilityLevel(level, capabilities),
                                com.github.rtgitsrc.reminder.domain.schedule.ScheduleMechanism.NONE,
                                reason,
                            )
                        )
                    }
                }
            }
        }
        val windowExhausted = outcomes.any {
            (it.result as? SchedulingResult.Unscheduled)?.reason == DowngradeReason.NOTIFICATION_WINDOW_EXHAUSTED
        }
        val notificationsOff = capabilities?.notificationsAllowed == false
        return ListUiState(
            groups = groups,
            allEmpty = reminders.isEmpty(),
            pendingCount = pending?.reminders?.size ?: 0,
            today = now.toLocalDateTime(zone).date,
            warnings = warnings,
            notificationsOff = notificationsOff,
            notificationWindowExhausted = windowExhausted,
            capabilities = capabilities,
            timeZone = zone,
            now = now,
        )
    }
}
