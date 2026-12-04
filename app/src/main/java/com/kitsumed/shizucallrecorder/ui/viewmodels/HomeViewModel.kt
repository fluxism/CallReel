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
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recordings.CallGroupItem
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.data.recordings.RecordingsRepository
import com.kitsumed.shizucallrecorder.integrations.drive.GoogleDriveBackupManager
import com.kitsumed.shizucallrecorder.playback.PlaybackState
import com.kitsumed.shizucallrecorder.playback.RecordingPlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns the Recordings & Calls home experience, in-app waveform audio playback,
 * and Google Drive backup state.
 */
class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = AppPreferences(appContext)
    private val repository = RecordingsRepository(appContext)
    private val playerController = RecordingPlayerController(appContext, viewModelScope)

    private val _recordings = MutableStateFlow<List<RecordingItem>>(emptyList())
    val recordings: StateFlow<List<RecordingItem>> = _recordings.asStateFlow()

    private val _callGroups = MutableStateFlow<List<CallGroupItem>>(emptyList())
    val callGroups: StateFlow<List<CallGroupItem>> = _callGroups.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isDriveAutoUploadEnabled = MutableStateFlow(preferences.isGoogleDriveAutoUploadEnabled())
    val isDriveAutoUploadEnabled: StateFlow<Boolean> = _isDriveAutoUploadEnabled.asStateFlow()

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
        viewModelScope.launch {
            _isLoading.value = true
            val list = repository.loadRecordings()
            _recordings.value = list
            _callGroups.value = buildCallGroups(list)
            playerController.selectIfEmpty(list.firstOrNull())
            _isLoading.value = false
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    // --- Playback Controls ---

    fun playOrToggle(item: RecordingItem) = playerController.playOrToggle(item)

    fun togglePlayPause() = playerController.togglePlayPause()

    fun seekToFraction(fraction: Float) = playerController.seekToFraction(fraction)

    fun skipBackward15s() = playerController.seekBy(-15_000L)

    fun skipForward15s() = playerController.seekBy(15_000L)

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

    /**
     * Toggles the "Save to Google Drive" switch. When turning ON, requests Google Drive `drive.file`
     * authorization (launching [onResolutionNeeded] if user consent is required).
     */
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

    /** Uploads a specific recording to Google Drive, falling back cleanly to the Google Drive app share sheet if OAuth isn't available. */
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
                    // Fall back immediately to the native Google Drive app Save sheet so saving always works.
                    GoogleDriveBackupManager.openSaveToDriveApp(appContext, item.uri, item.mimeType)
                }
            }
        }
    }

    /** Completes a pending Drive toggle or upload after the user finishes Google's consent activity. */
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

    private fun buildCallGroups(list: List<RecordingItem>): List<CallGroupItem> {
        return list
            .groupBy { it.displayTitle }
            .map { (title, items) ->
                val sorted = items.sortedByDescending { it.lastModifiedMs }
                CallGroupItem(
                    displayTitle = title,
                    latestRecording = sorted.first(),
                    recordingCount = sorted.size,
                    totalDurationMs = sorted.sumOf { it.durationMs },
                    videoCount = sorted.count { it.hasVideo },
                    recordings = sorted
                )
            }
            .sortedByDescending { it.latestRecording.lastModifiedMs }
    }

    override fun onCleared() {
        playerController.release()
        super.onCleared()
    }
}
