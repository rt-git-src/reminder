package com.github.rtgitsrc.reminder.platform.ios

/**
 * Swift-only AlarmKit surface exposed to Kotlin (SPEC §9.3). Implemented in
 * Swift inside iosApp and handed to Kotlin at startup.
 */
interface IosAlarmCompletion {
    fun complete(success: Boolean)
}

interface IosUrgentAlarmBridge {
    fun isAvailable(): Boolean
    fun isAuthorized(): Boolean
    fun requestAuthorization(callback: IosAlarmCompletion)
    fun schedule(
        id: String,
        revision: String,
        epochMillis: Long,
        title: String,
        isRepeating: Boolean,
        callback: IosAlarmCompletion,
    )

    fun cancel(id: String)
    fun scheduledIds(): List<String>
}

/** Injectable deep-link mailbox, also usable before the UI is created. */
class IosNavigationState {
    val editorId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}
