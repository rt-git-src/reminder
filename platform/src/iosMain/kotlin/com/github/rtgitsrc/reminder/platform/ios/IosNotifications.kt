@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.model.Level
import com.github.rtgitsrc.reminder.domain.model.Reminder
import com.github.rtgitsrc.reminder.domain.model.effectiveTime
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSDateComponents
import platform.Foundation.NSTimeZone
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionAuthenticationRequired
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationInterruptionLevelActive
import platform.UserNotifications.UNNotificationInterruptionLevelTimeSensitive
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

object IosNotificationAction {
    const val DONE = "done"
    const val SNOOZE_HOUR = "snooze_hour"
    const val TOMORROW = "tomorrow"
    const val REPEAT = "repeat"

    const val CATEGORY_ONE_OFF = "ONE_OFF"
    const val CATEGORY_REPEATING = "REPEATING"
}

object IosNotifications {

    fun ensureCategories() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val done = UNNotificationAction.actionWithIdentifier(
            IosNotificationAction.DONE,
            "Done",
            UNNotificationActionOptionAuthenticationRequired,
        )
        val snooze = UNNotificationAction.actionWithIdentifier(
            IosNotificationAction.SNOOZE_HOUR,
            "In 1 hour",
            0u,
        )
        val tomorrow = UNNotificationAction.actionWithIdentifier(
            IosNotificationAction.TOMORROW,
            "Tomorrow",
            UNNotificationActionOptionAuthenticationRequired,
        )
        val repeat = UNNotificationAction.actionWithIdentifier(
            IosNotificationAction.REPEAT,
            "Repeat",
            UNNotificationActionOptionAuthenticationRequired,
        )
        val oneOff = UNNotificationCategory.categoryWithIdentifier(
            IosNotificationAction.CATEGORY_ONE_OFF,
            listOf(done, snooze, tomorrow),
            emptyList<String>(),
            0u,
        )
        val repeating = UNNotificationCategory.categoryWithIdentifier(
            IosNotificationAction.CATEGORY_REPEATING,
            listOf(repeat),
            emptyList<String>(),
            0u,
        )
        center.setNotificationCategories(setOf(oneOff, repeating))
    }

    suspend fun requestAuthorization(): Boolean = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            options = platform.UserNotifications.UNAuthorizationOptionAlert or
                platform.UserNotifications.UNAuthorizationOptionSound or
                platform.UserNotifications.UNAuthorizationOptionBadge,
        ) { granted, _ ->
            if (continuation.isActive) continuation.resume(granted)
        }
    }

    suspend fun schedule(
        reminder: Reminder,
        level: Level,
    ): Boolean = suspendCancellableCoroutine { continuation ->
        ensureCategories()
        val content = UNMutableNotificationContent().apply {
            title = reminder.title.ifBlank { "(No title)" }
            body = reminder.notes.ifBlank { "Reminder" }
            sound = UNNotificationSound.defaultSound()
            categoryIdentifier = if (reminder.repeat != null) {
                IosNotificationAction.CATEGORY_REPEATING
            } else {
                IosNotificationAction.CATEGORY_ONE_OFF
            }
            interruptionLevel = if (level == Level.IMPORTANT) {
                UNNotificationInterruptionLevelTimeSensitive
            } else {
                UNNotificationInterruptionLevelActive
            }
            userInfo = mapOf(
                "reminderId" to reminder.id,
                "revision" to reminder.revision,
            )
        }
        val effective = reminder.effectiveTime
        val utc = kotlinx.datetime.TimeZone.UTC
        val local = effective.toLocalDateTime(utc)
        val components = NSDateComponents().apply {
            year = local.year.toLong()
            month = local.month.number.toLong()
            day = local.day.toLong()
            hour = local.hour.toLong()
            minute = local.minute.toLong()
            second = local.second.toLong()
            timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
        }
        val trigger = UNCalendarNotificationTrigger.triggerWithDateMatchingComponents(
            dateComponents = components,
            repeats = false,
        )
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = reminder.id,
            content = content,
            trigger = trigger,
        )
        UNUserNotificationCenter.currentNotificationCenter()
            .addNotificationRequest(request) { error ->
                if (continuation.isActive) continuation.resume(error == null)
            }
    }

    suspend fun pendingIdentifiers(): Set<String> = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter()
            .getPendingNotificationRequestsWithCompletionHandler { requests ->
                val ids = requests.orEmpty().filterIsInstance<UNNotificationRequest>().map { it.identifier }.toSet()
                if (continuation.isActive) continuation.resume(ids)
            }
    }

    suspend fun deliveredRevisions(): Map<String, String?> = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter()
            .getDeliveredNotificationsWithCompletionHandler { notifications ->
                val result = notifications.orEmpty()
                    .filterIsInstance<platform.UserNotifications.UNNotification>()
                    .associate { it.request.identifier to (it.request.content.userInfo["revision"] as? String) }
                if (continuation.isActive) continuation.resume(result)
            }
    }

    fun removePending(ids: Set<String>) {
        if (ids.isEmpty()) return
        UNUserNotificationCenter.currentNotificationCenter()
            .removePendingNotificationRequestsWithIdentifiers(ids.toList())
    }

    fun removeDelivered(ids: Set<String>) {
        if (ids.isEmpty()) return
        UNUserNotificationCenter.currentNotificationCenter()
            .removeDeliveredNotificationsWithIdentifiers(ids.toList())
    }

    fun removeAllPendingAndDelivered() {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.getPendingNotificationRequestsWithCompletionHandler { requests ->
            val ids = requests.orEmpty().filterIsInstance<UNNotificationRequest>().map { it.identifier }
            center.removePendingNotificationRequestsWithIdentifiers(ids)
        }
        center.getDeliveredNotificationsWithCompletionHandler { notifications ->
            val ids = notifications.orEmpty().filterIsInstance<platform.UserNotifications.UNNotification>()
                .map { it.request.identifier }
            center.removeDeliveredNotificationsWithIdentifiers(ids)
        }
    }

}
