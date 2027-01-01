package com.github.rtgitsrc.reminder.platform.ios

import com.github.rtgitsrc.reminder.domain.schedule.AlertCapabilities
import com.github.rtgitsrc.reminder.domain.schedule.PermissionChecker
import com.github.rtgitsrc.reminder.domain.schedule.PlatformKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNNotificationSettingEnabled
import platform.UserNotifications.UNNotificationSettings
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.concurrent.Volatile
import kotlin.coroutines.resume

class IosPermissionChecker internal constructor(
    private val bridgeHolder: IosUrgentBridgeHolder,
) : PermissionChecker {

    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var refreshJob: Job? = null

    // Keep optimistic defaults until the eager startup refresh completes, matching
    // the behaviour of the other platforms and avoiding false "disabled" warnings.
    @Volatile
    private var notificationStatus: Long = UNAuthorizationStatusProvisional

    @Volatile
    private var timeSensitiveEnabled = true

    private val bridge: IosUrgentAlarmBridge?
        get() = bridgeHolder.bridge

    override fun canPostNotifications(): Boolean = notificationsAllowed()

    override fun canScheduleExact(): Boolean = true

    override fun canUseFullScreenAlarm(): Boolean = false

    override fun canUseUrgentAlarm(): Boolean {
        val bridge = bridge ?: return false
        return bridge.isAvailable() && bridge.isAuthorized()
    }

    suspend fun refresh() {
        val settings = awaitSettings() ?: return
        notificationStatus = settings.authorizationStatus
        timeSensitiveEnabled = settings.timeSensitiveSetting == UNNotificationSettingEnabled
    }

    /** Runs the startup refresh once without creating an untracked scope per call. */
    fun refreshAsync() {
        if (refreshJob?.isActive == true) return
        refreshJob = refreshScope.launch { refresh() }
    }

    /** Cancels pending refresh work when the owning Koin instance closes. */
    fun close() {
        refreshScope.cancel()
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

    private fun notificationsAllowed(): Boolean {
        return notificationStatus == UNAuthorizationStatusAuthorized ||
                notificationStatus == UNAuthorizationStatusProvisional
    }

    private suspend fun awaitSettings(): UNNotificationSettings? = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter()
            .getNotificationSettingsWithCompletionHandler { settings ->
                if (continuation.isActive) continuation.resume(settings)
            }
    }
}
