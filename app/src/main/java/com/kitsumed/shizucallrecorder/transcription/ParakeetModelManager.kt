/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.transcription

import android.content.Context
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed interface ParakeetModelState {
    data object NotInstalled : ParakeetModelState
    data class Downloading(val message: String, val progress: Float?, val cancellable: Boolean = true) : ParakeetModelState
    data class Ready(val spec: ParakeetModelSpec, val dir: File) : ParakeetModelState
    data class Error(val reason: String) : ParakeetModelState
}

/**
 * Downloads, extracts, SHA-256 verifies, and manages the on-device NVIDIA Parakeet TDT 0.6B v2 model.
 *
 * The download is a plain HTTPS file fetch from sherpa-onnx GitHub Releases — zero user data is
 * transmitted. Once verified, all transcription runs 100% locally offline.
 */
class ParakeetModelManager private constructor(context: Context) {

    companion object {
        private const val VERIFIED_MARKER = "verified.ok"

        @Volatile
        private var instance: ParakeetModelManager? = null

        fun getInstance(context: Context): ParakeetModelManager {
            return instance ?: synchronized(this) {
                instance ?: ParakeetModelManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val rootDir = File(context.applicationContext.filesDir, "models")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow<ParakeetModelState>(ParakeetModelState.NotInstalled)
    val state: StateFlow<ParakeetModelState> = _state.asStateFlow()

    private var downloadJob: Job? = null
    @Volatile private var activeConnection: HttpURLConnection? = null
    @Volatile private var cancelRequested = false

    init {
        refresh()
    }

    fun dirFor(spec: ParakeetModelSpec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8): File =
        File(rootDir, spec.id)

    /** Fast local presence & file-size check used at startup and after model operations. */
    fun refresh(spec: ParakeetModelSpec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8): ParakeetModelState {
        val dir = dirFor(spec)
        val marker = File(dir, VERIFIED_MARKER)
        val resolved = when {
            !dir.exists() -> ParakeetModelState.NotInstalled
            !marker.exists() -> ParakeetModelState.Error("Model verification incomplete. Please download again.")
            else -> spec.files.firstOrNull { File(dir, it.name).length() != it.bytes }
                ?.let { ParakeetModelState.Error("${it.name} is missing or incomplete. Please download again.") }
                ?: ParakeetModelState.Ready(spec, dir)
        }
        _state.value = resolved
        return resolved
    }

    /** Returns the ready model directory, or null if the model is not yet installed. */
    fun getReadyModelDir(spec: ParakeetModelSpec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8): File? {
        return (refresh(spec) as? ParakeetModelState.Ready)?.dir
    }

    /** Starts downloading and streaming-unpacking the Parakeet TDT 0.6B v2 archive. */
    @Synchronized
    fun startDownload(spec: ParakeetModelSpec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8) {
        if (downloadJob?.isActive == true) return
        cancelRequested = false
        downloadJob = scope.launch {
            val staging = File(rootDir, "${spec.id}.staging")
            try {
                staging.deleteRecursively()
                staging.mkdirs()
                _state.value = ParakeetModelState.Downloading("Connecting to download server…", 0f, cancellable = true)

                val conn = (URL(spec.downloadUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                }
                activeConnection = conn
                try {
                    val code = conn.responseCode
                    if (code != HttpURLConnection.HTTP_OK) {
                        throw IOException("Download server returned HTTP $code")
                    }
                    conn.inputStream.use { raw ->
                        extractAndVerifyTarBz2(raw, spec, staging)
                    }
                } finally {
                    activeConnection = null
                    conn.disconnect()
                }

                val missing = spec.files.filter { !File(staging, it.name).exists() }
                if (missing.isNotEmpty()) {
                    throw IOException("Archive missing files: ${missing.joinToString { it.name }}")
                }

                File(staging, VERIFIED_MARKER).writeText(spec.id)
                val targetDir = dirFor(spec)
                targetDir.deleteRecursively()
                if (!staging.renameTo(targetDir)) {
                    throw IOException("Could not finalize model files. Check free device storage.")
                }

                AppLogger.i("Parakeet speech model downloaded and verified successfully.")
                refresh(spec)
            } catch (e: Exception) {
                staging.deleteRecursively()
                if (cancelRequested) {
                    AppLogger.i("Parakeet model download canceled by user.")
                    refresh(spec)
                } else {
                    AppLogger.e("Parakeet model download failed", e)
                    _state.value = ParakeetModelState.Error(
                        e.message ?: "Download failed. Check Wi-Fi connection and free storage, then try again."
                    )
                }
            }
        }
    }

    /** Cancels an active download and cleans up temporary files. */
    fun cancelDownload() {
        cancelRequested = true
        scope.launch { activeConnection?.disconnect() }
    }

    /** Deletes the installed Parakeet model to reclaim storage (~631 MB). */
    fun deleteModel(spec: ParakeetModelSpec = ParakeetModelSpec.PARAKEET_TDT_V2_INT8) {
        cancelDownload()
        dirFor(spec).deleteRecursively()
        File(rootDir, "${spec.id}.staging").deleteRecursively()
        refresh(spec)
    }

    private fun extractAndVerifyTarBz2(
        rawStream: InputStream,
        spec: ParakeetModelSpec,
        stagingDir: File
    ) {
        val buffered = BufferedInputStream(rawStream, 1 shl 16)
        var bytesDone = 0L
        TarArchiveInputStream(BZip2CompressorInputStream(buffered)).use { tar ->
            while (true) {
                val entry = tar.nextEntry ?: break
                if (entry.isDirectory) continue
                val baseName = entry.name.substringAfterLast('/')
                val wanted = spec.files.firstOrNull { it.name == baseName } ?: continue

                copyAndVerifyFile(tar, wanted, stagingDir) { chunkBytes ->
                    bytesDone += chunkBytes
                    val fraction = (bytesDone.toFloat() / spec.totalBytes.toFloat()).coerceIn(0f, 1f)
                    _state.value = ParakeetModelState.Downloading(
                        message = "Downloading & verifying Parakeet model…",
                        progress = fraction,
                        cancellable = true
                    )
                }
            }
        }
    }

    private fun copyAndVerifyFile(
        input: InputStream,
        wanted: ModelFileSpec,
        stagingDir: File,
        onBytes: (Int) -> Unit
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        val outFile = File(stagingDir, wanted.name)
        var total = 0L
        outFile.outputStream().use { out ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                if (cancelRequested) throw IOException("Download canceled")
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
                out.write(buf, 0, read)
                total += read
                onBytes(read)
                if (total > wanted.bytes) break
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        if (total != wanted.bytes || actualSha != wanted.sha256) {
            outFile.delete()
            throw IOException("${wanted.name} failed SHA-256 verification. Please try downloading again.")
        }
    }
}
