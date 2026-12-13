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

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure JVM-serializable metadata entry persisted by [RecordingsCacheStore].
 *
 * Uses raw strings instead of [android.net.Uri] so the binary index can be read/written in < 2ms
 * and fully unit-tested on the JVM without Android framework mocks.
 */
data class CachedRecordingEntry(
    val uriString: String,
    val fileName: String,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
    val durationMs: Long,
    val mimeType: String,
    val mediaKind: MediaKind
) {
    /** Returns true when this cached entry still matches the scanned file's size and mtime and holds a valid duration. */
    fun matchesDurationFor(sizeBytes: Long, lastModifiedMs: Long): Boolean {
        return durationMs >= 0L &&
            this.sizeBytes == sizeBytes &&
            this.lastModifiedMs == lastModifiedMs
    }
}

data class CachedLibrarySnapshot(
    val folderUriString: String,
    val entries: List<CachedRecordingEntry>
)

/**
 * Fast, atomic local binary cache for the scanned recordings list and resolved media durations.
 *
 * Enables instant (zero-spinner) cold startups for large libraries and prevents repeated
 * `MediaMetadataRetriever` probes on unchanged files across app launches.
 */
class RecordingsCacheStore(private val cacheFile: File) {

    companion object {
        private const val MAGIC: Int = 0x43524943 // "CRIC" (CallReel Index Cache)
        private const val FORMAT_VERSION: Int = 1
        private const val MAX_ENTRIES: Int = 100_000
        private const val MAX_STRING_BYTES: Int = 65_536
    }

    private val ioLock = Any()

    /**
     * Loads the cached snapshot if it exists, is valid, and matches [expectedFolderUri].
     * Returns `null` on cache miss, folder mismatch, or file corruption.
     */
    fun load(expectedFolderUri: String): CachedLibrarySnapshot? = synchronized(ioLock) {
        if (!cacheFile.exists() || !cacheFile.isFile) return null
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(cacheFile), 16_384)).use { input ->
                val magic = input.readInt()
                val version = input.readInt()
                if (magic != MAGIC || version != FORMAT_VERSION) {
                    return null
                }

                val folderUri = readUtf8(input)
                if (folderUri != expectedFolderUri) {
                    return null
                }

                val count = input.readInt()
                if (count < 0 || count > MAX_ENTRIES) {
                    return null
                }

                val entries = ArrayList<CachedRecordingEntry>(count)
                repeat(count) {
                    val uriString = readUtf8(input)
                    val fileName = readUtf8(input)
                    val lastModifiedMs = input.readLong()
                    val sizeBytes = input.readLong()
                    val durationMs = input.readLong()
                    val mimeType = readUtf8(input)
                    val kindByte = input.readByte().toInt()
                    val mediaKind = when (kindByte) {
                        0 -> MediaKind.AUDIO
                        1 -> MediaKind.VIDEO
                        else -> return null
                    }
                    entries.add(
                        CachedRecordingEntry(
                            uriString = uriString,
                            fileName = fileName,
                            lastModifiedMs = lastModifiedMs,
                            sizeBytes = sizeBytes,
                            durationMs = durationMs,
                            mimeType = mimeType,
                            mediaKind = mediaKind
                        )
                    )
                }

                CachedLibrarySnapshot(folderUriString = folderUri, entries = entries)
            }
        } catch (_: Exception) {
            runCatching { cacheFile.delete() }
            null
        }
    }

    /**
     * Atomically writes [snapshot] to disk via a sibling temp file + rename.
     */
    fun save(snapshot: CachedLibrarySnapshot) = synchronized(ioLock) {
        val parent = cacheFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val tmpFile = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(tmpFile), 16_384)).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(FORMAT_VERSION)
                writeUtf8(out, snapshot.folderUriString)
                out.writeInt(snapshot.entries.size)
                for (entry in snapshot.entries) {
                    writeUtf8(out, entry.uriString)
                    writeUtf8(out, entry.fileName)
                    out.writeLong(entry.lastModifiedMs)
                    out.writeLong(entry.sizeBytes)
                    out.writeLong(entry.durationMs)
                    writeUtf8(out, entry.mimeType)
                    out.writeByte(if (entry.mediaKind == MediaKind.VIDEO) 1 else 0)
                }
                out.flush()
            }
            if (!tmpFile.renameTo(cacheFile)) {
                if (cacheFile.exists()) cacheFile.delete()
                if (!tmpFile.renameTo(cacheFile)) {
                    tmpFile.copyTo(cacheFile, overwrite = true)
                    tmpFile.delete()
                }
            }
        } catch (_: Exception) {
            runCatching { tmpFile.delete() }
        }
    }

    /** Removes any persisted cache file. */
    fun clear() = synchronized(ioLock) {
        runCatching { cacheFile.delete() }
        Unit
    }

    private fun writeUtf8(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readUtf8(input: DataInputStream): String {
        val len = input.readInt()
        if (len < 0 || len > MAX_STRING_BYTES) {
            throw IllegalStateException("Invalid cached string length: $len")
        }
        if (len == 0) return ""
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return String(bytes, StandardCharsets.UTF_8)
    }
}
