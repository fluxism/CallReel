/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitsumed.shizucallrecorder.billing.BillingManager
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.onboarding.OnboardingStatus
import com.kitsumed.shizucallrecorder.security.PinManager
import com.kitsumed.shizucallrecorder.ui.screens.DisclaimerScreen
import com.kitsumed.shizucallrecorder.ui.screens.HomeScreen
import com.kitsumed.shizucallrecorder.ui.screens.PermissionsScreen
import com.kitsumed.shizucallrecorder.ui.screens.PinLockScreen
import com.kitsumed.shizucallrecorder.ui.screens.SettingsScreen
import com.kitsumed.shizucallrecorder.ui.screens.SponsorScreen
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme
import com.kitsumed.shizucallrecorder.ui.viewmodels.AppNavigationViewModel
import com.kitsumed.shizucallrecorder.ui.viewmodels.HomeViewModel
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsViewModel
import rikka.shizuku.Shizuku

/**
 * Top-level router composable called from [MainActivity].
 *
 * Decides which of three destinations to display - the one-time disclaimer, the permissions
 * checklist, or the main settings, wraps every destination in the app theme compose.
 *
 * ## State flow
 * - [AppNavigationViewModel] is the "Brain" for routing: it owns [AppNavigationViewModel.onboardingStatus]
 *   and decides which screen is active.
 * - [SettingsViewModel] is the "Brain" for settings: it owns [SettingsViewModel.updateTrigger]
 *   and all user-preference persistence.
 * - Both expose `StateFlow`s observed via [collectAsState] - the "bridge" that watches a data
 *   stream and triggers a refresh (recompose) whenever a value changes.
 * - [LocalLifecycleOwner] is the object that tells this composable whether the current screen
 *   is visible, in the background, or being destroyed. We attach a [LifecycleEventObserver]
 *   via [DisposableEffect] to refresh state whenever the user returns to the app (e.g. after
 *   granting a permission in the system Settings app).
 */
@Composable
fun AppNavigationScreen(
    openProUpgradeRequested: Boolean = false,
    onProUpgradeRequestConsumed: () -> Unit = {}
) {
    val activityContext = LocalContext.current

    // AppNavigationViewModel - the "Brain" for routing: owns onboarding state.
    val appNavViewModel: AppNavigationViewModel = viewModel()

    // SettingsViewModel - the "Brain" for settings: owns theme + preference state.
    val settingsViewModel: SettingsViewModel = viewModel()

    // HomeViewModel - owns recordings list, calls tab, audio player, and Google Drive toggle.
    val homeViewModel: HomeViewModel = viewModel()

    // Controls navigation between the main Home screen and the Settings screen.
    var isViewingSettings by remember { mutableStateOf(false) }

    /**
     * [collectAsState] bridges the [AppNavigationViewModel.onboardingStatus] `StateFlow` to Compose.
     * Every time the flow emits a new [OnboardingStatus.Status] value, Compose triggers a
     * refresh (recompose) so [resolveScreen] picks the correct destination.
     */
    val onboardingStatus by appNavViewModel.onboardingStatus.collectAsState()

    /**
     * [collectAsState] bridges the [SettingsViewModel.updateTrigger] `StateFlow` to Compose.
     * Reading allow us to trigger a refresh (recompose) whenever the user changes a setting that requires a
     * major UI update (e.g. theme change) that can only be updated here in the AppNavigationScreen.
     */
    val settingsViewModelUpdateTrigger by settingsViewModel.updateTrigger.collectAsState() // reading .value here is required so it trigger a recomposition as soon as it changes.

    // AppPreferences is used to read preferences directly.
    val preferences = settingsViewModel.preferences

    val billingManager = remember(activityContext) { BillingManager.getInstance(activityContext) }
    val proState by billingManager.proState.collectAsState()

    // PIN Lock Protection (CallReel Pro): locks on cold start and after leaving the app for > 5 seconds.
    val isPinLockActive = remember(settingsViewModelUpdateTrigger, proState.hasProAccess) {
        PinManager.isLockActive(preferences, proState.hasProAccess)
    }
    var isAppUnlocked by rememberSaveable { mutableStateOf(!isPinLockActive) }
    var lastStoppedAtMs by rememberSaveable { mutableLongStateOf(0L) }

    LaunchedEffect(isPinLockActive) {
        if (!isPinLockActive) {
            isAppUnlocked = true
        }
    }

    // Protect app switcher previews when PIN lock is enabled.
    LaunchedEffect(isPinLockActive) {
        val window = (activityContext as? Activity)?.window ?: return@LaunchedEffect
        if (isPinLockActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // Listen for refresh in the SettingsViewModel, as certain settings changes may change some checks in the onboarding status.
    LaunchedEffect(settingsViewModelUpdateTrigger) {
        val newStatus = OnboardingStatus.getStatus(activityContext, preferences)
        if (newStatus != onboardingStatus) {
            appNavViewModel.refresh()
        }
    }

    // resolveScreen reads the flow-backed onboardingStatus - no direct preference reads here,
    // which is what caused the stale-state bug that existed before this architecture.
    val screenState = resolveScreen(onboardingStatus, isViewingSettings)

    BackHandler(enabled = screenState == AppScreen.Settings && isAppUnlocked) {
        isViewingSettings = false
    }

    DisposableEffect(appNavViewModel) {
        val binderReceivedListener = Shizuku.OnBinderReceivedListener {
            appNavViewModel.refresh()
        }
        val binderDeadListener = Shizuku.OnBinderDeadListener {
            appNavViewModel.refresh()
        }
        val permissionResultListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
            appNavViewModel.refresh()
        }
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        onDispose {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        lastStoppedAtMs = SystemClock.elapsedRealtime()
    }

    // Trigger when the app resume activity, we want to refresh the navigation screens since
    // the user may have changed something in the system settings (e.g. granted a permission) that affects the onboarding status.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        appNavViewModel.refresh()
        billingManager.refresh()
        if (PinManager.isLockActive(preferences, billingManager.hasProAccess()) && lastStoppedAtMs > 0L) {
            val awayMs = SystemClock.elapsedRealtime() - lastStoppedAtMs
            if (awayMs >= PinManager.RELOCK_GRACE_MS) {
                isAppUnlocked = false
            }
        }
    }

    // Derive the active theme from AppPreferences so a theme change triggers a refresh (recompose)
    // and is applied immediately.
    val darkTheme = when ( preferences.getThemeMode()) {
        AppPreferences.ThemeMode.LIGHT -> false
        AppPreferences.ThemeMode.DARK   -> true
        AppPreferences.ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val dynamicColor = preferences.isDynamicColorEnabled()

    // -------- Show the right screen
    ShizuCallRecorderTheme(darkTheme = darkTheme, dynamicColor = dynamicColor) {
        if (isPinLockActive && !isAppUnlocked) {
            PinLockScreen(
                onVerifyPin = { candidate -> PinManager.verifyStoredPin(preferences, candidate) },
                onUnlocked = { isAppUnlocked = true }
            )
            return@ShizuCallRecorderTheme
        }
        AnimatedContent(
            targetState = screenState,
            transitionSpec = {
                val movingForward = targetState.ordinal > initialState.ordinal
                // Slide in from the right when moving forward (1), slide out to the left when moving forward (-1).
                val slideDirection = if (movingForward) 1 else -1

                val enterSpec = slideInHorizontally(tween(350)) { width -> width * slideDirection } + fadeIn(tween(350))
                val exitSpec = slideOutHorizontally(tween(300)) { width -> -width * slideDirection } + fadeOut(tween(300))

                enterSpec togetherWith exitSpec
            },
            label = "AppScreenNavigationTransition"
        ) { targetScreenState ->
            when (targetScreenState) {
                AppScreen.Disclaimer -> DisclaimerScreen(
                    onContinue = {
                        preferences.setDisclaimerAccepted(true)
                        appNavViewModel.refresh()
                    }
                )

                AppScreen.Permissions -> PermissionsScreen(
                    status              = onboardingStatus,
                    onPermissionGranted = { appNavViewModel.refresh() }
                )

                AppScreen.Home -> {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onOpenSettings = { isViewingSettings = true },
                        openProUpgradeRequested = openProUpgradeRequested,
                        onProUpgradeRequestConsumed = onProUpgradeRequestConsumed
                    )
                }

                AppScreen.Settings -> {
                    val lastReminderTime = preferences.getLastForcedReminderSupportProjectTimeInApp()
                    val currentTime = System.currentTimeMillis()

                    var showSponsorScreen by remember {
                        // Check if it's been more than a year since the last reminder. 31536000000 ms = 1 year.
                        mutableStateOf(ForkConfig.SHOW_UPSTREAM_SPONSOR_PROMPTS && currentTime - lastReminderTime > 31536000000L) // FORK: see ForkConfig
                    }

                    if (showSponsorScreen) {
                        SponsorScreen(onDismiss = {
                            preferences.setLastForcedReminderSupportProjectTimeInApp(currentTime)
                            // We also update the notification time since it work by opening the app and then having this logic
                            // show the sponsor screen. Showing it again after they have already seen it would be annoying.
                            preferences.setLastForcedReminderSupportProjectTimeNotification(currentTime)
                            showSponsorScreen = false // Trigger recompose
                        })
                    } else {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onNavigateBack = { isViewingSettings = false },
                            openProUpgradeRequested = openProUpgradeRequested,
                            onProUpgradeRequestConsumed = onProUpgradeRequestConsumed
                        )
                    }
                }
            }
        }
    }
}

// -------- Private helpers

/** The three top-level screens. [AppNavigationScreen] shows one of these at a time. */
private enum class AppScreen {
    /** The user has not yet accepted the legal disclaimer. */
    Disclaimer,

    /** One or more required permissions are still missing. */
    Permissions,

    /** Main Recordings & Calls browser with waveform player. */
    Home,

    /** Configuration & app preferences. */
    Settings
}

private fun resolveScreen(status: OnboardingStatus.Status, isViewingSettings: Boolean): AppScreen {
    return when {
        !status.disclaimerAccepted -> AppScreen.Disclaimer
        !status.isComplete()       -> AppScreen.Permissions
        isViewingSettings          -> AppScreen.Settings
        else                       -> AppScreen.Home
    }
}
