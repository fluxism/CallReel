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

import android.content.Context
import android.os.Binder
import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import com.kitsumed.shizucallrecorder.ILogCallback
import com.kitsumed.shizucallrecorder.IVideoRecordingCallback
import com.kitsumed.shizucallrecorder.IVideoShellService
import com.kitsumed.shizucallrecorder.services.shell.recording.AudioConfig
import com.kitsumed.shizucallrecorder.services.shell.utils.ShellWorkarounds
import com.kitsumed.shizucallrecorder.utils.AppLogger
import java.io.FileInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Isolated Shizuku user-service running in its own shell process (`ElevatedVideoShellService`) to own
 * screen mirroring and video encoding.
 *
 * Isolating video from [com.kitsumed.shizucallrecorder.services.shell.ShellService] ensures that any
 * native crash inside a device's hardware video encoder or display mirror can never kill the audio recording.
 */
@Keep
class VideoShellService : IVideoShellService.Stub {

    private val isInitialized = AtomicBoolean(false)
    private val stateLock = Any()

    @Volatile
    private var videoRecorder: ShellVideoRecorder? = null

    @Volatile
    private var audioPipe: ParcelFileDescriptor? = null

    @Volatile
    private var audioPipeReaderThread: Thread? = null

    @Volatile
    private var lastVideoHadContent = false

    @Keep
    constructor() : this(null)

    @Keep
    constructor(context: Context?)

    private fun ensureInitialized() {
        if (isInitialized.compareAndSet(false, true)) {
            AppLogger.d("VideoShellService initializing as UID ${android.os.Process.myUid()}")
            ShellWorkarounds.apply()
            AppLogger.d("VideoShellService applied shell ActivityThread workarounds")
        } else {
            AppLogger.d("VideoShellService already initialized")
        }
    }

    override fun setLogCallback(listener: ILogCallback, isRedactionEnabled: Boolean) = clearIdentity {
        AppLogger.initAsRemote(listener, isRedactionEnabled)
        ensureInitialized()
    }

    override fun startVideoRecording(
        outputFile: ParcelFileDescriptor,
        audioPipe: ParcelFileDescriptor,
        audioChannelCount: Int,
        startPaused: Boolean,
        preferSoftwareEncoder: Boolean,
        callback: IVideoRecordingCallback,
    ): Boolean = clearIdentity {
        ensureInitialized()
        synchronized(stateLock) {
            if (videoRecorder != null) {
                AppLogger.w("VideoShellService.startVideoRecording() called while a video recording is already active.")
                runCatching { outputFile.close() }
                runCatching { audioPipe.close() }
                return false
            }

            lastVideoHadContent = false
            var recorder: ShellVideoRecorder? = null
            recorder = ShellVideoRecorder(
                outputFile = outputFile,
                audioChannelCount = audioChannelCount,
                preferSoftwareEncoder = preferSoftwareEncoder,
                onFailure = { hasContent ->
                    synchronized(stateLock) {
                        if (videoRecorder === recorder) {
                            videoRecorder = null
                            closeAudioPipeLocked()
                        }
                        lastVideoHadContent = hasContent
                    }
                    runCatching { callback.onVideoRecordingFailure(hasContent) }.onFailure {
                        AppLogger.w("Failed to deliver video failure callback.", it)
                    }
                },
            )

            return try {
                recorder.start()
                if (startPaused) recorder.pause()
                videoRecorder = recorder
                this.audioPipe = audioPipe
                audioPipeReaderThread = thread(name = "VideoShellService-AudioPipeReader", isDaemon = true) {
                    readAudioPipeLoop(audioPipe, recorder, audioChannelCount)
                }
                true
            } catch (t: Throwable) {
                // ShellVideoRecorder.start() already logged and closed outputFile.
                runCatching { audioPipe.close() }
                false
            }
        }
    }

    override fun stopVideoRecording(): Boolean = clearIdentity {
        ensureInitialized()
        val recorder: ShellVideoRecorder?
        val readerThread: Thread?
        synchronized(stateLock) {
            recorder = videoRecorder
            videoRecorder = null
            closeAudioPipeLocked()
            readerThread = audioPipeReaderThread
            audioPipeReaderThread = null
        }

        if (readerThread != null && readerThread !== Thread.currentThread()) {
            runCatching { readerThread.join(1_000L) }
        }
        if (recorder != null) {
            lastVideoHadContent = recorder.stop()
        }
        lastVideoHadContent
    }

    override fun pauseVideoRecording() {
        clearIdentity {
            ensureInitialized()
            videoRecorder?.pause()
        }
    }

    override fun resumeVideoRecording() {
        clearIdentity {
            ensureInitialized()
            videoRecorder?.resume()
        }
    }

    override fun destroy() {
        AppLogger.i("VideoShellService.destroy() – terminating video shell process")
        runCatching { stopVideoRecording() }
        exitProcess(0)
    }

    private fun readAudioPipeLoop(
        pipe: ParcelFileDescriptor,
        recorder: ShellVideoRecorder,
        audioChannelCount: Int,
    ) {
        val frameSize = audioChannelCount * AudioConfig.PCM_BYTES_PER_SAMPLE
        val blockBytes = AudioConfig.BLOCK_SIZE_BYTES * audioChannelCount
        val readArray = ByteArray(blockBytes)
        val directBuffer = ByteBuffer.allocateDirect(blockBytes).order(ByteOrder.nativeOrder())

        try {
            FileInputStream(pipe.fileDescriptor).use { input ->
                var offset = 0
                while (videoRecorder === recorder) {
                    val read = input.read(readArray, offset, blockBytes - offset)
                    if (read < 0) {
                        if (offset >= frameSize) {
                            val validBytes = offset - (offset % frameSize)
                            directBuffer.clear()
                            directBuffer.put(readArray, 0, validBytes)
                            directBuffer.flip()
                            recorder.offerAudio(directBuffer, validBytes / frameSize)
                        }
                        break
                    }
                    offset += read
                    if (offset == blockBytes) {
                        directBuffer.clear()
                        directBuffer.put(readArray, 0, blockBytes)
                        directBuffer.flip()
                        recorder.offerAudio(directBuffer, blockBytes / frameSize)
                        offset = 0
                    }
                }
            }
        } catch (e: IOException) {
            // Expected when stopVideoRecording() closes the pipe or audio recording ends.
            AppLogger.d("Video audio pipe reader ended: ${e.message ?: e.javaClass.simpleName}")
        } catch (t: Throwable) {
            AppLogger.w("Video audio pipe reader stopped unexpectedly.", t)
        } finally {
            runCatching { pipe.close() }
        }
    }

    private fun closeAudioPipeLocked() {
        val pipe = audioPipe
        audioPipe = null
        if (pipe != null) {
            runCatching { pipe.close() }
        }
    }

    private inline fun <T> clearIdentity(block: () -> T): T {
        val identityToken = Binder.clearCallingIdentity()
        val workSourceToken = Binder.clearCallingWorkSource()
        try {
            return block()
        } finally {
            Binder.restoreCallingWorkSource(workSourceToken)
            Binder.restoreCallingIdentity(identityToken)
        }
    }
}
