/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.ui.viewmodels

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recordings.PriorityBatchLoader
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.data.recordings.RecordingsLibrary
import com.kitsumed.shizucallrecorder.data.recordings.RecordingsRepository
import com.kitsumed.shizucallrecorder.integrations.drive.GoogleDriveBackupManager
import com.kitsumed.shizucallrecorder.playback.PlaybackState
import com.kitsumed.shizucallrecorder.playback.RecordingPlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Owns the Audio & Video tabs, in-app waveform audio playback, lazy video thumbnail loading,
 * cache-first recordings loading, progressive duration probing, and Google Drive backup state.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val MIN_AUTO_REFRESH_INTERVAL_MS = 500L
        private const val INITIAL_DURATION_PREFETCH_COUNT = 20
        private const val MAX_CONCURRENT_DURATION_PROBES = 4
        private const val DURATION_BATCH_FLUSH_MS = 45L
        private const val DURATION_CACHE_SAVE_THRESHOLD = 24
        private const val MAX_CONCURRENT_THUMBNAIL_DECODES = 2
        private const val MAX_MEMORY_THUMBNAILS = 60
    }

    private val appContext = application.applicationContext
    private val preferences = AppPreferences(appContext)
    private val repository = RecordingsRepository(appContext)
    private val playerController = RecordingPlayerController(
        context = appContext,
        scope = viewModelScope,
        onDurationResolved = { item, durationMs ->
            repository.rememberDuration(item, durationMs)
            applyResolvedDurations(mapOf(item.uri.toString() to durationMs))
            persistCurrentLibrary()
        }
    )

    private val _audioRecordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val audioRecordings: StateFlow<List<RecordingItem>> = _audioRecordings.asStateFlow()

    private val _videoRecordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val videoRecordings: StateFlow<List<RecordingItem>> = _videoRecordings.asStateFlow()

    private val _videoThumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val videoThumbnails: StateFlow<Map<String, Bitmap>> = _videoThumbnails.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isDriveAutoUploadEnabled = MutableStateFlow(preferences.isGoogleDriveAutoUploadEnabled())
    val isDriveAutoUploadEnabled: StateFlow<Boolean> = _isDriveAutoUploadEnabled.asStateFlow()

    private val _autoRecordIncoming = MutableStateFlow(preferences.isAutoRecordIncomingEnabled())
    val autoRecordIncoming: StateFlow<Boolean> = _autoRecordIncoming.asStateFlow()

    private val _autoRecordOutgoing = MutableStateFlow(preferences.isAutoRecordOutgoingEnabled())
    val autoRecordOutgoing: StateFlow<Boolean> = _autoRecordOutgoing.asStateFlow()

    private val _uploadingUri = MutableStateFlow<Uri?>(null)
    val uploadingUri: StateFlow<Uri?> = _uploadingUri.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val playbackState: StateFlow<PlaybackState> = playerController.state

    private var pendingDriveUploadItem: RecordingItem? = null
    private var pendingEnableAutoUpload: Boolean = false

    // Refresh coalescing & folder change tracking.
    private var refreshJob: Job? = null
    private var activeFolderUri: String? = null
    private var hasCompletedInitialScan: Boolean = false
    private var lastRefreshCompletedAtMs: Long = 0L

    // Bounded, priority-ordered duration probing.
    private val unsavedDurationsCount = AtomicInteger(0)
    private val persistLock = Any()
    private var cachePersistJob: Job? = null
    private val durationLoader = PriorityBatchLoader<RecordingItem, Long>(
        scope = viewModelScope,
        workerDispatcher = Dispatchers.IO,
        maxConcurrency = MAX_CONCURRENT_DURATION_PROBES,
        batchFlushIntervalMs = DURATION_BATCH_FLUSH_MS,
        keyOf = { it.uri.toString() },
        load = { item -> repository.loadDurationMs(item) },
        onBatchReady = { batch ->
            applyResolvedDurations(batch)
            if (unsavedDurationsCount.addAndGet(batch.size) >= DURATION_CACHE_SAVE_THRESHOLD) {
                persistCurrentLibrary()
            }
        },
        onWaveIdle = {
            if (unsavedDurationsCount.get() > 0) {
                persistCurrentLibrary()
            }
        }
    )

    // Lazy, bounded-concurrency, LRU-capped video thumbnails.
    private val thumbnailLock = Any()
    private val thumbnailLru = LinkedHashMap<String, Bitmap>(MAX_MEMORY_THUMBNAILS + 4, 0.75f, true)
    private val thumbnailInFlight = HashSet<String>()
    private val thumbnailJobs = HashMap<String, Job>()
    private val thumbnailSemaphore = Semaphore(MAX_CONCURRENT_THUMBNAIL_DECODES)

    init {
        refreshRecordings()
    }

    /**
     * Refreshes the recordings list using a two-stage strategy:
     * 1. Instant local cache hydration on cold start (zero spinner when cached).
     * 2. Fast single-query SAF scan with cached durations reused immediately, followed by
     *    non-blocking priority duration resolution for uncached items.
     */
    fun refreshRecordings(force: Boolean = false) {
        _isDriveAutoUploadEnabled.value = preferences.isGoogleDriveAutoUploadEnabled()
        _autoRecordIncoming.value = preferences.isAutoRecordIncomingEnabled()
        _autoRecordOutgoing.value = preferences.isAutoRecordOutgoingEnabled()

        val currentFolderUri = preferences.getRecordingFolderUri()?.toString()
        val folderChanged = hasCompletedInitialScan && currentFolderUri != activeFolderUri
        val nowMs = SystemClock.elapsedRealtime()

        if (!force && !folderChanged) {
            if (refreshJob?.isActive == true && currentFolderUri == activeFolderUri) {
                return
            }
            if (hasCompletedInitialScan &&
                currentFolderUri == activeFolderUri &&
                (nowMs - lastRefreshCompletedAtMs) < MIN_AUTO_REFRESH_INTERVAL_MS
            ) {
                return
            }
        }

        if (folderChanged) {
            durationLoader.cancelAll()
            cancelThumbnailLoads()
            clearMemoryThumbnails()
            _audioRecordings.value = emptyList()
            _videoRecordings.value = emptyList()
            hasCompletedInitialScan = false
        }

        activeFolderUri = currentFolderUri
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val hadItemsBefore = _audioRecordings.value.isNotEmpty() || _videoRecordings.value.isNotEmpty()

            // Stage 1: Instant local disk cache hydration (typically < 2 ms).
            if (!hadItemsBefore && !hasCompletedInitialScan) {
                val cached = repository.loadCachedLibrary()
                if (cached != null) {
                    _audioRecordings.value = cached.audioRecordings
                    _videoRecordings.value = cached.videoRecordings
                    playerController.selectIfEmpty(cached.audioRecordings.firstOrNull())
                    _isLoading.value = false
                } else {
                    _isLoading.value = true
                }
            }

            // Stage 2: Fast single-query SAF scan without blocking on MediaMetadataRetriever.
            val scanned = repository.scanLibraryFast()
            val mergedAudio = mergeKnownDurations(scanned.audioRecordings, _audioRecordings.value)
            val mergedVideo = mergeKnownDurations(scanned.videoRecordings, _videoRecordings.value)

            if (_audioRecordings.value != mergedAudio) {
                _audioRecordings.value = mergedAudio
            }
            if (_videoRecordings.value != mergedVideo) {
                _videoRecordings.value = mergedVideo
            }

            playerController.selectIfEmpty(mergedAudio.firstOrNull())
            val activeUri = playerController.state.value.activeItem?.uri
            if (activeUri != null) {
                mergedAudio.firstOrNull { it.uri == activeUri }?.let { playerController.updateActiveItem(it) }
            }

            pruneStaleThumbnails(mergedVideo)
            hasCompletedInitialScan = true
            lastRefreshCompletedAtMs = SystemClock.elapsedRealtime()
            _isLoading.value = false

            // Stage 3: Kick off duration probing for the top initial items so the first viewport
            // populates immediately even before Compose reports scroll visibility.
            val initialAudioNeeded = mergedAudio.take(INITIAL_DURATION_PREFETCH_COUNT).filter { !it.hasDuration }
            if (initialAudioNeeded.isNotEmpty()) {
                durationLoader.prioritize(initialAudioNeeded)
            } else if (mergedAudio.isEmpty()) {
                val initialVideoNeeded = mergedVideo.take(INITIAL_DURATION_PREFETCH_COUNT).filter { !it.hasDuration }
                if (initialVideoNeeded.isNotEmpty()) {
                    durationLoader.prioritize(initialVideoNeeded)
                }
            }
        }
    }

    /** Prioritizes asynchronous duration resolution for currently visible (and near-visible) rows. */
    fun prioritizeDurations(items: List<RecordingItem>) {
        val needed = items.filter { !it.hasDuration }
        if (needed.isNotEmpty()) {
            durationLoader.prioritize(needed)
        }
    }

    /** Lazily loads video thumbnails for visible cards on the Video tab with bounded concurrency and LRU memory cap. */
    fun requestVideoThumbnails(items: List<RecordingItem>) {
        if (items.isEmpty()) return
        for (video in items) {
            val key = video.uri.toString()
            val shouldStart = synchronized(thumbnailLock) {
                if (thumbnailLru.containsKey(key)) {
                    // Touch entry to refresh LRU recency.
                    thumbnailLru[key]
                    false
                } else {
                    thumbnailInFlight.add(key)
                }
            }
            if (!shouldStart) continue

            val job = viewModelScope.launch {
                var bitmap: Bitmap? = null
                try {
                    bitmap = thumbnailSemaphore.withPermit {
                        repository.loadVideoThumbnail(video)
                    }
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    val updatedSnapshot = synchronized(thumbnailLock) {
                        thumbnailInFlight.remove(key)
                        thumbnailJobs.remove(key)
                        if (bitmap != null) {
                            thumbnailLru[key] = bitmap
                            while (thumbnailLru.size > MAX_MEMORY_THUMBNAILS) {
                                val eldest = thumbnailLru.entries.firstOrNull()?.key ?: break
                                thumbnailLru.remove(eldest)
                            }
                            LinkedHashMap(thumbnailLru)
                        } else {
                            null
                        }
                    }
                    if (updatedSnapshot != null) {
                        _videoThumbnails.value = updatedSnapshot
                    }
                }
            }
            synchronized(thumbnailLock) {
                if (key in thumbnailInFlight) {
                    thumbnailJobs[key] = job
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    /** Enables or disables automatic call recording for both incoming and outgoing calls. */
    fun setRecordCallsEnabled(enabled: Boolean) {
        preferences.setAutoRecordIncomingEnabled(enabled)
        preferences.setAutoRecordOutgoingEnabled(enabled)
        _autoRecordIncoming.value = enabled
        _autoRecordOutgoing.value = enabled
        _snackbarMessage.value = appContext.getString(
            if (enabled) R.string.home_record_calls_enabled_msg else R.string.home_record_calls_disabled_msg
        )
    }

    // --- Audio Playback Controls ---

    fun playOrToggleAudio(item: RecordingItem) = playerController.playOrToggle(item)

    fun toggleAudioPlayPause() = playerController.togglePlayPause()

    fun pauseAudioIfPlaying() {
        if (playerController.state.value.isPlaying) {
            playerController.togglePlayPause()
        }
    }

    fun seekAudioToFraction(fraction: Float) = playerController.seekToFraction(fraction)

    fun skipAudioBackward15s() = playerController.seekBy(-15_000L)

    fun skipAudioForward15s() = playerController.seekBy(15_000L)

    // --- File Actions ---

    fun deleteRecording(item: RecordingItem) {
        viewModelScope.launch {
            val deleted = repository.deleteRecording(item)
            if (deleted) {
                val key = item.uri.toString()
                if (item.isVideo) {
                    _videoRecordings.update { list -> list.filterNot { it.uri == item.uri } }
                    removeThumbnailFromMemory(key)
                } else {
                    _audioRecordings.update { list -> list.filterNot { it.uri == item.uri } }
                }
                playerController.onItemDeleted(item)
                playerController.selectIfEmpty(_audioRecordings.value.firstOrNull())
                persistCurrentLibrary()
                _snackbarMessage.value = appContext.getString(R.string.general_deleted)
            } else {
                _snackbarMessage.value = appContext.getString(R.string.delete_recording_confirmation_failed)
            }
        }
    }

    fun renameRecording(item: RecordingItem, newBaseName: String) {
        viewModelScope.launch {
            val renamedUri = repository.renameRecording(item, newBaseName)
            if (renamedUri != null) {
                if (item.isVideo) {
                    removeThumbnailFromMemory(item.uri.toString())
                }
                refreshRecordings(force = true)
                _snackbarMessage.value = appContext.getString(R.string.home_recording_renamed)
            } else {
                _snackbarMessage.value = appContext.getString(R.string.home_recording_rename_failed)
            }
        }
    }

    // --- Google Drive Backup ---

    fun toggleGoogleDriveBackup(
        enabled: Boolean,
        onResolutionNeeded: (PendingIntent) -> Unit
    ) {
        if (!enabled) {
            preferences.setGoogleDriveAutoUploadEnabled(false)
            _isDriveAutoUploadEnabled.value = false
            _snackbarMessage.value = appContext.getString(R.string.drive_auto_backup_disabled_msg)
            return
        }

        viewModelScope.launch {
            when (val auth = GoogleDriveBackupManager.requestAuthorization(appContext)) {
                is GoogleDriveBackupManager.AuthOutcome.Authorized -> {
                    preferences.setGoogleDriveAutoUploadEnabled(true)
                    _isDriveAutoUploadEnabled.value = true
                    _snackbarMessage.value = appContext.getString(R.string.drive_auto_backup_enabled_msg)
                }
                is GoogleDriveBackupManager.AuthOutcome.NeedsResolution -> {
                    pendingEnableAutoUpload = true
                    onResolutionNeeded(auth.pendingIntent)
                }
                is GoogleDriveBackupManager.AuthOutcome.Failed -> {
                    preferences.setGoogleDriveAutoUploadEnabled(false)
                    _isDriveAutoUploadEnabled.value = false
                    _snackbarMessage.value = appContext.getString(R.string.drive_auth_setup_hint)
                }
            }
        }
    }

    fun uploadRecordingToDrive(
        item: RecordingItem,
        onResolutionNeeded: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _uploadingUri.value = item.uri
            when (val result = GoogleDriveBackupManager.uploadFile(appContext, item.uri, item.fileName, item.mimeType)) {
                is GoogleDriveBackupManager.UploadOutcome.Success -> {
                    _uploadingUri.value = null
                    markItemUploadedLocally(item)
                    _snackbarMessage.value = appContext.getString(R.string.drive_upload_success_msg, item.displayTitle)
                }
                is GoogleDriveBackupManager.UploadOutcome.NeedsAuthorization -> {
                    _uploadingUri.value = null
                    pendingDriveUploadItem = item
                    onResolutionNeeded(result.pendingIntent)
                }
                is GoogleDriveBackupManager.UploadOutcome.Failed -> {
                    _uploadingUri.value = null
                    GoogleDriveBackupManager.openSaveToDriveApp(appContext, item.uri, item.mimeType)
                }
            }
        }
    }

    fun onDriveAuthorizationActivityResult(resultCode: Int, data: Intent?) {
        val enableAuto = pendingEnableAutoUpload
        val pendingItem = pendingDriveUploadItem
        pendingEnableAutoUpload = false
        pendingDriveUploadItem = null

        val token = when (
            val parsed = GoogleDriveBackupManager.parseAuthorizationActivityResult(appContext, resultCode, data)
        ) {
            is GoogleDriveBackupManager.AuthActivityResult.Authorized -> parsed.accessToken
            is GoogleDriveBackupManager.AuthActivityResult.Canceled -> {
                _snackbarMessage.value = appContext.getString(R.string.drive_auth_canceled_msg)
                return
            }
            is GoogleDriveBackupManager.AuthActivityResult.Failed -> {
                if (pendingItem != null) {
                    GoogleDriveBackupManager.openSaveToDriveApp(appContext, pendingItem.uri, pendingItem.mimeType)
                } else {
                    _snackbarMessage.value = appContext.getString(R.string.drive_auth_setup_hint)
                }
                return
            }
        }

        if (enableAuto) {
            preferences.setGoogleDriveAutoUploadEnabled(true)
            _isDriveAutoUploadEnabled.value = true
            _snackbarMessage.value = appContext.getString(R.string.drive_auto_backup_enabled_msg)
        }

        if (pendingItem != null) {
            viewModelScope.launch {
                _uploadingUri.value = pendingItem.uri
                when (GoogleDriveBackupManager.uploadFile(appContext, pendingItem.uri, pendingItem.fileName, pendingItem.mimeType, token)) {
                    is GoogleDriveBackupManager.UploadOutcome.Success -> {
                        markItemUploadedLocally(pendingItem)
                        _snackbarMessage.value = appContext.getString(R.string.drive_upload_success_msg, pendingItem.displayTitle)
                    }
                    else -> {
                        GoogleDriveBackupManager.openSaveToDriveApp(appContext, pendingItem.uri, pendingItem.mimeType)
                    }
                }
                _uploadingUri.value = null
            }
        }
    }

    override fun onCleared() {
        durationLoader.cancelAll()
        cancelThumbnailLoads()
        playerController.release()
        super.onCleared()
    }

    // --- Internal helpers ---

    private fun applyResolvedDurations(batch: Map<String, Long>) {
        if (batch.isEmpty()) return

        var updatedActiveAudio: RecordingItem? = null
        val activeUriKey = playerController.state.value.activeItem?.uri?.toString()

        _audioRecordings.update { list ->
            var changed = false
            val next = list.map { item ->
                val key = item.uri.toString()
                val resolved = batch[key]
                if (resolved != null && item.durationMs != resolved) {
                    changed = true
                    val updated = item.copy(durationMs = resolved)
                    if (key == activeUriKey) updatedActiveAudio = updated
                    updated
                } else {
                    item
                }
            }
            if (changed) next else list
        }

        _videoRecordings.update { list ->
            var changed = false
            val next = list.map { item ->
                val resolved = batch[item.uri.toString()]
                if (resolved != null && item.durationMs != resolved) {
                    changed = true
                    item.copy(durationMs = resolved)
                } else {
                    item
                }
            }
            if (changed) next else list
        }

        updatedActiveAudio?.let { playerController.updateActiveItem(it) }
    }

    private fun mergeKnownDurations(
        scanned: List<RecordingItem>,
        existing: List<RecordingItem>
    ): List<RecordingItem> {
        if (scanned.isEmpty() || existing.isEmpty()) return scanned
        val knownByUri = HashMap<String, RecordingItem>(existing.size)
        for (item in existing) {
            if (item.hasDuration) {
                knownByUri[item.uri.toString()] = item
            }
        }
        if (knownByUri.isEmpty()) return scanned

        return scanned.map { item ->
            if (item.hasDuration) {
                item
            } else {
                val prev = knownByUri[item.uri.toString()]
                if (prev != null &&
                    prev.sizeBytes == item.sizeBytes &&
                    prev.lastModifiedMs == item.lastModifiedMs
                ) {
                    item.copy(durationMs = prev.durationMs)
                } else {
                    item
                }
            }
        }
    }

    private fun markItemUploadedLocally(item: RecordingItem) {
        if (item.isVideo) {
            _videoRecordings.update { list ->
                list.map { if (it.uri == item.uri) it.copy(isUploadedToDrive = true) else it }
            }
        } else {
            _audioRecordings.update { list ->
                list.map { if (it.uri == item.uri) it.copy(isUploadedToDrive = true) else it }
            }
        }
    }

    private fun persistCurrentLibrary() {
        unsavedDurationsCount.set(0)
        synchronized(persistLock) {
            cachePersistJob?.cancel()
            cachePersistJob = viewModelScope.launch {
                repository.persistLibraryCache(
                    RecordingsLibrary(
                        audioRecordings = _audioRecordings.value,
                        videoRecordings = _videoRecordings.value
                    )
                )
            }
        }
    }

    private fun pruneStaleThumbnails(videos: List<RecordingItem>) {
        val validKeys = videos.mapTo(HashSet(videos.size * 2)) { it.uri.toString() }
        val updatedSnapshot = synchronized(thumbnailLock) {
            val iterator = thumbnailLru.entries.iterator()
            var removed = false
            while (iterator.hasNext()) {
                if (iterator.next().key !in validKeys) {
                    iterator.remove()
                    removed = true
                }
            }
            if (removed) LinkedHashMap(thumbnailLru) else null
        }
        if (updatedSnapshot != null) {
            _videoThumbnails.value = updatedSnapshot
        }
    }

    private fun removeThumbnailFromMemory(key: String) {
        val updatedSnapshot = synchronized(thumbnailLock) {
            thumbnailJobs.remove(key)?.cancel()
            thumbnailInFlight.remove(key)
            if (thumbnailLru.remove(key) != null) LinkedHashMap(thumbnailLru) else null
        }
        if (updatedSnapshot != null) {
            _videoThumbnails.value = updatedSnapshot
        }
    }

    private fun clearMemoryThumbnails() {
        synchronized(thumbnailLock) {
            thumbnailLru.clear()
        }
        _videoThumbnails.value = emptyMap()
    }

    private fun cancelThumbnailLoads() {
        val jobs = synchronized(thumbnailLock) {
            val list = ArrayList(thumbnailJobs.values)
            thumbnailJobs.clear()
            thumbnailInFlight.clear()
            list
        }
        for (job in jobs) {
            job.cancel()
        }
    }
}
