package com.github.rtgitsrc.reminder.platform.android

import android.app.AlarmManager
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.ReminderClock
import com.github.rtgitsrc.reminder.domain.model.TimeZoneProvider
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.DowngradeReason
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.PlatformKind
import com.github.rtgitsrc.reminder.domain.schedule.ReconciliationResult
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduleOutcome
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.domain.schedule.ScheduleMechanism
import com.github.rtgitsrc.reminder.domain.schedule.SchedulingResult
import com.github.rtgitsrc.reminder.domain.schedule.capabilityLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

fun androidCapabilities(
    permissions: PermissionChecker,
): AlertCapabilities = AlertCapabilities(
    platform = PlatformKind.ANDROID,
    notificationsAllowed = permissions.canPostNotifications(),
    exactAlarmsAllowed = permissions.canScheduleExact(),
    fullScreenAllowed = permissions.canUseFullScreenAlarm(),
)

class AndroidReminderScheduler(
    private val context: android.content.Context,
    private val repository: ReminderRepository,
    private val clock: ReminderClock,
    private val timeZones: TimeZoneProvider,
    private val permissions: PermissionChecker,
    private val sessions: UrgentSessionManager,
    private val notifications: NotificationMetaStore,
    private val urgent: UrgentAlarmController,
) : ReminderScheduler {

    private val mutex = Mutex()

    suspend fun <T> serializeNotificationChange(block: suspend () -> T): T = mutex.withLock { block() }

    override suspend fun reconcile(): ReconciliationResult = withContext(Dispatchers.IO) {
        reconcileRegistrations()
    }

    private suspend fun reconcileRegistrations(): ReconciliationResult = mutex.withLock {
        val now = clock.now()
        val capabilities = androidCapabilities(permissions)
        val reminders = repository.getAll()
        val byId = reminders.associateBy { it.id }
        (AndroidAlarms.registeredIds(context) - byId.keys).forEach { AndroidAlarms.cancelFire(context, it) }
        val previousSession = sessions.active()
        if (previousSession != null) {
            val current = byId[previousSession.reminderId]
            if (current == null || current.finished || current.revision != previousSession.revision) {
                urgent.onActionAccepted(previousSession.reminderId, previousSession.revision)
            }
        }
        val activeSession = sessions.active()
        val outcomes = mutableListOf<ReminderScheduleOutcome>()

        for (reminder in reminders) {
            coroutineContext.ensureActive()
            AndroidAlarms.cancelFire(context, reminder.id)
            if (!reminder.finished && reminder.effectiveTime > now) {
                if (!capabilities.notificationsAllowed) {
                    outcomes += ReminderScheduleOutcome(
                        reminder.id,
                        reminder.revision,
                        SchedulingResult.Unscheduled(DowngradeReason.NOTIFICATIONS_DISABLED),
                    )
                    cancelIfStale(reminder, activeSession)
                    continue
                }
                val result = schedule(reminder, capabilities)
                outcomes += ReminderScheduleOutcome(reminder.id, reminder.revision, result)
                cancelIfStale(reminder, activeSession)
            } else {
                // Pending/finished: no alert is registered. Keep a still-valid
                // displayed notification or ringing session intact.
                cancelIfStale(reminder, activeSession)
            }
        }

        // Registrations for records that no longer exist.
        for (id in notifications.ids()) {
            if (id !in byId && activeSession?.reminderId != id) {
                AndroidNotifications.cancel(context, id)
            }
        }

        ReconciliationResult(capabilities, outcomes)
    }

    private fun cancelIfStale(
        reminder: Reminder,
        activeSession: ActiveSession?,
    ) {
        val posted = notifications.get(reminder.id) ?: return
        if (activeSession?.reminderId == reminder.id) return
        val staleRevision = posted.revision != reminder.revision
        val staleTime = posted.effectiveMillis != reminder.effectiveTime.toEpochMilliseconds()
        if (reminder.finished || staleRevision || staleTime) {
            AndroidNotifications.cancel(context, reminder.id)
        }
    }

    private fun schedule(
        reminder: Reminder,
        capabilities: AlertCapabilities,
    ): SchedulingResult {
        val manager = context.getSystemService(AlarmManager::class.java)
            ?: return SchedulingResult.Unscheduled(DowngradeReason.SCHEDULING_FAILED)
        val level = capabilityLevel(reminder.level, capabilities)
        val triggerAt = reminder.effectiveTime.toEpochMilliseconds()
        val pending = AndroidAlarms.firePendingIntent(context, reminder)
        return try {
            when (level) {
                com.github.rtgitsrc.reminder.domain.model.Level.NORMAL -> {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                    if (reminder.level != com.github.rtgitsrc.reminder.domain.model.Level.NORMAL) {
                        SchedulingResult.Fallback(
                            level,
                            ScheduleMechanism.INEXACT_ALARM,
                            DowngradeReason.EXACT_ALARM_NOT_ALLOWED,
                        )
                    } else {
                        SchedulingResult.Scheduled(level, ScheduleMechanism.INEXACT_ALARM)
                    }
                }

                com.github.rtgitsrc.reminder.domain.model.Level.IMPORTANT -> {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                    SchedulingResult.Scheduled(level, ScheduleMechanism.EXACT_ALARM)
                }

                com.github.rtgitsrc.reminder.domain.model.Level.URGENT -> {
                    manager.setAlarmClock(
                        AlarmManager.AlarmClockInfo(triggerAt, AndroidAlarms.showIntent(context)),
                        pending,
                    )
                    SchedulingResult.Scheduled(level, ScheduleMechanism.ALARM_CLOCK)
                }
            }
        } catch (security: SecurityException) {
            // Permission was revoked between the capability check and the call.
            try {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
                SchedulingResult.Fallback(
                    com.github.rtgitsrc.reminder.domain.model.Level.NORMAL,
                    ScheduleMechanism.INEXACT_ALARM,
                    DowngradeReason.EXACT_ALARM_NOT_ALLOWED,
                )
            } catch (failure: Exception) {
                SchedulingResult.Unscheduled(DowngradeReason.SCHEDULING_FAILED)
            }
        } catch (failure: Exception) {
            SchedulingResult.Unscheduled(DowngradeReason.SCHEDULING_FAILED)
        }
    }

}
