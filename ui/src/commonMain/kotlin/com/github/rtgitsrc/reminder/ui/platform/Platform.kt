package com.github.rtgitsrc.reminder.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

interface AppInfo {
    val version: String
}

interface PermissionUi {
    fun requestNotifications()
    fun requestExactAlarm()
    fun requestUrgentAlarm() = requestExactAlarm()
    fun openAppSettings()
}

object NoopPermissionUi : PermissionUi {
    override fun requestNotifications() = Unit
    override fun requestExactAlarm() = Unit
    override fun openAppSettings() = Unit
}

val LocalPermissionUi = staticCompositionLocalOf<PermissionUi> { NoopPermissionUi }

/**
 * SAF / UIDocumentPicker launchers live in the shared UI as expect/actual
 * (SPEC §15 M6). The handle is opaque to the domain.
 */
@Composable
expect fun rememberCreateYamlLauncher(onResult: (String?) -> Unit): (String) -> Unit

@Composable
expect fun rememberOpenYamlLauncher(onResult: (String?) -> Unit): () -> Unit
