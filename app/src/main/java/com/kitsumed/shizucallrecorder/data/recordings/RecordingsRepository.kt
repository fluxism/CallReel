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
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class RecordingsLibrary(
    val audioRecordings: List<RecordingItem> = emptyList(),
    val videoRecordings: List<RecordingItem> = emptyList()
) {
    val isEmpty: Boolean get() = audioRecordings.isEmpty() && videoRecordings.isEmpty()
}

/**
 * Pure media-classification helper used during SAF scans and unit tests.
 */
internal object RecordingMediaClassifier {
    private const val DIR_MIME_TYPE = "vnd.android.document/directory"
    private val AUDIO_EXTENSIONS = setOf("opus", "ogg", "m4a", "aac", "mp3", "wav", "amr", "3gp", "webm", "flac")
    private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov")

    fun isDirectoryMime(mimeType: String?): Boolean = mimeType == DIR_MIME_TYPE

    fun classify(fileName: String, mimeType: String?): MediaKind? {
        if (isDirectoryMime(mimeType)) return null
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeType.orEmpty().lowercase(Locale.US)
        if (ext in VIDEO_EXTENSIONS || mime.startsWith("video/")) return MediaKind.VIDEO
        if (ext in AUDIO_EXTENSIONS || mime.startsWith("audio/")) return MediaKind.AUDIO
        return null
    }
}

/**
 * Scans and manages saved audio and video recordings inside the user's SAF recording folder,
 * separating audio files and video files into dedicated lists for the Audio / Video tabs.
 *
 * Performance architecture:
 * 1. Persists a fast binary index cache ([RecordingsCacheStore]) for zero-spinner cold starts
 *    and cross-session duration reuse.
 * 2. Replaces `DocumentFile` (which incurs ~8 Binder IPC calls per file) with direct
 *    [DocumentsContract] child-document cursor projections (1 IPC call per directory).
 * 3. Decouples `MediaMetadataRetriever` duration extraction from folder scanning so lists
 *    appear immediately and durations resolve lazily / in bounded parallel batches.
 * 4. Persists scaled video thumbnails to a bounded JPEG disk cache ([VideoThumbnailDiskCache]).
 */
class RecordingsRepository(private val context: Context) {

    companion object {
        private const val MAX_SCAN_DEPTH = 4
        private const val INDEX_CACHE_FILE_NAME = "recordings_index_v1.bin"
        private const val VIDEO_THUMBS_DIR_NAME = "video_thumbs"

        private val CHILD_PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE
        )
    }

    private data class CachedDuration(
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val durationMs: Long
    ) {
        fun matches(sizeBytes: Long, lastModifiedMs: Long): Boolean {
            return durationMs >= 0L &&
                this.sizeBytes == sizeBytes &&
                this.lastModifiedMs == lastModifiedMs
        }
    }

    private val appContext = context.applicationContext
    private val preferences = AppPreferences(appContext)
    private val cacheStore = RecordingsCacheStore(File(appContext.cacheDir, INDEX_CACHE_FILE_NAME))
    private val thumbnailDiskCache = VideoThumbnailDiskCache(File(appContext.cacheDir, VIDEO_THUMBS_DIR_NAME))

    private val durationCache = ConcurrentHashMap<String, CachedDuration>()
    @Volatile
    private var durationCacheFolderUri: String? = null

    /**
     * Loads the last persisted library snapshot for the currently configured recording folder
     * without touching SAF. Returns `null` on cache miss or folder change.
     */
    suspend fun loadCachedLibrary(): RecordingsLibrary? = withContext(Dispatchers.IO) {
        val folderUri = preferences.getRecordingFolderUri()?.toString() ?: return@withContext null
        val snapshot = cacheStore.load(folderUri) ?: return@withContext null
        hydrateDurationCache(folderUri, snapshot.entries)

        val uploadedUris = preferences.getDriveUploadedUris()
        val audioItems = ArrayList<RecordingItem>(snapshot.entries.size)
        val videoItems = ArrayList<RecordingItem>()

        for (entry in snapshot.entries) {
            val item = RecordingItem(
                uri = entry.uriString.toUri(),
                fileName = entry.fileName,
                displayTitle = RecordingFileNameParser.parseDisplayTitle(entry.fileName),
                direction = RecordingFileNameParser.parseDirection(entry.fileName),
                lastModifiedMs = entry.lastModifiedMs,
                sizeBytes = entry.sizeBytes,
                durationMs = entry.durationMs,
                mimeType = entry.mimeType,
                mediaKind = entry.mediaKind,
                isUploadedToDrive = entry.uriString in uploadedUris
            )
            if (entry.mediaKind == MediaKind.VIDEO) {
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

    /**
     * Quickly scans the user's SAF recording folder using single-query [DocumentsContract]
     * projections (1 Binder IPC per directory, zero `MediaMetadataRetriever` calls).
     *
     * Unchanged files immediately reuse their cached `durationMs`; new or modified files start
     * with [RecordingItem.DURATION_UNKNOWN] so the UI renders immediately without waiting.
     */
    suspend fun scanLibraryFast(): RecordingsLibrary = withContext(Dispatchers.IO) {
        val folderUri = preferences.getRecordingFolderUri()
        if (folderUri == null) {
            clearInMemoryCache()
            cacheStore.clear()
            return@withContext RecordingsLibrary()
        }

        val folderUriString = folderUri.toString()
        ensureDurationCacheHydrated(folderUriString)

        val rootDocId = runCatching {
            if (DocumentsContract.isDocumentUri(appContext, folderUri)) {
                DocumentsContract.getDocumentId(folderUri)
            } else {
                DocumentsContract.getTreeDocumentId(folderUri)
            }
        }.getOrElse {
            AppLogger.w("Could not resolve SAF tree document ID for $folderUri", it)
            clearInMemoryCache()
            cacheStore.clear()
            return@withContext RecordingsLibrary()
        }

        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(folderUri, rootDocId)
        val uploadedUris = preferences.getDriveUploadedUris()

        val audioItems = ArrayList<RecordingItem>()
        val videoItems = ArrayList<RecordingItem>()
        val activeKeys = HashSet<String>()

        val queue = ArrayDeque<Pair<String, Int>>()
        val visitedDirs = HashSet<String>()
        queue.addLast(rootDocId to 0)
        visitedDirs.add(rootDocId)

        var rootScanSucceeded = false

        while (queue.isNotEmpty()) {
            val (dirDocId, depth) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootDocUri, dirDocId)
            val cursor = try {
                appContext.contentResolver.query(childrenUri, CHILD_PROJECTION, null, null, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.w("Failed listing recording folder: $childrenUri", e)
                if (depth == 0) {
                    clearInMemoryCache()
                    cacheStore.clear()
                    return@withContext RecordingsLibrary()
                }
                continue
            }

            if (cursor == null) {
                if (depth == 0) {
                    clearInMemoryCache()
                    cacheStore.clear()
                    return@withContext RecordingsLibrary()
                }
                continue
            }

            if (depth == 0) rootScanSucceeded = true

            cursor.use { c ->
                val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idIdx < 0) return@use

                while (c.moveToNext()) {
                    val childDocId = if (!c.isNull(idIdx)) c.getString(idIdx) else null
                    if (childDocId.isNullOrEmpty()) continue

                    val rawMime = if (mimeIdx >= 0 && !c.isNull(mimeIdx)) c.getString(mimeIdx) else null
                    if (RecordingMediaClassifier.isDirectoryMime(rawMime)) {
                        if (depth < MAX_SCAN_DEPTH && visitedDirs.add(childDocId)) {
                            queue.addLast(childDocId to (depth + 1))
                        }
                        continue
                    }

                    val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else null
                    if (name.isNullOrEmpty()) continue

                    val sizeBytes = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    if (sizeBytes <= 0L) continue

                    val mediaKind = RecordingMediaClassifier.classify(name, rawMime) ?: continue
                    val lastModifiedMs = if (modIdx >= 0 && !c.isNull(modIdx)) c.getLong(modIdx) else 0L
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(rootDocUri, childDocId)
                    val uriKey = fileUri.toString()
                    activeKeys.add(uriKey)

                    val cachedDuration = durationCache[uriKey]
                        ?.takeIf { it.matches(sizeBytes, lastModifiedMs) }
                        ?.durationMs
                        ?: RecordingItem.DURATION_UNKNOWN

                    val resolvedMime = rawMime?.takeIf { it.isNotBlank() }
                        ?: if (mediaKind == MediaKind.VIDEO) "video/mp4" else "audio/*"

                    val item = RecordingItem(
                        uri = fileUri,
                        fileName = name,
                        displayTitle = RecordingFileNameParser.parseDisplayTitle(name),
                        direction = RecordingFileNameParser.parseDirection(name),
                        lastModifiedMs = lastModifiedMs,
                        sizeBytes = sizeBytes,
                        durationMs = cachedDuration,
                        mimeType = resolvedMime,
                        mediaKind = mediaKind,
                        isUploadedToDrive = uriKey in uploadedUris
                    )

                    if (mediaKind == MediaKind.VIDEO) {
                        videoItems.add(item)
                    } else {
                        audioItems.add(item)
                    }
                }
            }
        }

        if (!rootScanSucceeded) {
            return@withContext RecordingsLibrary()
        }

        // Prune removed files from the in-memory duration cache.
        durationCache.keys.retainAll(activeKeys)

        val library = RecordingsLibrary(
            audioRecordings = audioItems.sortedByDescending { it.lastModifiedMs },
            videoRecordings = videoItems.sortedByDescending { it.lastModifiedMs }
        )

        persistSnapshotLocked(folderUriString, library)
        library
    }

    /**
     * Resolves a single recording's duration off the main thread, hitting the in-memory cache first
     * and falling back to [MediaMetadataRetriever].
     */
    suspend fun loadDurationMs(item: RecordingItem): Long = withContext(Dispatchers.IO) {
        val key = item.uri.toString()
        durationCache[key]
            ?.takeIf { it.matches(item.sizeBytes, item.lastModifiedMs) }
            ?.let { return@withContext it.durationMs }

        val durationMs = readDurationMs(item.uri)
        durationCache[key] = CachedDuration(item.sizeBytes, item.lastModifiedMs, durationMs)
        durationMs
    }

    /** Records an already-known duration (e.g., learned from `MediaPlayer`) in the duration cache. */
    fun rememberDuration(item: RecordingItem, durationMs: Long) {
        if (durationMs < 0L) return
        durationCache[item.uri.toString()] = CachedDuration(item.sizeBytes, item.lastModifiedMs, durationMs)
    }

    /** Persists the current in-memory library snapshot (including newly resolved durations) to disk. */
    suspend fun persistLibraryCache(library: RecordingsLibrary) = withContext(Dispatchers.IO) {
        val folderUriString = preferences.getRecordingFolderUri()?.toString() ?: return@withContext
        persistSnapshotLocked(folderUriString, library)
    }

    /**
     * Extracts or loads a disk-cached scaled thumbnail frame for a video recording off the main thread.
     */
    suspend fun loadVideoThumbnail(item: RecordingItem): Bitmap? = withContext(Dispatchers.IO) {
        val key = item.uri.toString()
        thumbnailDiskCache.get(key, item.sizeBytes, item.lastModifiedMs)?.let { return@withContext it }

        val retriever = MediaMetadataRetriever()
        val decoded = try {
            retriever.setDataSource(appContext, item.uri)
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
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }

        if (decoded != null) {
            thumbnailDiskCache.put(key, item.sizeBytes, item.lastModifiedMs, decoded)
        }
        decoded
    }

    /** Deletes a single audio or video recording file. */
    suspend fun deleteRecording(item: RecordingItem): Boolean = withContext(Dispatchers.IO) {
        val deleted = runCatching {
            DocumentsContract.deleteDocument(appContext.contentResolver, item.uri)
        }.getOrDefault(false)
        if (deleted) {
            val key = item.uri.toString()
            durationCache.remove(key)
            if (item.isVideo) {
                thumbnailDiskCache.remove(key, item.sizeBytes, item.lastModifiedMs)
            }
        }
        deleted
    }

    /** Renames a recording while preserving its file extension, returning the new URI on success. */
    suspend fun renameRecording(item: RecordingItem, newBaseName: String): Uri? = withContext(Dispatchers.IO) {
        val sanitized = newBaseName.trim().replace('/', '_').replace('\\', '_')
        if (sanitized.isBlank()) return@withContext null
        val ext = item.fileName.substringAfterLast('.', "")
        val targetName = if (ext.isNotEmpty() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
            "$sanitized.$ext"
        } else {
            sanitized
        }
        val renamedUri = runCatching {
            DocumentsContract.renameDocument(appContext.contentResolver, item.uri, targetName)
        }.getOrNull()

        if (renamedUri != null) {
            val oldKey = item.uri.toString()
            val newKey = renamedUri.toString()
            val existingDuration = durationCache.remove(oldKey)
                ?: if (item.hasDuration) CachedDuration(item.sizeBytes, item.lastModifiedMs, item.durationMs) else null
            if (existingDuration != null) {
                durationCache[newKey] = existingDuration
            }
            if (item.isVideo) {
                thumbnailDiskCache.remove(oldKey, item.sizeBytes, item.lastModifiedMs)
            }
        }
        renamedUri
    }

    private fun ensureDurationCacheHydrated(folderUriString: String) {
        if (durationCacheFolderUri == folderUriString) return
        val snapshot = cacheStore.load(folderUriString)
        if (snapshot != null) {
            hydrateDurationCache(folderUriString, snapshot.entries)
        } else {
            durationCache.clear()
            durationCacheFolderUri = folderUriString
        }
    }

    private fun hydrateDurationCache(folderUriString: String, entries: List<CachedRecordingEntry>) {
        if (durationCacheFolderUri != folderUriString) {
            durationCache.clear()
            durationCacheFolderUri = folderUriString
        }
        for (entry in entries) {
            if (entry.durationMs >= 0L) {
                durationCache.putIfAbsent(
                    entry.uriString,
                    CachedDuration(entry.sizeBytes, entry.lastModifiedMs, entry.durationMs)
                )
            }
        }
    }

    private fun clearInMemoryCache() {
        durationCache.clear()
        durationCacheFolderUri = null
    }

    private fun persistSnapshotLocked(folderUriString: String, library: RecordingsLibrary) {
        val total = library.audioRecordings.size + library.videoRecordings.size
        val entries = ArrayList<CachedRecordingEntry>(total)
        for (item in library.audioRecordings) {
            entries.add(item.toCachedEntry())
        }
        for (item in library.videoRecordings) {
            entries.add(item.toCachedEntry())
        }
        cacheStore.save(CachedLibrarySnapshot(folderUriString = folderUriString, entries = entries))
    }

    private fun RecordingItem.toCachedEntry(): CachedRecordingEntry {
        val uriKey = uri.toString()
        val bestDuration = if (durationMs >= 0L) {
            durationMs
        } else {
            durationCache[uriKey]?.takeIf { it.matches(sizeBytes, lastModifiedMs) }?.durationMs
                ?: RecordingItem.DURATION_UNKNOWN
        }
        return CachedRecordingEntry(
            uriString = uriKey,
            fileName = fileName,
            lastModifiedMs = lastModifiedMs,
            sizeBytes = sizeBytes,
            durationMs = bestDuration,
            mimeType = mimeType,
            mediaKind = mediaKind
        )
    }

    private fun readDurationMs(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
