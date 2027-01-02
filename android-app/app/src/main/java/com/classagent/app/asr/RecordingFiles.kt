package com.classagent.app.asr

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class RecordingAudioResult(
    val sessionId: String,
    val courseId: String,
    val courseName: String,
    val backend: String,
    val startedAt: Long,
    val wavFile: File,
    val markerCount: Int = 0,
) {
    val byteCount: Long get() = (wavFile.length() - PcmWindows.HEADER).coerceAtLeast(0L)
}

/** A session is discoverable before capture starts, independently of Activity lifecycle. */
object RecordingFiles {
    private val sessionIdPattern = Regex("rec-[a-f0-9-]{36}")
    private val active = mutableSetOf<String>()

    private fun directory(root: File, id: String): File {
        require(sessionIdPattern.matches(id))
        return File(root, "recordings/$id")
    }

    @Synchronized
    private fun create(root: File, courseId: String, name: String, backend: String): RecordingAudioResult {
        val id = "rec-${UUID.randomUUID()}"
        val dir = directory(root, id)
        check(dir.mkdirs())
        val startedAt = System.currentTimeMillis()
        val marker = File(dir, "pending")
        FileOutputStream(marker).use { output ->
            DataOutputStream(output).apply {
                writeUTF(courseId)
                writeUTF(name)
                writeUTF(backend)
                writeLong(startedAt)
                flush()
            }
            output.fd.sync()
        }
        active.add(id)
        return RecordingAudioResult(id, courseId, name, backend, startedAt, File(dir, "audio.wav"))
    }

    /** Never publish a filename to ASR until the writer has released the descriptor. */
    fun capture(
        root: File,
        courseId: String,
        name: String,
        backend: String,
        markCount: () -> Int = { 0 },
        writeAudio: (FileOutputStream) -> Unit,
    ): RecordingAudioResult {
        val session = create(root, courseId, name, backend)
        try {
            FileOutputStream(File(session.wavFile.parentFile, "capture.part")).use { out ->
                out.write(PcmWindows.header(0))
                writeAudio(out)
                out.fd.sync()
            }
            check(finalize(session.wavFile)) { "No complete PCM samples" }
            val count = markCount()
            DataOutputStream(FileOutputStream(File(session.wavFile.parentFile, "pending"), true)).use {
                it.writeInt(count)
            }
            return session.copy(markerCount = count)
        } finally {
            synchronized(this) { active.remove(session.sessionId) }
        }
    }

    private fun finalize(wav: File): Boolean {
        val partial = File(wav.parentFile, "capture.part")
        if (!wav.exists() && partial.length() >= PcmWindows.HEADER + 2) {
            RandomAccessFile(partial, "rw").use { file ->
                val size = (file.length() - PcmWindows.HEADER) and -2L
                require(size <= Int.MAX_VALUE - 36L)
                file.setLength(size + PcmWindows.HEADER)
                file.write(PcmWindows.header(size.toInt()))
                file.fd.sync()
            }
            Files.move(partial.toPath(), wav.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
        return wav.length() > PcmWindows.HEADER
    }

    /** Also recovers a complete-frame prefix after a process kill or microphone interruption. */
    @Synchronized
    fun pending(root: File): List<RecordingAudioResult> =
        File(root, "recordings").listFiles().orEmpty().mapNotNull { dir ->
            if (dir.name in active || !sessionIdPattern.matches(dir.name)) return@mapNotNull null
            val marker = File(dir, "pending")
            if (!marker.isFile) return@mapNotNull null
            runCatching {
                val wav = File(dir, "audio.wav")
                if (!finalize(wav)) return@runCatching null
                DataInputStream(marker.inputStream()).use { input ->
                    RecordingAudioResult(
                        dir.name, input.readUTF(), input.readUTF(), input.readUTF(), input.readLong(), wav,
                        if (input.available() >= 4) input.readInt() else 0,
                    )
                }
            }.getOrNull()
        }.sortedBy { it.startedAt }

    // The owning state writer calls this ONLY after a successful durable archive + transcript commit.
    @Synchronized
    fun acknowledge(root: File, ids: Collection<String>) {
        ids.filter { sessionIdPattern.matches(it) && it !in active }.forEach { id ->
            val dir = directory(root, id)
            if (File(dir, "pending").delete()) {
                dir.listFiles().orEmpty().filter { it.name.endsWith(".chunk") }.forEach { it.delete() }
            }
        }
    }

    @Synchronized
    fun remove(root: File, id: String): Boolean {
        if (!sessionIdPattern.matches(id)) return true // legacy archive without managed audio
        if (id in active) return false
        val dir = directory(root, id)
        if (!dir.exists()) return true
        if (dir.canonicalFile != dir.absoluteFile) return false
        val files = dir.listFiles() ?: return false
        if (files.any { !it.isFile }) return false
        files.forEach { it.delete() }
        return dir.delete()
    }

    @Synchronized
    fun removeAll(root: File): Boolean {
        if (active.isNotEmpty()) return false
        val recordings = File(root, "recordings")
        if (!recordings.exists()) return true
        val dirs = recordings.listFiles() ?: return false
        return dirs.filter { sessionIdPattern.matches(it.name) }.map { remove(root, it.name) }.all { it }
    }
}

data class TranscriptWindow(val offsetSec: Int, val text: String)

/** One bounded allocation per window, same offsets and checkpoints for cloud and native ASR. */
object PcmWindows {
    const val HEADER = 44
    const val BYTES_PER_SECOND = 32000
    const val MAX_BYTES = BYTES_PER_SECOND * 25

    fun header(size: Int): ByteArray = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray())
        putInt(36 + size)
        put("WAVEfmt ".toByteArray())
        putInt(16)
        putShort(1)
        putShort(1)
        putInt(16000)
        putInt(BYTES_PER_SECOND)
        putShort(2)
        putShort(16)
        put("data".toByteArray())
        putInt(size)
    }.array()

    // For internal, fixed-format recordings only. Quick voice provides raw PCM.
    fun payloadSize(file: File): Long = file.length() - if (file.extension == "wav") HEADER else 0

    suspend fun decode(
        file: File,
        checkActive: () -> Unit = {},
        recognize: (ByteArray) -> String,
    ): List<TranscriptWindow> {
        val windows = mutableListOf<TranscriptWindow>()
        val wav = file.extension == "wav"
        RandomAccessFile(file, "r").use { input ->
            var remaining = payloadSize(file)
            require(remaining > 0 && remaining % 2 == 0L)
            if (wav) {
                val bytes = ByteArray(HEADER)
                input.readFully(bytes)
                require(bytes.contentEquals(header(remaining.toInt()))) { "Invalid recording header" }
            }
            var offset = 0L
            while (remaining > 0L) {
                checkActive()
                check(file.isFile) { "Recording was deleted" }
                val count = minOf(remaining, MAX_BYTES.toLong()).toInt()
                val checkpoint = File(file.parentFile, "asr-$offset.chunk")
                val text = if (wav && checkpoint.isFile) {
                    input.seek(input.filePointer + count)
                    checkpoint.readText()
                } else {
                    val samples = ByteArray(count)
                    input.readFully(samples)
                    val output = if (samples.all { it == 0.toByte() }) "" else recognize(samples).trim()
                    checkActive()
                    if (wav) {
                        val temp = File(file.parentFile, "asr-$offset.tmp")
                        temp.writeText(output)
                        Files.move(temp.toPath(), checkpoint.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    }
                    output
                }
                if (text.isNotBlank()) windows.add(TranscriptWindow((offset / BYTES_PER_SECOND).toInt(), text))
                remaining -= count
                offset += count
            }
        }
        return windows
    }
}
