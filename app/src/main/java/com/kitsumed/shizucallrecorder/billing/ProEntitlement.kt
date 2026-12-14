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
 * CallReel subscription tiers ordered from lowest to highest entitlement.
 */
enum class SubscriptionTier(val key: String) {
    /** Free: up to 1 hour/day recording, local audio & video capture. */
    FREE("free"),

    /** CallReel Plus ($2.99/mo): unlimited recording duration + Save to Google Drive. */
    PLUS("plus"),

    /** CallReel Pro ($3.99/mo): Plus + On-device Parakeet AI transcription + PIN lock + VIP Support. */
    PRO("pro");

    val hasPlusAccess: Boolean get() = this >= PLUS
    val hasProAccess: Boolean get() = this >= PRO

    companion object {
        fun fromKey(key: String?): SubscriptionTier =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: FREE
    }
}

/**
 * Constants and immutable state describing the user's CallReel subscription entitlement.
 */
object ProEntitlement {
    /**
     * Subscription product ID for CallReel Plus ($2.99/mo via active `monthly` base plan) in Google Play Console.
     * The legacy product ID string is retained so existing installs automatically pick up the monthly plan.
     */
    const val PRODUCT_ID_PLUS = "callreel_plus_yearly"

    /**
     * Subscription product ID for CallReel Pro ($3.99/mo via active `monthly` base plan) in Google Play Console.
     * The legacy product ID string is retained so existing installs automatically pick up the monthly plan.
     */
    const val PRODUCT_ID_PRO = "callreel_pro_yearly"

    /**
     * Legacy non-consumable one-time IAP from earlier releases.
     * Existing owners are automatically grandfathered into [SubscriptionTier.PRO].
     */
    const val PRODUCT_ID_LEGACY_PRO = "callreel_pro_unlock"

    val SUBSCRIPTION_PRODUCT_IDS = listOf(PRODUCT_ID_PLUS, PRODUCT_ID_PRO)

    /** Maximum active (non-paused) recording duration per day on the free tier: 1 hour. */
    const val FREE_RECORDING_LIMIT_MS = 60 * 60 * 1000L

    /** Advance warning threshold shown before the free daily limit stops the recording: 30 seconds remaining. */
    const val FREE_LIMIT_WARNING_BEFORE_MS = 30 * 1000L

    /** Fallback price labels displayed before Google Play returns localized subscription offers. */
    const val FALLBACK_PLUS_PRICE_LABEL = "$2.99/mo"
    const val FALLBACK_PRO_PRICE_LABEL = "$3.99/mo"

    /** Free daily recording duration in whole hours for UI display. */
    const val FREE_RECORDING_LIMIT_HOURS = 1

    /** Free daily recording duration in whole minutes. */
    const val FREE_RECORDING_LIMIT_MINUTES = 60

    /** Formats a Play Billing price and ISO-8601 billing period (e.g. "P1M" -> "$3.99/mo"). */
    fun formatSubscriptionPrice(formattedPrice: String, billingPeriod: String?): String {
        val suffix = when (billingPeriod) {
            "P1Y" -> "/yr"
            "P1M" -> "/mo"
            "P1W" -> "/wk"
            "P3M" -> "/3 mo"
            "P6M" -> "/6 mo"
            else -> ""
        }
        return if (suffix.isEmpty() || formattedPrice.endsWith(suffix)) {
            formattedPrice
        } else {
            "$formattedPrice$suffix"
        }
    }

    /** Resolves the highest granted tier across active subscriptions and legacy one-time unlocks. */
    fun resolveTier(
        hasActivePlusSub: Boolean,
        hasActiveProSub: Boolean,
        hasLegacyOneTimePro: Boolean
    ): SubscriptionTier = when {
        hasActiveProSub || hasLegacyOneTimePro -> SubscriptionTier.PRO
        hasActivePlusSub -> SubscriptionTier.PLUS
        else -> SubscriptionTier.FREE
    }
}

/**
 * High-level status for user feedback in the subscription upgrade UI.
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
    val tier: SubscriptionTier = SubscriptionTier.FREE,
    val plusFormattedPrice: String = ProEntitlement.FALLBACK_PLUS_PRICE_LABEL,
    val proFormattedPrice: String = ProEntitlement.FALLBACK_PRO_PRICE_LABEL,
    val isPlusProductLoaded: Boolean = false,
    val isProProductLoaded: Boolean = false,
    val isConnecting: Boolean = false,
    val isPurchasePending: Boolean = false,
    val feedback: BillingFeedback = BillingFeedback.NONE,
    val feedbackDetail: String? = null
) {
    /** True for CallReel Plus ($2.99/mo) and CallReel Pro ($3.99/mo) subscribers. */
    val hasPlusAccess: Boolean get() = tier.hasPlusAccess

    /** True for CallReel Pro ($3.99/mo) subscribers and grandfathered legacy Pro owners. */
    val hasProAccess: Boolean get() = tier.hasProAccess

    /** True whenever the user has any paid tier (unlimited recording duration). */
    val hasUnlimitedRecording: Boolean get() = tier.hasPlusAccess
}
