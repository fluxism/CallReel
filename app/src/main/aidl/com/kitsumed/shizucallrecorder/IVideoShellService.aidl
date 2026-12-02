package com.kitsumed.shizucallrecorder;

import android.os.ParcelFileDescriptor;
import com.kitsumed.shizucallrecorder.ILogCallback;
import com.kitsumed.shizucallrecorder.IVideoRecordingCallback;

/**
 * AIDL interface for the isolated privileged video shell service (UID 2000/0).
 *
 * Running video mirroring and encoding in its own Shizuku user-service process guarantees that
 * a native codec or display-mirror crash can never terminate the audio recording process.
 *
 * Added by the CallReel fork.
 */
interface IVideoShellService {

    /**
     * Sets the remote logger callback so logs from the video shell process reach the main app.
     */
    void setLogCallback(
        ILogCallback appLoggerCallback,
        boolean isRedactionEnabled
    ) = 1;

    /**
     * Starts recording the screen and the PCM audio arriving on [audioPipe] into [outputFile].
     *
     * This service takes ownership of both [outputFile] and [audioPipe] and closes them,
     * including when this method returns false.
     *
     * @param outputFile Writable (read-write) descriptor for the MP4 file.
     * @param audioPipe Read end of the PCM16 pipe fed by the audio shell process.
     * @param audioChannelCount 1 (mono) or 2 (interleaved stereo) at 16 kHz.
     * @param startPaused True if the call recording is currently paused.
     * @param preferSoftwareEncoder True to skip hardware AVC encoders and use the software encoder.
     * @param callback Callback invoked if video fails after starting.
     * @return True if video recording started.
     */
    boolean startVideoRecording(
        in ParcelFileDescriptor outputFile,
        in ParcelFileDescriptor audioPipe,
        int audioChannelCount,
        boolean startPaused,
        boolean preferSoftwareEncoder,
        in IVideoRecordingCallback callback
    ) = 2;

    /**
     * Stops the active video recording and finalizes its file.
     *
     * @return True if the file of the last video recording contains video.
     */
    boolean stopVideoRecording() = 3;

    /**
     * Pauses the active video recording timeline.
     */
    void pauseVideoRecording() = 4;

    /**
     * Resumes the active video recording timeline.
     */
    void resumeVideoRecording() = 5;

    /**
     * Special Shizuku transaction code used to terminate this user-service process.
     */
    void destroy() = 16777114;
}
