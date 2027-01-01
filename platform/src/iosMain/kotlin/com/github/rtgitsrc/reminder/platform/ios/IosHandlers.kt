@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.domain.repository.MutationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.mp.KoinPlatform
import platform.UserNotifications.UNNotificationDefaultActionIdentifier
import platform.UserNotifications.UNNotificationResponse
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Swift connects the OS expiration handler to this cancellation handle. */
class IosBackgroundWork internal constructor(private val job: Job) {
    fun cancel() = job.cancel()
}

private fun startWork(completion: (Boolean) -> Unit, block: suspend () -> Boolean): IosBackgroundWork {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var success = false
    val job = scope.launch {
        try {
            success = withTimeoutOrNull(20_000) { block() } == true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            success = false
        }
    }
    // Also runs if expiration cancels the job before its body starts.
    job.invokeOnCompletion {
        val completedSuccessfully = success && it == null
        dispatch_async(dispatch_get_main_queue()) { completion(completedSuccessfully) }
        scope.cancel()
    }
    return IosBackgroundWork(job)
}

private suspend fun dispatchAction(id: String, revision: String, action: String): Boolean {
    val actions = KoinPlatform.getKoin().get<ReminderActions>()
    val result = when (action) {
        IosNotificationAction.DONE -> actions.done(id, revision)
        IosNotificationAction.SNOOZE_HOUR -> actions.snoozeHour(id, revision)
        IosNotificationAction.TOMORROW -> actions.snoozeTomorrow(id, revision)
        IosNotificationAction.REPEAT -> actions.repeatNow(id, revision)
        else -> return false
    }
    return result is MutationResult.Applied
}

object IosNotificationResponseHandler {
    fun handleResponse(response: UNNotificationResponse, completion: () -> Unit) {
        val request = response.notification.request
        val id = request.content.userInfo["reminderId"] as? String
        val revision = request.content.userInfo["revision"] as? String
        if (id == null || revision == null) {
            completion()
        } else if (response.actionIdentifier == UNNotificationDefaultActionIdentifier) {
            KoinPlatform.getKoin().get<IosNavigationState>().openEditor(id)
            completion()
        } else {
            startWork({ completion() }) { dispatchAction(id, revision, response.actionIdentifier) }
        }
    }
}

object IosAppIntentHandler {
    fun perform(reminderId: String, revision: String, action: String, completion: () -> Unit) {
        startWork({ completion() }) { dispatchAction(reminderId, revision, action) }
    }
}

object IosBackgroundRefresh {
    fun run(completion: (Boolean) -> Unit): IosBackgroundWork = startWork(completion) {
        val koin = KoinPlatform.getKoin()
        koin.get<IosBackupFileStore>().cleanupStaleFiles()
        val actions = koin.get<ReminderActions>()
        val result = actions.reconcileNow()
        koin.get<RefreshBus>().ping()
        result != null && !actions.schedulingFailed.value
    }
}
