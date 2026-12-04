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

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.recordings.RecordingItem
import com.kitsumed.shizucallrecorder.transcription.ParakeetModelManager
import com.kitsumed.shizucallrecorder.transcription.ParakeetModelState
import com.kitsumed.shizucallrecorder.transcription.TranscriptionJobState
import com.kitsumed.shizucallrecorder.transcription.TranscriptionManager

/**
 * Modal dialog displaying a call's on-device Parakeet transcript, model download progress,
 * or live chunk-by-chunk transcription progress.
 */
@Composable
fun TranscriptDialog(
    item: RecordingItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val modelManager = remember(context) { ParakeetModelManager.getInstance(context) }
    val transcriptionManager = remember(context) { TranscriptionManager.getInstance(context) }

    val modelState by modelManager.state.collectAsState()
    val jobState by transcriptionManager.jobState.collectAsState()
    val transcripts by transcriptionManager.transcripts.collectAsState()

    val uriKey = item.uri.toString()
    val savedTranscript = transcripts[uriKey]
    val isRunningThis = jobState is TranscriptionJobState.Running && (jobState as TranscriptionJobState.Running).uriString == uriKey
    val failureForThis = (jobState as? TranscriptionJobState.Failed)?.takeIf { it.uriString == uriKey }
    var copiedNotice by remember { mutableStateOf(false) }

    // Automatically start transcribing when the model is ready and no transcript exists yet.
    LaunchedEffect(modelState, savedTranscript, isRunningThis, failureForThis) {
        if (modelState is ParakeetModelState.Ready && savedTranscript == null && !isRunningThis && failureForThis == null) {
            transcriptionManager.transcribe(item.uri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.transcription_model_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.general_close)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                when (val mState = modelState) {
                    is ParakeetModelState.NotInstalled, is ParakeetModelState.Error -> {
                        if (mState is ParakeetModelState.Error) {
                            Text(
                                text = mState.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            text = stringResource(R.string.transcription_download_prompt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { modelManager.startDownload() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.transcription_download_button))
                        }
                    }

                    is ParakeetModelState.Downloading -> {
                        Text(
                            text = mState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        if (mState.progress != null) {
                            LinearProgressIndicator(
                                progress = { mState.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${(mState.progress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        if (mState.cancellable) {
                            OutlinedButton(
                                onClick = { modelManager.cancelDownload() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.general_cancel))
                            }
                        }
                    }

                    is ParakeetModelState.Ready -> {
                        when {
                            isRunningThis -> {
                                val running = jobState as TranscriptionJobState.Running
                                Text(
                                    text = running.stage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                LinearProgressIndicator(
                                    progress = { running.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = stringResource(R.string.transcription_on_device_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedButton(
                                    onClick = { transcriptionManager.cancel() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.general_cancel))
                                }
                            }

                            failureForThis != null -> {
                                Text(
                                    text = failureForThis.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Button(
                                    onClick = {
                                        transcriptionManager.clearError()
                                        transcriptionManager.transcribe(item.uri)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.transcription_retry_button))
                                }
                            }

                            savedTranscript != null -> {
                                val displayBody = remember(savedTranscript) {
                                    savedTranscript.formattedWithTimestamps()
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 380.dp)
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = displayBody,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier
                                                .verticalScroll(rememberScrollState())
                                                .padding(14.dp)
                                        )
                                    }
                                }

                                if (copiedNotice) {
                                    Text(
                                        text = stringResource(R.string.transcription_copied),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText(item.displayTitle, displayBody))
                                            copiedNotice = true
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.transcription_copy))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, item.displayTitle)
                                                putExtra(Intent.EXTRA_TEXT, displayBody)
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, item.displayTitle))
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(stringResource(R.string.general_share))
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = { transcriptionManager.transcribe(item.uri) }) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.transcription_rerun))
                                    }
                                    TextButton(onClick = onDismiss) {
                                        Text(stringResource(R.string.general_close))
                                    }
                                }
                            }

                            else -> {
                                Button(
                                    onClick = { transcriptionManager.transcribe(item.uri) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.transcription_action_transcribe))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
