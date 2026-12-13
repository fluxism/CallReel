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
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class TranscriptSegment(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class SavedTranscript(
    val uriString: String,
    val text: String,
    val segments: List<TranscriptSegment>,
    val modelName: String,
    val createdAtMs: Long
) {
    /** Formatted human-readable text with [MM:SS] timestamps when multiple segments exist. */
    fun formattedWithTimestamps(): String {
        if (segments.isEmpty()) return text
        if (segments.size == 1) return segments.first().text
        return segments.joinToString("\n\n") { seg ->
            "[${formatTimestamp(seg.startMs)}] ${seg.text}"
        }
    }

    companion object {
        fun formatTimestamp(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return "%02d:%02d".format(mins, secs)
        }
    }
}

/**
 * Local JSON persistence for on-device call transcripts (100% private, never leaves the device).
 */
class TranscriptStore private constructor(context: Context) {

    companion object {
        @Volatile
        private var instance: TranscriptStore? = null

        fun getInstance(context: Context): TranscriptStore {
            return instance ?: synchronized(this) {
                instance ?: TranscriptStore(context.applicationContext).also { instance = it }
            }
        }
    }

    private val dir = File(context.applicationContext.filesDir, "transcripts")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Any()
    private var initialLoadCompleted = false
    private val pendingSaves = HashMap<String, SavedTranscript>()
    private val pendingDeletes = HashSet<String>()

    private val _transcripts = MutableStateFlow<Map<String, SavedTranscript>>(emptyMap())
    val transcripts: StateFlow<Map<String, SavedTranscript>> = _transcripts.asStateFlow()

    init {
        ioScope.launch {
            loadAll()
        }
    }

    fun get(uri: Uri): SavedTranscript? = _transcripts.value[uri.toString()]

    fun save(transcript: SavedTranscript) {
        if (!dir.exists()) dir.mkdirs()
        val file = fileFor(transcript.uriString)
        val json = JSONObject().apply {
            put("uri", transcript.uriString)
            put("text", transcript.text)
            put("modelName", transcript.modelName)
            put("createdAtMs", transcript.createdAtMs)
            put("segments", JSONArray().apply {
                transcript.segments.forEach { seg ->
                    put(JSONObject().apply {
                        put("startMs", seg.startMs)
                        put("endMs", seg.endMs)
                        put("text", seg.text)
                    })
                }
            })
        }
        file.writeText(json.toString())
        synchronized(stateLock) {
            if (!initialLoadCompleted) {
                pendingDeletes.remove(transcript.uriString)
                pendingSaves[transcript.uriString] = transcript
            }
            _transcripts.value = _transcripts.value + (transcript.uriString to transcript)
        }
    }

    fun delete(uri: Uri) {
        val key = uri.toString()
        fileFor(key).delete()
        synchronized(stateLock) {
            if (!initialLoadCompleted) {
                pendingSaves.remove(key)
                pendingDeletes.add(key)
            }
            _transcripts.value = _transcripts.value - key
        }
    }

    private fun loadAll() {
        val loaded = HashMap<String, SavedTranscript>()
        if (dir.exists()) {
            dir.listFiles { f -> f.extension == "json" }?.forEach { file ->
                runCatching {
                    val obj = JSONObject(file.readText())
                    val uri = obj.getString("uri")
                    val text = obj.getString("text")
                    val modelName = obj.optString("modelName", ParakeetModelSpec.PARAKEET_TDT_V2_INT8.displayName)
                    val createdAtMs = obj.optLong("createdAtMs", file.lastModified())
                    val segArr = obj.optJSONArray("segments")
                    val segments = buildList {
                        if (segArr != null) {
                            for (i in 0 until segArr.length()) {
                                val s = segArr.getJSONObject(i)
                                add(TranscriptSegment(s.getLong("startMs"), s.getLong("endMs"), s.getString("text")))
                            }
                        }
                    }
                    loaded[uri] = SavedTranscript(uri, text, segments, modelName, createdAtMs)
                }
            }
        }
        synchronized(stateLock) {
            pendingDeletes.forEach { loaded.remove(it) }
            loaded.putAll(pendingSaves)
            pendingDeletes.clear()
            pendingSaves.clear()
            initialLoadCompleted = true
            _transcripts.value = loaded
        }
    }

    private fun fileFor(uriString: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(uriString.toByteArray())
        val hash = digest.joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$hash.json")
    }
}
