package com.github.rtgitsrc.reminder.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.window.ComposeUIViewController
import com.github.rtgitsrc.reminder.domain.actions.ReminderActions
import com.github.rtgitsrc.reminder.domain.events.RefreshBus
import com.github.rtgitsrc.reminder.platform.ios.IosAlarmCompletion
import com.github.rtgitsrc.reminder.platform.ios.IosNavigationState
import com.github.rtgitsrc.reminder.platform.ios.IosPermissionChecker
import com.github.rtgitsrc.reminder.platform.ios.IosUrgentAlarmBridge
import com.github.rtgitsrc.reminder.platform.ios.currentIosUrgentAlarmBridge
import com.github.rtgitsrc.reminder.platform.ios.registerIosUrgentAlarmBridge
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import com.github.rtgitsrc.reminder.ui.platform.PermissionUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter

/** Called from Swift before any shared service is used. Idempotent. */
fun startIosKoin(urgentBridge: IosUrgentAlarmBridge?) {
    val created = KoinPlatform.getKoinOrNull() == null
    if (created) {
        startKoin {
            modules(appModules())
        }
    }
    registerIosUrgentAlarmBridge(urgentBridge)
    if (created) {
        KoinPlatform.getKoin().get<IosPermissionChecker>().refreshAsync()
    }
}

fun MainViewController(urgentBridge: IosUrgentAlarmBridge?) = run {
    startIosKoin(urgentBridge)
    val koin = KoinPlatform.getKoin()
    val navigation = koin.get<IosNavigationState>()
    val permissionUi = IosPermissionUi()
    ComposeUIViewController {
        CompositionLocalProvider(LocalPermissionUi provides permissionUi) {
            ReminderApp(editorEvents = navigation.editorIds)
        }
    }
}

private class IosPermissionUi : PermissionUi {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun afterPermissionChange() {
        val koin = KoinPlatform.getKoinOrNull() ?: return
        scope.launch {
            try {
                koin.get<ReminderActions>().reconcileNow()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Scheduling failures are surfaced through the shared state flow.
            }
            koin.get<RefreshBus>().ping()
        }
    }

    override fun requestNotifications() {
        UNUserNotificationCenter.currentNotificationCenter()
            .requestAuthorizationWithOptions(
                options = UNAuthorizationOptionAlert or
                        UNAuthorizationOptionSound or
                        UNAuthorizationOptionBadge,
            ) { _, _ -> afterPermissionChange() }
    }

    override fun requestExactAlarm() = Unit

    override fun requestUrgentAlarm() {
        val active = currentIosUrgentAlarmBridge()
        if (active != null && active.isAvailable() && !active.isAuthorized()) {
            active.requestAuthorization(object : IosAlarmCompletion {
                override fun complete(success: Boolean, error: String?) = afterPermissionChange()
            })
        } else {
            // AlarmKit is unavailable (iOS 17-25) or was already denied: send the
            // user to Settings instead of leaving the Urgent selection silent.
            openAppSettings()
        }
    }

    override fun openAppSettings() {
        val url = NSURL(string = UIApplicationOpenSettingsURLString)
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
    }
}
