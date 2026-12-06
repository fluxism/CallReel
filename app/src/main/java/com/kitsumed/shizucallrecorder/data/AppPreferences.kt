/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.data

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingSource
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.utils.AppLogger

/**
 * AppPreferences wraps [android.content.SharedPreferences] to provide typed access to all
 * user-configurable settings stored on the device.
 */
class AppPreferences(context: Context) {

    companion object {
        private const val PREFS_NAME = "shizucallrecorder_prefs"
    }

    /**
     * Single source of truth for all default settings values.
     * These value are the default app settings.
     */
    object DefaultsValue {
        // --- Onboarding & Legal ---
        const val DISCLAIMER_ACCEPTED = false

        // Calculates (Install Time - 10 Months) to leave exactly 2 months remaining
        fun LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(context: Context): Long = (runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrDefault(Long.MIN_VALUE)) - 25920000000L // 300 days in milliseconds
        
        // --- Storage & General ---
        val RECORDING_FOLDER_URI: String? = null
        const val VIBRATION_ENABLED = true
        val CALL_DETECTION_MODE = CallDetectionMode.getDefaultModeForDevice().key
        const val RECORD_THIRD_PARTY_CALLS = false
        const val VIDEO_RECORDING_ENABLED = false // FORK: video call recording

        const val POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED = false
        const val AUTO_RECORD_INCOMING = false
        const val AUTO_RECORD_OUTGOING = false

        
        // --- Filters & Contacts ---
        const val IGNORE_ANONYMOUS_INCOMING = false
        const val IGNORE_CROSS_COUNTRY_INCOMING = false
        const val IGNORE_CROSS_COUNTRY_OUTGOING = false
        val IGNORE_CONTACTS_MODE_INCOMING = IgnoreContactsMode.NONE
        val IGNORE_CONTACTS_MODE_OUTGOING = IgnoreContactsMode.NONE
        val IGNORED_CONTACTS_INCOMING = emptySet<String>()
        val IGNORED_CONTACTS_OUTGOING = emptySet<String>()
        
        // --- Developer & Debug ---
        const val LOGGING_ENABLED = false
        const val DEBUG_ENABLED = false
        const val DEBUG_CALLER_NUMBER = ""
        
        // --- Audio Quality / Capture Config ---
        val AUDIO_SOURCE = RecordingSource.VOICE_CALL
        val PLAYBACK_CAPTURE_ALLOWED = CapturePlan.AudioPlayback.isSupportedForAndroidVersion() // If supported, allow by default.
        val AUDIO_CHANNEL_SPLIT = false
        val AUDIO_CODEC = RecordingCodec.OPUS
        val AUDIO_BITRATE = RecordingCodec.OPUS.defaultBitRate

        // --- File Naming ---
        const val FILE_NAME_TEMPLATE = "{name}_{phone_number}_{date:year}{date:month}{date:day}_{date:hours}{date:minutes}_{direction}"

        // --- Onboarding Hints ---
        const val SETTINGS_HINT_SEEN = false

        // --- UI & Appearance ---
        val THEME_MODE = ThemeMode.SYSTEM
        const val DYNAMIC_COLOR = false
        const val SHOW_TOASTS = true
        const val SHOW_RECORDING_OVERLAY = false
        const val OVERLAY_Y_POSITION = -1
        // --- Security ---
        const val SHIZUKU_AUTO_MANAGE = false
        const val SHIZUKU_START_ON_RECORD = false
        const val SHIZUKU_KEEP_ALIVE = false
        const val SHIZUKU_AUTH_KEY = ""
        // --- Pro & Billing ---
        const val IS_PRO_UNLOCKED = false
        const val SUBSCRIPTION_TIER = "free"
        val PLUS_CACHED_PRICE: String? = null
        val PRO_CACHED_PRICE: String? = null
        const val DEBUG_FORCE_PRO = false
        const val DEBUG_FORCE_TIER = "live"
        const val FREE_DAILY_USAGE_DATE = ""
        const val FREE_DAILY_USAGE_MS = 0L
        // --- PIN Lock Protection (Pro) ---
        const val PIN_LOCK_ENABLED = false
        val PIN_HASH: String? = null
        val PIN_SALT: String? = null
        // --- On-Device Transcription (Pro) ---
        const val AUTO_TRANSCRIBE_ENABLED = false
        // --- Google Drive Backup (Plus) ---
        const val GOOGLE_DRIVE_AUTO_UPLOAD = false
        val GOOGLE_DRIVE_FOLDER_ID: String? = null
        val GOOGLE_DRIVE_UPLOADED_URIS = emptySet<String>()
    }

    /**
     * Enum containing all SharedPreferences keys to prevent string typos.
     * Add new keys here when adding new settings.
     */
    enum class Key(val id: String) {
        // --- Onboarding & Legal ---
        DISCLAIMER_ACCEPTED("disclaimer_accepted"),

        LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP("last_forced_reminder_support_project_time_inapp"),
        LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION("last_forced_reminder_support_project_time_notification"),
        // --- Others ---
        RECORDING_FOLDER_URI("recording_folder_uri"),
        VIBRATION_ENABLED("vibration_enabled"),
        POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED ("post_recording_file_actions_notification_enabled"),
        AUTO_RECORD_INCOMING("auto_record_incoming"),
        AUTO_RECORD_OUTGOING("auto_record_outgoing"),
        IGNORE_ANONYMOUS_INCOMING("ignore_anonymous_incoming"),
        IGNORE_CROSS_COUNTRY_INCOMING("ignore_cross_country_incoming"),
        IGNORE_CROSS_COUNTRY_OUTGOING("ignore_cross_country_outgoing"),
        IGNORE_CONTACTS_MODE_INCOMING("ignore_contacts_mode_incoming"),
        IGNORE_CONTACTS_MODE_OUTGOING("ignore_contacts_mode_outgoing"),
        IGNORED_CONTACTS_INCOMING("ignored_contacts_incoming"),
        IGNORED_CONTACTS_OUTGOING("ignored_contacts_outgoing"),
        LOGGING_ENABLED("logging_enabled"),
        DEBUG_ENABLED("debug_enabled"),
        DEBUG_CALLER_NUMBER("debug_caller_number"),
        AUDIO_SOURCE("audio_source"),
        PLAYBACK_CAPTURE_ALLOWED("playback_capture_allowed"),
        AUDIO_CHANNEL_SPLIT("audio_channel_split"),
        AUDIO_CODEC("audio_codec"),
        AUDIO_BITRATE("audio_bitrate"),
        FILE_NAME_TEMPLATE("file_name_template"),
        THEME_MODE("theme_mode"),
        DYNAMIC_COLOR("dynamic_color"),
        SHOW_TOASTS("show_toasts"),
        SHOW_RECORDING_OVERLAY("show_recording_overlay"),
        OVERLAY_Y_POSITION("overlay_y_position"),
        SHIZUKU_AUTO_MANAGE("shizuku_auto_manage"),
        SHIZUKU_START_ON_RECORD("shizuku_start_on_record"),
        SHIZUKU_KEEP_ALIVE("shizuku_keep_alive"),
        SHIZUKU_AUTH_KEY("shizuku_auth_key"),
        CALL_DETECTION_MODE("call_detection_mode"),
        RECORD_THIRD_PARTY_CALLS("record_third_party_calls"),
        VIDEO_RECORDING_ENABLED("video_recording_enabled"), // FORK: video call recording
        IS_PRO_UNLOCKED("is_pro_unlocked"),
        SUBSCRIPTION_TIER("subscription_tier"),
        PLUS_CACHED_PRICE("plus_cached_price"),
        PRO_CACHED_PRICE("pro_cached_price"),
        DEBUG_FORCE_PRO("debug_force_pro"),
        DEBUG_FORCE_TIER("debug_force_tier"),
        FREE_DAILY_USAGE_DATE("free_daily_usage_date"),
        FREE_DAILY_USAGE_MS("free_daily_usage_ms"),
        PIN_LOCK_ENABLED("pin_lock_enabled"),
        PIN_HASH("pin_hash"),
        PIN_SALT("pin_salt"),
        AUTO_TRANSCRIBE_ENABLED("auto_transcribe_enabled"),
        GOOGLE_DRIVE_AUTO_UPLOAD("google_drive_auto_upload"),
        GOOGLE_DRIVE_FOLDER_ID("google_drive_folder_id"),
        GOOGLE_DRIVE_UPLOADED_URIS("google_drive_uploaded_uris"),
        SETTINGS_HINT_SEEN("settings_hint_seen");
    }

    // -------- Nested enums

    /**
     * Controls which contacts are excluded from automatic recording for a given call direction.
     *
     * @param key The lowercase string stored in SharedPreferences.
     */
    enum class IgnoreContactsMode(val key: String) {
        /** Record all contacts; ignore no one. */
        NONE("none"),
        /** Skip recording for all numbers that appear in the device's Contacts. */
        ALL("all"),
        /** Skip recording only for the numbers explicitly added to the ignore list. */
        SELECTED("selected");

        companion object {
            /**
             * Parses a key string back into an enum constant.
             *
             * @throws IllegalArgumentException if no matching entry is found.
             * @param key The string stored in SharedPreferences.
             * @return The matching [IgnoreContactsMode], or throws an error if unrecognized.
             */
            fun fromKey(key: String?): IgnoreContactsMode {
                return entries.firstOrNull { it.key == key } ?: throw IllegalArgumentException("Unknown IgnoreContactsMode key: $key")
            }
        }
    }

    /**
     * Controls the app theme.
     *
     * @param key The lowercase string.
     */
    enum class ThemeMode(val key: String, val displayNameResId: Int) {
        SYSTEM("system", R.string.settings_theme_mode_system),
        LIGHT("light", R.string.settings_theme_mode_light),
        DARK("dark", R.string.settings_theme_mode_dark);
        companion object {
            /**
             * Parses a key string back into an enum constant.
             *
             * @throws IllegalArgumentException if no matching entry is found.
             * @param key The string stored in SharedPreferences.
             * @return The matching [ThemeMode], or throws an error if unrecognized.
             */
            fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: throw IllegalArgumentException("Unknown ThemeMode key: $key")
        }
    }

    // -------- SharedPreferences instance

    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // -------- Helpers to simplify reading/writing

    private fun getBoolean(key: Key, default: Boolean = false) = prefs.getBoolean(key.id, default)
    private fun setBoolean(key: Key, value: Boolean) = prefs.edit { putBoolean(key.id, value) }

    private fun getString(key: Key, default: String? = null) = prefs.getString(key.id, default)
    private fun setString(key: Key, value: String?) = prefs.edit { putString(key.id, value) }

    private fun getInt(key: Key, default: Int = 0) = prefs.getInt(key.id, default)
    private fun setInt(key: Key, value: Int) = prefs.edit { putInt(key.id, value) }

    private fun getLong(key: Key, default: Long = 0L) = prefs.getLong(key.id, default)
    private fun setLong(key: Key, value: Long) = prefs.edit { putLong(key.id, value) }

    private fun getStringSet(key: Key, default: Set<String> = emptySet()) = prefs.getStringSet(key.id, default)?.toSet().orEmpty()
    private fun setStringSet(key: Key, value: Set<String>) = prefs.edit { putStringSet(key.id, value) }

    // ==========================================
    // -------- Accessors (By Category) ---------
    // ==========================================

    // -------- Onboarding & Disclaimer --------

    /** Checks if the user has accepted the disclaimer. */
    fun isDisclaimerAccepted() = getBoolean(Key.DISCLAIMER_ACCEPTED, DefaultsValue.DISCLAIMER_ACCEPTED)
    
    /** Sets whether the user has accepted the disclaimer. */
    fun setDisclaimerAccepted(accepted: Boolean) = setBoolean(Key.DISCLAIMER_ACCEPTED, accepted)

    /** Gets the timestamp of the last forced reminder about support project shown in-app. */
    fun getLastForcedReminderSupportProjectTimeInApp() = getLong(Key.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP, DefaultsValue.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(appContext))

    /** Sets the timestamp of the last forced reminder about support project shown in-app. */
    fun setLastForcedReminderSupportProjectTimeInApp(time: Long) = setLong(Key.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP, time)

    /** Gets the timestamp of the last forced reminder about support project shown in notifications. */
    fun getLastForcedReminderSupportProjectTimeNotification() = getLong(Key.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION, DefaultsValue.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(appContext))

    /** Sets the timestamp of the last forced reminder about support project shown in notifications. */
    fun setLastForcedReminderSupportProjectTimeNotification(time: Long) = setLong(Key.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION, time)

    // -------- Storage & General --------

    /** Gets the user-selected folder URI for storing recordings. */
    fun getRecordingFolderUri(): Uri? = getString(Key.RECORDING_FOLDER_URI, DefaultsValue.RECORDING_FOLDER_URI)?.toUri()
    
    /** Sets the user-selected folder URI for storing recordings. */
    fun setRecordingFolderUri(uri: Uri?) = setString(Key.RECORDING_FOLDER_URI, uri?.toString())

    /** Checks if vibration is enabled for notifications/actions. */
    fun isVibrationEnabled() = getBoolean(Key.VIBRATION_ENABLED, DefaultsValue.VIBRATION_ENABLED)
    
    /** Sets whether vibration is enabled. */
    fun setVibrationEnabled(enabled: Boolean) = setBoolean(Key.VIBRATION_ENABLED, enabled)

    /** Checks if post-recording file actions notification is enabled. */
    fun isPostRecordingFileActionsNotificationEnabled() = getBoolean(Key.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED, DefaultsValue.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED)
    /** Sets whether post-recording file actions notification is enabled. */
    fun setPostRecordingFileActionsNotificationEnabled(enabled: Boolean) = setBoolean(Key.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED, enabled)

    /**
     * Gets the current preferred detection mode, automatically falling back
     * to a supported system mode if the saved preference is illegal for the current API.
     */
    fun getCallDetectionMode(): CallDetectionMode {
        val savedKey = getString(Key.CALL_DETECTION_MODE, DefaultsValue.CALL_DETECTION_MODE)
        val savedMode = try {
            CallDetectionMode.fromKey(savedKey)
        } catch (e: IllegalArgumentException) {
            AppLogger.e( "Invalid saved CallDetectionMode key: $savedKey, falling back to default. Error: ${e.message}")
            CallDetectionMode.getDefaultModeForDevice()
        }

        // Safety fallback for API compatibility mismatches, for example if user update or downgrade Android version
        return if (savedMode.isSupportedOnCurrentApi()) {
            savedMode
        } else {
            AppLogger.w( "Saved CallDetectionMode ${savedMode.key} is not supported on current API level, falling back to default.")
            CallDetectionMode.getDefaultModeForDevice()
        }
    }

    /**
     * Sets the call direction mode.
     * @throws IllegalArgumentException if the provided mode is not supported on the current API level, to prevent saving an invalid preference.
     */
    fun setCallDetectionMode(mode: CallDetectionMode) {
        if (!mode.isSupportedOnCurrentApi()) {
            throw IllegalArgumentException("Mode ${mode.name} is not supported on API ${Build.VERSION.SDK_INT}")
        }
        setString(Key.CALL_DETECTION_MODE, mode.key)
    }

    /** Checks if recording of calls from third-party apps (e.g. WhatsApp, Signal) is enabled. */
    fun isRecordThirdPartyCallsEnabled() = getBoolean(Key.RECORD_THIRD_PARTY_CALLS, DefaultsValue.RECORD_THIRD_PARTY_CALLS)
    /** Sets whether recording of calls from third-party apps is enabled. */
    fun setRecordThirdPartyCallsEnabled(enabled: Boolean) = setBoolean(Key.RECORD_THIRD_PARTY_CALLS, enabled)

    /** FORK: Returns true if the screen should also be recorded when a recorded call is a video call. */
    fun isVideoRecordingEnabled() = getBoolean(Key.VIDEO_RECORDING_ENABLED, DefaultsValue.VIDEO_RECORDING_ENABLED)

    fun setVideoRecordingEnabled(enabled: Boolean) = setBoolean(Key.VIDEO_RECORDING_ENABLED, enabled)

    // -------- Automation --------

    /** Checks if auto-recording for incoming calls is enabled. */
    fun isAutoRecordIncomingEnabled() = getBoolean(Key.AUTO_RECORD_INCOMING, DefaultsValue.AUTO_RECORD_INCOMING)
    
    /** Sets whether auto-recording for incoming calls is enabled. */
    fun setAutoRecordIncomingEnabled(enabled: Boolean) = setBoolean(Key.AUTO_RECORD_INCOMING, enabled)

    /** Checks if auto-recording for outgoing calls is enabled. */
    fun isAutoRecordOutgoingEnabled() = getBoolean(Key.AUTO_RECORD_OUTGOING, DefaultsValue.AUTO_RECORD_OUTGOING)
    
    /** Sets whether auto-recording for outgoing calls is enabled. */
    fun setAutoRecordOutgoingEnabled(enabled: Boolean) = setBoolean(Key.AUTO_RECORD_OUTGOING, enabled)

    // -------- Filters & Contacts --------

    /** Checks if recording should be ignored for incoming anonymous calls. */
    fun isIgnoreAnonymousIncomingEnabled() = getBoolean(Key.IGNORE_ANONYMOUS_INCOMING, DefaultsValue.IGNORE_ANONYMOUS_INCOMING)
    
    /** Sets whether to ignore recording for incoming anonymous calls. */
    fun setIgnoreAnonymousIncomingEnabled(enabled: Boolean) = setBoolean(Key.IGNORE_ANONYMOUS_INCOMING, enabled)

    /** Checks if recording should be ignored for incoming cross-country calls. */
    fun isIgnoreCrossCountryIncomingEnabled() = getBoolean(Key.IGNORE_CROSS_COUNTRY_INCOMING, DefaultsValue.IGNORE_CROSS_COUNTRY_INCOMING)
    
    /** Sets whether to ignore recording for incoming cross-country calls. */
    fun setIgnoreCrossCountryIncomingEnabled(enabled: Boolean) = setBoolean(Key.IGNORE_CROSS_COUNTRY_INCOMING, enabled)

    /** Checks if recording should be ignored for outgoing cross-country calls. */
    fun isIgnoreCrossCountryOutgoingEnabled() = getBoolean(Key.IGNORE_CROSS_COUNTRY_OUTGOING, DefaultsValue.IGNORE_CROSS_COUNTRY_OUTGOING)
    
    /** Sets whether to ignore recording for outgoing cross-country calls. */
    fun setIgnoreCrossCountryOutgoingEnabled(enabled: Boolean) = setBoolean(Key.IGNORE_CROSS_COUNTRY_OUTGOING, enabled)

    /** Gets the contacts mode defining which incoming calls are ignored. */
    fun getIgnoreContactsModeIncoming() = IgnoreContactsMode.fromKey(getString(Key.IGNORE_CONTACTS_MODE_INCOMING, DefaultsValue.IGNORE_CONTACTS_MODE_INCOMING.key))
    
    /** Sets the contacts mode defining which incoming calls are ignored. */
    fun setIgnoreContactsModeIncoming(mode: IgnoreContactsMode) = setString(Key.IGNORE_CONTACTS_MODE_INCOMING, mode.key)

    /** Gets the contacts mode defining which outgoing calls are ignored. */
    fun getIgnoreContactsModeOutgoing() = IgnoreContactsMode.fromKey(getString(Key.IGNORE_CONTACTS_MODE_OUTGOING, DefaultsValue.IGNORE_CONTACTS_MODE_OUTGOING.key))
    
    /** Sets the contacts mode defining which outgoing calls are ignored. */
    fun setIgnoreContactsModeOutgoing(mode: IgnoreContactsMode) = setString(Key.IGNORE_CONTACTS_MODE_OUTGOING, mode.key)

    /** Gets the set of specific contact lookup id to ignore for incoming calls. */
    fun getIgnoredContactsIncoming() = getStringSet(Key.IGNORED_CONTACTS_INCOMING, DefaultsValue.IGNORED_CONTACTS_INCOMING)
    
    /** Sets the set of specific contact lookup id to ignore for incoming calls. */
    fun setIgnoredContactsIncoming(numbers: Set<String>) = setStringSet(Key.IGNORED_CONTACTS_INCOMING, numbers)

    /** Gets the set of specific contact lookup id to ignore for outgoing calls. */
    fun getIgnoredContactsOutgoing() = getStringSet(Key.IGNORED_CONTACTS_OUTGOING, DefaultsValue.IGNORED_CONTACTS_OUTGOING)
    
    /** Sets the set of specific contact lookup id to ignore for outgoing calls. */
    fun setIgnoredContactsOutgoing(numbers: Set<String>) = setStringSet(Key.IGNORED_CONTACTS_OUTGOING, numbers)

    // -------- Debug --------

    /** Checks if logging features are enabled. */
    fun isLoggingEnabled() = getBoolean(Key.LOGGING_ENABLED, DefaultsValue.LOGGING_ENABLED)

    /** Sets whether logging features are enabled. */
    fun setLoggingEnabled(enabled: Boolean) = setBoolean(Key.LOGGING_ENABLED, enabled)

    /** Checks if debug features are enabled. */
    fun isDebugEnabled() = getBoolean(Key.DEBUG_ENABLED, DefaultsValue.DEBUG_ENABLED)
    
    /** Sets whether debug features are enabled. */
    fun setDebugEnabled(enabled: Boolean) = setBoolean(Key.DEBUG_ENABLED, enabled)

    /** Gets the caller number override used for debugging. */
    fun getDebugCallerNumber() = getString(Key.DEBUG_CALLER_NUMBER, DefaultsValue.DEBUG_CALLER_NUMBER) ?: DefaultsValue.DEBUG_CALLER_NUMBER
    
    /** Sets the caller number override used for debugging. */
    fun setDebugCallerNumber(number: String) = setString(Key.DEBUG_CALLER_NUMBER, number)

    // -------- Audio Quality --------

    /** Gets the configured audio source. */
    fun getAudioSource(): RecordingSource {
        val audioSourceKey = getString(Key.AUDIO_SOURCE) ?: DefaultsValue.AUDIO_SOURCE.key
        return RecordingSource.fromKey(audioSourceKey) ?: DefaultsValue.AUDIO_SOURCE
    }
    
    /** Sets the configured audio source. */
    fun setAudioSource(source: RecordingSource) {
        setString(Key.AUDIO_SOURCE, source.key)
    }

    /** Gets the configured audio codec. */
    fun getAudioCodec(): RecordingCodec {
        val audioSourceKey = getString(Key.AUDIO_CODEC) ?: DefaultsValue.AUDIO_CODEC.key
        return RecordingCodec.fromKey(audioSourceKey)

    }
    /** Sets the configured audio codec. */
    fun setAudioCodec(codec: String) = setString(Key.AUDIO_CODEC, codec)

    /** Sets if the playback API can be used for audio capture when necessary. */
    fun setPlaybackCaptureAllowed(enabled: Boolean) = setBoolean(Key.PLAYBACK_CAPTURE_ALLOWED, enabled)

    /** Checks if the playback API can be used for audio capture when necessary. */
    fun isPlaybackCaptureAllowed() = getBoolean(Key.PLAYBACK_CAPTURE_ALLOWED, DefaultsValue.PLAYBACK_CAPTURE_ALLOWED)

    /** Sets if the audio should be recorded in separate channels for each participant. */
    fun setAudioChannelSplitEnabled(enabled: Boolean) = setBoolean(Key.AUDIO_CHANNEL_SPLIT, enabled)

    /** Checks if the audio should be recorded in separate channels for each participant. */
    fun isAudioChannelSplitEnabled() = getBoolean(Key.AUDIO_CHANNEL_SPLIT, DefaultsValue.AUDIO_CHANNEL_SPLIT)

    /** Gets the configured audio bitrate. */
    fun getAudioBitRate() = getInt(Key.AUDIO_BITRATE, DefaultsValue.AUDIO_BITRATE)

    /** Sets the configured audio bitrate. */
    fun setAudioBitRate(bitRate: Int) = setInt(Key.AUDIO_BITRATE, bitRate)

    // -------- File Naming --------

    /** Gets the user configured file name template. */
    fun getFileNameTemplate() = getString(Key.FILE_NAME_TEMPLATE, DefaultsValue.FILE_NAME_TEMPLATE) ?: DefaultsValue.FILE_NAME_TEMPLATE

    /** Sets the user configured file name template. */
    fun setFileNameTemplate(template: String) = setString(Key.FILE_NAME_TEMPLATE, template)

    // -------- UI & Appearance --------

    /** Gets the current UI theme mode. */
    fun getThemeMode() = ThemeMode.fromKey(getString(Key.THEME_MODE, DefaultsValue.THEME_MODE.key))
    
    /** Sets the current UI theme mode. */
    fun setThemeMode(mode: ThemeMode) = setString(Key.THEME_MODE, mode.key)

    /** Checks if dynamic color (Material You) is enabled. */
    fun isDynamicColorEnabled() = getBoolean(Key.DYNAMIC_COLOR, DefaultsValue.DYNAMIC_COLOR)
    
    /** Sets whether dynamic color is enabled. */
    fun setDynamicColorEnabled(enabled: Boolean) = setBoolean(Key.DYNAMIC_COLOR, enabled)

    /** Checks if toast notifications are enabled. */
    fun isShowToastsEnabled() = getBoolean(Key.SHOW_TOASTS, DefaultsValue.SHOW_TOASTS)

    /** Sets whether toast notifications are enabled. */
    fun setShowToastsEnabled(enabled: Boolean) = setBoolean(Key.SHOW_TOASTS, enabled)

    /** Checks if the recording overlay is enabled. */
    fun isOverlayEnabled() = getBoolean(Key.SHOW_RECORDING_OVERLAY, DefaultsValue.SHOW_RECORDING_OVERLAY)

    /** Sets whether the recording overlay is enabled. */
    fun setOverlayEnabled(enabled: Boolean) = setBoolean(Key.SHOW_RECORDING_OVERLAY, enabled)

    /** Gets the Y position of the recording overlay. */
    fun getOverlayYPosition() = getInt(Key.OVERLAY_Y_POSITION, DefaultsValue.OVERLAY_Y_POSITION)

    /** Sets the Y position of the recording overlay. */
    fun setOverlayYPosition(y: Int) = setInt(Key.OVERLAY_Y_POSITION, y)

    // -------- Security --------

    /** Checks if the app should manage starting/stopping Shizuku. */
    fun isShizukuAutoManageEnabled() = getBoolean(Key.SHIZUKU_AUTO_MANAGE, DefaultsValue.SHIZUKU_AUTO_MANAGE)

    /** Sets whether the app should manage starting/stopping Shizuku. */
    fun setShizukuAutoManageEnabled(enabled: Boolean) = setBoolean(Key.SHIZUKU_AUTO_MANAGE, enabled)

    /** Checks if Shizuku should only start when recording starts. */
    fun isShizukuStartOnRecordEnabled() = getBoolean(Key.SHIZUKU_START_ON_RECORD, DefaultsValue.SHIZUKU_START_ON_RECORD)

    /** Sets whether Shizuku should only start when recording starts. */
    fun setShizukuStartOnRecordEnabled(enabled: Boolean) = setBoolean(Key.SHIZUKU_START_ON_RECORD, enabled)

    /** Checks if Shizuku should be kept alive when no longer needed. */
    fun isShizukuKeepAliveEnabled() = getBoolean(Key.SHIZUKU_KEEP_ALIVE, DefaultsValue.SHIZUKU_KEEP_ALIVE)

    /** Sets whether Shizuku should be kept alive when no longer needed. */
    fun setShizukuKeepAliveEnabled(enabled: Boolean) = setBoolean(Key.SHIZUKU_KEEP_ALIVE, enabled)

    /** Gets the Shizuku auth key. */
    fun getShizukuAuthKey() = getString(Key.SHIZUKU_AUTH_KEY, DefaultsValue.SHIZUKU_AUTH_KEY) ?: DefaultsValue.SHIZUKU_AUTH_KEY

    /** Sets the Shizuku auth key. */
    fun setShizukuAuthKey(key: String) = setString(Key.SHIZUKU_AUTH_KEY, key)

    // -------- Pro & Billing --------

    /** Cached Play Billing Pro entitlement (legacy boolean; migrated into [getSubscriptionTierKey]). */
    fun isProUnlocked() = getBoolean(Key.IS_PRO_UNLOCKED, DefaultsValue.IS_PRO_UNLOCKED)

    /** Persists the legacy boolean flag alongside [setSubscriptionTierKey]. */
    fun setProUnlocked(unlocked: Boolean) = setBoolean(Key.IS_PRO_UNLOCKED, unlocked)

    /** Cached Play Billing subscription tier key ("free", "plus", or "pro"). */
    fun getSubscriptionTierKey(): String {
        val stored = getString(Key.SUBSCRIPTION_TIER, null)
        if (stored != null) return stored
        // Preserve entitlement for existing installs that only wrote IS_PRO_UNLOCKED.
        return if (isProUnlocked()) "pro" else DefaultsValue.SUBSCRIPTION_TIER
    }

    /** Persists the Play Billing subscription tier key locally for offline reliability. */
    fun setSubscriptionTierKey(tierKey: String) {
        setString(Key.SUBSCRIPTION_TIER, tierKey)
        setBoolean(Key.IS_PRO_UNLOCKED, tierKey == "pro")
    }

    /** Cached localized CallReel Plus price string returned by Google Play (e.g., "$19.99/yr"). */
    fun getPlusCachedPrice(): String? = getString(Key.PLUS_CACHED_PRICE, DefaultsValue.PLUS_CACHED_PRICE)

    /** Persists the localized CallReel Plus price string returned by Google Play. */
    fun setPlusCachedPrice(price: String?) = setString(Key.PLUS_CACHED_PRICE, price)

    /** Cached localized CallReel Pro price string returned by Google Play (e.g., "$29.99/yr"). */
    fun getProCachedPrice(): String? = getString(Key.PRO_CACHED_PRICE, DefaultsValue.PRO_CACHED_PRICE)

    /** Persists the localized CallReel Pro price string returned by Google Play. */
    fun setProCachedPrice(price: String?) = setString(Key.PRO_CACHED_PRICE, price)

    /** Debug-only override to simulate Pro unlocked during local QA. */
    fun isDebugForceProEnabled() = getBoolean(Key.DEBUG_FORCE_PRO, DefaultsValue.DEBUG_FORCE_PRO)

    /** Debug-only override setter. */
    fun setDebugForceProEnabled(enabled: Boolean) {
        setBoolean(Key.DEBUG_FORCE_PRO, enabled)
        setDebugForceTierKey(if (enabled) "pro" else "live")
    }

    /** Debug-only override tier key: "live", "free", "plus", or "pro". */
    fun getDebugForceTierKey(): String {
        val stored = getString(Key.DEBUG_FORCE_TIER, null)
        if (stored != null) return stored
        return if (isDebugForceProEnabled()) "pro" else DefaultsValue.DEBUG_FORCE_TIER
    }

    /** Sets the debug-only override tier key ("live", "free", "plus", or "pro"). */
    fun setDebugForceTierKey(tierKey: String) {
        setString(Key.DEBUG_FORCE_TIER, tierKey)
        setBoolean(Key.DEBUG_FORCE_PRO, tierKey == "pro")
    }

    /** ISO-8601 local date (YYYY-MM-DD) for accumulated free-tier daily recording usage. */
    fun getFreeDailyUsageDate(): String = getString(Key.FREE_DAILY_USAGE_DATE, DefaultsValue.FREE_DAILY_USAGE_DATE) ?: DefaultsValue.FREE_DAILY_USAGE_DATE

    /** Accumulated active recording duration in milliseconds used on [getFreeDailyUsageDate]. */
    fun getFreeDailyUsageMs(): Long = getLong(Key.FREE_DAILY_USAGE_MS, DefaultsValue.FREE_DAILY_USAGE_MS)

    /** Atomically updates the free-tier daily usage date and accumulated active recording duration. */
    fun setFreeDailyUsage(dateIso: String, usedMs: Long) {
        prefs.edit {
            putString(Key.FREE_DAILY_USAGE_DATE.id, dateIso)
            putLong(Key.FREE_DAILY_USAGE_MS.id, usedMs.coerceAtLeast(0L))
        }
    }

    // -------- PIN Lock Protection (Pro) --------

    /** True if the user enabled PIN protection to open CallReel. */
    fun isPinLockEnabled() = getBoolean(Key.PIN_LOCK_ENABLED, DefaultsValue.PIN_LOCK_ENABLED)

    /** Enables or disables PIN protection. */
    fun setPinLockEnabled(enabled: Boolean) = setBoolean(Key.PIN_LOCK_ENABLED, enabled)

    /** Base64-encoded PBKDF2 hash of the user's PIN, or null if not set. */
    fun getPinHash(): String? = getString(Key.PIN_HASH, DefaultsValue.PIN_HASH)

    /** Base64-encoded random salt for the user's PIN hash, or null if not set. */
    fun getPinSalt(): String? = getString(Key.PIN_SALT, DefaultsValue.PIN_SALT)

    /** Stores salted PIN hash and salt. */
    fun setPinCredentials(hashBase64: String?, saltBase64: String?) {
        setString(Key.PIN_HASH, hashBase64)
        setString(Key.PIN_SALT, saltBase64)
    }

    // -------- On-Device Transcription (Pro) --------

    /** True if finished calls should be transcribed automatically on-device with Parakeet. */
    fun isAutoTranscribeEnabled() = getBoolean(Key.AUTO_TRANSCRIBE_ENABLED, DefaultsValue.AUTO_TRANSCRIBE_ENABLED)

    /** Enables or disables automatic on-device call transcription. */
    fun setAutoTranscribeEnabled(enabled: Boolean) = setBoolean(Key.AUTO_TRANSCRIBE_ENABLED, enabled)

    // -------- Google Drive Backup --------

    /** Checks if automatic backup of finished recordings to Google Drive is enabled. */
    fun isGoogleDriveAutoUploadEnabled() = getBoolean(Key.GOOGLE_DRIVE_AUTO_UPLOAD, DefaultsValue.GOOGLE_DRIVE_AUTO_UPLOAD)

    /** Enables or disables automatic backup of finished recordings to Google Drive. */
    fun setGoogleDriveAutoUploadEnabled(enabled: Boolean) = setBoolean(Key.GOOGLE_DRIVE_AUTO_UPLOAD, enabled)

    /** Cached Google Drive folder ID for "CallReel Recordings". */
    fun getGoogleDriveFolderId(): String? = getString(Key.GOOGLE_DRIVE_FOLDER_ID, DefaultsValue.GOOGLE_DRIVE_FOLDER_ID)

    /** Persists the Google Drive folder ID for "CallReel Recordings". */
    fun setGoogleDriveFolderId(folderId: String?) = setString(Key.GOOGLE_DRIVE_FOLDER_ID, folderId)

    /** Set of SAF recording URI strings already uploaded to Google Drive. */
    fun getDriveUploadedUris(): Set<String> = getStringSet(Key.GOOGLE_DRIVE_UPLOADED_URIS, DefaultsValue.GOOGLE_DRIVE_UPLOADED_URIS)

    /** Marks a recording URI as uploaded to Google Drive (bounded to the most recent 500 entries). */
    fun markDriveUploaded(uriString: String) {
        val updated = (getDriveUploadedUris() + uriString).toList().takeLast(500).toSet()
        setStringSet(Key.GOOGLE_DRIVE_UPLOADED_URIS, updated)
    }

    // -------- Onboarding Hints --------

    /** True once the user has seen/dismissed the first-use "Enable recordings" gear tooltip. */
    fun hasSeenSettingsHint() = getBoolean(Key.SETTINGS_HINT_SEEN, DefaultsValue.SETTINGS_HINT_SEEN)

    /** Marks the first-use "Enable recordings" gear tooltip as seen. */
    fun setSettingsHintSeen(seen: Boolean) = setBoolean(Key.SETTINGS_HINT_SEEN, seen)
}
