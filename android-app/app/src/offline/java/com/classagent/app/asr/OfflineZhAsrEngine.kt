package com.classagent.app.asr

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
 * 100% on-device offline Chinese ASR powered by sherpa-onnx 2.0.4 + FunASR Paraformer-zh int8.
 * Works completely offline (Airplane Mode) with zero network dependency.
 */
object OfflineZhAsrEngine {
    private const val TAG = "OfflineZhAsr"
    private const val ASSET_DIR = "asr/paraformer-zh"
    private const val MODEL_FILE = "model.int8.onnx"
    private const val TOKENS_FILE = "tokens.txt"
    const val SAMPLE_RATE = 16000
    const val MODEL_LABEL = "sherpa-onnx/paraformer-zh-2023-09-14/model.int8.onnx"

    private val initMutex = Mutex()
    @Volatile
    private var recognizer: OfflineRecognizer? = null

    fun isModelBundled(context: Context): Boolean {
        return runCatching {
            val entries = context.assets.list(ASSET_DIR) ?: return false
            entries.contains(MODEL_FILE) && entries.contains(TOKENS_FILE)
        }.getOrDefault(false)
    }

    private fun copyAssetIfNeeded(context: Context, assetPath: String, destFile: File) {
        val expectedLen = runCatching {
            context.assets.openFd(assetPath).use { it.length }
        }.getOrDefault(-1L)
        if (destFile.exists() && expectedLen > 0L && destFile.length() == expectedLen) {
            return
        }
        destFile.parentFile?.mkdirs()
        val tmp = File(destFile.parentFile, "${destFile.name}.part")
        context.assets.open(assetPath).use { input ->
            tmp.outputStream().buffered(64 * 1024).use { output ->
                input.copyTo(output)
            }
        }
        if (destFile.exists()) destFile.delete()
        check(tmp.renameTo(destFile)) { "Cannot publish offline model" }
        Log.i(TAG, "Copied $assetPath -> ${destFile.absolutePath} (${destFile.length()} bytes)")
    }

    suspend fun ensureInitialized(context: Context): Boolean = withContext(Dispatchers.IO) {
        if (recognizer != null) return@withContext true
        initMutex.withLock {
            if (recognizer != null) return@withLock true
            if (!isModelBundled(context)) {
                Log.w(TAG, "Bundled offline ASR model not found under assets/$ASSET_DIR")
                return@withLock false
            }
            val t0 = System.currentTimeMillis()
            val targetDir = File(context.filesDir, ASSET_DIR)
            val modelFile = File(targetDir, MODEL_FILE)
            val tokensFile = File(targetDir, TOKENS_FILE)
            copyAssetIfNeeded(context, "$ASSET_DIR/$MODEL_FILE", modelFile)
            copyAssetIfNeeded(context, "$ASSET_DIR/$TOKENS_FILE", tokensFile)

            val config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    paraformer = OfflineParaformerModelConfig(model = modelFile.absolutePath),
                    tokens = tokensFile.absolutePath,
                    numThreads = 4,
                    debug = false,
                    provider = "cpu",
                ),
                decodingMethod = "greedy_search",
            )
            // Pass null AssetManager so sherpa-onnx mmaps/loads directly from filesDir paths
            recognizer = OfflineRecognizer(assetManager = null, config = config)
            Log.i(TAG, "Initialized $MODEL_LABEL in ${System.currentTimeMillis() - t0} ms")
            true
        }
    }

    suspend fun transcribePcmFile(context: Context, pcmFile: File): OfflineAsrResult? = withContext(Dispatchers.IO) {
        if (!pcmFile.exists() || PcmWindows.payloadSize(pcmFile) <= 0) return@withContext null
        if (!ensureInitialized(context)) return@withContext null
        val job = currentCoroutineContext()
        initMutex.withLock {
            val rec = recognizer ?: return@withLock null
            val t0 = System.currentTimeMillis()
            val windows = PcmWindows.decode(pcmFile, { job.ensureActive() }) { bytes ->
                val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                val samples = FloatArray(bytes.size / 2) { bb.short.toFloat() / 32768f }
                val stream = rec.createStream()
                try {
                    stream.acceptWaveform(samples, SAMPLE_RATE)
                    rec.decode(stream)
                    ZhStemHotwordCorrector.normalize(rec.getResult(stream).text)
                } finally {
                    stream.release()
                }
            }
            OfflineAsrResult(
                text = windows.joinToString("\n") { it.text },
                durationSec = PcmWindows.payloadSize(pcmFile) / PcmWindows.BYTES_PER_SECOND.toFloat(),
                elapsedMs = System.currentTimeMillis() - t0,
                windows = windows,
            )
        }
    }
}
