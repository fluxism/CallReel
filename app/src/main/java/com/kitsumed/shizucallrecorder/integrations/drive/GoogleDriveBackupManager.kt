/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.integrations.drive

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.recording.RecordingNotificationHelper
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/**
 * Handles optional backup of CallReel recordings to the user's Google Drive using the
 * narrow non-restricted `drive.file` scope (accesses only files created by CallReel),
 * plus an instant "Send to Google Drive app" fallback that works without cloud OAuth setup.
 */
object GoogleDriveBackupManager {

    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val DRIVE_FOLDER_NAME = "CallReel Recordings"
    private const val GOOGLE_DRIVE_PACKAGE = "com.google.android.apps.docs"
    private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_API = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name"

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    sealed class AuthOutcome {
        data class Authorized(val accessToken: String) : AuthOutcome()
        data class NeedsResolution(val pendingIntent: PendingIntent) : AuthOutcome()
        data class Failed(val message: String) : AuthOutcome()
    }

    sealed class AuthActivityResult {
        data class Authorized(val accessToken: String) : AuthActivityResult()
        data object Canceled : AuthActivityResult()
        data class Failed(val statusCode: Int, val message: String) : AuthActivityResult()
    }

    sealed class UploadOutcome {
        data class Success(val fileName: String) : UploadOutcome()
        data class NeedsAuthorization(val pendingIntent: PendingIntent) : UploadOutcome()
        data class Failed(val message: String) : UploadOutcome()
    }

    /**
     * Checks or requests Google Drive (`drive.file`) authorization via Google Play Services Identity API.
     */
    suspend fun requestAuthorization(context: Context): AuthOutcome = suspendCancellableCoroutine { cont ->
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()

        Identity.getAuthorizationClient(context)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (!cont.isActive) return@addOnSuccessListener
                val pending = result.pendingIntent
                val token = result.accessToken
                when {
                    result.hasResolution() && pending != null -> cont.resume(AuthOutcome.NeedsResolution(pending))
                    !token.isNullOrBlank() -> cont.resume(AuthOutcome.Authorized(token))
                    else -> cont.resume(AuthOutcome.Failed("Google Drive did not return an access token."))
                }
            }
            .addOnFailureListener { e ->
                if (!cont.isActive) return@addOnFailureListener
                AppLogger.w("Google Drive authorization failed", e)
                cont.resume(AuthOutcome.Failed(e.localizedMessage ?: "Google Drive sign-in is unavailable on this device."))
            }
    }

    /**
     * Parses the ActivityResult returned by Google Play Services' authorization consent UI.
     * Inspects [data] even when [resultCode] != [Activity.RESULT_OK], because GMS finishes
     * AuthorizationActivity with RESULT_CANCELED and a serialized error Status extra on OAuth
     * configuration failures (such as UNREGISTERED_ON_API_CONSOLE / INTERNAL_ERROR).
     */
    fun parseAuthorizationActivityResult(
        context: Context,
        resultCode: Int,
        data: Intent?
    ): AuthActivityResult {
        if (data == null) {
            return if (resultCode == Activity.RESULT_CANCELED) {
                AuthActivityResult.Canceled
            } else {
                AuthActivityResult.Failed(
                    CommonStatusCodes.INTERNAL_ERROR,
                    "Google Drive authorization returned no result data (resultCode=$resultCode)."
                )
            }
        }
        return try {
            val token = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
                .accessToken
            if (!token.isNullOrBlank()) {
                AuthActivityResult.Authorized(token)
            } else {
                AuthActivityResult.Failed(
                    CommonStatusCodes.INTERNAL_ERROR,
                    "Google Drive authorization completed without an access token."
                )
            }
        } catch (e: ApiException) {
            val code = e.statusCode
            val msg = e.status.statusMessage ?: e.localizedMessage ?: CommonStatusCodes.getStatusCodeString(code)
            if (code == CommonStatusCodes.CANCELED) {
                AuthActivityResult.Canceled
            } else {
                AppLogger.w("Google Drive authorization activity failed (statusCode=$code, message=$msg)", e)
                AuthActivityResult.Failed(code, msg)
            }
        } catch (e: Exception) {
            AppLogger.w("Failed extracting Google Drive authorization result", e)
            AuthActivityResult.Failed(
                CommonStatusCodes.INTERNAL_ERROR,
                e.localizedMessage ?: "Failed extracting Google Drive authorization result."
            )
        }
    }

    /** Extracts the OAuth access token after the user completes the Google Drive consent UI. */
    fun extractAccessTokenFromIntent(context: Context, data: Intent?): String? {
        return when (val parsed = parseAuthorizationActivityResult(context, Activity.RESULT_OK, data)) {
            is AuthActivityResult.Authorized -> parsed.accessToken
            else -> null
        }
    }

    /**
     * Uploads a single SAF file to the user's `CallReel Recordings` Google Drive folder.
     */
    suspend fun uploadFile(
        context: Context,
        fileUri: Uri,
        fileName: String,
        mimeType: String,
        accessTokenOverride: String? = null
    ): UploadOutcome = withContext(Dispatchers.IO) {
        val token = accessTokenOverride ?: when (val auth = requestAuthorization(context)) {
            is AuthOutcome.Authorized -> auth.accessToken
            is AuthOutcome.NeedsResolution -> return@withContext UploadOutcome.NeedsAuthorization(auth.pendingIntent)
            is AuthOutcome.Failed -> return@withContext UploadOutcome.Failed(auth.message)
        }

        val preferences = AppPreferences(context)
        val folderId = resolveOrCreateFolder(token, preferences)
            ?: return@withContext UploadOutcome.Failed("Could not access or create '$DRIVE_FOLDER_NAME' in Google Drive.")

        val uploaded = multipartUpload(context, token, folderId, fileUri, fileName, mimeType)
        if (uploaded) {
            preferences.markDriveUploaded(fileUri.toString())
            AppLogger.i("Uploaded '$fileName' to Google Drive.")
            UploadOutcome.Success(fileName)
        } else {
            UploadOutcome.Failed("Google Drive upload failed. Check your connection and try again.")
        }
    }

    /**
     * Enqueues a fire-and-forget upload after a call recording ends (when "Save to Google Drive" is enabled).
     * Runs on an application-scoped IO coroutine so uploads complete even after the foreground service stops.
     */
    fun enqueuePostCallUpload(
        context: Context,
        audioUri: Uri?,
        videoUri: Uri?
    ) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        if (!prefs.isGoogleDriveAutoUploadEnabled()) return

        backgroundScope.launch {
            val targets = listOfNotNull(audioUri, videoUri).distinct()
            if (targets.isEmpty()) return@launch

            val notificationHelper = RecordingNotificationHelper(appContext)
            var uploadedCount = 0
            var needsAuth = false

            for (uri in targets) {
                val doc = DocumentFile.fromSingleUri(appContext, uri) ?: continue
                if (!doc.exists() || doc.length() <= 0L) continue
                val name = doc.name ?: "callreel_recording"
                val mime = doc.type ?: if (name.endsWith(".mp4", ignoreCase = true)) "video/mp4" else "audio/*"

                when (uploadFile(appContext, uri, name, mime)) {
                    is UploadOutcome.Success -> uploadedCount++
                    is UploadOutcome.NeedsAuthorization -> needsAuth = true
                    is UploadOutcome.Failed -> {
                        AppLogger.w("Auto-upload to Google Drive failed for $name")
                    }
                }
            }

            when {
                uploadedCount > 0 -> {
                    notificationHelper.showDriveBackupNotification(
                        title = appContext.getString(R.string.drive_notification_uploaded_title),
                        message = appContext.getString(R.string.drive_notification_uploaded_body, uploadedCount, DRIVE_FOLDER_NAME)
                    )
                }
                needsAuth -> {
                    notificationHelper.showDriveBackupNotification(
                        title = appContext.getString(R.string.drive_notification_auth_title),
                        message = appContext.getString(R.string.drive_notification_auth_body)
                    )
                }
            }
        }
    }

    /**
     * Opens the Google Drive app's native "Save to Drive" sheet if installed, falling back to Android's share sheet.
     * Works immediately with zero Google Cloud OAuth configuration.
     */
    fun openSaveToDriveApp(context: Context, fileUri: Uri, mimeType: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "audio/*" }
            putExtra(Intent.EXTRA_STREAM, fileUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val driveIntent = Intent(sendIntent).setPackage(GOOGLE_DRIVE_PACKAGE)
        val hasDriveApp = context.packageManager.resolveActivity(driveIntent, 0) != null

        val target = if (hasDriveApp) {
            driveIntent
        } else {
            Intent.createChooser(sendIntent, context.getString(R.string.drive_share_chooser_title))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(target) }.onFailure {
            AppLogger.w("Failed launching Google Drive share intent", it)
        }
    }

    private fun resolveOrCreateFolder(accessToken: String, preferences: AppPreferences): String? {
        preferences.getGoogleDriveFolderId()?.takeIf { it.isNotBlank() }?.let { cachedId ->
            if (verifyFolderExists(accessToken, cachedId)) return cachedId
        }

        // Search for existing CallReel folder created by this app.
        val query = "name='$DRIVE_FOLDER_NAME' and mimeType='application/vnd.google-apps.folder' and trashed=false"
        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val searchUrl = URL("$DRIVE_FILES_API?q=$encodedQuery&fields=files(id,name)&pageSize=1")

        runCatching {
            val conn = (searchUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            try {
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                    val files = JSONObject(body).optJSONArray("files")
                    if (files != null && files.length() > 0) {
                        val id = files.getJSONObject(0).optString("id")
                        if (id.isNotBlank()) {
                            preferences.setGoogleDriveFolderId(id)
                            return id
                        }
                    }
                } else {
                    val err = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }
                    AppLogger.w("Drive folder search HTTP $code: $err")
                }
            } finally {
                conn.disconnect()
            }
        }

        // Create the folder.
        return runCatching {
            val createUrl = URL("$DRIVE_FILES_API?fields=id")
            val payload = JSONObject().apply {
                put("name", DRIVE_FOLDER_NAME)
                put("mimeType", "application/vnd.google-apps.folder")
            }.toString()

            val conn = (createUrl.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                    val id = JSONObject(body).optString("id")
                    if (id.isNotBlank()) {
                        preferences.setGoogleDriveFolderId(id)
                        id
                    } else {
                        null
                    }
                } else {
                    val err = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }
                    AppLogger.w("Drive folder create HTTP $code: $err")
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun verifyFolderExists(accessToken: String, folderId: String): Boolean {
        return runCatching {
            val url = URL("$DRIVE_FILES_API/$folderId?fields=id,trashed")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            try {
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                    !JSONObject(body).optBoolean("trashed", false)
                } else {
                    false
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun multipartUpload(
        context: Context,
        accessToken: String,
        folderId: String,
        fileUri: Uri,
        fileName: String,
        mimeType: String
    ): Boolean {
        val boundary = "CallReelBoundary${System.currentTimeMillis()}"
        val metadataJson = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put(folderId))
        }.toString()

        val resolvedMime = mimeType.ifBlank { "application/octet-stream" }

        return runCatching {
            val input = context.contentResolver.openInputStream(fileUri) ?: return false
            val conn = (URL(DRIVE_UPLOAD_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 60_000
                setChunkedStreamingMode(64 * 1024)
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }
            try {
                input.use { fileStream ->
                    BufferedOutputStream(conn.outputStream).use { out ->
                        val header = buildString {
                            append("--$boundary\r\n")
                            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                            append(metadataJson)
                            append("\r\n--$boundary\r\n")
                            append("Content-Type: $resolvedMime\r\n\r\n")
                        }
                        out.write(header.toByteArray(Charsets.UTF_8))

                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = fileStream.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }

                        out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                        out.flush()
                    }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    val err = conn.errorStream?.let { BufferedReader(InputStreamReader(it)).use(BufferedReader::readText) }
                    AppLogger.w("Drive upload HTTP $code: $err")
                }
                code in 200..299
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            AppLogger.w("Drive multipart upload threw exception", it)
        }.getOrDefault(false)
    }
}
