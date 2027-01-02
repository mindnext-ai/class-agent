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

internal class AndroidCaptureSource : CaptureSource {
    private val recorder: AudioRecord

    @SuppressLint("MissingPermission")
    constructor() {
        val sampleRate = 16000
        val channel = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val size = AudioRecord.getMinBufferSize(sampleRate, channel, encoding)
        check(size > 0)
        recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, channel, encoding, maxOf(size * 2, 16384))
    }

    override fun start() {
        check(recorder.state == AudioRecord.STATE_INITIALIZED)
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
    }

    override fun read(bytes: ByteArray) = recorder.read(bytes, 0, bytes.size, AudioRecord.READ_NON_BLOCKING)

    override fun close() {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
    }
}

class QuickVoiceRecorder(
    private val context: Context,
    private val onInterrupted: () -> Unit = {},
) : AutoCloseable {
    private class Session(val loop: CaptureLoop, val file: File) {
        lateinit var thread: Thread
        @Volatile var discard = false
        @Volatile var success = false
    }

    private var current: Session? = null

    @Synchronized
    fun start(): Boolean {
        if (current != null) return false
        val loop = CaptureLoop.open(::AndroidCaptureSource) ?: return false
        var target: File? = null
        return try {
            loop.start()
            val file = File.createTempFile("voice-", ".pcm", context.cacheDir)
            target = file
            val session = Session(loop, file)
            session.thread = Thread({
                try {
                    FileOutputStream(file).use { out -> loop.readInto(out) }
                    session.success = file.length() >= 3200L
                } catch (_: Exception) {
                    session.success = false
                    val interrupted = synchronized(this@QuickVoiceRecorder) {
                        if (current === session) {
                            current = null
                            true
                        } else false
                    }
                    if (interrupted) onInterrupted()
                } finally {
                    loop.close()
                    if (session.discard || !session.success) file.delete()
                }
            }, "QuickVoiceRecorder")
            session.thread.start()
            current = session
            true
        } catch (_: Exception) {
            loop.close()
            target?.delete()
            false
        }
    }

    @Synchronized
    private fun stop(discard: Boolean): Session? {
        val session = current ?: return null
        current = null
        session.discard = discard
        session.loop.stop()
        if (discard && !session.thread.isAlive) session.file.delete()
        return session
    }

    suspend fun stopAndGetFile(): File? {
        val session = stop(discard = false) ?: return null
        return try {
            withContext(Dispatchers.IO) {
                session.thread.join()
                if (session.success) session.file else null
            }
        } catch (failure: Exception) {
            session.discard = true
            session.file.delete()
            throw failure
        }
    }

    override fun close() { stop(discard = true) }
}
