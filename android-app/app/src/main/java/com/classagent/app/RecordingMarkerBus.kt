package com.classagent.app

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class QuickMarkerEvent(
    val signalType: String, // "important" | "confused"
    val source: String,     // "notification" | "headset"
    val timestampMs: Long,
)

data class CaptureStatus(
    val recording: Boolean = false,
    val message: String? = null,
)

/** Process-local event bus replacing Flutter's EventChannel for native Compose UI. */
object RecordingMarkerBus {
    private val _events = MutableSharedFlow<QuickMarkerEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<QuickMarkerEvent> = _events.asSharedFlow()

    private val _status = MutableStateFlow(CaptureStatus())
    val status = _status.asStateFlow()
    private val _rescan = MutableStateFlow(0L)
    val rescan = _rescan.asStateFlow()

    private val marks = java.util.concurrent.atomic.AtomicInteger(0)
    fun mark() { if (status.value.recording) marks.incrementAndGet() }
    fun markCount() = marks.get()

    fun requestRescan() = _rescan.update { it + 1 }
    fun captureChanged(recording: Boolean, message: String? = null) {
        if (recording) marks.set(0)
        _status.value = CaptureStatus(recording, message)
    }

    fun emit(event: QuickMarkerEvent) {
        mark()
        _events.tryEmit(event)
    }

}
