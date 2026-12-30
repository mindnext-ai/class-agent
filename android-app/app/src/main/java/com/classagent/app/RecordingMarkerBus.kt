package com.classagent.app

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File

data class QuickMarkerEvent(
    val signalType: String, // "important" | "confused"
    val source: String,     // "notification" | "headset"
    val timestampMs: Long,
)

data class RecordingAudioResult(
    val pcmFile: File,
    val byteCount: Long,
)

/** Process-local event bus replacing Flutter's EventChannel for native Compose UI. */
object RecordingMarkerBus {
    private val _events = MutableSharedFlow<QuickMarkerEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<QuickMarkerEvent> = _events.asSharedFlow()

    private val _audioFiles = MutableSharedFlow<RecordingAudioResult>(extraBufferCapacity = 4)
    val audioFiles: SharedFlow<RecordingAudioResult> = _audioFiles.asSharedFlow()

    fun emit(event: QuickMarkerEvent) {
        _events.tryEmit(event)
    }

    fun emitAudioFile(result: RecordingAudioResult) {
        _audioFiles.tryEmit(result)
    }
}
