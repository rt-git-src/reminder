@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.github.rtgitsrc.reminder.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.window.ComposeUIViewController
import com.github.rtgitsrc.reminder.platform.ios.IosAlarmCompletion
import com.github.rtgitsrc.reminder.platform.ios.IosNavigationState
import com.github.rtgitsrc.reminder.platform.ios.IosUrgentAlarmBridge
import com.github.rtgitsrc.reminder.ui.platform.LocalPermissionUi
import com.github.rtgitsrc.reminder.ui.platform.PermissionUi
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNUserNotificationCenter

/** Called from Swift before any shared service is used. */
fun initIosKoin(urgentBridge: IosUrgentAlarmBridge?) {
    if (KoinPlatform.getKoinOrNull() == null) {
        startKoin {
            modules(appModules())
            if (urgentBridge != null) modules(module { single<IosUrgentAlarmBridge> { urgentBridge } })
        }
    }
}

fun MainViewController(urgentBridge: IosUrgentAlarmBridge?) = ComposeUIViewController {
    initIosKoin(urgentBridge)
    val editorId by KoinPlatform.getKoin().get<IosNavigationState>().editorId.collectAsState()
    CompositionLocalProvider(LocalPermissionUi provides IosPermissionUi(urgentBridge)) {
        ReminderApp(initialEditorId = editorId)
    }
}

private class IosPermissionUi(
    private val bridge: IosUrgentAlarmBridge?,
) : PermissionUi {

    override fun requestNotifications() {
        UNUserNotificationCenter.currentNotificationCenter()
            .requestAuthorizationWithOptions(
                options = platform.UserNotifications.UNAuthorizationOptionAlert or
                    platform.UserNotifications.UNAuthorizationOptionSound or
                    platform.UserNotifications.UNAuthorizationOptionBadge,
            ) { _, _ -> }
    }

    override fun requestExactAlarm() = Unit

    override fun requestUrgentAlarm() {
        val active = bridge
        if (active != null && active.isAvailable() && !active.isAuthorized()) {
            active.requestAuthorization(object : IosAlarmCompletion {
                override fun complete(success: Boolean) = Unit
            })
        } else {
            openAppSettings()
        }
    }

    override fun openAppSettings() {
        val url = NSURL(string = UIApplicationOpenSettingsURLString)
        if (url != null) {
            UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
        }
    }
}
