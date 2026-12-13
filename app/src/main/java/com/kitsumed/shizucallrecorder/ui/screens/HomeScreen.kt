/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.billing.BillingManager
import com.kitsumed.shizucallrecorder.billing.ProEntitlement
import com.kitsumed.shizucallrecorder.billing.SubscriptionTier
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recordings.RecordingFileNameParser
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import com.kitsumed.shizucallrecorder.playback.PlaybackState
import com.kitsumed.shizucallrecorder.system.openShizukuManager
import com.kitsumed.shizucallrecorder.transcription.TranscriptionManager
import com.kitsumed.shizucallrecorder.ui.common.CallReelLogoMark
import com.kitsumed.shizucallrecorder.ui.viewmodels.HomeViewModel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class HomeTab { AUDIO, VIDEO }

/**
 * Primary CallReel screen modeled after the CallReel studio mockup:
 * connected CR header + settings gear, Audio / Video segmented pill tabs,
 * Save to Google Drive toggle, interactive audio waveform player dock, and built-in video player.
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    openProUpgradeRequested: Boolean = false,
    onProUpgradeRequestConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context) }
    val billingManager = remember(context) { BillingManager.getInstance(context) }
    val proState by billingManager.proState.collectAsState()
    val transcriptionManager = remember(context) { TranscriptionManager.getInstance(context) }
    val transcripts by transcriptionManager.transcripts.collectAsState()

    val audioRecordings by viewModel.audioRecordings.collectAsState()
    val videoRecordings by viewModel.videoRecordings.collectAsState()
    val videoThumbnails by viewModel.videoThumbnails.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val playbackState by viewModel.playbackState.collectAsState()
    val autoRecordIncoming by viewModel.autoRecordIncoming.collectAsState()
    val autoRecordOutgoing by viewModel.autoRecordOutgoing.collectAsState()
    val uploadingUri by viewModel.uploadingUri.collectAsState()
    val snackbarMessage by viewModel.snackbarMessage.collectAsState()

    var selectedTab by remember { mutableStateOf(HomeTab.AUDIO) }
    var showSettingsHint by remember { mutableStateOf(!preferences.hasSeenSettingsHint()) }
    var showProUpgradeDialog by remember { mutableStateOf(false) }
    var upgradeInitialTier by remember { mutableStateOf(SubscriptionTier.PRO) }
    var showSearchBar by remember { mutableStateOf(false) }
    var playingVideoItem by remember { mutableStateOf<RecordingItem?>(null) }
    var transcribingItem by remember { mutableStateOf<RecordingItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<RecordingItem?>(null) }
    var pendingRenameItem by remember { mutableStateOf<RecordingItem?>(null) }
    var shizukuInstalled by remember { mutableStateOf(ShizukuConnectionManager.isInstalled(context)) }
    var shizukuAvailable by remember { mutableStateOf(ShizukuConnectionManager.isAvailable()) }
    val showShizukuAlert = !shizukuAvailable && (
        !shizukuInstalled || !preferences.isShizukuAutoManageEnabled() || preferences.getShizukuAuthKey().isBlank()
    )

    fun openUpgradeModal(preferredTier: SubscriptionTier) {
        billingManager.clearFeedback()
        upgradeInitialTier = preferredTier
        showProUpgradeDialog = true
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveAuthorizationActivityResult(
            resultCode = result.resultCode,
            data = result.data
        )
    }

    DisposableEffect(context) {
        val refreshShizuku = {
            shizukuInstalled = ShizukuConnectionManager.isInstalled(context)
            shizukuAvailable = ShizukuConnectionManager.isAvailable()
        }
        val binderReceivedListener = Shizuku.OnBinderReceivedListener { refreshShizuku() }
        val binderDeadListener = Shizuku.OnBinderDeadListener { refreshShizuku() }
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        onDispose {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshRecordings()
        shizukuInstalled = ShizukuConnectionManager.isInstalled(context)
        shizukuAvailable = ShizukuConnectionManager.isAvailable()
    }

    LaunchedEffect(openProUpgradeRequested) {
        if (openProUpgradeRequested) {
            openUpgradeModal(SubscriptionTier.PRO)
            onProUpgradeRequestConsumed()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    val filteredAudio = remember(audioRecordings, searchQuery, transcripts) {
        if (searchQuery.isBlank()) {
            audioRecordings
        } else {
            val q = searchQuery.trim()
            audioRecordings.filter {
                it.displayTitle.contains(q, ignoreCase = true) ||
                    it.fileName.contains(q, ignoreCase = true) ||
                    transcripts[it.uri.toString()]?.text?.contains(q, ignoreCase = true) == true
            }
        }
    }

    val filteredVideo = remember(videoRecordings, searchQuery, transcripts) {
        if (searchQuery.isBlank()) {
            videoRecordings
        } else {
            val q = searchQuery.trim()
            videoRecordings.filter {
                it.displayTitle.contains(q, ignoreCase = true) ||
                    it.fileName.contains(q, ignoreCase = true) ||
                    transcripts[it.uri.toString()]?.text?.contains(q, ignoreCase = true) == true
            }
        }
    }

    val hasAnyRecordings = audioRecordings.isNotEmpty() || videoRecordings.isNotEmpty()

    val audioListState = rememberLazyListState()
    val videoListState = rememberLazyListState()
    val currentFilteredAudio by rememberUpdatedState(filteredAudio)
    val currentFilteredVideo by rememberUpdatedState(filteredVideo)

    // Prioritize duration extraction only for visible (+ small lookahead) audio rows.
    LaunchedEffect(selectedTab, audioListState) {
        if (selectedTab != HomeTab.AUDIO) return@LaunchedEffect
        snapshotFlow {
            val list = currentFilteredAudio
            if (list.isEmpty()) return@snapshotFlow emptyList()
            val visible = audioListState.layoutInfo.visibleItemsInfo
            val start = ((visible.firstOrNull()?.index ?: 0) - 2).coerceAtLeast(0)
            val end = ((visible.lastOrNull()?.index ?: 15) + 8).coerceAtMost(list.lastIndex)
            if (start > end) return@snapshotFlow emptyList()
            buildList {
                for (idx in start..end) {
                    val item = list[idx]
                    if (!item.hasDuration) add(item)
                }
            }
        }
            .distinctUntilChangedBy { items -> items.map { it.uri } }
            .collect { needed ->
                if (needed.isNotEmpty()) {
                    viewModel.prioritizeDurations(needed)
                }
            }
    }

    // Lazily load video durations and thumbnails only when the Video tab is active and cards are near the viewport.
    LaunchedEffect(selectedTab, videoListState) {
        if (selectedTab != HomeTab.VIDEO) return@LaunchedEffect
        snapshotFlow {
            val list = currentFilteredVideo
            if (list.isEmpty()) return@snapshotFlow emptyList()
            val visible = videoListState.layoutInfo.visibleItemsInfo
            val start = ((visible.firstOrNull()?.index ?: 0) - 2).coerceAtLeast(0)
            val end = ((visible.lastOrNull()?.index ?: 10) + 6).coerceAtMost(list.lastIndex)
            if (start > end) return@snapshotFlow emptyList()
            list.subList(start, end + 1).toList()
        }
            .distinctUntilChangedBy { items -> items.map { it.uri to it.hasDuration } }
            .collect { window ->
                if (window.isNotEmpty()) {
                    viewModel.prioritizeDurations(window)
                    viewModel.requestVideoThumbnails(window)
                }
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (selectedTab == HomeTab.AUDIO && playbackState.activeItem != null) {
                WaveformPlayerDock(
                    playbackState = playbackState,
                    onTogglePlayPause = viewModel::toggleAudioPlayPause,
                    onSeekFraction = viewModel::seekAudioToFraction,
                    onSkipBack15 = viewModel::skipAudioBackward15s,
                    onSkipForward15 = viewModel::skipAudioForward15s
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
            // Top bar matching mockup: CR CallReel + Pro pill + Search + Settings gear
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CallReelLogoMark(
                        width = 34.dp,
                        height = 22.dp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        onClick = { openUpgradeModal(SubscriptionTier.PRO) },
                        shape = RoundedCornerShape(50),
                        color = if (proState.hasPlusAccess) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Text(
                            text = when (proState.tier) {
                                SubscriptionTier.PRO -> stringResource(R.string.pro_badge_short)
                                SubscriptionTier.PLUS -> stringResource(R.string.plus_badge_short)
                                SubscriptionTier.FREE -> stringResource(R.string.pro_free_badge_short, ProEntitlement.FREE_RECORDING_LIMIT_HOURS)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (proState.hasPlusAccess) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasAnyRecordings) {
                        IconButton(onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) viewModel.setSearchQuery("")
                        }) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.home_search_recordings),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    IconButton(onClick = {
                        if (showSettingsHint) {
                            preferences.setSettingsHintSeen(true)
                            showSettingsHint = false
                        }
                        onOpenSettings()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.general_settings),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            // Segmented Pill Tabs: Audio | Video
            SegmentedMediaTabs(
                selectedTab = selectedTab,
                audioCount = audioRecordings.size,
                videoCount = videoRecordings.size,
                onSelectTab = { selectedTab = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Optional Search Bar
            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = { Text(stringResource(R.string.home_search_hint)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            // Show an unmistakable alert banner if Shizuku is missing or stopped.
            if (showShizukuAlert) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (!shizukuInstalled) R.string.home_shizuku_alert_not_installed_title
                                    else R.string.home_shizuku_alert_not_running_title
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_shizuku_alert_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = { context.openShizukuManager() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(
                                    if (!shizukuInstalled) R.string.permission_shizuku_install
                                    else R.string.permission_shizuku_open
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Record calls quick toggle card
            RecordCallsToggleCard(
                incomingEnabled = autoRecordIncoming,
                outgoingEnabled = autoRecordOutgoing,
                onCheckedChange = { wantEnabled ->
                    viewModel.setRecordCallsEnabled(wantEnabled)
                    if (wantEnabled && showSettingsHint) {
                        preferences.setSettingsHintSeen(true)
                        showSettingsHint = false
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Main Content List
            if (isLoading && !hasAnyRecordings) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else if (selectedTab == HomeTab.AUDIO) {
                if (filteredAudio.isEmpty()) {
                    EmptyMediaState(
                        isVideoTab = false,
                        isFiltered = searchQuery.isNotBlank(),
                        onRefresh = { viewModel.refreshRecordings(force = true) },
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    LazyColumn(
                        state = audioListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                    ) {
                        items(
                            items = filteredAudio,
                            key = { it.uri.toString() },
                            contentType = { "audio_row" }
                        ) { item ->
                            val isSelected = playbackState.activeItem?.uri == item.uri
                            val isPlayingThis = isSelected && playbackState.isPlaying
                            val isUploading = uploadingUri == item.uri
                            val hasTranscript = transcripts.containsKey(item.uri.toString())

                            AudioRecordingRow(
                                item = item,
                                isSelected = isSelected,
                                isPlaying = isPlayingThis,
                                isUploading = isUploading,
                                hasTranscript = hasTranscript,
                                hasPlusAccess = proState.hasPlusAccess,
                                hasProAccess = proState.hasProAccess,
                                onPlayClick = { viewModel.playOrToggleAudio(item) },
                                onTranscribeClick = {
                                    if (proState.hasProAccess) {
                                        transcribingItem = item
                                    } else {
                                        openUpgradeModal(SubscriptionTier.PRO)
                                    }
                                },
                                onShareClick = { shareRecording(context, item) },
                                onUploadDriveClick = {
                                    if (!proState.hasPlusAccess) {
                                        openUpgradeModal(SubscriptionTier.PLUS)
                                    } else {
                                        viewModel.uploadRecordingToDrive(item) { pendingIntent ->
                                            driveAuthLauncher.launch(IntentSenderRequest.Builder(pendingIntent).build())
                                        }
                                    }
                                },
                                onRenameClick = { pendingRenameItem = item },
                                onDeleteClick = { pendingDeleteItem = item }
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                thickness = 0.75.dp
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            } else {
                // Video Tab
                if (filteredVideo.isEmpty()) {
                    EmptyMediaState(
                        isVideoTab = true,
                        isFiltered = searchQuery.isNotBlank(),
                        onRefresh = { viewModel.refreshRecordings(force = true) },
                        onOpenSettings = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    )
                } else {
                    LazyColumn(
                        state = videoListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = filteredVideo,
                            key = { it.uri.toString() },
                            contentType = { "video_card" }
                        ) { item ->
                            val thumb = videoThumbnails[item.uri.toString()]
                            val isUploading = uploadingUri == item.uri
                            val hasTranscript = transcripts.containsKey(item.uri.toString())

                            VideoRecordingCard(
                                item = item,
                                thumbnail = thumb,
                                isUploading = isUploading,
                                hasTranscript = hasTranscript,
                                hasPlusAccess = proState.hasPlusAccess,
                                hasProAccess = proState.hasProAccess,
                                onPlayClick = {
                                    viewModel.pauseAudioIfPlaying()
                                    playingVideoItem = item
                                },
                                onTranscribeClick = {
                                    if (proState.hasProAccess) {
                                        transcribingItem = item
                                    } else {
                                        openUpgradeModal(SubscriptionTier.PRO)
                                    }
                                },
                                onShareClick = { shareRecording(context, item) },
                                onUploadDriveClick = {
                                    if (!proState.hasPlusAccess) {
                                        openUpgradeModal(SubscriptionTier.PLUS)
                                    } else {
                                        viewModel.uploadRecordingToDrive(item) { pendingIntent ->
                                            driveAuthLauncher.launch(IntentSenderRequest.Builder(pendingIntent).build())
                                        }
                                    }
                                },
                                onRenameClick = { pendingRenameItem = item },
                                onDeleteClick = { pendingDeleteItem = item }
                            )
                        }
                        item { Spacer(modifier = Modifier.height(16.dp)) }
                    }
                }
            }
            }

            // First-use flashing bubble in the top-right corner pointing at the Settings gear icon.
            AnimatedVisibility(
                visible = showSettingsHint,
                enter = fadeIn(tween(250)),
                exit = fadeOut(tween(200)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 60.dp, end = 16.dp)
            ) {
                EnableRecordingsGearBubble(
                    onClick = {
                        preferences.setSettingsHintSeen(true)
                        showSettingsHint = false
                        onOpenSettings()
                    }
                )
            }
        }
    }

    // In-App Video Player Dialog
    playingVideoItem?.let { video ->
        VideoPlayerDialog(
            item = video,
            onShare = { shareRecording(context, video) },
            onOpenExternally = { openMediaExternally(context, video.uri, video.mimeType) },
            onDismiss = { playingVideoItem = null }
        )
    }

    // On-Device Parakeet Transcript Dialog (CallReel Pro)
    transcribingItem?.let { rec ->
        TranscriptDialog(
            item = rec,
            onDismiss = { transcribingItem = null }
        )
    }

    // Plus / Pro Subscription Modal
    if (showProUpgradeDialog) {
        ProUpgradeDialog(
            proState = proState,
            initialSelectedTier = upgradeInitialTier,
            onSubscribeClick = { tier ->
                context.findHostActivity()?.let { activity ->
                    billingManager.launchSubscriptionFlow(activity, tier)
                }
            },
            onRestoreClick = { billingManager.restorePurchases() },
            onDismiss = {
                billingManager.clearFeedback()
                showProUpgradeDialog = false
            }
        )
    }

    // Delete Confirmation Dialog
    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text(stringResource(R.string.delete_recording_confirmation_title)) },
            text = { Text(stringResource(R.string.delete_recording_confirmation_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteRecording(item)
                    pendingDeleteItem = null
                }) {
                    Text(
                        text = stringResource(R.string.general_delete),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text(stringResource(R.string.general_cancel))
                }
            }
        )
    }

    // Rename Dialog
    pendingRenameItem?.let { item ->
        var newName by remember(item.uri) {
            mutableStateOf(RecordingFileNameParser.stripExtension(item.fileName))
        }
        AlertDialog(
            onDismissRequest = { pendingRenameItem = null },
            title = { Text(stringResource(R.string.home_rename_recording_title)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameRecording(item, newName)
                    pendingRenameItem = null
                }) {
                    Text(stringResource(R.string.general_ok), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRenameItem = null }) {
                    Text(stringResource(R.string.general_cancel))
                }
            }
        )
    }
}

@Composable
private fun SegmentedMediaTabs(
    selectedTab: HomeTab,
    audioCount: Int,
    videoCount: Int,
    onSelectTab: (HomeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val audioLabel = if (audioCount > 0) {
                "${stringResource(R.string.home_tab_audio)} ($audioCount)"
            } else {
                stringResource(R.string.home_tab_audio)
            }
            val videoLabel = if (videoCount > 0) {
                "${stringResource(R.string.home_tab_video)} ($videoCount)"
            } else {
                stringResource(R.string.home_tab_video)
            }

            listOf(
                HomeTab.AUDIO to audioLabel,
                HomeTab.VIDEO to videoLabel
            ).forEach { (tab, label) ->
                val isSelected = selectedTab == tab
                Surface(
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shadowElevation = if (isSelected) 2.dp else 0.dp
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordCallsToggleCard(
    incomingEnabled: Boolean,
    outgoingEnabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isEnabled = incomingEnabled || outgoingEnabled
    val subtitle = when {
        incomingEnabled && outgoingEnabled -> stringResource(R.string.home_record_calls_subtitle_both)
        incomingEnabled -> stringResource(R.string.home_record_calls_subtitle_incoming)
        outgoingEnabled -> stringResource(R.string.home_record_calls_subtitle_outgoing)
        else -> stringResource(R.string.home_record_calls_subtitle_off)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isEnabled) 1.5.dp else 1.dp,
            color = if (isEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!isEnabled) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (isEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = if (isEnabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.home_record_calls_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Switch(
                checked = isEnabled,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@Composable
private fun AudioRecordingRow(
    item: RecordingItem,
    isSelected: Boolean,
    isPlaying: Boolean,
    isUploading: Boolean,
    hasTranscript: Boolean,
    hasPlusAccess: Boolean,
    hasProAccess: Boolean,
    onPlayClick: () -> Unit,
    onTranscribeClick: () -> Unit,
    onShareClick: () -> Unit,
    onUploadDriveClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
                else Color.Transparent
            )
            .clickable(onClick = onPlayClick)
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Circular play/pause button matching mockup
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (isPlaying) MaterialTheme.colorScheme.primary
                    else Color.Transparent
                )
                .border(
                    width = 1.6.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) stringResource(R.string.general_pause) else stringResource(R.string.general_play),
                tint = if (isPlaying) MaterialTheme.colorScheme.onPrimary
                else if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isUploadedToDrive) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = stringResource(R.string.drive_synced_badge),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (hasTranscript) {
                    Surface(
                        onClick = onTranscribeClick,
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.transcription_badge_done),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = formatRelativeTimestamp(item.lastModifiedMs),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isUploading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Text(
                text = RecordingFileNameParser.formatDurationOrPlaceholder(item.durationMs),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        RecordingOverflowMenu(
            expanded = menuExpanded,
            onExpandedChange = { menuExpanded = it },
            hasTranscript = hasTranscript,
            hasPlusAccess = hasPlusAccess,
            hasProAccess = hasProAccess,
            onTranscribeClick = onTranscribeClick,
            onUploadDriveClick = onUploadDriveClick,
            onShareClick = onShareClick,
            onRenameClick = onRenameClick,
            onDeleteClick = onDeleteClick
        )
    }
}

@Composable
private fun VideoRecordingCard(
    item: RecordingItem,
    thumbnail: Bitmap?,
    isUploading: Boolean,
    hasTranscript: Boolean,
    hasPlusAccess: Boolean,
    hasProAccess: Boolean,
    onPlayClick: () -> Unit,
    onTranscribeClick: () -> Unit,
    onShareClick: () -> Unit,
    onUploadDriveClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onPlayClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Video Thumbnail Preview with Play Badge & Duration Pill
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = item.displayTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.home_action_play_video),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (item.hasDuration) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = RecordingFileNameParser.formatDuration(item.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isUploadedToDrive) {
                        Icon(
                            imageVector = Icons.Default.CloudDone,
                            contentDescription = stringResource(R.string.drive_synced_badge),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                val metaLine = buildString {
                    append(formatRelativeTimestamp(item.lastModifiedMs))
                    val sizeText = RecordingFileNameParser.formatFileSize(item.sizeBytes)
                    if (sizeText.isNotEmpty()) {
                        append(" · ")
                        append(sizeText)
                    }
                }
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isUploading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            RecordingOverflowMenu(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                hasTranscript = hasTranscript,
                hasPlusAccess = hasPlusAccess,
                hasProAccess = hasProAccess,
                onTranscribeClick = onTranscribeClick,
                onUploadDriveClick = onUploadDriveClick,
                onShareClick = onShareClick,
                onRenameClick = onRenameClick,
                onDeleteClick = onDeleteClick
            )
        }
    }
}

@Composable
private fun RecordingOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    hasTranscript: Boolean,
    hasPlusAccess: Boolean,
    hasProAccess: Boolean,
    onTranscribeClick: () -> Unit,
    onUploadDriveClick: () -> Unit,
    onShareClick: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Box {
        IconButton(
            onClick = { onExpandedChange(true) },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.home_more_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            DropdownMenuItem(
                text = {
                    val label = if (hasTranscript) {
                        stringResource(R.string.transcription_action_view)
                    } else {
                        stringResource(R.string.transcription_action_transcribe)
                    }
                    Text(if (hasProAccess) label else "$label · ${stringResource(R.string.pro_badge_short)}")
                },
                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onTranscribeClick()
                }
            )
            DropdownMenuItem(
                text = {
                    val label = stringResource(R.string.drive_action_save_to_drive)
                    Text(if (hasPlusAccess) label else "$label · ${stringResource(R.string.plus_badge_short)}")
                },
                leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onUploadDriveClick()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.general_share)) },
                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onShareClick()
                }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.home_action_rename)) },
                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                onClick = {
                    onExpandedChange(false)
                    onRenameClick()
                }
            )
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(R.string.general_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                onClick = {
                    onExpandedChange(false)
                    onDeleteClick()
                }
            )
        }
    }
}

/**
 * Bottom waveform playback dock directly matching the CallReel studio mockup:
 * tappable/draggable waveform bars, progress scrubber, 00:00 / duration timestamps,
 * and centered -15s / Play-Pause / +15s controls.
 */
@Composable
private fun WaveformPlayerDock(
    playbackState: PlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onSkipBack15: () -> Unit,
    onSkipForward15: () -> Unit
) {
    val activeItem = playbackState.activeItem ?: return
    val bars = remember(activeItem.fileName) {
        RecordingFileNameParser.generateWaveformBars(activeItem.fileName, barCount = 38)
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val inactiveBarColor = primaryColor.copy(alpha = 0.28f)
    val trackBgColor = primaryColor.copy(alpha = 0.18f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp)
        ) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                modifier = Modifier.padding(bottom = 10.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = activeItem.displayTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (playbackState.errorMessage != null) {
                    Text(
                        text = playbackState.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Interactive Waveform Bar Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .pointerInput(activeItem.uri) {
                        detectTapGestures { offset ->
                            if (size.width > 0) {
                                onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                    .pointerInput(activeItem.uri) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                onSeekFraction((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
            ) {
                val count = bars.size
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.56f).coerceAtLeast(3f)
                val centerY = size.height / 2f
                val progress = playbackState.progress

                bars.forEachIndexed { index, amp ->
                    val barFraction = (index + 0.5f) / count
                    val barHeight = (size.height * amp).coerceAtLeast(6f)
                    val left = index * slotWidth + (slotWidth - barWidth) / 2f
                    val top = centerY - barHeight / 2f
                    drawRoundRect(
                        color = if (barFraction <= progress || (progress == 0f && index < count / 2)) {
                            if (progress == 0f) primaryColor.copy(alpha = if (index < count * 0.55f) 0.9f else 0.35f)
                            else primaryColor
                        } else {
                            inactiveBarColor
                        },
                        topLeft = Offset(left, top),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Scrubber Line + Thumb
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .pointerInput(activeItem.uri) {
                        detectTapGestures { offset ->
                            if (size.width > 0) {
                                onSeekFraction((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
            ) {
                val y = size.height / 2f
                val thumbX = (size.width * playbackState.progress).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                drawLine(
                    color = trackBgColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 3.dp.toPx()
                )
                drawLine(
                    color = primaryColor,
                    start = Offset(0f, y),
                    end = Offset(thumbX, y),
                    strokeWidth = 3.dp.toPx()
                )
                drawCircle(
                    color = primaryColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(thumbX, y)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = RecordingFileNameParser.formatDuration(playbackState.positionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val resolvedDockDuration = if (playbackState.durationMs > 0L) {
                    playbackState.durationMs
                } else {
                    activeItem.durationMs
                }
                Text(
                    text = RecordingFileNameParser.formatDurationOrPlaceholder(resolvedDockDuration),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Transport controls: -15s · Play/Pause · +15s
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSkipBack15) {
                    Icon(
                        imageVector = Icons.Default.FastRewind,
                        contentDescription = stringResource(R.string.home_skip_back_15),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "15",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.width(18.dp))

                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (playbackState.isPlaying) stringResource(R.string.general_pause) else stringResource(R.string.general_play),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(18.dp))

                TextButton(onClick = onSkipForward15) {
                    Text(
                        text = "15",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Icon(
                        imageVector = Icons.Default.FastForward,
                        contentDescription = stringResource(R.string.home_skip_forward_15),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyMediaState(
    isVideoTab: Boolean,
    isFiltered: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isVideoTab) Icons.Default.Videocam else Icons.Default.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = when {
                isFiltered -> stringResource(R.string.home_empty_search_title)
                isVideoTab -> stringResource(R.string.home_empty_video_title)
                else -> stringResource(R.string.home_empty_title)
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                isFiltered -> stringResource(R.string.home_empty_search_subtitle)
                isVideoTab -> stringResource(R.string.home_empty_video_subtitle)
                else -> stringResource(R.string.home_empty_subtitle)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.home_refresh))
            }
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.general_settings), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Flashing first-use speech bubble tucked beneath the top-right Settings gear icon
 * prompting new users to enable automatic recordings.
 */
@Composable
private fun EnableRecordingsGearBubble(
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "enableRecordingsHint")
    val flashAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hintFlashAlpha"
    )
    val bobOffsetY by transition.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hintBobY"
    )

    val bubbleColor = MaterialTheme.colorScheme.primary
    val contentColor = MaterialTheme.colorScheme.onPrimary

    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier
            .offset(y = bobOffsetY.dp)
            .alpha(flashAlpha)
            .clickable(onClick = onClick)
    ) {
        // Upward caret pointing straight at the top-right Settings gear icon.
        Canvas(
            modifier = Modifier
                .padding(end = 20.dp)
                .width(16.dp)
                .height(9.dp)
        ) {
            val pointer = Path().apply {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path = pointer, color = bubbleColor)
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bubbleColor,
            shadowElevation = 8.dp
        ) {
            Text(
                text = stringResource(R.string.home_enable_recordings_hint),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }
    }
}

private data class CachedDateFormatters(
    val locale: Locale,
    val timeZoneId: String,
    val timeFormat: SimpleDateFormat,
    val dateFormat: SimpleDateFormat
)

private val relativeDateFormatters = object : ThreadLocal<CachedDateFormatters>() {
    override fun initialValue(): CachedDateFormatters = createFormatters(Locale.getDefault(), TimeZone.getDefault())
}

private fun createFormatters(locale: Locale, timeZone: TimeZone): CachedDateFormatters = CachedDateFormatters(
    locale = locale,
    timeZoneId = timeZone.id,
    timeFormat = SimpleDateFormat("HH:mm", locale).apply { this.timeZone = timeZone },
    dateFormat = SimpleDateFormat("MMM d", locale).apply { this.timeZone = timeZone }
)

private fun formatRelativeTimestamp(timestampMs: Long): String {
    if (timestampMs <= 0L) return ""
    val locale = Locale.getDefault()
    val timeZone = TimeZone.getDefault()
    var cached = relativeDateFormatters.get()
    if (cached == null || cached.locale != locale || cached.timeZoneId != timeZone.id) {
        cached = createFormatters(locale, timeZone)
        relativeDateFormatters.set(cached)
    }
    val date = Date(timestampMs)
    val timeStr = cached.timeFormat.format(date)
    return when {
        DateUtils.isToday(timestampMs) -> "Today · $timeStr"
        DateUtils.isToday(timestampMs + DateUtils.DAY_IN_MILLIS) -> "Yesterday · $timeStr"
        else -> {
            val dateStr = cached.dateFormat.format(date)
            "$dateStr · $timeStr"
        }
    }
}

private fun shareRecording(context: Context, item: RecordingItem) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType.ifBlank { if (item.isVideo) "video/mp4" else "audio/*" }
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, item.displayTitle)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(chooser) }
}

private fun openMediaExternally(context: Context, uri: Uri, mimeType: String) {
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(viewIntent) }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}
