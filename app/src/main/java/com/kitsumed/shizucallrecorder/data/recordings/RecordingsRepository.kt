/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.data.recordings

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.documentfile.provider.DocumentFile
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class RecordingsLibrary(
    val audioRecordings: List<RecordingItem> = emptyList(),
    val videoRecordings: List<RecordingItem> = emptyList()
)

/**
 * Scans and manages saved audio and video recordings inside the user's SAF recording folder,
 * separating audio files and video files into dedicated lists for the Audio / Video tabs.
 */
class RecordingsRepository(private val context: Context) {

    companion object {
        private val AUDIO_EXTENSIONS = setOf("opus", "ogg", "m4a", "aac", "mp3", "wav", "amr", "3gp", "webm", "flac")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov")
    }

    private val preferences = AppPreferences(context)

    /**
     * Loads all non-empty audio and video recordings sorted newest-first.
     */
    suspend fun loadLibrary(): RecordingsLibrary = withContext(Dispatchers.IO) {
        val folderUri = preferences.getRecordingFolderUri() ?: return@withContext RecordingsLibrary()
        val rootDir = DocumentFile.fromTreeUri(context, folderUri) ?: return@withContext RecordingsLibrary()
        if (!rootDir.exists() || !rootDir.canRead()) return@withContext RecordingsLibrary()

        val allFiles = mutableListOf<DocumentFile>()
        collectFilesRecursively(rootDir, allFiles, maxDepth = 4)

        val uploadedUris = preferences.getDriveUploadedUris()
        val audioItems = mutableListOf<RecordingItem>()
        val videoItems = mutableListOf<RecordingItem>()

        for (file in allFiles) {
            val name = file.name ?: continue
            if (file.length() <= 0L) continue

            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = file.type.orEmpty().lowercase(Locale.US)

            val isVideo = ext in VIDEO_EXTENSIONS || mime.startsWith("video/")
            val isAudio = !isVideo && (ext in AUDIO_EXTENSIONS || mime.startsWith("audio/"))

            if (!isVideo && !isAudio) continue

            val durationMs = readDurationMs(file.uri)
            val item = RecordingItem(
                uri = file.uri,
                fileName = name,
                displayTitle = RecordingFileNameParser.parseDisplayTitle(name),
                direction = RecordingFileNameParser.parseDirection(name),
                lastModifiedMs = file.lastModified(),
                sizeBytes = file.length(),
                durationMs = durationMs,
                mimeType = file.type ?: if (isVideo) "video/mp4" else "audio/*",
                mediaKind = if (isVideo) MediaKind.VIDEO else MediaKind.AUDIO,
                isUploadedToDrive = file.uri.toString() in uploadedUris
            )

            if (isVideo) {
                videoItems.add(item)
            } else {
                audioItems.add(item)
            }
        }

        RecordingsLibrary(
            audioRecordings = audioItems.sortedByDescending { it.lastModifiedMs },
            videoRecordings = videoItems.sortedByDescending { it.lastModifiedMs }
        )
    }

    /** Extracts a lightweight scaled thumbnail frame for a video recording off the main thread. */
    suspend fun loadVideoThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    1_000_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    320,
                    320
                ) ?: retriever.getScaledFrameAtTime(
                    0L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    320,
                    320
                )
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Deletes a single audio or video recording file. */
    suspend fun deleteRecording(item: RecordingItem): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            DocumentFile.fromSingleUri(context, item.uri)?.delete() == true
        }.getOrDefault(false)
    }

    /** Renames a recording while preserving its file extension. */
    suspend fun renameRecording(item: RecordingItem, newBaseName: String): Boolean = withContext(Dispatchers.IO) {
        val sanitized = newBaseName.trim().replace('/', '_').replace('\\', '_')
        if (sanitized.isBlank()) return@withContext false
        val ext = item.fileName.substringAfterLast('.', "")
        val targetName = if (ext.isNotEmpty() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
            "$sanitized.$ext"
        } else {
            sanitized
        }
        runCatching {
            DocumentFile.fromSingleUri(context, item.uri)?.renameTo(targetName) == true
        }.getOrDefault(false)
    }

    private fun collectFilesRecursively(dir: DocumentFile, out: MutableList<DocumentFile>, maxDepth: Int) {
        if (maxDepth < 0) return
        val children = runCatching { dir.listFiles() }.getOrElse {
            AppLogger.w("Failed listing recording folder: ${dir.uri}", it)
            return
        }
        for (child in children) {
            if (child.isDirectory) {
                collectFilesRecursively(child, out, maxDepth - 1)
            } else if (child.isFile) {
                out.add(child)
            }
        }
    }

    private fun readDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
