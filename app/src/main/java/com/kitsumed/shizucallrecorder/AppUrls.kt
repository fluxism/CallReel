/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder

/**
 * Centralised repository for all external URLs used throughout the app.
 */
object AppUrls {
    /** The repository of the original project this app is a fork of. */
    const val UPSTREAM_REPOSITORY = "https://github.com/kitsumed/ShizuCallRecorder"

    /** The main GitHub repository for this fork. */
    const val GITHUB_REPOSITORY = "https://github.com/fluxism/CallReel"

    /** Official CallReel website. */
    const val WEBSITE = "https://callreel.app"

    /** CallReel Privacy Policy (also referenced in Google Play Console). */
    const val PRIVACY_POLICY = "https://callreel.app/privacy"

    /** CallReel Setup & Support page. */
    const val SUPPORT_PAGE = "https://callreel.app/support"

    /** The GitHub Sponsors page for the original project. */
    const val GITHUB_SPONSOR = "https://github.com/sponsors/kitsumed#:~:text=Select a tier"

    /** The GitHub Wiki / docs page containing setup instructions and guides. */
    const val GITHUB_WIKI = "https://github.com/fluxism/CallReel/blob/main/docs/SUPPORT.md"

    /** The URL to open when the user wants to report a bug or create a new issue. */
    const val GITHUB_NEW_ISSUE = "https://github.com/fluxism/CallReel/issues/new/choose"

    /** Shizuku's Google Play Store page, opened when Shizuku is not installed. */
    const val SHIZUKU_PLAY_STORE = "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"

    /** Shizuku's GitHub releases page (maintained fork), for devices without Google Play. */
    const val SHIZUKU_GITHUB_RELEASES = "https://github.com/thedjchi/Shizuku/releases"

    /** Shizuku's detailed setup wiki page. */
    const val SHIZUKU_SETUP_GUIDE = "https://github.com/thedjchi/Shizuku/wiki/Setup"

    /** Google Play Subscriptions management page for canceling or changing plans. */
    const val PLAY_SUBSCRIPTIONS = "https://play.google.com/store/account/subscriptions"

    /** Priority VIP Support email for CallReel Pro subscribers. */
    const val VIP_SUPPORT_EMAIL = "support@callreel.app"
}
