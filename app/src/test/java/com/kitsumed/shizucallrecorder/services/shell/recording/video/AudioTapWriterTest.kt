package com.kitsumed.shizucallrecorder.services.shell.recording.video

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AudioTapWriterTest {

    @Test
    fun forwardsOfferedPcmBlocksWithoutModifyingSourceBuffer() {
        val written = ByteArrayOutputStream()
        val done = CountDownLatch(1)
        val out = object : OutputStream() {
            override fun write(b: Int) = written.write(b)
            override fun write(b: ByteArray, off: Int, len: Int) {
                written.write(b, off, len)
                if (written.size() >= 12) done.countDown()
            }
        }
        val tap = AudioTapWriter(out, Closeable { out.close() }, blockCapacityBytes = 8, logError = {})

        val first = ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4, 5, 6))
        val second = ByteBuffer.wrap(byteArrayOf(7, 8, 9, 10, 11, 12))
        tap.offer(first)
        tap.offer(second)

        // Source buffer positions/limits must not be touched by offer().
        assertTrue(first.position() == 0 && first.limit() == 6)
        assertTrue(second.position() == 0 && second.limit() == 6)

        assertTrue(done.await(2, TimeUnit.SECONDS))
        tap.close()

        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12), written.toByteArray())
        assertFalse(tap.isOpen)
    }

    @Test
    fun brokenPipeClosesTapQuietlyAndNeverThrowsToCaller() {
        val closed = CountDownLatch(1)
        val brokenStream = object : OutputStream() {
            override fun write(b: Int) = throw IOException("Broken pipe")
            override fun write(b: ByteArray, off: Int, len: Int) = throw IOException("Broken pipe")
        }
        val tap = AudioTapWriter(
            outputStream = brokenStream,
            closer = Closeable { closed.countDown() },
            blockCapacityBytes = 16,
            logError = {},
        )

        tap.offer(ByteBuffer.wrap(ByteArray(16) { it.toByte() }))
        assertTrue(closed.await(2, TimeUnit.SECONDS))

        // Wait briefly for writer loop to finish updating running flag.
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
        while (tap.isOpen && System.nanoTime() < deadline) {
            Thread.sleep(10)
        }
        assertFalse(tap.isOpen)

        // Subsequent offers after pipe death must be silent no-ops.
        tap.offer(ByteBuffer.wrap(ByteArray(16)))
        tap.close()
    }

    @Test
    fun slowConsumerDropsBlocksInsteadOfBlockingCaller() {
        val unblock = CountDownLatch(1)
        val blocked = CountDownLatch(1)
        val blockingStream = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {
                blocked.countDown()
                unblock.await(2, TimeUnit.SECONDS)
            }
        }
        val tap = AudioTapWriter(
            outputStream = blockingStream,
            closer = Closeable { unblock.countDown() },
            blockCapacityBytes = 16,
            queueBlocks = 2,
            logError = {},
        )

        // First block triggers the blocking write; subsequent offers must return immediately even when queue is full.
        tap.offer(ByteBuffer.wrap(ByteArray(16)))
        assertTrue(blocked.await(2, TimeUnit.SECONDS))

        val startNs = System.nanoTime()
        repeat(100) {
            tap.offer(ByteBuffer.wrap(ByteArray(16)))
        }
        val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
        assertTrue("offer() blocked for ${elapsedMs}ms", elapsedMs < 200)

        tap.close()
    }
}
