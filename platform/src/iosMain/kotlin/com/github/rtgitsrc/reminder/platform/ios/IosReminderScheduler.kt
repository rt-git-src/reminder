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

internal class IosReminderScheduler(
    private val repository: ReminderRepository,
    private val clock: ReminderClock,
    private val permissions: IosPermissionChecker,
    private val bridgeHolder: IosUrgentBridgeHolder,
) : ReminderScheduler {

    private val mutex = Mutex()

    /** Revisions for AlarmKit registrations, seeded from bridge-persisted state. */
    private val knownAlarmKitRevisions = mutableMapOf<String, String>()

    override suspend fun reconcile(): ReconciliationResult = mutex.withLock {
        permissions.refresh()
        IosNotifications.ensureCategories()
        val capabilities = permissions.capabilities()
        val activeBridge = bridgeHolder.bridge
        val now = clock.now()
        val reminders = repository.getAll()
        val byId = reminders.associateBy { it.id }
        val upcoming = reminders
            .filter { !it.finished && it.effectiveTime > now }
            .sortedBy { it.effectiveTime }

        val scheduledBefore = activeBridge?.scheduledIds().orEmpty().toSet()
        val alertingBefore = activeBridge?.alertingIds().orEmpty().toSet()
        val storedRevisions = activeBridge?.scheduledRevisions().orEmpty()
        // Only revisions the bridge persisted for surviving system registrations
        // are trustworthy across process restarts; drop stale in-memory entries.
        knownAlarmKitRevisions.clear()
        knownAlarmKitRevisions.putAll(storedRevisions)
        val outcomes = mutableListOf<ReminderScheduleOutcome>()
        val notificationIds = mutableSetOf<String>()
        val alarmKitRevisions = mutableMapOf<String, String>()
        var windowUsed = 0

        for (reminder in upcoming) {
            val requested = reminder.level
            var outcome: SchedulingResult? = null

            if (
                requested == Level.URGENT &&
                capabilities.alarmKitAvailable &&
                capabilities.alarmKitAuthorized &&
                activeBridge != null
            ) {
                // Reuse our own registration while the record is unchanged; otherwise
                // (re)schedule and let the bridge replace any stale AlarmKit alarm.
                // An alarm that is currently alerting must never be rescheduled just
                // because reconciliation ran again while it is ringing.
                val knownRevision = knownAlarmKitRevisions[reminder.id]
                val adopted = when {
                    // Only adopt a registration whose persisted revision matches
                    // the current record. Unknown registrations are replaced; a
                    // still-Pending legacy alerting alarm is preserved separately
                    // below without claiming its revision is current.
                    reminder.id in alertingBefore || reminder.id in scheduledBefore ->
                        knownRevision == reminder.revision

                    else -> false
                }
                if (adopted || scheduleAlarmKit(activeBridge, reminder)) {
                    alarmKitRevisions[reminder.id] = reminder.revision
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
                    } else {
                        capabilityLevel(requested, capabilities)
                    }
                    // A previous AlarmKit registration must not coexist with a notification.
                    activeBridge?.cancel(reminder.id)
                    if (IosNotifications.schedule(reminder, level)) {
                        notificationIds += reminder.id
                        windowUsed++
                        val alarmKitFailed = requested == Level.URGENT &&
                                capabilities.alarmKitAvailable &&
                                capabilities.alarmKitAuthorized
                        val reason = if (alarmKitFailed) {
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
            outcomes += ReminderScheduleOutcome(reminder.id, reminder.revision, outcome)
        }

        // Pending requests for anything other than this pass's notification-backed reminders
        // are obsolete. Pending reminders never retain a future alert.
        val pending = IosNotifications.pendingIdentifiers()
        IosNotifications.removePending(pending - notificationIds)

        // Currently displayed notifications are preserved while still valid. Edited,
        // finished or deleted records invalidate theirs.
        val delivered = IosNotifications.deliveredRevisions()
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

        // Switching mechanisms, editing, finishing or deleting invalidates AlarmKit
        // registrations. A still-valid, trust-preserving Pending reminder keeps only
        // a currently alerting registration; delayed future alarms are cancelled.
        val scheduledNow = activeBridge?.scheduledIds().orEmpty().toSet()
        val alertingNow = activeBridge?.alertingIds().orEmpty().toSet()
        val existingAlarmKitIds = knownAlarmKitRevisions.keys + scheduledNow + alertingNow
        val preservedPendingIds = reminders.asSequence()
            .filter { !it.finished && it.effectiveTime <= now }
            .map { it.id }
            .filter { id ->
                val current = byId.getValue(id)
                id in alertingNow &&
                        current.level == Level.URGENT &&
                        (knownAlarmKitRevisions[id] == null ||
                                knownAlarmKitRevisions[id] == current.revision)
            }
            .toSet()
        val cancelAlarmKitIds = existingAlarmKitIds - alarmKitRevisions.keys - preservedPendingIds
        cancelAlarmKitIds.forEach { activeBridge?.cancel(it) }

        val nextKnown = mutableMapOf<String, String>()
        for (id in preservedPendingIds) {
            // Preserve an unknown ringing registration without claiming it matches
            // the current revision; the next reconcile keeps treating it as unknown.
            val known = knownAlarmKitRevisions[id] ?: continue
            nextKnown[id] = known
        }
        nextKnown.putAll(alarmKitRevisions)
        knownAlarmKitRevisions.clear()
        knownAlarmKitRevisions.putAll(nextKnown)

        ReconciliationResult(capabilities, outcomes)
    }

    private suspend fun scheduleAlarmKit(
        bridge: IosUrgentAlarmBridge,
        reminder: Reminder,
    ): Boolean = suspendCancellableCoroutine { continuation ->
        bridge.schedule(
            id = reminder.id,
            revision = reminder.revision,
            epochMillis = reminder.effectiveTime.toEpochMilliseconds(),
            title = reminder.title.ifBlank { IosStrings.get("notification_no_title") },
            isRepeating = reminder.repeat != null,
            callback = object : IosAlarmCompletion {
                override fun complete(success: Boolean, error: String?) {
                    if (continuation.isActive) continuation.resume(success)
                }
            },
        )
    }
}
