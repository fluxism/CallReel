/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork (video call recording).
 */

package com.kitsumed.shizucallrecorder.services.shell.recording.video

import android.os.ParcelFileDescriptor
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.io.Closeable
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Forwards processed PCM blocks from the audio shell process to the isolated video shell process over a pipe.
 *
 * [offer] never blocks and never throws: if the video process lags or dies (EPIPE), blocks are dropped or the tap
 * closes itself quietly while the audio recording continues untouched.
 */
class AudioTapWriter internal constructor(
    private val outputStream: OutputStream,
    private val closer: Closeable,
    blockCapacityBytes: Int,
    queueBlocks: Int = QUEUE_BLOCKS,
    private val logError: (String) -> Unit = { AppLogger.d(it) },
) : Closeable {

    companion object {
        /** ~1 second of 20 ms audio blocks buffered before dropping. */
        const val QUEUE_BLOCKS = 50
        private const val WRITER_JOIN_TIMEOUT_MS = 500L

        fun fromPipe(writePipe: ParcelFileDescriptor, blockCapacityBytes: Int): AudioTapWriter {
            val stream = FileOutputStream(writePipe.fileDescriptor)
            return AudioTapWriter(
                outputStream = stream,
                closer = Closeable {
                    runCatching { stream.close() }
                    runCatching { writePipe.close() }
                },
                blockCapacityBytes = blockCapacityBytes,
            )
        }
    }

    private class Block(capacity: Int) {
        val bytes = ByteArray(capacity)
        var length = 0
    }

    private val running = AtomicBoolean(true)
    private val closed = AtomicBoolean(false)
    private val freeBlocks = ArrayBlockingQueue<Block>(queueBlocks)
    private val readyBlocks = ArrayBlockingQueue<Block>(queueBlocks)
    private val writerThread: Thread

    init {
        require(blockCapacityBytes > 0) { "blockCapacityBytes must be positive, got $blockCapacityBytes" }
        repeat(queueBlocks) { freeBlocks.add(Block(blockCapacityBytes)) }
        writerThread = thread(name = "ShellRecordingEngine-AudioTapWriter", isDaemon = true) {
            writeLoop()
        }
    }

    /** True while the tap is still accepting PCM blocks. */
    val isOpen: Boolean
        get() = running.get()

    /**
     * Enqueues a copy of the PCM bytes between [pcm]'s position and limit.
     * Never modifies [pcm], never blocks, and never throws.
     */
    fun offer(pcm: ByteBuffer) {
        if (!running.get()) return
        val block = freeBlocks.poll() ?: return

        val source = pcm.duplicate()
        val length = minOf(source.remaining(), block.bytes.size)
        if (length <= 0) {
            freeBlocks.offer(block)
            return
        }
        source.get(block.bytes, 0, length)
        block.length = length

        if (!readyBlocks.offer(block)) {
            freeBlocks.offer(block)
        }
    }

    private fun writeLoop() {
        try {
            while (running.get()) {
                val block = readyBlocks.poll(50, TimeUnit.MILLISECONDS) ?: continue
                try {
                    outputStream.write(block.bytes, 0, block.length)
                } finally {
                    freeBlocks.offer(block)
                }
            }
        } catch (e: IOException) {
            // Expected when the video process stops or dies (broken pipe).
            logError("Audio tap pipe closed (${e.message ?: e.javaClass.simpleName}). Detaching tap.")
        } catch (t: Throwable) {
            logError("Audio tap writer stopped unexpectedly: $t")
        } finally {
            running.set(false)
            closeUnderlying()
        }
    }

    override fun close() {
        running.set(false)
        closeUnderlying()
        if (writerThread !== Thread.currentThread()) {
            runCatching { writerThread.join(WRITER_JOIN_TIMEOUT_MS) }
        }
    }

    private fun closeUnderlying() {
        if (closed.compareAndSet(false, true)) {
            runCatching { closer.close() }
        }
    }
}
