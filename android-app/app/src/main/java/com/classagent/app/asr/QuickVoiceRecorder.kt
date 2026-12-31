package com.classagent.app.asr

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight 16kHz 16-bit mono PCM recorder for long-press quick voice input.
 * Feeds the exact same Paraformer-zh pipeline (on-device when bundled, cloud backend in slim APK).
 */
class QuickVoiceRecorder(private val context: Context) {
    private val isRecording = AtomicBoolean(false)
    private var audioRecord: AudioRecord? = null
    private var recordThread: Thread? = null
    private var outputFile: File? = null

    val recording: Boolean get() = isRecording.get()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording.get()) return true
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return false
        val target = File(context.cacheDir, "quick_voice_query.pcm")
        if (target.exists()) target.delete()
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf.coerceAtLeast(4096),
            )
        }.getOrNull() ?: return false
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }
        audioRecord = recorder
        outputFile = target
        isRecording.set(true)
        recorder.startRecording()
        recordThread = Thread {
            val buf = ByteArray(minBuf.coerceAtLeast(4096))
            runCatching {
                FileOutputStream(target).use { fos ->
                    while (isRecording.get()) {
                        val read = recorder.read(buf, 0, buf.size)
                        if (read > 0) fos.write(buf, 0, read)
                    }
                    fos.flush()
                }
            }
        }.apply {
            name = "QuickVoiceRecorder"
            start()
        }
        return true
    }

    suspend fun stopAndGetFile(): File? = withContext(Dispatchers.IO) {
        if (!isRecording.getAndSet(false)) return@withContext null
        runCatching { audioRecord?.stop() }
        runCatching { recordThread?.join(1500) }
        runCatching { audioRecord?.release() }
        audioRecord = null
        recordThread = null
        val file = outputFile
        if (file != null && file.exists() && file.length() >= 3200L) file else null
    }
}
