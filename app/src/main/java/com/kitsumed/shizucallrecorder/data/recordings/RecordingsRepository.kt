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
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Scans and manages saved audio and video recordings inside the user's SAF recording folder.
 */
class RecordingsRepository(private val context: Context) {

    companion object {
        private val AUDIO_EXTENSIONS = setOf("opus", "ogg", "m4a", "aac", "mp3", "wav", "amr", "3gp", "webm", "flac", "mkv")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm")
    }

    private val preferences = AppPreferences(context)

    /**
     * Loads all non-empty recordings sorted newest-first, pairing any sidecar `.mp4` video
     * files that share the same base filename.
     */
    suspend fun loadRecordings(): List<RecordingItem> = withContext(Dispatchers.IO) {
        val folderUri = preferences.getRecordingFolderUri() ?: return@withContext emptyList()
        val rootDir = DocumentFile.fromTreeUri(context, folderUri) ?: return@withContext emptyList()
        if (!rootDir.exists() || !rootDir.canRead()) return@withContext emptyList()

        val allFiles = mutableListOf<DocumentFile>()
        collectFilesRecursively(rootDir, allFiles, maxDepth = 4)

        val uploadedUris = preferences.getDriveUploadedUris()

        // Separate audio and video candidates by extension / MIME type.
        val videoByBase = mutableMapOf<String, DocumentFile>()
        val audioFiles = mutableListOf<DocumentFile>()

        for (file in allFiles) {
            val name = file.name ?: continue
            if (file.length() <= 0L) continue
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = file.type.orEmpty().lowercase(Locale.US)

            val isVideo = ext == "mp4" || mime.startsWith("video/")
            val isAudio = !isVideo && (ext in AUDIO_EXTENSIONS || mime.startsWith("audio/"))

            if (isVideo) {
                videoByBase[RecordingFileNameParser.stripExtension(name)] = file
            } else if (isAudio) {
                audioFiles.add(file)
            }
        }

        val items = mutableListOf<RecordingItem>()
        val matchedVideoBases = mutableSetOf<String>()

        for (audio in audioFiles) {
            val name = audio.name ?: continue
            val base = RecordingFileNameParser.stripExtension(name)
            val pairedVideo = videoByBase[base]
            if (pairedVideo != null) {
                matchedVideoBases.add(base)
            }
            val durationMs = readDurationMs(audio.uri)
            items.add(
                RecordingItem(
                    uri = audio.uri,
                    fileName = name,
                    displayTitle = RecordingFileNameParser.parseDisplayTitle(name),
                    direction = RecordingFileNameParser.parseDirection(name),
                    lastModifiedMs = audio.lastModified(),
                    sizeBytes = audio.length(),
                    durationMs = durationMs,
                    mimeType = audio.type ?: "audio/*",
                    pairedVideoUri = pairedVideo?.uri,
                    isUploadedToDrive = audio.uri.toString() in uploadedUris
                )
            )
        }

        // Also include standalone video recordings if the user deleted the audio file.
        for ((base, video) in videoByBase) {
            if (base in matchedVideoBases) continue
            val name = video.name ?: continue
            val durationMs = readDurationMs(video.uri)
            items.add(
                RecordingItem(
                    uri = video.uri,
                    fileName = name,
                    displayTitle = RecordingFileNameParser.parseDisplayTitle(name),
                    direction = RecordingFileNameParser.parseDirection(name),
                    lastModifiedMs = video.lastModified(),
                    sizeBytes = video.length(),
                    durationMs = durationMs,
                    mimeType = video.type ?: "video/mp4",
                    pairedVideoUri = video.uri,
                    isUploadedToDrive = video.uri.toString() in uploadedUris
                )
            )
        }

        items.sortedByDescending { it.lastModifiedMs }
    }

    /** Deletes a recording (and its paired video file, if any). */
    suspend fun deleteRecording(item: RecordingItem): Boolean = withContext(Dispatchers.IO) {
        val mainDeleted = runCatching {
            DocumentFile.fromSingleUri(context, item.uri)?.delete() == true
        }.getOrDefault(false)

        if (item.pairedVideoUri != null && item.pairedVideoUri != item.uri) {
            runCatching { DocumentFile.fromSingleUri(context, item.pairedVideoUri)?.delete() }
        }
        mainDeleted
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
