package com.classagent.app.asr

import android.content.Context
import android.util.Log
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineParaformerModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class OfflineAsrResult(
    val text: String,
    val durationSec: Float,
    val elapsedMs: Long,
    val modelName: String = OfflineZhAsrEngine.MODEL_LABEL,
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
        tmp.renameTo(destFile)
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
        if (!pcmFile.exists() || pcmFile.length() < 3200L) return@withContext null
        val ok = ensureInitialized(context)
        if (!ok) return@withContext null
        val bytes = pcmFile.readBytes()
        val sampleCount = bytes.size / 2
        if (sampleCount <= 0) return@withContext null
        val floats = FloatArray(sampleCount)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sampleCount) {
            floats[i] = (bb.short.toFloat() / 32768f).coerceIn(-1f, 1f)
        }
        transcribePcm16k(floats)
    }

    fun transcribePcm16k(samples: FloatArray): OfflineAsrResult? {
        val rec = recognizer ?: return null
        if (samples.isEmpty()) return null
        val t0 = System.currentTimeMillis()
        val durationSec = samples.size.toFloat() / SAMPLE_RATE.toFloat()
        val chunks = splitLongAudio(samples, SAMPLE_RATE, maxChunkSec = 25f)
        val builder = StringBuilder()
        for (chunk in chunks) {
            val stream = rec.createStream()
            try {
                stream.acceptWaveform(chunk, SAMPLE_RATE)
                rec.decode(stream)
                val raw = rec.getResult(stream).text
                val cleaned = ZhStemHotwordCorrector.normalize(raw)
                if (cleaned.isNotEmpty()) {
                    builder.append(cleaned)
                }
            } finally {
                stream.release()
            }
        }
        val finalText = ZhStemHotwordCorrector.normalize(builder.toString())
        val elapsedMs = System.currentTimeMillis() - t0
        Log.i(TAG, "Transcribed ${"%.2f".format(durationSec)}s in ${elapsedMs}ms: $finalText")
        return OfflineAsrResult(
            text = finalText,
            durationSec = durationSec,
            elapsedMs = elapsedMs,
        )
    }

    private fun splitLongAudio(samples: FloatArray, sampleRate: Int, maxChunkSec: Float): List<FloatArray> {
        val maxLen = (maxChunkSec * sampleRate).toInt()
        if (samples.size <= maxLen) return listOf(samples)
        val minLen = 5 * sampleRate
        val win = (0.05f * sampleRate).toInt().coerceAtLeast(1)
        val out = mutableListOf<FloatArray>()
        var pos = 0
        while (pos < samples.size) {
            if (samples.size - pos <= maxLen) {
                out.add(samples.copyOfRange(pos, samples.size))
                break
            }
            val start = pos + minLen
            val end = (pos + maxLen).coerceAtMost(samples.size)
            val nFrames = (end - start) / win
            val splitAt = if (nFrames <= 1) {
                end
            } else {
                val tailStart = (nFrames * 0.4f).toInt()
                var bestIdx = tailStart
                var bestRms = Float.MAX_VALUE
                for (f in tailStart until nFrames) {
                    var sumSq = 0.0
                    val base = start + f * win
                    for (k in 0 until win) {
                        val v = samples[base + k].toDouble()
                        sumSq += v * v
                    }
                    val rms = sqrt(sumSq / win).toFloat()
                    if (rms < bestRms) {
                        bestRms = rms
                        bestIdx = f
                    }
                }
                start + bestIdx * win + win / 2
            }
            out.add(samples.copyOfRange(pos, splitAt))
            pos = splitAt
        }
        return out
    }
}
