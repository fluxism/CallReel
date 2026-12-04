/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.system

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.AppUrls
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import com.kitsumed.shizucallrecorder.utils.AppLogger
/**
 * A folder-picker that asks for long-term read and write access to the chosen folder.
 *
 * Android normally only grants temporary access to a folder. This contract also requests
 * "persistable" access so the app can still read and write the folder after a reboot -
 * without asking the user again.
 */
class PersistentFolderPickerContract : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return super.createIntent(context, input).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            // Makes the access survive app restarts and reboots.
            addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_PREFIX_URI_PERMISSION)
        }
    }
}

/**
 * Locks in long-term read and write access to [uri] so it remains valid after a reboot.
 * Call this immediately after the user picks a folder with [PersistentFolderPickerContract].
 *
 * @param uri The folder URI returned by [PersistentFolderPickerContract].
 */
fun Context.takePersistableFolderPermission(uri: Uri) {
    contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    )
}

/**
 * Opens the App Info page for this app.
 * The user can manually grant or revoke permissions from here.
 */
fun Context.openAppSettings() {
    launchSmartIntent(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = "package:$packageName".toUri()
        }
    )
}

/**
 * Opens the Shizuku app.
 * If Shizuku is not installed, opens Shizuku's Google Play Store page so the user can install it.
 */
fun Context.openShizukuManager() {
    val launchIntent = ShizukuConnectionManager.getPackageName(this)
        ?.let { packageManager.getLaunchIntentForPackage(it) }
    if (launchIntent != null) {
        launchSmartIntent(launchIntent)
    } else {
        openShizukuPlayStore()
    }
}

/** Opens Shizuku's Google Play Store page in the Play Store or browser. */
fun Context.openShizukuPlayStore() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.SHIZUKU_PLAY_STORE.toUri() })
}

/** Opens Shizuku's GitHub releases page in the browser. */
fun Context.openShizukuGithub() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.SHIZUKU_GITHUB_RELEASES.toUri() })
}

/** Opens Shizuku's detailed setup guide wiki page in the browser. */
fun Context.openShizukuSetupGuide() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.SHIZUKU_SETUP_GUIDE.toUri() })
}

/** Opens Google Play's subscription management screen. */
fun Context.openPlaySubscriptions() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.PLAY_SUBSCRIPTIONS.toUri() })
}

/**
 * Opens an email composer pre-addressed to CallReel Pro VIP Support with device details,
 * falling back to the online support page if no email app is installed.
 */
fun Context.openVipSupportEmail(appVersion: String) {
    val subject = "[CallReel Pro VIP Support] $appVersion"
    val body = buildString {
        appendLine("Hi CallReel VIP Support,")
        appendLine()
        appendLine("Describe your question or issue below:")
        appendLine()
        appendLine("---")
        appendLine("App: CallReel $appVersion")
        appendLine("Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
    }
    val mailtoUri = Uri.Builder()
        .scheme("mailto")
        .opaquePart(AppUrls.VIP_SUPPORT_EMAIL)
        .build()
    val emailIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(AppUrls.VIP_SUPPORT_EMAIL))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    try {
        launchSmartIntent(emailIntent)
    } catch (_: Exception) {
        launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.SUPPORT_PAGE.toUri() })
    }
}

/** Opens the project GitHub page in the browser. */
fun Context.openGithub() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.GITHUB_REPOSITORY.toUri() })
}

/** Opens the Github wiki/documentation page in the browser. */
fun Context.openGithubWiki() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.GITHUB_WIKI.toUri() })
}

/** Opens the Github report issue page in the browser. */
fun Context.openGithubReportIssue() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.GITHUB_NEW_ISSUE.toUri() })
}

fun Context.openGithubSponsor() {
    launchSmartIntent(Intent(Intent.ACTION_VIEW).apply { data = AppUrls.GITHUB_SPONSOR.toUri() })
}

/**
 * Launches [intent] safely regardless of whether this [Context] is an [Activity] or not.
 *
 * When called from a non-Activity context (e.g. a ViewModel's applicationContext or a
 * background Service), Android requires [Intent.FLAG_ACTIVITY_NEW_TASK] to start a new
 * Activity.
 * @param intent The [Intent] to launch. The flag is added in-place only when needed.
 */
private fun Context.launchSmartIntent(intent: Intent) {
    if (this !is Activity) {
        if (BuildConfig.DEBUG) {
            AppLogger.w(
                "launchSmartIntent called from a non-Activity context (${this::class.simpleName}). " +
                "FLAG_ACTIVITY_NEW_TASK will be added automatically, but the user may not be able " +
                "to press Back to return to this app from the launched screen."
            )
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        AppLogger.e("No app available to handle intent: $intent", e)
    }
}
