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
 * Application-wide Google Play Billing manager for CallReel Pro ([ProEntitlement.PRODUCT_ID_PRO]).
 *
 * - Non-consumable one-time purchase tied to the user's Google Account (automatically restorable
 *   across devices and reinstalls).
 * - Persists the last verified Pro entitlement locally in [AppPreferences] so recordings work
 *   reliably offline without waiting on Play Store IPC.
 * - Re-verifies entitlement against Google Play on startup, resume, and explicit Restore taps.
 * - Always acknowledges purchases via [BillingClient.acknowledgePurchase] so Google Play does not
 *   auto-refund after 3 days.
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

    private var proProductDetails: ProductDetails? = null
    private var reconnectAttempt = 0
    private var isConnecting = false

    private val _proState = MutableStateFlow(
        ProState(
            isProUnlocked = computeEffectiveProStatus(),
            formattedPrice = preferences.getProCachedPrice() ?: ProEntitlement.FALLBACK_PRICE_LABEL
        )
    )
    val proState: StateFlow<ProState> = _proState.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    init {
        startConnection()
    }

    /** Fast synchronous entitlement check safe to call from foreground services. */
    fun isProUnlocked(): Boolean = computeEffectiveProStatus()

    private fun computeEffectiveProStatus(): Boolean {
        if (BuildConfig.DEBUG && preferences.isDebugForceProEnabled()) return true
        return preferences.isProUnlocked()
    }

    /** Refreshes entitlement and product price when the app comes to the foreground. */
    fun refresh() {
        _proState.update { it.copy(isProUnlocked = computeEffectiveProStatus()) }
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(isUserInitiatedRestore = false)
        } else {
            startConnection()
        }
    }

    /** Debug-only helper to toggle simulated Pro status for local QA. */
    fun setDebugForcePro(enabled: Boolean) {
        if (!BuildConfig.DEBUG) return
        preferences.setDebugForceProEnabled(enabled)
        _proState.update { it.copy(isProUnlocked = computeEffectiveProStatus()) }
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
                    queryProductDetails()
                    queryExistingPurchases(isUserInitiatedRestore = false)
                } else {
                    AppLogger.w("Google Play Billing setup failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}")
                    _proState.update {
                        it.copy(
                            isConnecting = false,
                            isProductLoaded = false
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

    private fun queryProductDetails(onReady: (() -> Unit)? = null) {
        if (!billingClient.isReady) return

        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(ProEntitlement.PRODUCT_ID_PRO)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { billingResult, queryProductDetailsResult ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = queryProductDetailsResult.productDetailsList
                    .firstOrNull { it.productId == ProEntitlement.PRODUCT_ID_PRO }
                proProductDetails = details
                val price = details?.oneTimePurchaseOfferDetails?.formattedPrice
                if (price != null) {
                    preferences.setProCachedPrice(price)
                }
                _proState.update {
                    it.copy(
                        formattedPrice = price ?: it.formattedPrice,
                        isProductLoaded = details != null
                    )
                }
                if (details == null) {
                    AppLogger.w("CallReel Pro product '${ProEntitlement.PRODUCT_ID_PRO}' not returned by Play Store. Ensure it is active in Play Console.")
                } else {
                    onReady?.invoke()
                }
            } else {
                AppLogger.w("queryProductDetailsAsync failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}")
            }
        }
    }

    /**
     * Queries Google Play for owned one-time purchases on the current Google Account.
     *
     * @param isUserInitiatedRestore When true, sets explicit user feedback (restored / none found).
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
        queryExistingPurchases(isUserInitiatedRestore = true)
    }

    private fun queryExistingPurchases(isUserInitiatedRestore: Boolean) {
        if (!billingClient.isReady) return

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                AppLogger.w("queryPurchasesAsync failed: code=${billingResult.responseCode}")
                if (isUserInitiatedRestore) {
                    _proState.update {
                        it.copy(
                            feedback = BillingFeedback.ERROR,
                            feedbackDetail = billingResult.debugMessage.takeIf { msg -> msg.isNotBlank() }
                        )
                    }
                }
                return@queryPurchasesAsync
            }

            val proPurchase = purchases.firstOrNull { purchase ->
                purchase.products.contains(ProEntitlement.PRODUCT_ID_PRO)
            }

            when (proPurchase?.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    grantProEntitlement(proPurchase, showSuccessFeedback = false, isRestore = isUserInitiatedRestore)
                }
                Purchase.PurchaseState.PENDING -> {
                    _proState.update {
                        it.copy(
                            isPurchasePending = true,
                            feedback = if (isUserInitiatedRestore) BillingFeedback.PURCHASE_PENDING else it.feedback
                        )
                    }
                }
                else -> {
                    // Authoritative OK response from Play with no active Pro purchase:
                    // revoke cached entitlement (e.g., purchase was refunded or user switched Google Accounts).
                    if (preferences.isProUnlocked()) {
                        AppLogger.i("No active Pro purchase found on Google Play; clearing cached entitlement.")
                        preferences.setProUnlocked(false)
                    }
                    _proState.update {
                        it.copy(
                            isProUnlocked = computeEffectiveProStatus(),
                            isPurchasePending = false,
                            feedback = if (isUserInitiatedRestore) BillingFeedback.NOTHING_TO_RESTORE else it.feedback
                        )
                    }
                }
            }
        }
    }

    /** Launches the Google Play Billing purchase sheet for CallReel Pro. */
    fun launchPurchaseFlow(activity: Activity) {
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

        val details = proProductDetails
        if (details == null) {
            // Try fetching once before failing gracefully.
            queryProductDetails {
                val loaded = proProductDetails
                if (loaded != null) {
                    launchBillingSheet(activity, loaded)
                }
            }
            if (proProductDetails == null) {
                _proState.update {
                    it.copy(
                        feedback = BillingFeedback.STORE_UNAVAILABLE,
                        feedbackDetail = null
                    )
                }
            }
            return
        }

        launchBillingSheet(activity, details)
    }

    private fun launchBillingSheet(activity: Activity, details: ProductDetails) {
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()

        val billingFlowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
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
                queryExistingPurchases(isUserInitiatedRestore = true)
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: List<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val proPurchase = purchases?.firstOrNull { it.products.contains(ProEntitlement.PRODUCT_ID_PRO) }
                if (proPurchase != null) {
                    handlePurchase(proPurchase)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _proState.update { it.copy(feedback = BillingFeedback.PURCHASE_CANCELED, feedbackDetail = null) }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                queryExistingPurchases(isUserInitiatedRestore = true)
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

    private fun handlePurchase(purchase: Purchase) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                grantProEntitlement(purchase, showSuccessFeedback = true, isRestore = false)
            }
            Purchase.PurchaseState.PENDING -> {
                AppLogger.i("CallReel Pro purchase is pending.")
                _proState.update {
                    it.copy(
                        isPurchasePending = true,
                        feedback = BillingFeedback.PURCHASE_PENDING,
                        feedbackDetail = null
                    )
                }
            }
            else -> {
                AppLogger.d("Ignoring purchase with state=${purchase.purchaseState}")
            }
        }
    }

    private fun grantProEntitlement(
        purchase: Purchase,
        showSuccessFeedback: Boolean,
        isRestore: Boolean
    ) {
        preferences.setProUnlocked(true)
        _proState.update {
            it.copy(
                isProUnlocked = true,
                isPurchasePending = false,
                feedback = when {
                    showSuccessFeedback -> BillingFeedback.PURCHASE_SUCCESS
                    isRestore -> BillingFeedback.RESTORED
                    else -> it.feedback
                },
                feedbackDetail = null
            )
        }

        if (!purchase.isAcknowledged) {
            val acknowledgeParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(acknowledgeParams) { ackResult ->
                if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    AppLogger.i("CallReel Pro purchase acknowledged successfully.")
                } else {
                    AppLogger.w("Failed to acknowledge Pro purchase: code=${ackResult.responseCode}, msg=${ackResult.debugMessage}")
                }
            }
        }
    }
}
