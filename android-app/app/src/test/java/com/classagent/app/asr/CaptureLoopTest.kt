package com.classagent.app.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class CaptureLoopTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Source(
        val rejectStart: Boolean = false,
        val read: (ByteArray) -> Int = { -3 },
    ) : CaptureSource {
        val closes = AtomicInteger()
        override fun start() { if (rejectStart) throw SecurityException("revoked") }
        override fun read(bytes: ByteArray): Int = read.invoke(bytes)
        override fun close() { closes.incrementAndGet() }
    }

    @Test
    fun p0_08_startFailureReleasesOnceAndAllowsNextSession() {
        assertNull(CaptureLoop.open { throw SecurityException("constructor denied") })
        val source = Source(rejectStart = true)
        val loop = checkNotNull(CaptureLoop.open { source })
        assertThrows(SecurityException::class.java) { loop.start() }
        loop.close()
        assertEquals(1, source.closes.get())
        CaptureLoop.open { Source() }.use { assertNotNull(it) }
    }

    @Test
    fun p0_08_negativeReadCannotSpinOrHoldMicrophone() {
        val source = Source()
        checkNotNull(CaptureLoop.open { source }).use { loop ->
            loop.start()
            assertNull(CaptureLoop.open { Source() })
            folder.newFile().outputStream().use { output ->
                assertThrows(IllegalStateException::class.java) { loop.readInto(output) }
            }
        }
        assertEquals(1, source.closes.get())
        CaptureLoop.open { Source() }.use { assertNotNull(it) }
    }

    @Test
    fun p0_08_disposeDuringReadWaitsForOwnerCleanupBeforeReuse() {
        val firstFrame = CountDownLatch(1)
        val source = Source { buffer ->
            if (firstFrame.count == 0L) 0 else {
                buffer[0] = 1
                2
            }
        }
        val loop = checkNotNull(CaptureLoop.open { source })
        val out = folder.newFile()
        val thread = Thread {
            loop.use {
                it.start()
                out.outputStream().use { output -> it.readInto(output) { firstFrame.countDown() } }
            }
        }
        thread.start()
        try {
            assertTrue(firstFrame.await(2, TimeUnit.SECONDS))
            assertNull(CaptureLoop.open { Source() })
        } finally {
            loop.stop()
            loop.stop()
            thread.join(2000L)
        }
        assertTrue(!thread.isAlive)
        assertEquals(1, source.closes.get())
        assertEquals(2L, out.length())
        CaptureLoop.open { Source() }.use { assertNotNull(it) }
    }
}
