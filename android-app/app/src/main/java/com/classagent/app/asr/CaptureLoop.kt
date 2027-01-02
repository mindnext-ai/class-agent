package com.classagent.app.asr

import java.io.Closeable
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/** Both modes use one microphone lease. Only the owner releases it, after reader cleanup. */
internal object MicrophoneLease {
    private val busy = AtomicBoolean()
    fun acquire(): Boolean = busy.compareAndSet(false, true)
    fun release() { busy.set(false) }
}

internal interface CaptureSource : Closeable {
    fun start()
    fun read(bytes: ByteArray): Int
}

/** Calls are non-blocking, including when Android denies a microphone during capture. */
internal class CaptureLoop(private val source: CaptureSource) : Closeable {
    private val closed = AtomicBoolean(false)
    private val running = AtomicBoolean(true)

    fun start() {
        try {
            source.start()
        } catch (failure: Exception) {
            close()
            throw failure
        }
    }

    fun stop() { running.set(false) }

    fun readInto(output: FileOutputStream, firstFrame: () -> Unit = {}) {
        val buffer = ByteArray(8192)
        var zeros = 0
        var frames = 0L
        var nextFlush = PcmWindows.MAX_BYTES.toLong()
        while (running.get()) {
            val count = source.read(buffer)
            check(count >= 0) { "Microphone read error $count" }
            if (count == 0) {
                check(++zeros < 300) { "No microphone frames for 3 seconds" }
                Thread.sleep(10)
                continue
            }
            zeros = 0
            output.write(buffer, 0, count)
            if (frames == 0L) firstFrame()
            frames += count
            if (frames >= nextFlush) {
                output.fd.sync()
                nextFlush += PcmWindows.MAX_BYTES
            }
            check(frames < Int.MAX_VALUE - buffer.size - 36L) { "Maximum WAV size reached" }
        }
    }

    override fun close() {
        stop()
        if (closed.compareAndSet(false, true)) {
            try {
                source.close()
            } finally {
                MicrophoneLease.release()
            }
        }
    }

    companion object {
        fun open(create: () -> CaptureSource): CaptureLoop? {
            if (!MicrophoneLease.acquire()) return null
            return try {
                CaptureLoop(create())
            } catch (_: Exception) {
                MicrophoneLease.release()
                null
            }
        }
    }
}
