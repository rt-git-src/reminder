package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduleOutcome
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.domain.schedule.ScheduleMechanism
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import com.github.rtgitsrc.reminder.domain.schedule.capabilityDowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.capabilityLevel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

private const val NOTIFICATION_WINDOW = 64

class IosReminderScheduler(
    private val repository: ReminderRepository,
    private val clock: ReminderClock,
    private val permissions: IosPermissionChecker,
    private val bridge: IosUrgentAlarmBridge?,
) : ReminderScheduler {

    private val mutex = Mutex()
    private val knownAlarmKitIds = mutableSetOf<String>()

    override suspend fun reconcile(): ReconciliationResult = mutex.withLock {
        permissions.refresh()
        IosNotifications.ensureCategories()
        val capabilities = permissions.capabilities()
        val now = clock.now()
        val reminders = repository.getAll()
        val upcoming = reminders
            .filter { !it.finished && it.effectiveTime > now }
            .sortedBy { it.effectiveTime }

        val outcomes = mutableListOf<ReminderScheduleOutcome>()
        val notificationIds = mutableSetOf<String>()
        val alarmKitIds = mutableSetOf<String>()
        var windowUsed = 0

        for (reminder in upcoming) {
            val requested = reminder.level
            var outcome: SchedulingResult? = null

            if (requested == Level.URGENT && capabilities.alarmKitAvailable && capabilities.alarmKitAuthorized) {
                val scheduled = scheduleAlarmKit(reminder)
                if (scheduled) {
                    alarmKitIds += reminder.id
                    IosNotifications.removePending(setOf(reminder.id))
                    outcome = SchedulingResult.Scheduled(Level.URGENT, ScheduleMechanism.ALARM_KIT)
                }
            }

            if (outcome == null) {
                if (!capabilities.notificationsAllowed) {
                    outcome = SchedulingResult.Unscheduled(DowngradeReason.NOTIFICATIONS_DISABLED)
                } else if (windowUsed >= NOTIFICATION_WINDOW) {
                    outcome = SchedulingResult.Unscheduled(DowngradeReason.NOTIFICATION_WINDOW_EXHAUSTED)
                } else {
                    val level = if (requested == Level.URGENT) {
                        if (capabilities.timeSensitiveAllowed) Level.IMPORTANT else Level.NORMAL
                    } else capabilityLevel(requested, capabilities)
                    bridge?.cancel(reminder.id)
                    if (IosNotifications.schedule(reminder, level)) {
                        notificationIds += reminder.id
                        windowUsed++
                        val alarmKitFailure = requested == Level.URGENT &&
                            capabilities.alarmKitAvailable && capabilities.alarmKitAuthorized
                        val reason = if (alarmKitFailure) {
                            DowngradeReason.SCHEDULING_FAILED
                        } else {
                            capabilityDowngradeReason(requested, capabilities)
                        }
                        outcome = if (reason != null) {
                            SchedulingResult.Fallback(level, ScheduleMechanism.NOTIFICATION, reason)
                        } else {
                            SchedulingResult.Scheduled(level, ScheduleMechanism.NOTIFICATION)
                        }
                    } else {
                        outcome = SchedulingResult.Unscheduled(DowngradeReason.SCHEDULING_FAILED)
                    }
                }
            }
            outcomes += ReminderScheduleOutcome(reminder.id, reminder.revision, outcome!!)
        }

        // Drop notification requests that are no longer scheduled.
        val reminderIds = reminders.map { it.id }.toSet()
        val pending = IosNotifications.pendingIdentifiers()
        IosNotifications.removePending(pending - notificationIds)

        // Delivered notifications for edited/finished/deleted records are invalid.
        val delivered = IosNotifications.deliveredRevisions()
        val byId = reminders.associateBy { it.id }
        val stale = delivered.mapNotNull { (id, revision) ->
            val current = byId[id]
            when {
                current == null -> id
                current.finished -> id
                revision != null && revision != current.revision -> id
                else -> null
            }
        }.toSet()
        IosNotifications.removeDelivered(stale)

        // Switching mechanisms or deleting must cancel AlarmKit registrations.
        val cancelKit = (knownAlarmKitIds + reminderIds + bridge?.scheduledIds().orEmpty()) - alarmKitIds
        cancelKit.forEach { bridge?.cancel(it) }
        knownAlarmKitIds.clear()
        knownAlarmKitIds.addAll(alarmKitIds)

        ReconciliationResult(capabilities, outcomes)
    }

    private suspend fun scheduleAlarmKit(reminder: Reminder): Boolean {
        val activeBridge = bridge ?: return false
        return suspendCancellableCoroutine { continuation ->
            activeBridge.schedule(
                id = reminder.id,
                revision = reminder.revision,
                epochMillis = reminder.effectiveTime.toEpochMilliseconds(),
                title = reminder.title.ifBlank { "(No title)" },
                isRepeating = reminder.repeat != null,
                callback = object : IosAlarmCompletion {
                    override fun complete(success: Boolean) {
                        if (continuation.isActive) continuation.resume(success)
                    }
                },
            )
        }
    }
}
