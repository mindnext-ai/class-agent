package com.classagent.app

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class QuickMarkerEvent(
    val signalType: String, // "important" | "confused"
    val source: String,     // "notification" | "headset"
    val timestampMs: Long,
)

/** Process-local event bus replacing Flutter's EventChannel for native Compose UI. */
object RecordingMarkerBus {
    private val _events = MutableSharedFlow<QuickMarkerEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<QuickMarkerEvent> = _events.asSharedFlow()

    fun emit(event: QuickMarkerEvent) {
        _events.tryEmit(event)
    }
}
