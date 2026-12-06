/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.services.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.kitsumed.shizucallrecorder.MainActivity
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.billing.ProEntitlement
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.call.EnrichedCallData
import com.kitsumed.shizucallrecorder.data.recording.VideoRecordingSupport
import com.kitsumed.shizucallrecorder.ui.theme.CallReelViolet

class RecordingNotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_ID_SERVICE = "recording_channel_service"
        const val CHANNEL_ID_ERROR = "recording_channel_error"
        const val CHANNEL_ID_POST_RECORDING_FILE_ACTIONS = "recording_channel_post_recording_file_actions"
        const val CHANNEL_ID_PRO_LIMIT = "recording_channel_pro_limit"
        const val CHANNEL_ID_CLOUD_BACKUP = "recording_channel_cloud_backup"

        const val SERVICE_NOTIFICATION_ID = 1
        const val ERROR_NOTIFICATION_ID = 2
        const val POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ID = 3
        const val FREE_LIMIT_NOTIFICATION_ID = 4
        const val CLOUD_BACKUP_NOTIFICATION_ID = 5
        private const val REQUEST_CODE_OPEN_RECORDING = 1001
        private const val REQUEST_CODE_SHARE_RECORDING = 1002
        private const val REQUEST_CODE_DELETE_RECORDING = 1003
        private const val REQUEST_CODE_UNLOCK_PRO = 1004
        private const val REQUEST_CODE_OPEN_APP = 1005
    }

    /**
     * Creates the Android notification channel for recording notifications.
     */

    fun createNotificationChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)

        // Recording Group
        val groupId = "recording_channel_group"
        val group = NotificationChannelGroup(groupId, "Recording Group")
        manager.createNotificationChannelGroup(group)

        // Recording Service Channel
        val serviceChannel = NotificationChannel(
            CHANNEL_ID_SERVICE, "Foreground Recording Service", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            this.group = groupId
            // Alert channel should be visible but we handle vibration manually
            setSound(null, null)
            enableLights(false)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(serviceChannel)

        // Error Channel
        val errorChannel = NotificationChannel(
            CHANNEL_ID_ERROR, "Recording Errors", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            this.group = groupId
            enableVibration(false) // We handle vibration manually
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(errorChannel)

        // Post Recording File Actions Channel
        val postCallChannel = NotificationChannel(CHANNEL_ID_POST_RECORDING_FILE_ACTIONS,
            "Post-Call Quick Actions",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            this.group = groupId
            setSound(null, null)
            enableLights(false)
            enableVibration(false)
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(postCallChannel)

        // Free Recording Limit Channel
        val proLimitChannel = NotificationChannel(
            CHANNEL_ID_PRO_LIMIT,
            "Recording Limits & Pro",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            this.group = groupId
            enableVibration(false)
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(proLimitChannel)

        // Google Drive Backup Channel
        val cloudBackupChannel = NotificationChannel(
            CHANNEL_ID_CLOUD_BACKUP,
            "Google Drive Backup",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            this.group = groupId
            setSound(null, null)
            enableLights(false)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(cloudBackupChannel)
    }

    /**
     * Creates a notification for the recording service based on the current state.
     * @param state The current state of the recording service.
     * @return A Notification object that can be used to update the foreground service notification.
     */
    fun getServiceNotification(state: RecordingServiceState): Notification {
        val titleRes: Int
        val contentRes: Int
        val actionIcon: Int?
        val actionText: String?
        val actionIntentAction: String?
        // We want to show the cross-country tip if we are unsure about the metadata, as it is better to be safe than sorry.
        val subRes: Int = if (state.metadata == null || state.metadata?.isCrossCountry == true) R.string.recording_notification_cross_country_tip else R.string.recording_notification_current_country_tip

        when (state) {
            is RecordingServiceState.Starting -> {
                titleRes = R.string.recording_standby_notification_title
                contentRes = R.string.recording_notification_waiting_shizuku
                actionIcon = null
                actionText = null
                actionIntentAction = null
            }
            is RecordingServiceState.Active -> {
                if (state.isPaused) {
                    titleRes = R.string.recording_standby_notification_title
                    contentRes = R.string.recording_notification_press_to_resume
                    actionIcon = R.drawable.ic_stop
                    actionText = context.getString(R.string.general_resume)
                    actionIntentAction = RecordingForegroundService.ACTION_RESUME_RECORDING
                } else {
                    titleRes = if (state.isVideoRecording) R.string.recording_notification_title_video else R.string.recording_notification_title
                    contentRes = R.string.recording_notification_press_to_pause
                    actionIcon = R.drawable.ic_mic
                    actionText = context.getString(R.string.general_pause)
                    actionIntentAction = RecordingForegroundService.ACTION_PAUSE_RECORDING
                }
            }
            is RecordingServiceState.Standby -> {
                titleRes = R.string.recording_standby_notification_title
                contentRes = R.string.recording_notification_press_to_start
                actionIcon = R.drawable.ic_mic
                actionText = context.getString(R.string.general_record)
                actionIntentAction = RecordingForegroundService.ACTION_MANUAL_START
            }
        }

        // The delete intent is triggered when the user dismisses the notification (Thanks Android 14+).
        val deletePendingIntent = PendingIntent.getService(
            context, 99,
            Intent(context, RecordingForegroundService::class.java).apply {
                action = RecordingForegroundService.ACTION_NOTIFICATION_DISMISSED
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID_SERVICE)
            .setSmallIcon(R.drawable.ic_mic)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
            .setContentTitle(context.getString(titleRes))
            .setContentText(context.getString(contentRes))
            .setSubText(context.getString(subRes))
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true) // Almost useless starting Android 14+ :)
            .setDeleteIntent(deletePendingIntent) // Android 14+ workaround :)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC) // Nothing sensible here, and we want to show it on lockscreen.
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setColor(CallReelViolet.toArgb())
            .setColorized(state.isRecordingActive && !state.isRecordingPaused)
            .setSilent(state.isStarting || state.isRecordingActive) // Don't do a screen-incursion if we are already recording.
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (actionText != null && actionIntentAction != null && actionIcon != null) {
            val actionPendingIntent = PendingIntent.getService(
                context, 1,
                Intent(context, RecordingForegroundService::class.java).apply {
                    action = actionIntentAction
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(actionIcon, actionText, actionPendingIntent)
        }

        // FORK: second action to start or stop the video by hand, while a recording is active.
        if (state is RecordingServiceState.Active && VideoRecordingSupport.isEnabled(AppPreferences(context))) {
            val isVideoRecording = state.isVideoRecording
            val videoPendingIntent = PendingIntent.getService(
                context, 2,
                Intent(context, RecordingForegroundService::class.java).apply {
                    action = if (isVideoRecording) RecordingForegroundService.ACTION_STOP_VIDEO else RecordingForegroundService.ACTION_START_VIDEO
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                if (isVideoRecording) R.drawable.ic_videocam_off else R.drawable.ic_videocam,
                context.getString(if (isVideoRecording) R.string.general_stop_video else R.string.general_record_video),
                videoPendingIntent
            )
        }

        return builder.build()
    }

    /**
     * Handles showing toasts for state changes.  It determines a toast based on the old and new state.
     * @param oldState The previous state of the recording service.
     * @param newState The new state of the recording service.
     */
    fun handleStateChangeToasts(oldState: RecordingServiceState, newState: RecordingServiceState) {
        if (oldState == newState) return // Ignore duplicates

        when (newState) {
            is RecordingServiceState.Standby  -> {
                if (newState.metadata == null) {
                    showToast(context.getString(R.string.recording_toast_ended))
                    vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), intArrayOf(0, 64, 0, 128), -1))
                } else {
                    val dirLabel = newState.metadata.direction.labelResId.let { context.getString(it) }
                    showToast(context.getString(R.string.recording_toast_standby, dirLabel))
                }
            }

            is RecordingServiceState.Active -> {
                // FORK: a change of the video state alone must not be announced as a new recording.
                if (oldState is RecordingServiceState.Active && oldState.isVideoRecording != newState.isVideoRecording) {
                    showToast(context.getString(if (newState.isVideoRecording) R.string.recording_toast_video_started else R.string.recording_toast_video_stopped))
                    return
                }

                val wasActiveAndPaused = oldState.isRecordingPaused

                if (newState.isPaused && !wasActiveAndPaused) {
                    // Recording was paused
                    showToast(context.getString(R.string.recording_toast_paused))
                    vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), intArrayOf(0, 64, 0, 128), -1))
                } else if (!newState.isPaused && wasActiveAndPaused) {
                    // Recording was resumed
                    showToast(context.getString(R.string.recording_toast_resumed))
                    vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), intArrayOf(0, 64, 0, 128), -1))
                } else if (!newState.isPaused) {
                    // Recording was started
                    showToast(context.getString(R.string.recording_started))
                    vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), intArrayOf(0, 64, 0, 128), -1))
                }
            }
            else -> {}
        }
    }

    /**
     * Shows a notification after a call recording has been completed, allowing the user to play, share, or delete the recording.
     * @param fileUri The URI of the recorded audio file.
     * @param callMetadata Metadata about the recorded call.
     */
    fun showPostCallNotification(fileUri: Uri, callMetadata: EnrichedCallData) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val number = callMetadata.getBestNumber()
        val callerText = when {
            callMetadata.callerName != null && number.isNotEmpty() -> "${callMetadata.callerName} ($number)"
            callMetadata.callerName != null -> callMetadata.callerName
            number.isNotEmpty() -> number
            else -> context.getString(R.string.post_recording_notification_unknown_caller)
        }

        // Play action
        val playIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(fileUri, "audio/*")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION // Allows the receiving app to read the SAF file
        }
        val playPendingIntent = PendingIntent.getActivity(
            context, REQUEST_CODE_OPEN_RECORDING, playIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Share action
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        val chooserIntent = Intent.createChooser(shareIntent, null)
        val sharePendingIntent = PendingIntent.getActivity(
            context, REQUEST_CODE_SHARE_RECORDING, chooserIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Delete action (Triggers our DeleteDialogConfirmationActivity)
        val deleteIntent = Intent(context, DeleteDialogConfirmationActivity::class.java).apply {
            putExtra(Intent.EXTRA_STREAM, fileUri)
        }
        val deletePendingIntent = PendingIntent.getActivity(
            context, REQUEST_CODE_DELETE_RECORDING, deleteIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_POST_RECORDING_FILE_ACTIONS)
            .setSmallIcon(R.drawable.ic_audio_file)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
            .setContentTitle(context.getString(R.string.post_recording_notification_title))
            .setContentText(callerText)
            .setColor(CallReelViolet.toArgb())
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_media_play, context.getString(R.string.general_play), playPendingIntent)
            .addAction(android.R.drawable.ic_menu_share, context.getString(R.string.general_share), sharePendingIntent)
            .addAction(android.R.drawable.ic_menu_delete, context.getString(R.string.general_delete), deletePendingIntent)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        manager.notify(POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ID, notification)
    }

    /**
     * Shows a short Toast message on the UI thread.
     */
    fun showToast(message: String) {
        if (!AppPreferences(context).isShowToastsEnabled()) return

        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Posts an error notification visible.
     *
     * @param message Human-readable error description to show in the notification body.
     */
    fun showErrorNotification(message: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_ERROR)
            .setSmallIcon(R.drawable.ic_outline_error)
            .setContentTitle(context.getString(R.string.recording_error_title))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setColor(CallReelViolet.toArgb())
            .setAutoCancel(false)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ERROR_NOTIFICATION_ID, notification)
        vibrate(VibrationEffect.createWaveform(longArrayOf(0, 100, 800), intArrayOf(0, 46, 184), -1))
    }

    /**
     * Notifies free-tier users when the 1-hour daily recording cap is reached, confirming
     * whether an active clip was saved and offering one-tap access to upgrade to Plus or Pro.
     */
    fun showFreeLimitReachedNotification(recordingSaved: Boolean = true) {
        val openProIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_PRO_UPGRADE, true)
        }
        val openProPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_UNLOCK_PRO,
            openProIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = context.getString(
            R.string.pro_free_limit_notification_title,
            ProEntitlement.FREE_RECORDING_LIMIT_HOURS
        )
        val body = context.getString(
            if (recordingSaved) {
                R.string.pro_free_limit_notification_body
            } else {
                R.string.pro_free_limit_exhausted_notification_body
            },
            ProEntitlement.FREE_RECORDING_LIMIT_HOURS
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_PRO_LIMIT)
            .setSmallIcon(R.drawable.ic_mic)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(CallReelViolet.toArgb())
            .setContentIntent(openProPendingIntent)
            .addAction(
                R.drawable.ic_mic,
                context.getString(R.string.pro_unlock_cta_short),
                openProPendingIntent
            )
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        context.getSystemService(NotificationManager::class.java).notify(FREE_LIMIT_NOTIFICATION_ID, notification)
        vibrate(VibrationEffect.createWaveform(longArrayOf(0, 200, 120, 200), intArrayOf(0, 80, 0, 140), -1))
    }

    /**
     * Posts a subtle themed notification after an automatic Google Drive upload finishes or fails.
     */
    fun showDriveBackupNotification(title: String, message: String) {
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_CLOUD_BACKUP)
            .setSmallIcon(R.drawable.ic_audio_file)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setColor(CallReelViolet.toArgb())
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        context.getSystemService(NotificationManager::class.java).notify(CLOUD_BACKUP_NOTIFICATION_ID, notification)
    }

    /**
     * Triggers a vibration if enabled in settings.
     */
    fun vibrate(effect: VibrationEffect) {
        if (!AppPreferences(context).isVibrationEnabled()) return

        if (Build.VERSION.SDK_INT >= 31) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            if (manager.defaultVibrator.hasVibrator()) {
                manager.defaultVibrator.vibrate(effect)
            }
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(effect)
            }
        }
    }
}
