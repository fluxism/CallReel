/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.recording

import android.app.Service
import android.net.Uri
import android.os.DeadObjectException
import android.os.ParcelFileDescriptor
import androidx.documentfile.provider.DocumentFile
import com.kitsumed.shizucallrecorder.IRecordingCallback
import com.kitsumed.shizucallrecorder.IShellService
import com.kitsumed.shizucallrecorder.IVideoRecordingCallback
import com.kitsumed.shizucallrecorder.IVideoShellService
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.call.EnrichedCallData
import com.kitsumed.shizucallrecorder.data.recording.RecordingFailure
import com.kitsumed.shizucallrecorder.data.recording.RecordingPlan
import com.kitsumed.shizucallrecorder.integrations.shizuku.VideoShellConnectionManager
import com.kitsumed.shizucallrecorder.system.storage.SafHelper
import com.kitsumed.shizucallrecorder.utils.AppLogger
import com.kitsumed.shizucallrecorder.utils.RecordingFileNameFormatter
import com.kitsumed.shizucallrecorder.utils.VideoFileNameFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Application-side owner of a single recording session.
 *
 * **Creating an instance of this class will immediately start a recording session (capturing audio) with the remote recording engine.**
 *
 * This class owns:
 *
 * - SAF destination creation
 * - The output ParcelFileDescriptor for the remote recording engine
 * - The resolved recording plan and metadata
 * - The communication with the remote recording engine through IShellService
 *
 * @throws InitializationException when failure happens during the initialization **on the application side** (SAF folder invalid, file creation failed, etc).
 */
class RecordingSession(
    val context: Service,
    remoteService: IShellService,
    val initializationMetadata: EnrichedCallData,
    val plan: RecordingPlan,
    private val listener: SessionListener
) {

    /**
     * Callback interface for receiving recording session events from the recording engine, such as failures.
     */
    interface SessionListener {
        /**
         * Called when the recording session receives a failure from the remote recording engine.
         *
         * **The session should be considered terminated after this callback.**
         */
        fun onSessionFailed(failure: RecordingFailure)
    }

    /**
     * Exception thrown when the recording session cannot be initialized.
     *
     * @property userFriendlyMessage A message suitable for displaying to the user.
     * @property technicalLogMessage A detailed technical message for logging purposes.
     * @property cause The underlying cause of the exception, if any.
     */
    class InitializationException(
        val userFriendlyMessage: String,
        technicalLogMessage: String,
        cause: Throwable? = null
    ) : Exception(technicalLogMessage, cause)


    /**
     * The URI of the current recording file, or null if no recording is active.
     */
    var currentRecordingUri: Uri? = null
        private set // Prevent modification from outside the class.

    // ---- FORK: video recording state

    /** The name of the audio file, sub-folders included. The video file is named after it. */
    private val audioFileName: String

    /** The URI of the current (or last) video file of this session, or null if video was never started. */
    var currentVideoUri: Uri? = null
        private set

    /** Synchronizes video state transitions ([isVideoActive], [videoShellService], [currentVideoUri]). */
    private val videoStateLock = Any()

    /** True while the isolated video shell service is recording video for this session. */
    @Volatile
    var isVideoActive: Boolean = false
        private set

    /** Tracks whether audio recording is currently paused so a newly started video matches it. */
    @Volatile
    private var isAudioPaused: Boolean = false

    /** Remote service for the isolated video shell process, or null when video is not active. */
    @Volatile
    private var videoShellService: IVideoShellService? = null

    /** Called (from a binder thread) when the video recording fails after it started. */
    @Volatile
    private var videoFailureListener: ((hasContent: Boolean) -> Unit)? = null

    private val videoCallback = object : IVideoRecordingCallback.Stub() {
        override fun onVideoRecordingFailure(hasContent: Boolean) {
            AppLogger.e("Isolated video shell service reported a video recording failure. hasContent=$hasContent")
            synchronized(videoStateLock) {
                if (!isVideoActive) return // Already stopped on our side.
                isVideoActive = false
                videoShellService = null
            }
            runCatching { shellService?.detachAudioTap() }
            if (!hasContent) deleteVideoFile()
            videoFailureListener?.invoke(hasContent)
        }
    }

    /**
     * The ParcelFileDescriptor for the current recording file, or null if no recording is active.
     *
     * This is the file descriptor passed to the remote recording engine.
     */
    private var outputPfd: ParcelFileDescriptor? = null

    /**
     * The remote shell service, or null if the recording session of this specific instance has been released or canceled.
     */
    private var shellService: IShellService? = remoteService

    /**
     * The callback implementation for receiving recording events from the remote recording engine.
     */
    private val recordingCallback = object : IRecordingCallback.Stub() {
        override fun onRecordingFailure(error: RecordingFailure) {
            AppLogger.e("Remote recording engine reported failure with error: $error")
            // Release resources and notify listener about failure
            when (error) {
                RecordingFailure.CAPTURE_IS_SILENT -> {
                    // Delete silent capture
                    cancel(context)
                }
                else -> {
                    // Keep file since it may still contain data
                    release()
                }
            }
            listener.onSessionFailed(error)
        }
    }

    init {
        val folderUri = AppPreferences(context).getRecordingFolderUri()

        if (!SafHelper.isFolderValid(context, folderUri)) {
            throw InitializationException(
                userFriendlyMessage = context.getString(R.string.recording_error_folder_missing),
                technicalLogMessage = "Cannot start recording: selected output folder is missing, invalid, or inaccessible."
            )
        }

        val fileName = RecordingFileNameFormatter.formatFileName(
            context,
            initializationMetadata,
            plan.codec
        )

        audioFileName = fileName

        val safResult = SafHelper.createAudioFile(
            context,
            folderUri,
            fileName,
            plan.codec.mimeType
        ) ?: throw InitializationException(
            userFriendlyMessage = context.getString(R.string.recording_error_file_creation),
            technicalLogMessage = "Failed to create audio file in SAF storage."
        )

        currentRecordingUri = safResult.uri
        outputPfd = safResult.descriptor

        try {
            remoteService.startRecording(outputPfd!!, plan, recordingCallback)
            AppLogger.i("Recording session initialized the remote recording engine successfully.")
        } catch (e: Exception) {
            cancel(context)
            when (e) {
                is DeadObjectException -> throw InitializationException(
                    userFriendlyMessage = context.getString(R.string.recording_error_shell_service_dead ),
                    technicalLogMessage = "Remote recording engine process died (already dead or hard native crash during startRecording execution).",
                    cause = e
                )
                else -> throw InitializationException(
                    userFriendlyMessage = context.getString(R.string.recording_error_binder_call_failed ),
                    technicalLogMessage = "Binder IPC failure (${e.javaClass.simpleName}) while calling startRecording().",
                    cause = e
                )
            }
        }
    }

    /**
     * Pauses the recording session.
     */
    fun pause() {
        isAudioPaused = true
        shellService?.pauseRecording()
        runCatching { videoShellService?.pauseVideoRecording() }
    }

    /**
     * Resumes the recording session.
     */
    fun resume() {
        isAudioPaused = false
        shellService?.resumeRecording()
        runCatching { videoShellService?.resumeVideoRecording() }
    }

    /**
     * Releases the recording session, stopping the recording and closing resources.
     *
     * **This method should be called when the recording session is no longer needed.**
     */
    fun release() {
        // FORK: stop the video first, so we learn whether its file is worth keeping.
        stopVideo()

        runCatching {
            shellService?.detachAudioTap()
        }

        runCatching {
            shellService?.stopRecording()
        }

        /*
         * The ShellRecordingEngine closes the FD after finalization.
         * Closing again here is safe as a fallback.
         */
        runCatching {
            outputPfd?.close()
        }

        shellService = null
        outputPfd = null
    }

    private enum class VideoStartAttemptResult {
        STARTED,
        FAILED,
        PROCESS_DIED,
    }

    /**
     * FORK: Starts recording the screen into an MP4 file next to the audio file of this session,
     * running in the isolated [VideoShellService] process.
     *
     * If the hardware encoder crashes the video shell process ([DeadObjectException]), this automatically
     * rebinds a fresh video process and retries once using the software AVC encoder.
     * The video never affects the audio recording.
     *
     * @param videoShellManager Manages the isolated video Shizuku user service.
     * @param onFailure Called from a binder thread if the video recording fails later.
     * @return true if the video recording is running (also when it already was).
     */
    suspend fun startVideo(
        videoShellManager: VideoShellConnectionManager,
        onFailure: (hasContent: Boolean) -> Unit,
    ): Boolean {
        if (shellService == null) return false
        if (isVideoActive) return true

        val folderUri = AppPreferences(context).getRecordingFolderUri()
        if (!SafHelper.isFolderValid(context, folderUri)) {
            AppLogger.e("Cannot start video recording: the output folder is missing, invalid, or inaccessible.")
            return false
        }

        videoFailureListener = onFailure

        val firstResult = attemptStartVideo(
            folderUri = folderUri,
            videoShellManager = videoShellManager,
            preferSoftwareEncoder = false,
        )
        if (firstResult == VideoStartAttemptResult.STARTED) return true
        if (firstResult == VideoStartAttemptResult.FAILED) return false

        // The hardware encoder crashed the isolated video process; retry once with the software AVC encoder.
        AppLogger.w("VideoShellService died during hardware encoder startup. Retrying in a fresh process with software AVC encoder...")
        delay(200L)
        if (shellService == null) return false

        val retryResult = attemptStartVideo(
            folderUri = folderUri,
            videoShellManager = videoShellManager,
            preferSoftwareEncoder = true,
        )
        return retryResult == VideoStartAttemptResult.STARTED
    }

    private suspend fun attemptStartVideo(
        folderUri: Uri,
        videoShellManager: VideoShellConnectionManager,
        preferSoftwareEncoder: Boolean,
    ): VideoStartAttemptResult {
        val audioService = shellService ?: return VideoStartAttemptResult.FAILED
        val videoFileName = VideoFileNameFormatter.fromAudioFileName(audioFileName, plan.codec.containerExtension)
        val safResult = SafHelper.createAudioFile(context, folderUri, videoFileName, VideoFileNameFormatter.MIME_TYPE)
        if (safResult == null) {
            AppLogger.e("Cannot start video recording: failed to create the video file in SAF storage.")
            return VideoStartAttemptResult.FAILED
        }
        currentVideoUri = safResult.uri

        var pipe: Array<ParcelFileDescriptor>? = null
        var videoService: IVideoShellService? = null
        var started = false
        var processDied = false

        try {
            videoService = videoShellManager.getVideoShellService()
            pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]

            audioService.attachAudioTap(writeEnd)

            val audioChannels = if (plan.isAudioChannelSplitEnabled) 2 else 1
            try {
                started = videoService.startVideoRecording(
                    safResult.descriptor,
                    readEnd,
                    audioChannels,
                    isAudioPaused,
                    preferSoftwareEncoder,
                    videoCallback,
                )
            } catch (e: DeadObjectException) {
                AppLogger.e(
                    "VideoShellService died (DeadObjectException) while calling startVideoRecording(preferSoftwareEncoder=$preferSoftwareEncoder).",
                    e
                )
                processDied = true
            }
        } catch (e: CancellationException) {
            runCatching { audioService.detachAudioTap() }
            deleteVideoFile()
            videoShellManager.unbind(remove = false)
            throw e
        } catch (e: Exception) {
            AppLogger.e(
                "Failed to start video recording (preferSoftwareEncoder=$preferSoftwareEncoder): ${e.javaClass.simpleName}",
                e
            )
        } finally {
            // Binder duplicated all passed descriptors into the remote processes; close our local copies.
            runCatching { safResult.descriptor.close() }
            pipe?.forEach { runCatching { it.close() } }
        }

        if (started && videoService != null) {
            synchronized(videoStateLock) {
                videoShellService = videoService
                isVideoActive = true
            }
            AppLogger.i("Video recording started for this session (preferSoftwareEncoder=$preferSoftwareEncoder).")
            return VideoStartAttemptResult.STARTED
        }

        AppLogger.e("The isolated video recording engine could not start (preferSoftwareEncoder=$preferSoftwareEncoder).")
        runCatching { audioService.detachAudioTap() }
        deleteVideoFile()
        videoShellManager.unbind(remove = processDied)
        return if (processDied) VideoStartAttemptResult.PROCESS_DIED else VideoStartAttemptResult.FAILED
    }

    /**
     * FORK: Stops the video recording of this session, if any. The audio recording continues.
     * A video file without any video in it is deleted.
     */
    fun stopVideo(videoShellManager: VideoShellConnectionManager? = null) {
        runCatching { shellService?.detachAudioTap() }

        val service: IVideoShellService?
        val wasActive: Boolean
        synchronized(videoStateLock) {
            service = videoShellService
            videoShellService = null
            wasActive = isVideoActive
            isVideoActive = false
        }

        if (wasActive) {
            val hasContent = try {
                service?.stopVideoRecording() == true
            } catch (e: Exception) {
                val nonEmpty = isCurrentVideoNonEmpty()
                AppLogger.w(
                    "Binder IPC failure (${e.javaClass.simpleName}) while calling stopVideoRecording(). nonEmpty=$nonEmpty",
                    e
                )
                nonEmpty
            }

            AppLogger.i("Video recording stopped for this session. hasContent=$hasContent")
            if (!hasContent) deleteVideoFile()
        }

        videoShellManager?.unbind(remove = false)
    }

    /**
     * FORK: Handles unexpected death of the isolated video shell process while video was active.
     * Leaves the audio recording untouched.
     */
    fun onVideoProcessDied(): Boolean {
        synchronized(videoStateLock) {
            if (!isVideoActive) return false
            isVideoActive = false
            videoShellService = null
        }
        runCatching { shellService?.detachAudioTap() }
        val nonEmpty = isCurrentVideoNonEmpty()
        if (!nonEmpty) deleteVideoFile()
        return nonEmpty
    }

    private fun isCurrentVideoNonEmpty(): Boolean {
        val uri = currentVideoUri ?: return false
        return runCatching {
            (DocumentFile.fromSingleUri(context, uri)?.length() ?: 0L) > 0L
        }.getOrDefault(false)
    }

    private fun deleteVideoFile() {
        val uri = currentVideoUri ?: return
        currentVideoUri = null
        AppLogger.i("Deleting the empty video file.")
        runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() }.onFailure {
            AppLogger.w("Failed to delete the empty video file.", it)
        }
    }

    /**
     * Releases the recording session, stopping the recording and DELETING the output file.
     *
     * **This method should be called when the output file should not be kept. When no data are expected.**
     */
    fun cancel(context: Service) {
        release()
        AppLogger.i("Recording session canceled. Deleting incomplete recording file.")
        currentRecordingUri?.let { uri ->
            try {
                DocumentFile.fromSingleUri(context, uri)?.delete()
            } catch (e: Exception) {
                AppLogger.w("Failed to delete incomplete recording file.", e)
            }
        }
    }
}