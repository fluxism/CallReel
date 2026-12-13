/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitsumed.shizucallrecorder.AppUrls
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.ForkConfig
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.billing.BillingManager
import com.kitsumed.shizucallrecorder.billing.ProEntitlement
import com.kitsumed.shizucallrecorder.billing.ProState
import com.kitsumed.shizucallrecorder.billing.SubscriptionTier
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.integrations.drive.GoogleDriveBackupManager
import com.kitsumed.shizucallrecorder.security.PinManager
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.system.PersistentFolderPickerContract
import com.kitsumed.shizucallrecorder.system.openGithubReportIssue
import com.kitsumed.shizucallrecorder.system.openGithubWiki
import com.kitsumed.shizucallrecorder.system.openVipSupportEmail
import com.kitsumed.shizucallrecorder.system.storage.SafHelper
import com.kitsumed.shizucallrecorder.system.takePersistableFolderPermission
import com.kitsumed.shizucallrecorder.transcription.ParakeetModelManager
import com.kitsumed.shizucallrecorder.transcription.ParakeetModelState
import com.kitsumed.shizucallrecorder.ui.common.CallReelLogoMark
import com.kitsumed.shizucallrecorder.ui.common.ContactSelectionDialog
import com.kitsumed.shizucallrecorder.ui.common.FileNameFormatDialog
import com.kitsumed.shizucallrecorder.ui.common.M3DropdownField
import com.kitsumed.shizucallrecorder.ui.common.OptionItem
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerState
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerType
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerViewModel
import com.kitsumed.shizucallrecorder.ui.viewmodels.DebugAction
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsViewModel
import com.mikepenz.aboutlibraries.ui.compose.android.produceLibraries
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.kitsumed.shizucallrecorder.system.permissions.PermissionChecks
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.xmlpull.v1.XmlPullParser
import java.util.Locale
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingSource
import com.kitsumed.shizucallrecorder.data.recording.VideoRecordingSupport
import com.mikepenz.aboutlibraries.ui.compose.style.LibraryActionBadges
import com.mikepenz.aboutlibraries.ui.compose.variant.LibrariesVariant
import com.mikepenz.aboutlibraries.ui.compose.variant.LibraryActionMode
import com.mikepenz.aboutlibraries.ui.compose.variant.LibraryBadges
import kotlin.time.Duration.Companion.milliseconds

/**
 * Stateful wrapper for the Settings screen that connects [SettingsViewModel] to [SettingsContent].
 *
 * @param viewModel Handles saving whenever the user changes a setting.
 * @param modifier  Optional modifier for the root [Surface].
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: (() -> Unit)? = null,
    openProUpgradeRequested: Boolean = false,
    onProUpgradeRequestConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val billingManager = remember(context) { BillingManager.getInstance(context) }
    val proState by billingManager.proState.collectAsState()
    var showProUpgradeDialog by remember { mutableStateOf(false) }
    var upgradeInitialTier by remember { mutableStateOf(SubscriptionTier.PRO) }

    LaunchedEffect(openProUpgradeRequested) {
        if (openProUpgradeRequested) {
            billingManager.clearFeedback()
            upgradeInitialTier = SubscriptionTier.PRO
            showProUpgradeDialog = true
            onProUpgradeRequestConsumed()
        }
    }
    
    // Trigger recomposition when settings change by viewmodel.refresh()
    val updateTrigger by viewModel.updateTrigger.collectAsState()

    // ContactPickerViewModel owns the contact-loading logic and dialog state.
    val contactPickerViewModel: ContactPickerViewModel = viewModel()
    val contactPickerState by contactPickerViewModel.contactPickerState.collectAsState()

    // Folder picker — PersistentFolderPickerContract keeps access alive after a reboot.
    val folderPickerLauncher = rememberLauncherForActivityResult(PersistentFolderPickerContract()) { uri ->
        if (uri != null) {
            context.takePersistableFolderPermission(uri)
            viewModel.preferences.setRecordingFolderUri(uri)
        }
        viewModel.refresh()
    }

    // Export logs picker — creates a new text file and gives us access to write to it, then passes the URI to the viewmodel for writing.
    val exportLogLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportLogs(uri)
        }
    }

    SettingsContent(
        preferences = viewModel.preferences,
        updateTrigger = updateTrigger,
        actions = viewModel,
        proState = proState,
        onNavigateBack = onNavigateBack,
        onOpenProUpgrade = { preferredTier ->
            billingManager.clearFeedback()
            upgradeInitialTier = preferredTier
            showProUpgradeDialog = true
        },
        onDebugForceTierChanged = { tierKey ->
            billingManager.setDebugForceTier(tierKey)
            viewModel.refresh()
        },
        onRefreshSettings = { viewModel.refresh() },
        contactPickerState = contactPickerState,
        onSelectFolder = { folderPickerLauncher.launch(null) },
        onOpenContactsIncoming = { contactPickerViewModel.openContactPicker(ContactPickerType.INCOMING) },
        onOpenContactsOutgoing = { contactPickerViewModel.openContactPicker(ContactPickerType.OUTGOING) },
        onConfirmContacts = { lookupIDs ->
            contactPickerViewModel.confirmContactPicker(lookupIDs)
            // Refresh the screen so the new contact list information is shown immediately after confirming and closing the dialog.
            viewModel.refresh()
        },
        onDismissContacts = { contactPickerViewModel.dismissContactPicker() },
        onExportLogs = { exportLogLauncher.launch("callreel_bug_report.log") },
        modifier = modifier
    )

    if (showProUpgradeDialog) {
        ProUpgradeDialog(
            proState = proState,
            initialSelectedTier = upgradeInitialTier,
            onSubscribeClick = { tier ->
                context.findActivity()?.let { activity ->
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
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Stateless visual layer for the Settings screen.
 *
 * @param preferences            The [AppPreferences] instance to read data from.
 * @param updateTrigger          Trigger value to force/detect recomposition when settings change.
 * @param actions                Implementation of [SettingsActions] to handle user interaction.
 * @param contactPickerState     Current state of the contact picker dialog.
 * @param onSelectFolder         Called when the user taps the recording-folder row.
 * @param onOpenContactsIncoming Called to open picker for incoming contacts.
 * @param onOpenContactsOutgoing Called to open picker for outgoing contacts.
 * @param onConfirmContacts      Called when contacts are confirmed from the dialog.
 * @param onDismissContacts      Called when we want to close the dialog without confirmation/saving.
 * @param onExportLogs           Called to export diagnostic logs using SAF.
 * @param modifier               Optional size/position modifier.
 */
@Composable
fun SettingsContent(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    proState: ProState = ProState(),
    onNavigateBack: (() -> Unit)? = null,
    onOpenProUpgrade: (SubscriptionTier) -> Unit = {},
    onDebugForceTierChanged: (String) -> Unit = {},
    onRefreshSettings: () -> Unit = {},
    contactPickerState: ContactPickerState?,
    onSelectFolder: () -> Unit,
    onOpenContactsIncoming: () -> Unit,
    onOpenContactsOutgoing: () -> Unit,
    onConfirmContacts: (Set<String>) -> Unit,
    onDismissContacts: () -> Unit,
    onExportLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            // Equivalent to .safeDrawingPadding() but allow UI to extend behind the status bar when scrolling
            contentPadding = WindowInsets.safeDrawing
                .add(WindowInsets(left = 20.dp, right = 20.dp, top = 8.dp, bottom = 0.dp))
                .asPaddingValues(),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onNavigateBack != null) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.general_close)
                                )
                            }
                        } else {
                            CallReelLogoMark(
                                width = 30.dp,
                                height = 20.dp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = stringResource(R.string.general_settings),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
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
                                SubscriptionTier.FREE -> stringResource(
                                    R.string.pro_free_badge_short,
                                    ProEntitlement.FREE_RECORDING_LIMIT_HOURS
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (proState.hasPlusAccess) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            item {
                ProStatusBanner(
                    proState = proState,
                    onUpgradeClick = onOpenProUpgrade
                )
            }
            item {
                RecordingSection(
                    preferences = preferences,
                    updateTrigger = updateTrigger,
                    actions = actions,
                    hasPlusAccess = proState.hasPlusAccess,
                    onRequestPlusUpgrade = { onOpenProUpgrade(SubscriptionTier.PLUS) },
                    onSelectFolder = onSelectFolder,
                    onOpenContactsIncoming = onOpenContactsIncoming,
                    onOpenContactsOutgoing = onOpenContactsOutgoing
                )
            }
            item {
                TranscriptionSection(
                    preferences = preferences,
                    updateTrigger = updateTrigger,
                    hasProAccess = proState.hasProAccess,
                    onRequestProUpgrade = { onOpenProUpgrade(SubscriptionTier.PRO) },
                    onRefreshSettings = onRefreshSettings
                )
            }
            item { AudioSection(preferences, updateTrigger, actions) }
            item {
                SecuritySection(
                    preferences = preferences,
                    updateTrigger = updateTrigger,
                    actions = actions,
                    hasProAccess = proState.hasProAccess,
                    onRequestProUpgrade = { onOpenProUpgrade(SubscriptionTier.PRO) },
                    onRefreshSettings = onRefreshSettings
                )
            }
            item { VisualSection(preferences, updateTrigger, actions) }
            item {
                AboutSection(
                    versionString = actions.getAppVersion(),
                    hasProAccess = proState.hasProAccess,
                    onRequestProUpgrade = { onOpenProUpgrade(SubscriptionTier.PRO) }
                )
            }
            item {
                DebugSection(
                    preferences = preferences,
                    updateTrigger = updateTrigger,
                    actions = actions,
                    onExportLogs = onExportLogs,
                    onDebugForceTierChanged = onDebugForceTierChanged
                )
            }
            item {  } // extra padding at bottom
        }
    }

    // The contact-picker dialog sits on top of the settings content.
    contactPickerState?.let { picker ->
        ContactSelectionDialog(
            title = when (picker.type) {
                ContactPickerType.INCOMING -> stringResource(R.string.settings_select_contacts_incoming)
                ContactPickerType.OUTGOING -> stringResource(R.string.settings_select_contacts_outgoing)
            },
            contacts = picker.contacts,
            initialSelection = picker.selectedContactsLookupId,
            onConfirm = onConfirmContacts,
            onDismiss = onDismissContacts
        )
    }
}

// ── Settings sections ──────────────────────────────────────────────────────────────────────

/** Shows the app version, server version, clipboard buttons, and a GitHub link.
 */
@Composable
private fun AboutSection(
    versionString: String,
    hasProAccess: Boolean,
    onRequestProUpgrade: () -> Unit
) {
    val context = LocalContext.current

    var showLicensesDialog by remember() { mutableStateOf(false) }
    var showSponsorScreen by remember() { mutableStateOf(false) }

    SettingsSection(title = stringResource(R.string.settings_section_about)) {
        // VIP Priority Support (CallReel Pro)
        ListItem(
            modifier = Modifier
                .clickable {
                    if (hasProAccess) {
                        context.openVipSupportEmail(versionString)
                    } else {
                        onRequestProUpgrade()
                    }
                }
                .semantics(mergeDescendants = true) {},
            leadingContent = {
                Icon(
                    imageVector = Icons.Default.SupportAgent,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            headlineContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_vip_support_title),
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.pro_badge_short),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            },
            supportingContent = {
                Text(
                    text = if (hasProAccess) {
                        stringResource(R.string.settings_vip_support_desc_active)
                    } else {
                        stringResource(R.string.settings_vip_support_desc_gate)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            trailingContent = {
                Icon(
                    imageVector = if (hasProAccess) Icons.Default.ChevronRight else Icons.Default.Lock,
                    contentDescription = null,
                    tint = if (hasProAccess) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

        ListItem(
            headlineContent = { Text(versionString) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        // FORK: the upstream licence (additional terms 3 and 4) requires a visible fork notice linking to the original project.
        ListItem(
            modifier = Modifier
                .clickable { context.startActivity(Intent(Intent.ACTION_VIEW, AppUrls.UPSTREAM_REPOSITORY.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .semantics(mergeDescendants = true) {},
            headlineContent = { Text(stringResource(R.string.about_fork_notice), style = MaterialTheme.typography.bodyMedium) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, AppUrls.WEBSITE.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.settings_open_website)) }
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, AppUrls.PRIVACY_POLICY.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.settings_open_privacy_policy)) }
        }
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { context.openGithubWiki() },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.settings_open_github_Wiki)) }
            OutlinedButton(
                onClick = { showLicensesDialog = true },
                modifier = Modifier.weight(1f)
            ) { Text(stringResource(R.string.settings_view_licenses)) }
        }
        if (ForkConfig.SHOW_UPSTREAM_SPONSOR_PROMPTS) { // FORK: see ForkConfig
            Button(
                onClick = { showSponsorScreen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) { Text(stringResource(R.string.sponsor_title)) }
        }
    }

    if (showSponsorScreen) {
        Dialog(
            onDismissRequest = { showSponsorScreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false, // False for edge-to-edge, since our SponsorScreen take full screen
                decorFitsSystemWindows = false,
                dismissOnClickOutside = false,
                dismissOnBackPress = true,

            )
        ) {
            SponsorScreen(onDismiss = { showSponsorScreen = false })
        }
    }

    // Handle license dialog
    if (showLicensesDialog) {
        Dialog(
            onDismissRequest = { showLicensesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.general_licenses),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(16.dp)
                    )

                    val libraries by produceLibraries(R.raw.aboutlibraries)
                    LibrariesContainer(libraries,
                        Modifier
                            .fillMaxSize()
                            .weight(1f),
                        variant = LibrariesVariant.Refined,
                        badges = LibraryBadges(version = true, license = true, author = true, description = true, funding = false),
                        actionMode = LibraryActionMode.Chips
                    )
                    TextButton(
                        onClick = { showLicensesDialog = false },
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(8.dp)
                    ) {
                        Text(stringResource(R.string.general_close))
                    }
                }
            }
        }
    }
}

/** Shows the theme and dynamic colour settings.
 *
 * @param preferences   The [AppPreferences] instance to read data from.
 * @param updateTrigger Trigger value to force recomposition when settings change.
 * @param actions       Implementation of [SettingsActions] to handle user interaction.
 */
@Composable
private fun VisualSection(preferences: AppPreferences, updateTrigger: Int, actions: SettingsActions) {
    val currentThemeMode = remember(updateTrigger) { preferences.getThemeMode() }
    val isDynamicColorEnabled = remember(updateTrigger) { preferences.isDynamicColorEnabled() }
    val isShowToastsEnabled = remember(updateTrigger) { preferences.isShowToastsEnabled() }
    val isRecordingOverlayEnabled = remember(updateTrigger) { preferences.isOverlayEnabled() }
    val context = LocalContext.current
    val resources = LocalResources.current

    // Read the current applied language without warnings
    val currentLanguage = remember {
        val currentLocales = AppCompatDelegate.getApplicationLocales()
        if (currentLocales.isEmpty) "" else currentLocales[0]?.toLanguageTag() ?: ""
    }

    // Fetch available languages from dynamically generated XML resource file.
    val languageOptions = remember(context) {
        val options = mutableListOf(OptionItem("", resources.getString(R.string.settings_language_system)))

        // Suppress the warning right here since AGP create this file dynamically at compile time
        @SuppressLint("DiscouragedApi")
        val resId = resources.getIdentifier("_generated_res_locale_config", "xml", context.packageName)

        try {
            val parser = resources.getXml(resId)
            var eventType = parser.eventType

            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                    val localeName = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
                    if (localeName != null) {
                        val locale = Locale.forLanguageTag(localeName)
                        val displayName = locale.getDisplayName(locale).replaceFirstChar {
                            if (it.isLowerCase()) it.titlecase(locale) else it.toString()
                        }
                        options.add(OptionItem(localeName, displayName))
                    }
                }
                eventType = parser.next()
            }
        } catch (_: Exception) {
            options.add(OptionItem("en", "English (Provided as fallback)"))
        }
        options.distinctBy { it.key }
    }

    SettingsSection(title = stringResource(R.string.settings_section_visual)) {
        M3DropdownField(
            label = stringResource(R.string.settings_language),
            selected = languageOptions.find { it.key == currentLanguage } ?: languageOptions.first(),
            options = languageOptions,
            onOptionSelected = { actions.setAppLanguage(it.key) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        val themeOptions = AppPreferences.ThemeMode.entries.map { mode ->
            OptionItem(mode.key, stringResource(mode.displayNameResId))
        }
        val defaultThemeMode = AppPreferences.DefaultsValue.THEME_MODE.key
        M3DropdownField(
            label    = stringResource(R.string.settings_theme_mode),
            selected = themeOptions.find { it.key == currentThemeMode.key } 
                ?: themeOptions.find { it.key == defaultThemeMode } 
                ?: themeOptions.first(),
            options  = themeOptions,
            onOptionSelected = { actions.setThemeMode(AppPreferences.ThemeMode.fromKey(it.key)) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        ToggleListItem(
            label           = stringResource(R.string.settings_dynamic_color),
            checked         = isDynamicColorEnabled,
            onCheckedChange = { actions.setDynamicColorEnabled(it) }
        )
        ToggleListItem(
            label           = stringResource(R.string.settings_show_toasts),
            checked         = isShowToastsEnabled,
            onCheckedChange = { actions.setShowToastsEnabled(it) }
        )
        ToggleListItem(
            label = stringResource(R.string.settings_overlay_title),
            description = stringResource(R.string.settings_overlay_subtitle),
            checked = isRecordingOverlayEnabled,
            onCheckedChange = { enabled ->
                if (enabled && !PermissionChecks.hasOverlayPermission(context)) {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        "package:${context.packageName}".toUri()
                    )
                    context.startActivity(intent)
                } else {
                    actions.setOverlayEnabled(enabled)
                }
            }
        )
    }
}

/** Shows On-Device AI Transcription settings (NVIDIA Parakeet TDT 0.6B v2 · CallReel Pro). */
@Composable
private fun TranscriptionSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    hasProAccess: Boolean,
    onRequestProUpgrade: () -> Unit,
    onRefreshSettings: () -> Unit
) {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val modelManager = remember(context, isPreview) {
        if (isPreview) null else ParakeetModelManager.getInstance(context)
    }
    val modelState by (modelManager?.state?.collectAsState() ?: remember { mutableStateOf<ParakeetModelState>(ParakeetModelState.NotInstalled) })
    val autoTranscribe = remember(updateTrigger) { preferences.isAutoTranscribeEnabled() }

    SettingsSection(title = stringResource(R.string.settings_section_transcription)) {
        ListItem(
            leadingContent = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            headlineContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.transcription_model_title),
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.pro_badge_short),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            },
            supportingContent = {
                Text(
                    text = when (val state = modelState) {
                        is ParakeetModelState.NotInstalled -> if (hasProAccess) {
                            stringResource(R.string.transcription_model_not_installed)
                        } else {
                            stringResource(R.string.transcription_pro_gate_desc)
                        }
                        is ParakeetModelState.Downloading -> {
                            val pct = state.progress?.let { " (${(it * 100).toInt()}%)" }.orEmpty()
                            "${state.message}$pct"
                        }
                        is ParakeetModelState.Ready -> stringResource(R.string.transcription_model_ready)
                        is ParakeetModelState.Error -> state.reason
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (modelState is ParakeetModelState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )

        val currentModelState = modelState
        if (currentModelState is ParakeetModelState.Downloading) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentModelState.progress != null) {
                    LinearProgressIndicator(
                        progress = { currentModelState.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                OutlinedButton(
                    onClick = { modelManager?.cancelDownload() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.general_cancel))
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentModelState is ParakeetModelState.Ready) {
                    OutlinedButton(
                        onClick = { modelManager?.deleteModel() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.transcription_delete_model))
                    }
                } else {
                    Button(
                        onClick = {
                            if (hasProAccess) {
                                modelManager?.startDownload()
                            } else {
                                onRequestProUpgrade()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (hasProAccess) Icons.Default.Download else Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.transcription_download_button))
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), thickness = 0.5.dp)

        ToggleListItem(
            label = stringResource(R.string.transcription_auto_title),
            description = if (hasProAccess) {
                stringResource(R.string.transcription_auto_desc)
            } else {
                stringResource(R.string.transcription_pro_gate_desc)
            },
            checked = hasProAccess && autoTranscribe,
            onCheckedChange = { wantEnabled ->
                if (!hasProAccess) {
                    onRequestProUpgrade()
                } else {
                    preferences.setAutoTranscribeEnabled(wantEnabled)
                    onRefreshSettings()
                }
            }
        )
    }
}

/** Shows the security settings.
 *
 * @param preferences   The [AppPreferences] instance to read data from.
 * @param updateTrigger Trigger value to force recomposition when settings change.
 * @param actions       Implementation of [SettingsActions] to handle user interaction.
 */
@Composable
private fun SecuritySection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    hasProAccess: Boolean,
    onRequestProUpgrade: () -> Unit,
    onRefreshSettings: () -> Unit
) {
    val autoManageShizuku = remember(updateTrigger) { preferences.isShizukuAutoManageEnabled() }
    val shizukuStartOnRecord = remember(updateTrigger) { preferences.isShizukuStartOnRecordEnabled() }
    val shizukuKeepAlive = remember(updateTrigger) { preferences.isShizukuKeepAliveEnabled() }
    val shizukuAuthKey = remember(updateTrigger) { preferences.getShizukuAuthKey() }
    val isPinEnabled = remember(updateTrigger) {
        preferences.isPinLockEnabled() && PinManager.hasPinConfigured(preferences)
    }
    var pinDialogMode by remember { mutableStateOf<PinSetupMode?>(null) }

    SettingsSection(title = stringResource(R.string.settings_section_security)) {
        // App PIN Lock Protection (CallReel Pro)
        ListItem(
            modifier = Modifier
                .clickable {
                    if (!hasProAccess) {
                        onRequestProUpgrade()
                    } else {
                        pinDialogMode = if (isPinEnabled) PinSetupMode.DISABLE else PinSetupMode.CREATE
                    }
                }
                .semantics(mergeDescendants = true) {},
            leadingContent = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            headlineContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_pin_lock_title),
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = stringResource(R.string.pro_badge_short),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                        )
                    }
                }
            },
            supportingContent = {
                Text(
                    text = if (hasProAccess) {
                        stringResource(R.string.settings_pin_lock_desc)
                    } else {
                        stringResource(R.string.settings_pin_lock_desc_pro_gate)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            },
            trailingContent = {
                Switch(
                    checked = hasProAccess && isPinEnabled,
                    onCheckedChange = { wantEnabled ->
                        if (!hasProAccess) {
                            onRequestProUpgrade()
                        } else {
                            pinDialogMode = if (wantEnabled) PinSetupMode.CREATE else PinSetupMode.DISABLE
                        }
                    }
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )

        if (hasProAccess && isPinEnabled) {
            ListItem(
                modifier = Modifier
                    .clickable { pinDialogMode = PinSetupMode.CHANGE }
                    .semantics(mergeDescendants = true) {},
                headlineContent = { Text(stringResource(R.string.settings_pin_change_title)) },
                supportingContent = { Text(stringResource(R.string.settings_pin_change_desc), style = MaterialTheme.typography.bodySmall) },
                trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            )
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp), thickness = 0.5.dp)

        ToggleListItem(
            label           = stringResource(R.string.settings_shizuku_auto_manage),
            checked         = autoManageShizuku,
            onCheckedChange = { actions.setShizukuAutoManageEnabled(it) },
            description     = stringResource(R.string.settings_shizuku_auto_manage_desc)
        )

        AnimatedVisibility(
            visible = autoManageShizuku,
            enter = fadeIn(animationSpec = tween(durationMillis = 500)) +
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(durationMillis = 450)) +
                    shrinkVertically(
                        animationSpec = tween(durationMillis = 450, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Column {
                var textState by remember(shizukuAuthKey) { mutableStateOf(shizukuAuthKey) }
                var isFocused by remember { mutableStateOf(false) }

                // Listen for textState updates
                LaunchedEffect(textState) {
                    // LaunchedEffect cancels the previous block and restarts when updating too quickly.
                    delay(100.milliseconds)
                    if (textState != shizukuAuthKey) {
                        actions.setShizukuAuthKey(textState)
                    }
                }

                OutlinedTextField(
                    value    = textState,
                    onValueChange = { textState = it },
                    label    = { Text(stringResource(R.string.settings_shizuku_auth_key)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        .onFocusChanged { isFocused = it.isFocused },
                    singleLine = true,
                    isError = textState.isBlank(),
                    visualTransformation = if (isFocused) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Password, showKeyboardOnFocus = true),
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null
                        )
                    }
                )

                if (textState.trim().isEmpty()) {
                    WarningCard(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        message = stringResource(R.string.recording_shizuku_auth_key_missing))
                }

                ToggleListItem(
                    label           = stringResource(R.string.settings_shizuku_start_on_record),
                    checked         = shizukuStartOnRecord,
                    onCheckedChange = { actions.setShizukuStartOnRecordEnabled(it) },
                    description     = stringResource(R.string.settings_shizuku_start_on_record_desc)
                )

                ToggleListItem(
                    label           = stringResource(R.string.settings_shizuku_keep_alive),
                    checked         = shizukuKeepAlive,
                    onCheckedChange = { actions.setShizukuKeepAliveEnabled(it) },
                    description     = stringResource(R.string.settings_shizuku_keep_alive_desc)
                )
            }
        }
    }

    pinDialogMode?.let { mode ->
        PinSetupDialog(
            mode = mode,
            onVerifyCurrentPin = { candidate -> PinManager.verifyStoredPin(preferences, candidate) },
            onPinConfirmed = { newPin ->
                PinManager.saveAndEnablePin(preferences, newPin)
                pinDialogMode = null
                onRefreshSettings()
            },
            onPinDisabled = {
                PinManager.disableAndClearPin(preferences)
                pinDialogMode = null
                onRefreshSettings()
            },
            onDismiss = { pinDialogMode = null }
        )
    }
}

/** Shows the recording folder, auto-record toggles, and contact-filter options.
 *
 * @param preferences              The [AppPreferences] instance to read data from.
 * @param updateTrigger          Trigger value to force recomposition when settings change.
 * @param actions                Implementation of [SettingsActions] to handle user interaction.
 * @param onSelectFolder         Called when the user taps the recording-folder row; opens the SAF picker
 *                               whose launcher lives in AppNavigation.
 * @param onOpenContactsIncoming Called when the user wants to pick incoming contacts to ignore;
 *                               opens the [ContactSelectionDialog] via [ContactPickerViewModel].
 * @param onOpenContactsOutgoing Called when the user wants to pick outgoing contacts to ignore;
 *                               opens the [ContactSelectionDialog] via [ContactPickerViewModel].
 */
@Composable
private fun RecordingSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    hasPlusAccess: Boolean,
    onRequestPlusUpgrade: () -> Unit,
    onSelectFolder: () -> Unit,
    onOpenContactsIncoming: () -> Unit,
    onOpenContactsOutgoing: () -> Unit
) {
    val context = LocalContext.current
    
    // Evaluate these here so they are fetched on every recomposition.
    val recordingFolderLabel = remember(updateTrigger) { SafHelper.getFolderDisplayNameOrNull(context, preferences.getRecordingFolderUri()) }
    val driveAutoUploadEnabled = remember(updateTrigger) { preferences.isGoogleDriveAutoUploadEnabled() }
    val scope = rememberCoroutineScope()
    var driveSwitchChecked by remember(driveAutoUploadEnabled) { mutableStateOf(driveAutoUploadEnabled) }
    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        when (GoogleDriveBackupManager.parseAuthorizationActivityResult(context, result.resultCode, result.data)) {
            is GoogleDriveBackupManager.AuthActivityResult.Authorized -> {
                preferences.setGoogleDriveAutoUploadEnabled(true)
                driveSwitchChecked = true
                Toast.makeText(context, context.getString(R.string.drive_auto_backup_enabled_msg), Toast.LENGTH_SHORT).show()
            }
            is GoogleDriveBackupManager.AuthActivityResult.Canceled -> {
                Toast.makeText(context, context.getString(R.string.drive_auth_canceled_msg), Toast.LENGTH_SHORT).show()
            }
            is GoogleDriveBackupManager.AuthActivityResult.Failed -> {
                Toast.makeText(context, context.getString(R.string.drive_auth_setup_hint), Toast.LENGTH_LONG).show()
            }
        }
    }
    val callDetectionMode = remember(updateTrigger) { preferences.getCallDetectionMode() }
    val recordThirdPartyCalls = remember(updateTrigger) { preferences.isRecordThirdPartyCallsEnabled() }
    val videoRecordingEnabled = remember(updateTrigger) { preferences.isVideoRecordingEnabled() }
    val fileNameFormat = remember(updateTrigger) { preferences.getFileNameTemplate() }
    val postRecordingFileNotifications = remember(updateTrigger) { preferences.isPostRecordingFileActionsNotificationEnabled() }
    val isVibrationEnabled = remember(updateTrigger) { preferences.isVibrationEnabled() }
    val autoRecordIncoming = remember(updateTrigger) { preferences.isAutoRecordIncomingEnabled() }
    val autoRecordOutgoing = remember(updateTrigger) { preferences.isAutoRecordOutgoingEnabled() }
    val ignoreAnonymousIncoming = remember(updateTrigger) { preferences.isIgnoreAnonymousIncomingEnabled() }
    val ignoreCrossCountryIncoming = remember(updateTrigger) { preferences.isIgnoreCrossCountryIncomingEnabled() }
    val ignoreContactsModeIncoming = remember(updateTrigger) { preferences.getIgnoreContactsModeIncoming() }
    val ignoreContactsModeOutgoing = remember(updateTrigger) { preferences.getIgnoreContactsModeOutgoing() }
    val ignoreCrossCountryOutgoing = remember(updateTrigger) { preferences.isIgnoreCrossCountryOutgoingEnabled() }
    val ignoredContactsIncomingCount = remember(updateTrigger) { preferences.getIgnoredContactsIncoming().size }
    val ignoredContactsOutgoingCount = remember(updateTrigger) { preferences.getIgnoredContactsOutgoing().size }

    var showFileNameFormatDialog by remember { mutableStateOf(false) }

    SettingsSection(title = stringResource(R.string.settings_section_recording)) {
        val detectionOptions = CallDetectionMode.entries.map { mode ->
            OptionItem(
                key = mode.key,
                label = stringResource(mode.titleResId),
                description = stringResource(mode.descriptionResId),
                // Automatically grays out option if the user device's OS API level is incompatible
                enabled = mode.isSupportedOnCurrentApi()
            )
        }

        M3DropdownField(
            label = stringResource(R.string.settings_call_detection_method),
            selected = detectionOptions.find { it.key == callDetectionMode.key } ?: detectionOptions.first(),
            options = detectionOptions,
            onOptionSelected = { selectedItem ->
                val chosenMode = CallDetectionMode.fromKey(selectedItem.key)
                actions.setCallDetectionMode(chosenMode)
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
        )

        AnimatedContent(
            targetState = callDetectionMode,
            transitionSpec = {
                val enterTransition = fadeIn(tween(300)) + expandVertically(tween(300))
                val exitTransition = fadeOut(tween(250)) + shrinkVertically(tween(250))

                enterTransition togetherWith exitTransition
            },
            label = "CallDetectionModeSettingsTransition"
        ) { targetMode ->
            when (targetMode) {
                CallDetectionMode.InCallService -> {
                    ToggleListItem(
                        label           = stringResource(R.string.settings_record_third_party_calls),
                        description     = stringResource(R.string.settings_record_third_party_calls_description),
                        checked         = recordThirdPartyCalls,
                        onCheckedChange = { actions.setRecordThirdPartyCalls(it) }
                    )
                }
                CallDetectionMode.PhoneState -> {
                    WarningCard(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        title = stringResource(R.string.settings_call_detection_method_warning_title),
                        message = stringResource(R.string.call_detection_mode_phonestate_limited_support)
                    )
                }
                //CallDetectionMode.NotificationListener -> {} // TODO: Add comment?
            }
        }

        // FORK: video call recording. Hidden where the device cannot do it.
        if (VideoRecordingSupport.isSupported) {
            ToggleListItem(
                label           = stringResource(R.string.settings_video_recording),
                description     = stringResource(R.string.settings_video_recording_description),
                checked         = videoRecordingEnabled,
                onCheckedChange = { actions.setVideoRecordingEnabled(it) }
            )
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), thickness = 0.5.dp)

        ListItem(
            modifier = Modifier
                .clickable { onSelectFolder() }
                .semantics(mergeDescendants = true) {},
            headlineContent = { Text(stringResource(R.string.settings_recording_folder_label)) },
            supportingContent = {
                Text(
                    text = recordingFolderLabel ?: stringResource(R.string.settings_tap_to_select_folder),
                    color = MaterialTheme.colorScheme.primary
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            trailingContent = {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null
                )
            },
        )

        ListItem(
            modifier = Modifier
                .clickable { showFileNameFormatDialog = true }
                .semantics(mergeDescendants = true) {},
            headlineContent = { Text(stringResource(R.string.settings_file_name_template)) },
            supportingContent = {
                Text(
                    text = fileNameFormat,
                    color = MaterialTheme.colorScheme.primary
                )
            },
            trailingContent = {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent)
        )

        ToggleListItem(
            label = if (hasPlusAccess) {
                stringResource(R.string.drive_save_switch_title)
            } else {
                "${stringResource(R.string.drive_save_switch_title)} · ${stringResource(R.string.plus_badge_short)}"
            },
            description = when {
                !hasPlusAccess -> stringResource(R.string.drive_save_switch_subtitle_plus_gate)
                driveSwitchChecked -> stringResource(R.string.drive_save_switch_subtitle_on)
                else -> stringResource(R.string.drive_save_switch_subtitle_off)
            },
            checked = hasPlusAccess && driveSwitchChecked,
            onCheckedChange = { wantEnabled ->
                if (!hasPlusAccess) {
                    onRequestPlusUpgrade()
                } else if (!wantEnabled) {
                    preferences.setGoogleDriveAutoUploadEnabled(false)
                    driveSwitchChecked = false
                    Toast.makeText(context, context.getString(R.string.drive_auto_backup_disabled_msg), Toast.LENGTH_SHORT).show()
                } else {
                    scope.launch {
                        when (val auth = GoogleDriveBackupManager.requestAuthorization(context)) {
                            is GoogleDriveBackupManager.AuthOutcome.Authorized -> {
                                preferences.setGoogleDriveAutoUploadEnabled(true)
                                driveSwitchChecked = true
                                Toast.makeText(context, context.getString(R.string.drive_auto_backup_enabled_msg), Toast.LENGTH_SHORT).show()
                            }
                            is GoogleDriveBackupManager.AuthOutcome.NeedsResolution -> {
                                driveAuthLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent).build())
                            }
                            is GoogleDriveBackupManager.AuthOutcome.Failed -> {
                                preferences.setGoogleDriveAutoUploadEnabled(false)
                                driveSwitchChecked = false
                                Toast.makeText(context, context.getString(R.string.drive_auth_setup_hint), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        )

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

        ToggleListItem(
            label = stringResource(R.string.settings_post_recording_notification),
            description = stringResource(R.string.settings_post_recording_notification_description),
            checked = postRecordingFileNotifications,
            onCheckedChange = { actions.setPostRecordingFileNotification(it) }
        )

        ToggleListItem(
            label           = stringResource(R.string.settings_vibration_enabled),
            checked         = isVibrationEnabled,
            onCheckedChange = { actions.setVibrationEnabled(it) }
        )

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

        ToggleListItem(
            label           = stringResource(R.string.settings_auto_record_incoming),
            checked         = autoRecordIncoming,
            onCheckedChange = { actions.setAutoRecordIncoming(it) }
        )
        AnimatedVisibility(
            visible = autoRecordIncoming,
            enter = fadeIn(animationSpec = tween(durationMillis = 500)) +
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(durationMillis = 450)) +
                    shrinkVertically(
                        animationSpec = tween(durationMillis = 450, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Column {
                ToggleListItem(
                    label           = stringResource(R.string.settings_ignore_anonymous_incoming),
                    checked         = ignoreAnonymousIncoming,
                    onCheckedChange = { actions.setIgnoreAnonymousIncoming(it) }
                )
                ToggleListItem(
                    label           = stringResource(R.string.settings_ignore_cross_country_incoming),
                    checked         = ignoreCrossCountryIncoming,
                    onCheckedChange = { actions.setIgnoreCrossCountryIncoming(it) },
                    enabled         = ignoreAnonymousIncoming
                )
                IgnoreContactsOptions(
                    label           = stringResource(R.string.settings_ignore_contacts_incoming),
                    selectedEnum     = ignoreContactsModeIncoming,
                    selectedCount    = ignoredContactsIncomingCount,
                    onSelected      = { actions.setIgnoreContactsModeIncoming(it) },
                    onSelectContacts = onOpenContactsIncoming
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp)

        ToggleListItem(
            label           = stringResource(R.string.settings_auto_record_outgoing),
            checked         = autoRecordOutgoing,
            onCheckedChange = { actions.setAutoRecordOutgoing(it) }
        )
        AnimatedVisibility(
            visible = autoRecordOutgoing,
            enter = fadeIn(animationSpec = tween(durationMillis = 500)) +
                    expandVertically(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessLow
                        ),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(durationMillis = 450)) +
                    shrinkVertically(
                        animationSpec = tween(durationMillis = 450, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Column {
                ToggleListItem(
                    label           = stringResource(R.string.settings_ignore_cross_country_outgoing),
                    checked         = ignoreCrossCountryOutgoing,
                    onCheckedChange = { actions.setIgnoreCrossCountryOutgoing(it) }
                )
                IgnoreContactsOptions(
                    label           = stringResource(R.string.settings_ignore_contacts_outgoing),
                    selectedEnum     = ignoreContactsModeOutgoing,
                    selectedCount    = ignoredContactsOutgoingCount,
                    onSelected      = { actions.setIgnoreContactsModeOutgoing(it) },
                    onSelectContacts = onOpenContactsOutgoing
                )
            }
        }
    }

    if (showFileNameFormatDialog) {
        FileNameFormatDialog(
            initialFormat = fileNameFormat,
            activeMode = preferences.getCallDetectionMode(),
            onConfirm = { format ->
                actions.setFileNameTemplate(format)
                showFileNameFormatDialog = false
            },
            onDismiss = { showFileNameFormatDialog = false }
        )
    }
}

/** Shows the audio source, codec, and bit-rate dropdowns.
 *
 * @param preferences   The [AppPreferences] instance to read data from.
 * @param updateTrigger Trigger value to force recomposition when settings change.
 * @param actions       Implementation of [SettingsActions] to handle user interaction.
 */
@Composable
private fun AudioSection(preferences: AppPreferences, updateTrigger: Int, actions: SettingsActions) {
    val isDebugEnabled = remember(updateTrigger) { preferences.isDebugEnabled() }
    val audioSource = remember(updateTrigger) { preferences.getAudioSource() }
    val audioCodec = remember(updateTrigger) { preferences.getAudioCodec() }
    val isPlaybackCaptureAllowed = remember(updateTrigger) { preferences.isPlaybackCaptureAllowed() }
    val isAudioChannelSplitEnabled = remember(updateTrigger) { preferences.isAudioChannelSplitEnabled() }
    val savedBitRate = remember(updateTrigger) { preferences.getAudioBitRate() }
        
    SettingsSection(title = stringResource(R.string.settings_section_audio)) {
        // Build the source list from the enum, hiding debug-only entries when debug is off.
        // Items that require an API level not available on this device are shown as disabled.
        val audioSourceOptions = RecordingSource.entries
            .filter { !it.isDebugOnly || isDebugEnabled }
            .map { source ->
                OptionItem(
                    key = source.key,
                    label = stringResource(source.titleResId),
                    description = stringResource(source.descriptionResId),
                    // Enabled only when the current SDK is within the source's API range.
                    enabled = Build.VERSION.SDK_INT >= source.minApi &&
                              (source.maxApi == null || Build.VERSION.SDK_INT <= source.maxApi)
                )
            }

        val selectedAudio = audioSourceOptions.find { it.key == audioSource.key }
            ?: audioSourceOptions.first()

        M3DropdownField(
            label = stringResource(R.string.settings_audio_source),
            selected = selectedAudio,
            options = audioSourceOptions,
            onOptionSelected = { actions.setAudioSource(it.key) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        val codecOptions = RecordingCodec.entries
            .map { codec ->
                // If stereo-only, then disable by default. If the user enable separate audio, enable all.
                val meetsStereoRequirement = !codec.isStereoOnly || isAudioChannelSplitEnabled

                OptionItem(
                    key = codec.key,
                    label = stringResource(codec.titleResId),
                    enabled = codec.isSupported() && meetsStereoRequirement
                )
            }
        
        M3DropdownField(
            label = stringResource(R.string.settings_audio_codec),
            selected = codecOptions.find { it.key == audioCodec.key && it.enabled }
                ?: codecOptions.first(), // "panic" fallback
            options = codecOptions,
            onOptionSelected = { actions.setAudioCodec(it.key) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )
        // Show the AAC recommendation if the user has issues.
        // LocalInspectionMode.current is true in Android Preview, it prevents a preview compilation error.
        if (!LocalInspectionMode.current && audioCodec.key != RecordingCodec.AAC.key) {
            Text(
                text = stringResource(R.string.settings_audio_bitrate_recommendation),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        val bitrateOptions = listOf(6000, 8000, 10000, 12000, 16000, 32000, 64000, 128000)
            .map { kbps ->
                val isSupportedForCodec = audioCodec.isBitRateSupported(kbps)
                // If the user has enabled separate audio channels, check if the kbps supports stereo.
                val isStereoSupported = if (isAudioChannelSplitEnabled && audioCodec.minStereoBitRate != null) kbps >= audioCodec.minStereoBitRate else true

                OptionItem(
                    key = kbps.toString(),
                    label = stringResource(R.string.audio_bitrate_kbps, kbps / 1000),
                    enabled = isSupportedForCodec && isStereoSupported
                )
            }

        M3DropdownField(
            label = stringResource(R.string.settings_audio_bitrate),
            selected = bitrateOptions.find { it.key == savedBitRate.toString() && it.enabled }
                ?: bitrateOptions.first(), // "panic" fallback
            options = bitrateOptions,
            onOptionSelected = { actions.setAudioBitRate(it.key.toInt()) },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        ToggleListItem(
            label = stringResource(R.string.settings_audio_channel_split),
            checked = isAudioChannelSplitEnabled,
            enabled = audioSource.isChannelSplitAllowed,
            onCheckedChange = { actions.setAudioChannelSplitEnabled(it) },
            description = stringResource(R.string.settings_audio_channel_split_desc)
        )

        ToggleListItem(
            label = stringResource(R.string.settings_audio_allow_playback_api),
            checked = isPlaybackCaptureAllowed,
            enabled = CapturePlan.AudioPlayback.isSupportedForAndroidVersion(),
            onCheckedChange = { actions.setPlaybackCaptureAllowed(it) },
            description = stringResource(R.string.settings_audio_allow_playback_api_desc)
        )
    }
}

/** Shows the debug toggle, and when enabled, a caller-number field and test-call buttons.
 *
 * @param preferences   The [AppPreferences] instance to read data from.
 * @param updateTrigger Trigger value to force recomposition when settings change.
 * @param actions       Implementation of [SettingsActions] to handle user interaction.
 * @param onExportLogs  Called to export logs via SAF when logging is enabled.
 */
@Composable
private fun DebugSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    onExportLogs: () -> Unit,
    onDebugForceTierChanged: (String) -> Unit = {}
) {
    val isDebugEnabled = remember(updateTrigger) { preferences.isDebugEnabled() }
    val debugCallerNumber = remember(updateTrigger) { preferences.getDebugCallerNumber() }
    val isLoggingEnabled = remember(updateTrigger) { preferences.isLoggingEnabled() }
    val context = LocalContext.current

    SettingsSection(title = stringResource(R.string.settings_section_debug)) {
        ToggleListItem(
            label           = stringResource(R.string.settings_debug_logging_enabled),
            checked         = isLoggingEnabled,
            onCheckedChange = { actions.setLoggingEnabled(it) },
            description     = if (!isLoggingEnabled) stringResource(R.string.settings_debug_logging_enabled_description) else null
        )

        AnimatedVisibility(
            visible = isLoggingEnabled,
            enter = fadeIn(animationSpec = tween(400)) +
                    expandVertically(
                        animationSpec = tween(400, easing = LinearOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(300)) +
                    shrinkVertically(
                        animationSpec = tween(300, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_debug_logging_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.settings_debug_logging_steps),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.settings_debug_logging_step_warning),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )

                    if (isDebugEnabled) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = stringResource(R.string.settings_debug_logging_step_warning_no_redaction),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportLogs,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.settings_debug_logging_generate_report))
                        }

                        OutlinedButton(
                            onClick = { context.openGithubReportIssue()},
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.settings_debug_logging_report_on_github))
                        }
                    }
                }

            }
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), thickness = 0.5.dp)

        ToggleListItem(
            label           = stringResource(R.string.settings_debug_mode),
            checked         = isDebugEnabled,
            onCheckedChange = { actions.setDebugEnabled(it) },
            description = stringResource(R.string.settings_debug_mode_description)
        )

        AnimatedVisibility(
            visible = isDebugEnabled,
            enter = fadeIn(animationSpec = tween(400)) +
                    expandVertically(
                        animationSpec = tween(400, easing = LinearOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(300)) +
                    shrinkVertically(
                        animationSpec = tween(300, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                var textState by remember(debugCallerNumber) { mutableStateOf(debugCallerNumber) }
                val allowedChars = "^[0-9+-]*$".toRegex()

                LaunchedEffect(textState) {
                    delay(100.milliseconds) // Cancel current if new textState comes in within x time
                    if (textState != debugCallerNumber) {
                        actions.setDebugCallerNumber(textState)
                    }
                }

                OutlinedTextField(
                    value    = textState,
                    onValueChange = { newValue ->
                        if (newValue.matches(allowedChars)) {
                            textState = newValue
                        }
                    },
                    label    = { Text(stringResource(R.string.settings_debug_caller_number)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Phone, showKeyboardOnFocus = true),
                )
                DebugActionGrid(actions)
                if (BuildConfig.DEBUG) {
                    val debugTierKey = remember(updateTrigger) { preferences.getDebugForceTierKey() }
                    val debugTierOptions = listOf(
                        OptionItem("live", stringResource(R.string.settings_debug_tier_live)),
                        OptionItem("free", stringResource(R.string.settings_debug_tier_free)),
                        OptionItem("plus", stringResource(R.string.settings_debug_tier_plus)),
                        OptionItem("pro", stringResource(R.string.settings_debug_tier_pro))
                    )
                    M3DropdownField(
                        label = stringResource(R.string.settings_debug_force_tier),
                        selected = debugTierOptions.find { it.key == debugTierKey } ?: debugTierOptions.first(),
                        options = debugTierOptions,
                        onOptionSelected = { onDebugForceTierChanged(it.key) }
                    )
                }
            }

        }
    }
}

// ── Internal helper composables ────────────────────────────────────────────────────────────


/** A titled card that groups related settings together.
 *
 * @param title   Section heading shown in the app's primary colour above the card.
 * @param content The slot for child Composables rendered inside the [ElevatedCard].
 */
@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text       = title,
            style      = MaterialTheme.typography.titleSmall,
            color      = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier   = Modifier.padding(start = 4.dp)
        )
        ElevatedCard(
            modifier  = Modifier.fillMaxWidth(),
            colors    = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

/**
 * A radio-button group for choosing which contacts to ignore.
 * When "selected" is active, shows a text field and a "Pick Contacts" button.
 *
 * @param label           Label shown above the radio buttons.
 * @param selectedEnum     The currently active mode ("none", "all", or "selected").
 * @param selectedCount    The number of contacts currently selected
 * @param onSelected      Called with the new active mode when the user taps a radio button.
 * @param onSelectContacts Called when the user taps the "Select Contacts" button; opens the
 *                        [ContactSelectionDialog] via [ContactPickerViewModel].
 */
@Composable
private fun IgnoreContactsOptions(
    label: String,
    selectedEnum: AppPreferences.IgnoreContactsMode,
    selectedCount: Int,
    onSelected: (AppPreferences.IgnoreContactsMode) -> Unit,
    onSelectContacts: () -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            text  = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(modifier = Modifier.height(8.dp))

        val enumEntries = AppPreferences.IgnoreContactsMode.entries
        enumEntries.forEach { ignoreContactMode ->
            val isCurrentlySelected = (selectedEnum == ignoreContactMode)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    // This make the box/text next to the radio button selectable, not just the button itself, which is more user-friendly.
                    .minimumInteractiveComponentSize()
                    .selectable(
                        selected = isCurrentlySelected,
                        onClick = { onSelected(ignoreContactMode) },
                        role = Role.RadioButton
                    )
                    .semantics(mergeDescendants = true) {
                    }
                    .padding(vertical = 4.dp)
            ) {
                RadioButton(selected = isCurrentlySelected, onClick = null)
                Text(
                    text = when (ignoreContactMode) {
                        AppPreferences.IgnoreContactsMode.NONE -> stringResource(R.string.settings_ignore_contacts_none)
                        AppPreferences.IgnoreContactsMode.ALL -> stringResource(R.string.settings_ignore_contacts_all)
                        AppPreferences.IgnoreContactsMode.SELECTED   -> stringResource(R.string.settings_ignore_contacts_selected)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
        AnimatedVisibility(
            visible = selectedEnum == AppPreferences.IgnoreContactsMode.SELECTED,
            enter = fadeIn(animationSpec = tween(400)) +
                    expandVertically(
                        animationSpec = tween(400, easing = LinearOutSlowInEasing),
                        expandFrom = Alignment.Top
                    ),
            exit = fadeOut(animationSpec = tween(300)) +
                    shrinkVertically(
                        animationSpec = tween(300, easing = LinearOutSlowInEasing),
                        shrinkTowards = Alignment.Top
                    )
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick  = onSelectContacts,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.small
            ) { Text(stringResource(R.string.settings_select_contacts, selectedCount)) }
        }
    }
}

/**
 * A red warning card used to highlight important information or potential issues in the settings.
 * @param message The main warning message to display.
 * @param modifier Modifier for styling the card.
 * @param title An optional title for the warning, shown in bold red text above the main message.
 */
@Composable
fun WarningCard(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Warning Icon aligned to the top of text lines
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 2.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Text Content Block
            Column(
                modifier = Modifier.weight(1f)
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** A row of buttons for simulating different call events during testing.
 *
 * @param actions Called via proxy for each button press.
 */
@Composable
private fun DebugActionGrid(actions: SettingsActions) {
    val items = listOf(
        DebugAction.RINGING  to stringResource(R.string.settings_debug_action_ringing),
        DebugAction.OFFHOOK  to stringResource(R.string.settings_debug_action_offhook),
        DebugAction.IDLE     to stringResource(R.string.settings_debug_action_idle)
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        items.forEach { (action, label) ->
            FilledTonalButton(
                onClick = { actions.triggerDebugAction(action) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp)
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * Safe Compose Preview for Settings.
 */
@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ShizuCallRecorderTheme(darkTheme = false, dynamicColor = false) {
        val mockContext = LocalContext.current
        val dummyPreferences = AppPreferences(mockContext)
        val dummyActions = object : SettingsActions {
            override fun setAutoRecordIncoming(enabled: Boolean) {}
            override fun setAutoRecordOutgoing(enabled: Boolean) {}
            override fun setVibrationEnabled(enabled: Boolean) {}
            override fun setIgnoreAnonymousIncoming(enabled: Boolean) {}
            override fun setIgnoreCrossCountryIncoming(enabled: Boolean) {}
            override fun setIgnoreCrossCountryOutgoing(enabled: Boolean) {}
            override fun setIgnoreContactsModeIncoming(modeEnum: AppPreferences.IgnoreContactsMode) {}
            override fun setIgnoreContactsModeOutgoing(modeEnum: AppPreferences.IgnoreContactsMode) {}
            override fun setAudioSource(source: String) {}
            override fun setAudioCodec(codec: String) {}
            override fun setAudioBitRate(bitRate: Int) {}
            override fun setThemeMode(mode: AppPreferences.ThemeMode) {}
            override fun setDynamicColorEnabled(enabled: Boolean) {}
            override fun setShowToastsEnabled(enabled: Boolean) {}
            override fun setAppLanguage(languageCode: String) {}
            override fun setLoggingEnabled(enabled: Boolean) {}
            override fun setDebugEnabled(enabled: Boolean) {}
            override fun setDebugCallerNumber(number: String) {}
            override fun triggerDebugAction(action: DebugAction) {}
            override fun exportLogs(uri: Uri) {}
            override fun getAppVersion(): String = "Version 1.0.0 (Mock)"
            override fun setShizukuAutoManageEnabled(enabled: Boolean) {}
            override fun setShizukuStartOnRecordEnabled(enabled: Boolean) {}
            override fun setShizukuKeepAliveEnabled(enabled: Boolean) {}
            override fun setShizukuAuthKey(key: String) {}
            override fun setFileNameTemplate(template: String) {}
            override fun setCallDetectionMode(mode: CallDetectionMode) {}
            override fun setRecordThirdPartyCalls(enabled: Boolean) {}
            override fun setVideoRecordingEnabled(enabled: Boolean) {}
            override fun setPostRecordingFileNotification(enabled: Boolean) {}
            override fun setOverlayEnabled(enabled: Boolean) {}
            override fun setPlaybackCaptureAllowed(enabled: Boolean) {}
            override fun setAudioChannelSplitEnabled(enabled: Boolean) {}
        }

        // File name template selection dialog
        //FileNameFormatDialog(AppPreferences.DefaultsValue.FILE_NAME_TEMPLATE, {},{})

        SettingsContent(
            preferences = dummyPreferences,
            updateTrigger = 0,
            actions = dummyActions,
            contactPickerState = null,
            onSelectFolder = {},
            onOpenContactsIncoming = {},
            onOpenContactsOutgoing = {},
            onConfirmContacts = {},
            onDismissContacts = {},
            onExportLogs = {}
        )
    }
}
