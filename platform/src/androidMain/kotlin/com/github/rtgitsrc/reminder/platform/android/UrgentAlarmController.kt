package com.github.rtgitsrc.reminder.platform.android

import android.content.Context
import android.content.Intent
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.repository.ReminderRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Owns the single Android urgent ringing session (SPEC §9.2). All entry
 * points are serialized through one mutex so takeover and stale callbacks
 * cannot interleave.
 */
class UrgentAlarmController(
    private val context: Context,
    private val repository: ReminderRepository,
    private val sessions: UrgentSessionManager,
    private val launcher: AlarmScreenLauncher,
) {
    private val mutex = Mutex()

    suspend fun fire(reminder: Reminder, allowFullScreen: Boolean) = mutex.withLock {
        sessions.active()?.let { previous ->
            endSession(previous, postSilentFollowUp = true)
        }
        val token = UUID.randomUUID().toString()
        sessions.start(reminder.id, reminder.revision, token)
        val fullScreen = if (allowFullScreen) {
            launcher.fullScreenIntent(reminder.id, reminder.revision, token)
        } else {
            null
        }
        AndroidNotifications.post(
            context = context,
            reminder = reminder,
            level = com.github.rtgitsrc.reminder.domain.model.Level.URGENT,
            silent = false,
            firingToken = token,
            fullScreenIntent = fullScreen,
        )
        AndroidAlarms.scheduleTimeout(context, token)
    }

    suspend fun onTimeout(token: String) = mutex.withLock {
        val active = sessions.active()?.takeIf { it.token == token } ?: return@withLock
        endSession(active, postSilentFollowUp = true)
    }

    suspend fun onDismissed(token: String) = mutex.withLock {
        val active = sessions.active()?.takeIf { it.token == token } ?: return@withLock
        // Notification timeout can invoke its delete intent before the exact
        // alarm receiver. Preserve the silent follow-up in either ordering.
        val timedOut = android.os.SystemClock.elapsedRealtime() >= active.stopAtElapsedMillis
        endSession(active, postSilentFollowUp = timedOut)
    }

    suspend fun onActionAccepted(reminderId: String, revision: String) = mutex.withLock {
        val active = sessions.active()
            ?.takeIf { it.reminderId == reminderId && it.revision == revision }
            ?: return@withLock
        endSession(active, postSilentFollowUp = false)
    }

    private suspend fun endSession(session: ActiveSession, postSilentFollowUp: Boolean) {
        sessions.stop(session.token) ?: return
        AndroidNotifications.cancel(context, session.reminderId)
        AndroidAlarms.cancelTimeout(context, session.token)
        launcher.dismiss(session.reminderId, session.token)
        context.sendBroadcast(
            Intent(ACTION_SESSION_ENDED)
                .setPackage(context.packageName)
                .putExtra(EXTRA_SESSION_TOKEN, session.token),
        )
        if (postSilentFollowUp) {
            val reminder = repository.get(session.reminderId)
            if (reminder != null && !reminder.finished && reminder.revision == session.revision) {
                AndroidNotifications.post(
                    context = context,
                    reminder = reminder,
                    level = reminder.level,
                    silent = true,
                )
            }
        }
    }
}
