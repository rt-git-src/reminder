package com.github.rtgitsrc.reminder.platform.ios

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import org.koin.mp.KoinPlatform
import kotlin.concurrent.Volatile

/**
 * Swift-only AlarmKit surface exposed to Kotlin (SPEC §9.3). Implemented in
 * Swift inside iosApp and handed to Kotlin at startup.
 */
interface IosAlarmCompletion {
    /** [error] is diagnostic text supplied by the Swift bridge; it is never shown verbatim. */
    fun complete(success: Boolean, error: String?)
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

    /** IDs of alarms whose system state is currently alerting. */
    fun alertingIds(): List<String>

    /**
     * Revision persisted for each AlarmKit registration the system still knows
     * about, keyed by lower-case reminder ID. Used to trust adoption after the
     * app process is restarted.
     */
    fun scheduledRevisions(): Map<String, String>
}

/**
 * Holds the Swift bridge so services resolved before the latest registration
 * still observe it. The bridge can be updated without restarting Koin.
 */
internal class IosUrgentBridgeHolder {
    @Volatile
    var bridge: IosUrgentAlarmBridge? = null
}

/** Registers (or replaces) the Swift AlarmKit bridge in an already-started Koin. */
fun registerIosUrgentAlarmBridge(bridge: IosUrgentAlarmBridge?) {
    KoinPlatform.getKoinOrNull()
        ?.get<IosUrgentBridgeHolder>()
        ?.bridge = bridge
}

/** Returns the most recently registered bridge, or null before Swift provides one. */
fun currentIosUrgentAlarmBridge(): IosUrgentAlarmBridge? {
    val koin = KoinPlatform.getKoinOrNull() ?: return null
    return koin.get<IosUrgentBridgeHolder>().bridge
}

/**
 * Injectable one-shot editor navigation mailbox, usable before the UI exists.
 * A channel avoids losing a tap while the same editor is already open.
 */
class IosNavigationState {
    private val editorEvents = Channel<String>(Channel.UNLIMITED)
    val editorIds: Flow<String> = editorEvents.receiveAsFlow()

    fun openEditor(id: String) {
        if (id.isNotBlank()) editorEvents.trySend(id)
    }
}
