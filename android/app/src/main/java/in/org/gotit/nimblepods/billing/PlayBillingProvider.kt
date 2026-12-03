/*
    LibrePods - AirPods liberated from Apple's ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package `in`.org.gotit.nimblepods.billing

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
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
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import `in`.org.gotit.nimblepods.R

private const val TAG = "PlayBillingProvider"
private const val PREMIUM_PRODUCT_ID = "nimblepods_premium_monthly"
private const val BILLING_PREFERENCES = "play_subscription_state"
private const val KEY_HAS_PREVIOUS_PURCHASE = "has_previous_purchase"

class PlayBillingProvider(context: Context) : BillingProvider, PurchasesUpdatedListener {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(BILLING_PREFERENCES, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isPremium = MutableStateFlow(false)
    override val isPremium: StateFlow<Boolean> = _isPremium
    private val _subscriptionStatus = MutableStateFlow(SubscriptionStatus.NONE)
    override val subscriptionStatus: StateFlow<SubscriptionStatus> = _subscriptionStatus
    private val _price = MutableStateFlow(appContext.getString(R.string.billing_loading_price))
    override val price: StateFlow<String> = _price

    private var productDetails: ProductDetails? = null
    private var selectedOfferToken: String? = null
    private var connectionInProgress = false

    private val billingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enableSubscriptionProducts()
                .build()
        )
        .build()

    init {
        connect()
    }

    private fun connect() {
        if (billingClient.isReady || connectionInProgress) return
        connectionInProgress = true
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connectionInProgress = false
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    scope.launch {
                        queryProductDetails()
                        queryExistingPurchases()
                    }
                } else {
                    Log.w(TAG, "Billing setup failed: ${result.debugMessage}")
                    _price.value = appContext.getString(R.string.billing_product_unavailable)
                }
            }

            override fun onBillingServiceDisconnected() {
                connectionInProgress = false
                scope.launch {
                    delay(1_500)
                    connect()
                }
            }
        })
    }

    private suspend fun queryProductDetails() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PREMIUM_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                )
            )
            .build()

        val result = billingClient.queryProductDetails(params)
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.w(TAG, "Product query failed: ${result.billingResult.debugMessage}")
            _price.value = appContext.getString(R.string.billing_product_unavailable)
            return
        }

        val details = result.productDetailsList?.firstOrNull()
        val offer = details?.subscriptionOfferDetails
            ?.firstOrNull { it.hasOneMonthFreeTrial() }
            ?: details?.subscriptionOfferDetails?.firstOrNull { it.offerId == null }
            ?: details?.subscriptionOfferDetails?.firstOrNull()
        val regularPhase = offer?.pricingPhases?.pricingPhaseList
            ?.lastOrNull { it.priceAmountMicros > 0L }

        if (details == null || offer == null || regularPhase == null) {
            productDetails = null
            selectedOfferToken = null
            _price.value = appContext.getString(R.string.billing_product_unavailable)
            Log.w(TAG, "No eligible subscription offer found for $PREMIUM_PRODUCT_ID")
            return
        }

        productDetails = details
        selectedOfferToken = offer.offerToken
        _price.value = if (offer.hasOneMonthFreeTrial()) {
            appContext.getString(R.string.subscription_price_trial, regularPhase.formattedPrice)
        } else {
            appContext.getString(R.string.subscription_price_monthly, regularPhase.formattedPrice)
        }
        Log.d(TAG, "Subscription offer loaded for ${details.name}")
    }

    private fun ProductDetails.SubscriptionOfferDetails.hasOneMonthFreeTrial(): Boolean {
        val firstPhase = pricingPhases.pricingPhaseList.firstOrNull() ?: return false
        return firstPhase.priceAmountMicros == 0L && firstPhase.billingPeriod == "P1M"
    }

    private suspend fun queryExistingPurchases() {
        if (!billingClient.isReady) return
        val result = billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            processPurchases(result.purchasesList)
        } else {
            Log.w(TAG, "Subscription query failed: ${result.billingResult.debugMessage}")
        }
    }

    override fun purchase(activity: Activity) {
        val details = productDetails
        val offerToken = selectedOfferToken
        if (!billingClient.isReady || details == null || offerToken == null) {
            Toast.makeText(activity, R.string.billing_product_unavailable, Toast.LENGTH_LONG).show()
            if (!billingClient.isReady) connect()
            return
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .setOfferToken(offerToken)
                        .build()
                )
            )
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.e(TAG, "Purchase flow failed: ${result.debugMessage}")
            Toast.makeText(activity, R.string.billing_start_failed, Toast.LENGTH_LONG).show()
        }
    }

    override fun manageSubscriptions(activity: Activity) {
        val uri = Uri.parse(
            "https://play.google.com/store/account/subscriptions" +
                "?sku=$PREMIUM_PRODUCT_ID&package=${appContext.packageName}"
        )
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "No activity could open subscription management", error)
            Toast.makeText(activity, R.string.billing_manage_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) processPurchases(purchases) else queryPurchases()
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> Log.d(TAG, "Purchase cancelled by user")
            else -> {
                Log.w(TAG, "Purchase update failed: ${result.debugMessage}")
                Toast.makeText(appContext, R.string.billing_start_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun processPurchases(purchases: List<Purchase>) {
        val matching = purchases.filter { PREMIUM_PRODUCT_ID in it.products }
        val purchased = matching.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val active = purchased.firstOrNull { !it.isSuspended }
        val suspended = purchased.firstOrNull { it.isSuspended }
        val pending = matching.any { it.purchaseState == Purchase.PurchaseState.PENDING }

        when {
            active != null -> {
                preferences.edit().putBoolean(KEY_HAS_PREVIOUS_PURCHASE, true).apply()
                _isPremium.value = true
                // Play keeps entitled subscriptions purchasable during grace periods; without
                // Developer API verification, do not guess whether an active purchase is in grace.
                _subscriptionStatus.value = SubscriptionStatus.ACTIVE
            }
            suspended != null -> {
                preferences.edit().putBoolean(KEY_HAS_PREVIOUS_PURCHASE, true).apply()
                _isPremium.value = false
                _subscriptionStatus.value = SubscriptionStatus.ON_HOLD
            }
            pending -> {
                _isPremium.value = false
                _subscriptionStatus.value = SubscriptionStatus.PENDING
            }
            else -> {
                _isPremium.value = false
                _subscriptionStatus.value = if (
                    preferences.getBoolean(KEY_HAS_PREVIOUS_PURCHASE, false)
                ) SubscriptionStatus.EXPIRED else SubscriptionStatus.NONE
            }
        }

        scope.launch {
            purchased.filterNot { it.isAcknowledged }.forEach { acknowledge(it) }
        }
    }

    private suspend fun acknowledge(purchase: Purchase) {
        val result = billingClient.acknowledgePurchase(
            AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
        )
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.e(TAG, "Purchase acknowledgement failed: ${result.debugMessage}")
        }
    }

    override fun queryPurchases() {
        scope.launch {
            if (!billingClient.isReady) connect() else queryExistingPurchases()
        }
    }

    override fun restorePurchases() = queryPurchases()
}
