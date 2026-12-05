package com.github.rtgitsrc.reminder.domain.events

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * App-level nudge emitted by platform receivers (resume, time zone, wall
 * clock changes) so the list re-emits without polling.
 */
class RefreshBus {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val events: SharedFlow<Unit> = _events

    fun ping() {
        _events.tryEmit(Unit)
    }
}
