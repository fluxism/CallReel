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

import android.net.Uri
import com.kitsumed.shizucallrecorder.data.call.CallDirection
import java.util.Locale

enum class MediaKind { AUDIO, VIDEO }

/**
 * A saved audio or video recording discovered inside the user's SAF recording folder.
 */
data class RecordingItem(
    val uri: Uri,
    val fileName: String,
    val displayTitle: String,
    val direction: CallDirection?,
    val lastModifiedMs: Long,
    val sizeBytes: Long,
    val durationMs: Long,
    val mimeType: String,
    val mediaKind: MediaKind = MediaKind.AUDIO,
    val isUploadedToDrive: Boolean = false
) {
    companion object {
        /** Sentinel indicating duration metadata has not been probed yet. */
        const val DURATION_UNKNOWN: Long = -1L
    }

    val isVideo: Boolean get() = mediaKind == MediaKind.VIDEO
    val hasDuration: Boolean get() = durationMs >= 0L
}

/**
 * Pure filename & duration parser for displaying saved recordings cleanly in the UI.
 */
object RecordingFileNameParser {

    // Matches legacy leading timestamp: 20261204_142731.123-0500_in_+15551234567
    private val LEADING_DATE_REGEX = Regex("""^\d{8}_\d{6}(?:\.\d+)?(?:[+-]\d{4})?[_\-\s]*""")
    private val DIRECTION_PREFIX_REGEX = Regex("""^(in|out)[_\-\s]+""", RegexOption.IGNORE_CASE)
    // Matches new trailing timestamp + direction: _20261204_1427_in or _20261204_1427_out
    private val TRAILING_DATE_DIR_REGEX = Regex("""[_\-\s]+\d{8}[_\-\s]*\d{4}(?:\d{2})?(?:[_\-\s]+(in|out))?$""", RegexOption.IGNORE_CASE)
    private val TRAILING_DIR_REGEX = Regex("""[_\-\s]+(in|out)$""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    /** Extracts the call direction (`in` / `out`) if present in the filename. */
    fun parseDirection(fileName: String): CallDirection? {
        val base = stripExtension(fileName)
        val withoutDate = LEADING_DATE_REGEX.replaceFirst(base, "")
        val prefixMatch = DIRECTION_PREFIX_REGEX.find(withoutDate)
        val dirToken = prefixMatch?.groupValues?.getOrNull(1)
            ?: TRAILING_DIR_REGEX.find(base)?.groupValues?.getOrNull(1)
        return when (dirToken?.lowercase(Locale.US)) {
            "in" -> CallDirection.INCOMING
            "out" -> CallDirection.OUTGOING
            else -> when {
                base.contains("_in_", ignoreCase = true) -> CallDirection.INCOMING
                base.contains("_out_", ignoreCase = true) -> CallDirection.OUTGOING
                else -> null
            }
        }
    }

    /** Produces a clean human-friendly caller/title from a recording filename. */
    fun parseDisplayTitle(fileName: String): String {
        val base = stripExtension(fileName)
        val withoutLeadingDate = LEADING_DATE_REGEX.replaceFirst(base, "")
        val withoutPrefixDir = DIRECTION_PREFIX_REGEX.replaceFirst(withoutLeadingDate, "")
        val withoutTrailingMeta = TRAILING_DATE_DIR_REGEX.replaceFirst(withoutPrefixDir, "")
        val cleaned = withoutTrailingMeta
            .replace('_', ' ')
            .trim()
            .replace(MULTI_SPACE_REGEX, " ")

        return cleaned.ifBlank {
            base.ifBlank { "Unknown Call" }
        }
    }

    /** Strips the last file extension (e.g. `.opus`, `.m4a`, `.mp4`). */
    fun stripExtension(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0) fileName.substring(0, dot) else fileName
    }

    /** Formats milliseconds as `MM:SS` or `H:MM:SS`. */
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /** Formats [durationMs], or returns [placeholder] when duration has not been probed yet. */
    fun formatDurationOrPlaceholder(durationMs: Long, placeholder: String = "--:--"): String {
        return if (durationMs < 0L) placeholder else formatDuration(durationMs)
    }

    /** Formats byte sizes cleanly (e.g., `14.2 MB`, `820 KB`). */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    /** Deterministic pseudo-waveform bars in `[0.16f..1.0f]` derived from the filename so every clip has a unique, stable silhouette. */
    fun generateWaveformBars(seedKey: String, barCount: Int = 36): List<Float> {
        var state = seedKey.hashCode().toLong() and 0xFFFFFFFFL
        if (state == 0L) state = 0x5244B5L
        return List(barCount) { index ->
            state = (state xor (state shl 13)) and 0xFFFFFFFFL
            state = (state xor (state ushr 17)) and 0xFFFFFFFFL
            state = (state xor (state shl 5)) and 0xFFFFFFFFL
            val raw = (state % 100L).toFloat() / 100f
            val pos = index.toFloat() / (barCount - 1).coerceAtLeast(1)
            val envelope = 0.45f + 0.55f * kotlin.math.sin(pos * Math.PI).toFloat()
            (0.18f + raw * 0.82f * envelope).coerceIn(0.16f, 1f)
        }
    }
}
