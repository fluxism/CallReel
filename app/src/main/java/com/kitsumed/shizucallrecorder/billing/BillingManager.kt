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

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams.SubscriptionProductReplacementParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.kitsumed.shizucallrecorder.BuildConfig
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Application-wide Google Play Billing manager for CallReel Plus ([ProEntitlement.PRODUCT_ID_PLUS])
 * and CallReel Pro ([ProEntitlement.PRODUCT_ID_PRO]) monthly subscriptions, with automatic
 * grandfathering for legacy one-time Pro owners ([ProEntitlement.PRODUCT_ID_LEGACY_PRO]).
 */
class BillingManager private constructor(context: Context) : PurchasesUpdatedListener {

    companion object {
        @Volatile
        private var instance: BillingManager? = null

        fun getInstance(context: Context): BillingManager {
            return instance ?: synchronized(this) {
                instance ?: BillingManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val preferences = AppPreferences(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var productDetailsById: Map<String, ProductDetails> = emptyMap()
    private var activeSubPurchase: Purchase? = null
    private var reconnectAttempt = 0
    private var isConnecting = false

    private val _proState = MutableStateFlow(
        ProState(
            tier = computeEffectiveTier(),
            plusFormattedPrice = cachedMonthlyOrFallback(
                preferences.getPlusCachedPrice(),
                ProEntitlement.FALLBACK_PLUS_PRICE_LABEL
            ),
            proFormattedPrice = cachedMonthlyOrFallback(
                preferences.getProCachedPrice(),
                ProEntitlement.FALLBACK_PRO_PRICE_LABEL
            )
        )
    )
    val proState: StateFlow<ProState> = _proState.asStateFlow()

    private fun cachedMonthlyOrFallback(cached: String?, fallback: String): String {
        // Ignore stale cached annual price labels from prior releases until Play Billing refreshes.
        return cached?.takeIf { !it.endsWith("/yr", ignoreCase = true) } ?: fallback
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    init {
        startConnection()
    }

    /** Fast synchronous entitlement helpers safe to call from foreground services. */
    fun currentTier(): SubscriptionTier = computeEffectiveTier()
    fun hasPlusAccess(): Boolean = computeEffectiveTier().hasPlusAccess
    fun hasProAccess(): Boolean = computeEffectiveTier().hasProAccess
    fun isProUnlocked(): Boolean = hasPlusAccess()

    private fun computeEffectiveTier(): SubscriptionTier {
        if (BuildConfig.DEBUG) {
            when (preferences.getDebugForceTierKey()) {
                "free" -> return SubscriptionTier.FREE
                "plus" -> return SubscriptionTier.PLUS
                "pro" -> return SubscriptionTier.PRO
            }
        }
        return SubscriptionTier.fromKey(preferences.getSubscriptionTierKey())
    }

    /** Refreshes subscription entitlement and localized prices when the app comes to the foreground. */
    fun refresh() {
        _proState.update { it.copy(tier = computeEffectiveTier()) }
        if (billingClient.isReady) {
            querySubscriptionProducts()
            queryExistingEntitlements(isUserInitiatedRestore = false)
        } else {
            startConnection()
        }
    }

    /** Debug-only helper to simulate Free / Plus / Pro / Live tiers during local QA. */
    fun setDebugForceTier(tierKey: String) {
        if (!BuildConfig.DEBUG) return
        preferences.setDebugForceTierKey(tierKey)
        _proState.update { it.copy(tier = computeEffectiveTier()) }
    }

    /** Clears transient banner/toast feedback after the user dismisses it. */
    fun clearFeedback() {
        _proState.update { it.copy(feedback = BillingFeedback.NONE, feedbackDetail = null) }
    }

    /** Starts or retries the connection to Google Play Billing. */
    fun startConnection() {
        if (billingClient.isReady || isConnecting) return
        isConnecting = true
        _proState.update { it.copy(isConnecting = true) }

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                isConnecting = false
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    reconnectAttempt = 0
                    AppLogger.i("Google Play Billing connected.")
                    _proState.update { it.copy(isConnecting = false) }
                    querySubscriptionProducts()
                    queryExistingEntitlements(isUserInitiatedRestore = false)
                } else {
                    AppLogger.w("Google Play Billing setup failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}")
                    _proState.update {
                        it.copy(
                            isConnecting = false,
                            isPlusProductLoaded = false,
                            isProProductLoaded = false
                        )
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                isConnecting = false
                AppLogger.w("Google Play Billing service disconnected. Scheduling reconnect...")
                _proState.update { it.copy(isConnecting = false) }
                scheduleReconnect()
            }
        })
    }

    private fun scheduleReconnect() {
        if (reconnectAttempt >= 5) return
        val delayMs = min(1000L shl reconnectAttempt, 30_000L)
        reconnectAttempt++
        scope.launch {
            delay(delayMs)
            startConnection()
        }
    }

    private fun querySubscriptionProducts(onReady: (() -> Unit)? = null) {
        if (!billingClient.isReady) return

        val productList = ProEntitlement.SUBSCRIPTION_PRODUCT_IDS.map { productId ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val map = queryProductDetailsResult.productDetailsList.associateBy { it.productId }
                productDetailsById = map

                val plusDetails = map[ProEntitlement.PRODUCT_ID_PLUS]
                val proDetails = map[ProEntitlement.PRODUCT_ID_PRO]

                val plusPrice = extractFormattedSubPrice(plusDetails)
                val proPrice = extractFormattedSubPrice(proDetails)

                if (plusPrice != null) preferences.setPlusCachedPrice(plusPrice)
                if (proPrice != null) preferences.setProCachedPrice(proPrice)

                _proState.update {
                    it.copy(
                        plusFormattedPrice = plusPrice ?: it.plusFormattedPrice,
                        proFormattedPrice = proPrice ?: it.proFormattedPrice,
                        isPlusProductLoaded = plusDetails != null,
                        isProProductLoaded = proDetails != null
                    )
                }

                if (plusDetails == null || proDetails == null) {
                    AppLogger.w(
                        "One or more subscription products not returned by Play Store " +
                            "(plus=${plusDetails != null}, pro=${proDetails != null})."
                    )
                }
                onReady?.invoke()
            } else {
                AppLogger.w("queryProductDetailsAsync(SUBS) failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}")
            }
        }
    }

    private fun extractFormattedSubPrice(details: ProductDetails?): String? {
        val offer = selectBestOffer(details) ?: return null
        val recurringPhase = offer.pricingPhases.pricingPhaseList.lastOrNull() ?: return null
        return ProEntitlement.formatSubscriptionPrice(recurringPhase.formattedPrice, recurringPhase.billingPeriod)
    }

    private fun selectBestOffer(details: ProductDetails?): ProductDetails.SubscriptionOfferDetails? {
        val offers = details?.subscriptionOfferDetails.orEmpty()
        if (offers.isEmpty()) return null
        // Prefer monthly (P1M) base plan offers when multiple base plans are present; within that,
        // prefer an introductory/promo offer when eligible, otherwise the base plan offer.
        val monthlyOffers = offers.filter { offer ->
            offer.pricingPhases.pricingPhaseList.lastOrNull()?.billingPeriod == "P1M"
        }.ifEmpty { offers }
        return monthlyOffers.firstOrNull { it.offerId != null } ?: monthlyOffers.first()
    }

    /**
     * Queries Google Play for active Plus/Pro subscriptions and legacy one-time Pro purchases.
     */
    fun restorePurchases() {
        if (!billingClient.isReady) {
            _proState.update {
                it.copy(
                    feedback = BillingFeedback.STORE_UNAVAILABLE,
                    feedbackDetail = null
                )
            }
            startConnection()
            return
        }
        queryExistingEntitlements(isUserInitiatedRestore = true)
    }

    private fun queryExistingEntitlements(isUserInitiatedRestore: Boolean) {
        if (!billingClient.isReady) return

        val subsParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(subsParams) { subsResult, subsPurchases ->
            if (subsResult.responseCode != BillingClient.BillingResponseCode.OK) {
                AppLogger.w("queryPurchasesAsync(SUBS) failed: code=${subsResult.responseCode}")
                if (isUserInitiatedRestore) {
                    _proState.update {
                        it.copy(
                            feedback = BillingFeedback.ERROR,
                            feedbackDetail = subsResult.debugMessage.takeIf { msg -> msg.isNotBlank() }
                        )
                    }
                }
                return@queryPurchasesAsync
            }

            // Also check legacy one-time Pro purchases so existing customers stay grandfathered in.
            val inAppParams = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()

            billingClient.queryPurchasesAsync(inAppParams) { inAppResult, inAppPurchases ->
                val legacyPurchases = if (inAppResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    inAppPurchases
                } else {
                    emptyList()
                }

                reconcilePurchases(
                    subsPurchases = subsPurchases,
                    inAppPurchases = legacyPurchases,
                    isUserInitiatedRestore = isUserInitiatedRestore,
                    showSuccessFeedback = false
                )
            }
        }
    }

    private fun reconcilePurchases(
        subsPurchases: List<Purchase>,
        inAppPurchases: List<Purchase>,
        isUserInitiatedRestore: Boolean,
        showSuccessFeedback: Boolean
    ) {
        val relevantSubs = subsPurchases.filter { p ->
            p.products.any { it in ProEntitlement.SUBSCRIPTION_PRODUCT_IDS }
        }
        val relevantLegacy = inAppPurchases.filter { p ->
            p.products.contains(ProEntitlement.PRODUCT_ID_LEGACY_PRO)
        }

        val purchasedSubs = relevantSubs.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val purchasedLegacy = relevantLegacy.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val anyPending = (relevantSubs + relevantLegacy).any { it.purchaseState == Purchase.PurchaseState.PENDING }

        val hasProSub = purchasedSubs.any { it.products.contains(ProEntitlement.PRODUCT_ID_PRO) }
        val hasPlusSub = purchasedSubs.any { it.products.contains(ProEntitlement.PRODUCT_ID_PLUS) }
        val hasLegacyPro = purchasedLegacy.isNotEmpty()

        activeSubPurchase = purchasedSubs.firstOrNull { it.products.contains(ProEntitlement.PRODUCT_ID_PRO) }
            ?: purchasedSubs.firstOrNull { it.products.contains(ProEntitlement.PRODUCT_ID_PLUS) }

        val resolvedTier = ProEntitlement.resolveTier(
            hasActivePlusSub = hasPlusSub,
            hasActiveProSub = hasProSub,
            hasLegacyOneTimePro = hasLegacyPro
        )

        preferences.setSubscriptionTierKey(resolvedTier.key)

        (purchasedSubs + purchasedLegacy).forEach { purchase ->
            if (!purchase.isAcknowledged) {
                acknowledgePurchase(purchase)
            }
        }

        val effectiveTier = computeEffectiveTier()
        _proState.update { current ->
            val feedback = when {
                showSuccessFeedback && resolvedTier != SubscriptionTier.FREE -> BillingFeedback.PURCHASE_SUCCESS
                anyPending -> BillingFeedback.PURCHASE_PENDING
                isUserInitiatedRestore && resolvedTier != SubscriptionTier.FREE -> BillingFeedback.RESTORED
                isUserInitiatedRestore -> BillingFeedback.NOTHING_TO_RESTORE
                else -> current.feedback
            }
            current.copy(
                tier = effectiveTier,
                isPurchasePending = anyPending,
                feedback = feedback,
                feedbackDetail = null
            )
        }
    }

    /** Launches the Google Play subscription sheet for [targetTier] (Plus or Pro). */
    fun launchSubscriptionFlow(activity: Activity, targetTier: SubscriptionTier) {
        val productId = when (targetTier) {
            SubscriptionTier.PLUS -> ProEntitlement.PRODUCT_ID_PLUS
            SubscriptionTier.PRO -> ProEntitlement.PRODUCT_ID_PRO
            SubscriptionTier.FREE -> return
        }

        if (!billingClient.isReady) {
            _proState.update {
                it.copy(
                    feedback = BillingFeedback.STORE_UNAVAILABLE,
                    feedbackDetail = null
                )
            }
            startConnection()
            return
        }

        val details = productDetailsById[productId]
        if (details == null) {
            querySubscriptionProducts {
                val loaded = productDetailsById[productId]
                if (loaded != null) {
                    launchBillingSheet(activity, loaded)
                } else {
                    _proState.update {
                        it.copy(
                            feedback = BillingFeedback.STORE_UNAVAILABLE,
                            feedbackDetail = null
                        )
                    }
                }
            }
            return
        }

        launchBillingSheet(activity, details)
    }

    private fun launchBillingSheet(activity: Activity, details: ProductDetails) {
        val offer = selectBestOffer(details)
        if (offer == null) {
            _proState.update {
                it.copy(feedback = BillingFeedback.STORE_UNAVAILABLE, feedbackDetail = null)
            }
            return
        }

        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offer.offerToken)

        val flowBuilder = BillingFlowParams.newBuilder()

        // If the user is already subscribed to another tier (e.g., upgrading Plus -> Pro),
        // perform an in-place subscription replacement with prorated charge.
        val existingSub = activeSubPurchase
        val existingProductId = existingSub?.products?.firstOrNull { it in ProEntitlement.SUBSCRIPTION_PRODUCT_IDS }
        if (existingSub != null && existingProductId != null && existingProductId != details.productId) {
            val replacementMode = if (details.productId == ProEntitlement.PRODUCT_ID_PRO) {
                SubscriptionProductReplacementParams.ReplacementMode.CHARGE_PRORATED_PRICE
            } else {
                SubscriptionProductReplacementParams.ReplacementMode.DEFERRED
            }
            productParamsBuilder.setSubscriptionProductReplacementParams(
                SubscriptionProductReplacementParams.newBuilder()
                    .setOldProductId(existingProductId)
                    .setReplacementMode(replacementMode)
                    .build()
            )
            flowBuilder.setSubscriptionUpdateParams(
                BillingFlowParams.SubscriptionUpdateParams.newBuilder()
                    .setOldPurchaseToken(existingSub.purchaseToken)
                    .build()
            )
        }

        val billingFlowParams = flowBuilder
            .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
            .build()

        val result = billingClient.launchBillingFlow(activity, billingFlowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            AppLogger.w("launchBillingFlow failed: code=${result.responseCode}, msg=${result.debugMessage}")
            _proState.update {
                it.copy(
                    feedback = when (result.responseCode) {
                        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> BillingFeedback.RESTORED
                        BillingClient.BillingResponseCode.USER_CANCELED -> BillingFeedback.PURCHASE_CANCELED
                        BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
                        BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> BillingFeedback.STORE_UNAVAILABLE
                        else -> BillingFeedback.ERROR
                    },
                    feedbackDetail = result.debugMessage.takeIf { msg -> msg.isNotBlank() }
                )
            }
            if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
                queryExistingEntitlements(isUserInitiatedRestore = true)
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.isNotEmpty()) {
                    val subs = list.filter { p -> p.products.any { it in ProEntitlement.SUBSCRIPTION_PRODUCT_IDS } }
                    val legacy = list.filter { p -> p.products.contains(ProEntitlement.PRODUCT_ID_LEGACY_PRO) }
                    reconcilePurchases(
                        subsPurchases = subs,
                        inAppPurchases = legacy,
                        isUserInitiatedRestore = false,
                        showSuccessFeedback = true
                    )
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _proState.update { it.copy(feedback = BillingFeedback.PURCHASE_CANCELED, feedbackDetail = null) }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryExistingEntitlements(isUserInitiatedRestore = true)
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> {
                _proState.update { it.copy(feedback = BillingFeedback.STORE_UNAVAILABLE, feedbackDetail = null) }
            }
            else -> {
                AppLogger.w("onPurchasesUpdated error: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}")
                _proState.update {
                    it.copy(
                        feedback = BillingFeedback.ERROR,
                        feedbackDetail = billingResult.debugMessage.takeIf { msg -> msg.isNotBlank() }
                    )
                }
            }
        }
    }

    private fun acknowledgePurchase(purchase: Purchase) {
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { ackResult ->
            if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                AppLogger.i("CallReel subscription purchase acknowledged successfully.")
            } else {
                AppLogger.w("Failed to acknowledge purchase: code=${ackResult.responseCode}, msg=${ackResult.debugMessage}")
            }
        }
    }
}
