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
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.data.recordings.RecordingsRepository
import com.kitsumed.shizucallrecorder.integrations.drive.GoogleDriveBackupManager
import com.kitsumed.shizucallrecorder.playback.PlaybackState
import com.kitsumed.shizucallrecorder.playback.RecordingPlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Owns the Audio & Video tabs, in-app waveform audio playback, video thumbnail loading,
 * and Google Drive backup state.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = AppPreferences(appContext)
    private val repository = RecordingsRepository(appContext)
    private val playerController = RecordingPlayerController(appContext, viewModelScope)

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

    init {
        refreshRecordings()
    }

    fun refreshRecordings() {
        _isDriveAutoUploadEnabled.value = preferences.isGoogleDriveAutoUploadEnabled()
        _autoRecordIncoming.value = preferences.isAutoRecordIncomingEnabled()
        _autoRecordOutgoing.value = preferences.isAutoRecordOutgoingEnabled()
        viewModelScope.launch {
            _isLoading.value = true
            val library = repository.loadLibrary()
            _audioRecordings.value = library.audioRecordings
            _videoRecordings.value = library.videoRecordings
            playerController.selectIfEmpty(library.audioRecordings.firstOrNull())
            _isLoading.value = false

            // Load video thumbnails asynchronously so list scrolling stays silky smooth.
            val existingThumbs = _videoThumbnails.value
            for (video in library.videoRecordings) {
                val key = video.uri.toString()
                if (key !in existingThumbs) {
                    launch {
                        repository.loadVideoThumbnail(video.uri)?.let { bmp ->
                            _videoThumbnails.update { it + (key to bmp) }
                        }
                    }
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
                playerController.onItemDeleted(item)
                refreshRecordings()
                _snackbarMessage.value = appContext.getString(R.string.general_deleted)
            } else {
                _snackbarMessage.value = appContext.getString(R.string.delete_recording_confirmation_failed)
            }
        }
    }

    fun renameRecording(item: RecordingItem, newBaseName: String) {
        viewModelScope.launch {
            val ok = repository.renameRecording(item, newBaseName)
            if (ok) {
                refreshRecordings()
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
                    refreshRecordings()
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

    fun onDriveAuthorizationActivityResult(resultOk: Boolean, data: Intent?) {
        val enableAuto = pendingEnableAutoUpload
        val pendingItem = pendingDriveUploadItem
        pendingEnableAutoUpload = false
        pendingDriveUploadItem = null

        if (!resultOk) {
            _snackbarMessage.value = appContext.getString(R.string.drive_auth_canceled_msg)
            return
        }

        val token = GoogleDriveBackupManager.extractAccessTokenFromIntent(appContext, data)
        if (token.isNullOrBlank()) {
            _snackbarMessage.value = appContext.getString(R.string.drive_auth_setup_hint)
            return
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
                        refreshRecordings()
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
        playerController.release()
        super.onCleared()
    }
}
