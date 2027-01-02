package com.classagent.app.asr

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.io.RandomAccessFile

class RecordingFilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun p0_02_twoSessionsSurviveRestartAndAcknowledgingOneDoesNotEraseTheOther() {
        val root = folder.root
        val a = RecordingFiles.capture(root, "A", "同名课", "https://a.test", { 2 }) { it.write(byteArrayOf(1, 2)) }
        val firstBytes = a.wavFile.readBytes()
        val b = RecordingFiles.capture(root, "B", "同名课", "https://b.test") {
            assertEquals(listOf(a), RecordingFiles.pending(root))
            it.write(byteArrayOf(3, 4))
        }
        assertNotEquals(a.sessionId, b.sessionId)
        assertArrayEquals(firstBytes, a.wavFile.readBytes())
        assertArrayEquals(PcmWindows.header(2) + byteArrayOf(3, 4), b.wavFile.readBytes())
        val recovered = RecordingFiles.pending(root).associateBy { it.courseId }
        assertEquals(a, recovered["A"])
        assertEquals(b, recovered["B"])
        assertEquals(2, recovered["A"]?.markerCount)
        RecordingFiles.acknowledge(root, listOf(a.sessionId))
        assertEquals(listOf(b), RecordingFiles.pending(root))
        assertTrue(a.wavFile.exists())
        assertTrue(RecordingFiles.remove(root, b.sessionId))
        assertTrue(RecordingFiles.pending(root).isEmpty())
        assertTrue(a.wavFile.exists())
        assertFalse(b.wavFile.exists())
    }

    @Test
    fun p0_02_repairInterruptedCaptureOnlyAfterWriterCloses() {
        val root = folder.root
        assertThrows(IOException::class.java) {
            RecordingFiles.capture(root, "course", "课堂", "") { out ->
                out.write(byteArrayOf(7, 8, 9))
                assertTrue(RecordingFiles.pending(root).isEmpty())
                assertFalse(RecordingFiles.removeAll(root))
                throw IOException("interrupted")
            }
        }
        val recovered = RecordingFiles.pending(root).single()
        assertEquals("course", recovered.courseId)
        assertEquals("", recovered.backend)
        assertEquals(2L, recovered.byteCount)
        assertArrayEquals(PcmWindows.header(2) + byteArrayOf(7, 8), recovered.wavFile.readBytes())
        assertEquals(recovered, RecordingFiles.pending(root).single())
    }

    @Test
    fun p0_02_failedEmptyCaptureDoesNotPublishPreviousFile() {
        val root = folder.root
        val previous = RecordingFiles.capture(root, "1", "one", "device") { it.write(byteArrayOf(1, 2)) }
        RecordingFiles.acknowledge(root, listOf(previous.sessionId))
        assertThrows(IllegalStateException::class.java) {
            RecordingFiles.capture(root, "2", "two", "device") {}
        }
        assertTrue(RecordingFiles.pending(root).isEmpty())
        assertTrue(previous.wavFile.exists())
    }

    @Test
    fun p0_07_longAudioBoundedAcrossWindowsAndNoLostTail() = runBlocking {
        val file = folder.newFile("lecture.pcm")
        val bytes = 120L * 60 * PcmWindows.BYTES_PER_SECOND + 2
        // Sparse raw PCM keeps test fixtures small. Mark the first byte in each window.
        RandomAccessFile(file, "rw").use { output ->
            output.setLength(bytes)
            var offset = 0L
            while (offset < bytes) {
                output.seek(offset)
                output.write(1)
                offset += PcmWindows.MAX_BYTES
            }
        }
        var total = 0L
        val result = PcmWindows.decode(file) { slice ->
            assertTrue(slice.size <= 800_000)
            assertEquals(0, slice.size % 2)
            total += slice.size
            "课"
        }
        assertEquals(bytes, total)
        assertEquals(289, result.size)
        assertEquals(7200, result.last().offsetSec)
    }

    @Test
    fun p0_07_resumeAfterFailureSkipsCommittedWindowWithoutDuplicatingTranscript() = runBlocking {
        val session = RecordingFiles.capture(folder.root, "1", "one", "https://example.test") {
            it.write(ByteArray(PcmWindows.MAX_BYTES) { 1 })
            it.write(byteArrayOf(2, 2))
        }
        var calls = 0
        val failure = runCatching {
            PcmWindows.decode(session.wavFile) {
                if (++calls > 1) throw IOException("no network")
                "first"
            }
        }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(session, RecordingFiles.pending(folder.root).single())
        val recovered = PcmWindows.decode(session.wavFile) { bytes ->
            calls++
            assertEquals(2, bytes.size)
            "second"
        }
        assertEquals(3, calls)
        assertEquals(listOf(TranscriptWindow(0, "first"), TranscriptWindow(25, "second")), recovered)
        RecordingFiles.acknowledge(folder.root, listOf(session.sessionId))
        assertTrue(session.wavFile.parentFile!!.listFiles()!!.none { it.name.endsWith(".chunk") })
    }

    @Test
    fun p0_07_silenceAndCancellationDoNotProduceSpuriousTranscript() = runBlocking {
        val file = folder.newFile("silent.pcm")
        file.writeBytes(ByteArray(32_000))
        assertTrue(PcmWindows.decode(file) { error("silent frames must not reach recognizer") }.isEmpty())
        val stopped = runCatching {
            PcmWindows.decode(file, { throw InterruptedException() }) { "unexpected" }
        }.exceptionOrNull()
        assertTrue(stopped is InterruptedException)
    }
}
