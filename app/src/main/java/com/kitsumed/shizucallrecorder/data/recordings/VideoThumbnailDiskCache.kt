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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Lightweight bounded disk cache for scaled video recording thumbnails.
 *
 * Avoids spinning up hardware video decoders via `MediaMetadataRetriever` across app launches
 * when the user switches to the Video tab.
 */
class VideoThumbnailDiskCache(
    private val cacheDir: File,
    private val maxFiles: Int = 200
) {
    private val ioLock = Any()

    /** Loads a previously cached thumbnail for a video matching `(uriString, sizeBytes, lastModifiedMs)`. */
    fun get(uriString: String, sizeBytes: Long, lastModifiedMs: Long): Bitmap? = synchronized(ioLock) {
        val file = fileFor(uriString, sizeBytes, lastModifiedMs)
        if (!file.exists() || !file.isFile) return null
        val bitmap = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        if (bitmap != null) {
            runCatching { file.setLastModified(System.currentTimeMillis()) }
        } else {
            runCatching { file.delete() }
        }
        bitmap
    }

    /** Persists a scaled thumbnail JPEG atomically and prunes oldest entries past [maxFiles]. */
    fun put(uriString: String, sizeBytes: Long, lastModifiedMs: Long, bitmap: Bitmap) = synchronized(ioLock) {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
        val target = fileFor(uriString, sizeBytes, lastModifiedMs)
        val tmp = File(cacheDir, "${target.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                out.flush()
            }
            if (!tmp.renameTo(target)) {
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                }
            }
            pruneIfNeeded()
        } catch (_: Exception) {
            runCatching { tmp.delete() }
        }
    }

    /** Deletes any cached thumbnail for the specified recording fingerprint. */
    fun remove(uriString: String, sizeBytes: Long, lastModifiedMs: Long) = synchronized(ioLock) {
        runCatching { fileFor(uriString, sizeBytes, lastModifiedMs).delete() }
        Unit
    }

    private fun pruneIfNeeded() {
        val files = cacheDir.listFiles { f -> f.isFile && f.extension == "jpg" } ?: return
        if (files.size <= maxFiles) return
        files.sortBy { it.lastModified() }
        val toDelete = files.size - maxFiles
        for (i in 0 until toDelete) {
            runCatching { files[i].delete() }
        }
    }

    private fun fileFor(uriString: String, sizeBytes: Long, lastModifiedMs: Long): File {
        val key = "$uriString|$sizeBytes|$lastModifiedMs"
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        val hash = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(cacheDir, "$hash.jpg")
    }
}
