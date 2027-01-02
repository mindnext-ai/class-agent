package com.classagent.app.asr

import android.content.Context
import java.io.File

data class OfflineAsrResult(
    val text: String,
    val durationSec: Float,
    val elapsedMs: Long,
    val modelName: String = OfflineZhAsrEngine.MODEL_LABEL,
    val windows: List<TranscriptWindow> = emptyList(),
) {
    val rtf: Float
        get() = if (durationSec > 0f) (elapsedMs / 1000f) / durationSec else 0f
}

/**
 * Slim cloud-first flavor stub: no sherpa-onnx AAR or ONNX model bundled in the APK.
 * Audio recordings automatically route to the backend /api/v1/asr/offline/transcribe endpoint.
 */
object OfflineZhAsrEngine {
    const val SAMPLE_RATE = 16000
    const val MODEL_LABEL = "cloud-backend"

    fun isModelBundled(context: Context): Boolean = false

    suspend fun ensureInitialized(context: Context): Boolean = false

    suspend fun transcribePcmFile(context: Context, pcmFile: File): OfflineAsrResult? = null
}
