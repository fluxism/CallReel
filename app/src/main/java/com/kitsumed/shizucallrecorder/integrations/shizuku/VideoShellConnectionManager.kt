/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork (video call recording).
 */

package com.kitsumed.shizucallrecorder.integrations.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.IVideoShellService
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.shell.recording.video.VideoShellService
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Manages binding to the isolated [VideoShellService] Shizuku user service.
 *
 * Kept separate from [ShizukuConnectionManager] so a crash or disconnect of the video shell
 * process never tears down the audio [com.kitsumed.shizucallrecorder.services.shell.ShellService].
 */
class VideoShellConnectionManager(
    private val context: Context,
    private val onBinderDied: () -> Unit = {},
) {
    companion object {
        private const val BIND_TIMEOUT_MS = 10_000L
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        Shizuku.UserServiceArgs(ComponentName(context.packageName, VideoShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("ElevatedVideoShellService")
            .debuggable(BuildConfig.DEBUG)
            .version(version)
    }

    @Volatile
    private var serviceConnection: ServiceConnection? = null

    /**
     * Binds to [VideoShellService] and returns its AIDL proxy.
     *
     * @throws IllegalStateException if Shizuku is unavailable, permission is missing, or binding times out.
     */
    suspend fun getVideoShellService(): IVideoShellService = withTimeout(BIND_TIMEOUT_MS) {
        suspendCancellableCoroutine { continuation ->
            if (!ShizukuConnectionManager.isAvailable()) {
                continuation.resumeWithException(IllegalStateException("Shizuku is not running"))
                return@suspendCancellableCoroutine
            }
            if (!ShizukuConnectionManager.hasPermission()) {
                continuation.resumeWithException(SecurityException("Shizuku permission is not granted"))
                return@suspendCancellableCoroutine
            }

            // Clean up any stale connection before rebinding.
            unbind(remove = false)

            lateinit var connection: ServiceConnection
            connection = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
                    if (serviceConnection !== connection) {
                        // A newer unbind/rebind superseded this callback.
                        return
                    }
                    if (binder == null || !binder.isBinderAlive) {
                        val e = IllegalStateException("Shizuku returned a null or dead binder for VideoShellService")
                        AppLogger.e(e.message!!, e)
                        unbind(remove = true)
                        if (continuation.isActive) continuation.resumeWithException(e)
                        return
                    }

                    val proxy = IVideoShellService.Stub.asInterface(binder)
                    AppLogger.i("VideoShellService connected successfully")
                    try {
                        val appPreferences = AppPreferences(context)
                        proxy.setLogCallback(AppLogger.callback, !appPreferences.isDebugEnabled())
                    } catch (e: Exception) {
                        AppLogger.e("Failed to initialize VideoShellService log callback.", e)
                        unbind(remove = true)
                        if (continuation.isActive) continuation.resumeWithException(e)
                        return
                    }

                    if (continuation.isActive) {
                        continuation.resume(proxy)
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {
                    if (serviceConnection !== connection) {
                        // Ignore late disconnects from an already-unbound/superseded connection.
                        return
                    }
                    AppLogger.w("VideoShellService disconnected prematurely.")
                    unbind(remove = true)
                    if (continuation.isActive) {
                        continuation.resumeWithException(IllegalStateException("VideoShellService disconnected prematurely"))
                    } else {
                        onBinderDied()
                    }
                }
            }

            serviceConnection = connection
            continuation.invokeOnCancellation {
                if (serviceConnection === connection) {
                    unbind(remove = false)
                }
            }

            try {
                AppLogger.i("Binding VideoShellService...")
                Shizuku.bindUserService(userServiceArgs, connection)
            } catch (e: Exception) {
                AppLogger.e("Failed to bind VideoShellService", e)
                if (serviceConnection === connection) serviceConnection = null
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }
    }

    /**
     * Unbinds [VideoShellService]. Pass [remove] = true after a crash so Shizuku discards any dead
     * service record before a subsequent bind.
     */
    fun unbind(remove: Boolean = false) {
        val conn = serviceConnection ?: return
        serviceConnection = null
        try {
            if (ShizukuConnectionManager.isAvailable()) {
                Shizuku.unbindUserService(userServiceArgs, conn, remove)
                AppLogger.d("VideoShellService unbound (remove=$remove)")
            }
        } catch (e: Exception) {
            AppLogger.w("Error while unbinding VideoShellService", e)
        }
    }
}
