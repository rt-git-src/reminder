package com.github.rtgitsrc.reminder.platform.android

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.ReminderScheduler
import com.github.rtgitsrc.reminder.domain.schedule.capabilityLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform

private fun backgroundScope() = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Leave headroom within the broadcast deadline, including error cleanup. */
private fun BroadcastReceiver.execute(block: suspend () -> Unit) {
    val pending = goAsync()
    val scope = backgroundScope()
    scope.launch {
        try {
            if (withTimeoutOrNull(8_000) { block(); true } == null) {
                Log.w("ReminderReceiver", "Background work timed out; reconciliation will retry on app launch")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Log.w("ReminderReceiver", "Background work failed")
        } finally {
            pending.finish()
            scope.cancel()
        }
    }
}

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        execute { handle(context, intent) }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val revision = intent.getStringExtra(EXTRA_REVISION) ?: return
        val effectiveMillis = intent.getLongExtra(EXTRA_EFFECTIVE_MILLIS, -1L)
        val koin = KoinPlatform.getKoin()
        val scheduler = koin.get<ReminderScheduler>() as AndroidReminderScheduler
        scheduler.serializeNotificationChange {
            val repository = koin.get<ReminderRepository>()
            val reminder = repository.get(id) ?: return@serializeNotificationChange
            if (reminder.finished) return@serializeNotificationChange
            if (reminder.revision != revision) return@serializeNotificationChange
            if (reminder.effectiveTime.toEpochMilliseconds() != effectiveMillis) return@serializeNotificationChange

            val permissions = koin.get<PermissionChecker>()
            val capabilities = androidCapabilities(permissions)
            if (!capabilities.notificationsAllowed) return@serializeNotificationChange
            val level = capabilityLevel(reminder.level, capabilities)
            if (level == Level.URGENT) {
                koin.get<UrgentAlarmController>().fire(reminder, capabilities.fullScreenAllowed)
            } else {
                AndroidNotifications.post(context, reminder, level)
            }
        }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        execute { handle(context, intent) }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return
        val revision = intent.getStringExtra(EXTRA_REVISION) ?: return
        val action = intent.getStringExtra(EXTRA_ACTION) ?: return
        if (action != ReminderActionNames.SNOOZE_HOUR &&
            context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        val koin = KoinPlatform.getKoin()
        val actions = koin.get<ReminderActions>()
        val result = when (action) {
            ReminderActionNames.DONE -> actions.done(id, revision)
            ReminderActionNames.SNOOZE_HOUR -> actions.snoozeHour(id, revision)
            ReminderActionNames.TOMORROW -> actions.snoozeTomorrow(id, revision)
            ReminderActionNames.REPEAT -> actions.repeatNow(id, revision)
            else -> return
        }
        if (result !is MutationResult.Applied) return

        val scheduler = koin.get<ReminderScheduler>() as AndroidReminderScheduler
        scheduler.serializeNotificationChange {
            // Only the notification for the accepted revision may be dismissed.
            val meta = koin.get<NotificationMetaStore>()
            val session = koin.get<UrgentSessionManager>().active()
            if (session != null && session.reminderId == id && session.revision == revision) {
                koin.get<UrgentAlarmController>().onActionAccepted(id, revision)
            } else if (meta.get(id)?.revision == revision) {
                AndroidNotifications.cancel(context, id)
            }
        }
        koin.get<RefreshBus>().ping()
    }
}

class UrgentTimeoutReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra(EXTRA_SESSION_TOKEN) ?: return
        execute { KoinPlatform.getKoin().get<UrgentAlarmController>().onTimeout(token) }
    }
}

class UrgentDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val token = intent.getStringExtra(EXTRA_SESSION_TOKEN) ?: return
        execute { KoinPlatform.getKoin().get<UrgentAlarmController>().onDismissed(token) }
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        execute {
            val koin = KoinPlatform.getKoin()
            koin.get<ReminderActions>().reconcileNow()
            koin.get<RefreshBus>().ping()
        }
    }
}
