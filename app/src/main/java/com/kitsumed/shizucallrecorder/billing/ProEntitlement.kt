/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.billing

/**
 * Constants and immutable state describing the user's CallReel Pro entitlement.
 */
object ProEntitlement {
    /** Non-consumable one-time in-app product ID configured in Google Play Console. */
    const val PRODUCT_ID_PRO = "callreel_pro_unlock"

    /** Maximum active (non-paused) recording duration per call on the free tier: 5 minutes. */
    const val FREE_RECORDING_LIMIT_MS = 5 * 60 * 1000L

    /** Advance warning threshold shown before the free limit stops the recording: 30 seconds remaining. */
    const val FREE_LIMIT_WARNING_BEFORE_MS = 30 * 1000L

    /** Fallback price label displayed before Google Play returns the user's localized currency price. */
    const val FALLBACK_PRICE_LABEL = "$9.99"

    /** Free duration in whole minutes for UI display. */
    const val FREE_RECORDING_LIMIT_MINUTES = 5
}

/**
 * High-level status for user feedback in the Pro upgrade UI.
 */
enum class BillingFeedback {
    NONE,
    PURCHASE_SUCCESS,
    PURCHASE_PENDING,
    PURCHASE_CANCELED,
    RESTORED,
    NOTHING_TO_RESTORE,
    STORE_UNAVAILABLE,
    ERROR
}

/**
 * Reactive UI state emitted by [BillingManager].
 */
data class ProState(
    val isProUnlocked: Boolean = false,
    val formattedPrice: String = ProEntitlement.FALLBACK_PRICE_LABEL,
    val isProductLoaded: Boolean = false,
    val isConnecting: Boolean = false,
    val isPurchasePending: Boolean = false,
    val feedback: BillingFeedback = BillingFeedback.NONE,
    val feedbackDetail: String? = null
)
