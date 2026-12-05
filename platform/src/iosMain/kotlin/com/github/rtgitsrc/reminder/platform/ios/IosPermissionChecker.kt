@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.PlatformKind
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNNotificationSettingEnabled
import platform.UserNotifications.UNNotificationSettings
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

class IosPermissionChecker(
    private val bridge: IosUrgentAlarmBridge?,
) : PermissionChecker {

    private var notificationStatus: Long = UNAuthorizationStatusProvisional
    private var timeSensitiveEnabled = true

    override fun canPostNotifications(): Boolean = notificationsAllowed()

    override fun canScheduleExact(): Boolean = true

    override fun canUseFullScreenAlarm(): Boolean = false

    override fun canUseUrgentAlarm(): Boolean =
        bridge?.isAvailable() == true && bridge.isAuthorized()

    suspend fun refresh() {
        val settings = awaitSettings() ?: return
        notificationStatus = settings.authorizationStatus
        timeSensitiveEnabled = settings.timeSensitiveSetting == UNNotificationSettingEnabled
    }

    fun capabilities(): AlertCapabilities = AlertCapabilities(
        platform = PlatformKind.IOS,
        notificationsAllowed = notificationsAllowed(),
        exactAlarmsAllowed = true,
        fullScreenAllowed = false,
        alarmKitAvailable = bridge?.isAvailable() == true,
        alarmKitAuthorized = bridge?.isAuthorized() == true,
        timeSensitiveAllowed = timeSensitiveEnabled,
    )

    private fun notificationsAllowed(): Boolean =
        notificationStatus == UNAuthorizationStatusAuthorized ||
            notificationStatus == UNAuthorizationStatusProvisional

    private suspend fun awaitSettings(): UNNotificationSettings? = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter()
            .getNotificationSettingsWithCompletionHandler { settings ->
                if (continuation.isActive) continuation.resume(settings)
            }
    }
}
