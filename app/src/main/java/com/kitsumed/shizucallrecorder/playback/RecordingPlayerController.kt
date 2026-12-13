/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Snapshot of active recording playback for the bottom waveform player dock.
 */
data class PlaybackState(
    val activeItem: RecordingItem? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Lightweight in-app audio player backed by Android's [MediaPlayer], supporting
 * play/pause, waveform scrubbing, and +/- 15-second skip controls.
 */
class RecordingPlayerController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onDurationResolved: (RecordingItem, Long) -> Unit = { _, _ -> }
) {
    private var mediaPlayer: MediaPlayer? = null
    private var tickerJob: Job? = null

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Selects [item] without starting playback immediately (e.g., to preview waveform). */
    fun selectIfEmpty(item: RecordingItem?) {
        if (_state.value.activeItem == null && item != null) {
            _state.update {
                it.copy(
                    activeItem = item,
                    positionMs = 0L,
                    durationMs = item.durationMs.coerceAtLeast(0L),
                    isPlaying = false,
                    errorMessage = null
                )
            }
        }
    }

    /** Updates metadata (e.g. asynchronously resolved duration) when [updated] is the active track. */
    fun updateActiveItem(updated: RecordingItem) {
        _state.update { current ->
            if (current.activeItem?.uri != updated.uri) return@update current
            val nextDuration = if (current.durationMs > 0L) {
                current.durationMs
            } else {
                updated.durationMs.coerceAtLeast(0L)
            }
            current.copy(activeItem = updated, durationMs = nextDuration)
        }
    }

    /** Plays [item], or toggles play/pause if [item] is already loaded. */
    fun playOrToggle(item: RecordingItem) {
        val current = _state.value.activeItem
        if (current?.uri == item.uri && mediaPlayer != null) {
            togglePlayPause()
            return
        }
        startNewTrack(item)
    }

    /** Toggles play/pause on the currently selected track. */
    fun togglePlayPause() {
        val active = _state.value.activeItem ?: return
        val player = mediaPlayer
        if (player == null) {
            startNewTrack(active)
            return
        }

        runCatching {
            if (player.isPlaying) {
                player.pause()
                stopTicker()
                _state.update { it.copy(isPlaying = false, positionMs = player.currentPosition.toLong()) }
            } else {
                player.start()
                startTicker()
                _state.update { it.copy(isPlaying = true, errorMessage = null) }
            }
        }.onFailure {
            AppLogger.w("Failed toggling MediaPlayer playback", it)
            startNewTrack(active)
        }
    }

    /** Seeks to an exact position in milliseconds. */
    fun seekTo(positionMs: Long) {
        val player = mediaPlayer ?: return
        val duration = _state.value.durationMs.coerceAtLeast(0L)
        val clamped = positionMs.coerceIn(0L, duration)
        runCatching {
            player.seekTo(clamped.toInt())
            _state.update { it.copy(positionMs = clamped) }
        }
    }

    /** Seeks to a normalized fraction in `[0f..1f]` (used when tapping the waveform). */
    fun seekToFraction(fraction: Float) {
        val active = _state.value.activeItem ?: return
        val clampedFraction = fraction.coerceIn(0f, 1f)
        val duration = _state.value.durationMs.coerceAtLeast(active.durationMs.coerceAtLeast(0L))
        if (mediaPlayer == null) {
            if (duration > 0L) {
                startNewTrack(active, initialPositionMs = (duration * clampedFraction).toLong())
            } else {
                startNewTrack(active, initialFraction = clampedFraction)
            }
        } else if (duration > 0L) {
            seekTo((duration * clampedFraction).toLong())
        }
    }

    /** Skips forward or backward by [deltaMs] (e.g., `-15_000L` or `+15_000L`). */
    fun seekBy(deltaMs: Long) {
        val currentPos = mediaPlayer?.let { runCatching { it.currentPosition.toLong() }.getOrNull() }
            ?: _state.value.positionMs
        seekTo(currentPos + deltaMs)
    }

    /** Stops playback if the deleted track was currently active. */
    fun onItemDeleted(deletedItem: RecordingItem) {
        if (_state.value.activeItem?.uri == deletedItem.uri) {
            releasePlayer()
            _state.value = PlaybackState()
        }
    }

    fun release() {
        releasePlayer()
    }

    private fun startNewTrack(
        item: RecordingItem,
        initialPositionMs: Long = 0L,
        initialFraction: Float? = null
    ) {
        releasePlayer()
        try {
            var resolvedSeekMs = initialPositionMs
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(context, item.uri)
                prepare()
                val preparedDuration = duration.toLong().coerceAtLeast(0L)
                if (initialFraction != null && preparedDuration > 0L) {
                    resolvedSeekMs = (preparedDuration * initialFraction.coerceIn(0f, 1f)).toLong()
                }
                if (resolvedSeekMs > 0L && preparedDuration > 0L) {
                    seekTo(resolvedSeekMs.toInt().coerceIn(0, duration))
                }
                setOnCompletionListener {
                    stopTicker()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            positionMs = 0L
                        )
                    }
                    runCatching { seekTo(0) }
                }
                setOnErrorListener { _, what, extra ->
                    AppLogger.w("MediaPlayer playback error: what=$what extra=$extra")
                    stopTicker()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            errorMessage = "Unable to play this recording format on this device."
                        )
                    }
                    true
                }
                start()
            }

            mediaPlayer = player
            val preparedDuration = player.duration.toLong().takeIf { it > 0L }
            val resolvedDuration = preparedDuration ?: item.durationMs.coerceAtLeast(0L)
            if (preparedDuration != null && !item.hasDuration) {
                onDurationResolved(item, preparedDuration)
            }
            _state.value = PlaybackState(
                activeItem = if (preparedDuration != null && !item.hasDuration) item.copy(durationMs = preparedDuration) else item,
                isPlaying = true,
                positionMs = resolvedSeekMs.coerceIn(0L, resolvedDuration),
                durationMs = resolvedDuration,
                errorMessage = null
            )
            startTicker()
        } catch (e: Exception) {
            AppLogger.e("Could not start playback for ${item.fileName}", e)
            releasePlayer()
            _state.value = PlaybackState(
                activeItem = item,
                isPlaying = false,
                positionMs = 0L,
                durationMs = item.durationMs.coerceAtLeast(0L),
                errorMessage = "Could not play recording. Try opening it in an external player."
            )
        }
    }

    private fun startTicker() {
        stopTicker()
        tickerJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                _state.update { it.copy(positionMs = pos) }
                delay(120L)
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun releasePlayer() {
        stopTicker()
        mediaPlayer?.let { player ->
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
        }
        mediaPlayer = null
    }
}
