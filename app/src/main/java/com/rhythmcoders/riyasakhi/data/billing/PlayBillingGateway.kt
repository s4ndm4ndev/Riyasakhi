package com.rhythmcoders.riyasakhi.data.billing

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
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.rhythmcoders.riyasakhi.domain.OwnedPurchase
import com.rhythmcoders.riyasakhi.domain.OwnedQuery
import com.rhythmcoders.riyasakhi.domain.PRO_PRODUCT_ID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PlayBillingGateway(context: Context) : BillingGateway {
    private var listener: (PurchaseEvent) -> Unit = {}
    private var product: ProductDetails? = null
    private val connectLock = Mutex()

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> listener(toEvent(result, purchases)) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override fun setListener(listener: (PurchaseEvent) -> Unit) {
        this.listener = listener
    }

    /** Connects to the Play Store app if needed. False if it is missing or not answering. */
    private suspend fun ready(): Boolean = connectLock.withLock {
        if (client.isReady) return@withLock true
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() = Unit // auto reconnection handles it
            })
        }
    }

    override suspend fun queryOwned(): OwnedQuery {
        if (!ready()) return OwnedQuery.Unreachable
        val result = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        )
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return OwnedQuery.Unreachable
        return OwnedQuery.Reachable(result.purchasesList.map(::toOwned))
    }

    override suspend fun loadPrice(): String? {
        val details = loadProduct() ?: return null
        val offer = details.oneTimePurchaseOfferDetailsList?.firstOrNull() ?: details.oneTimePurchaseOfferDetails
        return offer?.formattedPrice
    }

    private suspend fun loadProduct(): ProductDetails? {
        product?.let { return it }
        if (!ready()) return null
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            )
            .build()
        val result = client.queryProductDetails(params)
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return null
        return result.productDetailsList?.firstOrNull()?.also { product = it }
    }

    override suspend fun launchPurchase(activity: Activity): LaunchResult {
        val details = loadProduct() ?: return LaunchResult.UNAVAILABLE
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()),
            )
            .build()
        val result = client.launchBillingFlow(activity, flow)
        return if (result.responseCode == BillingClient.BillingResponseCode.OK) LaunchResult.STARTED else LaunchResult.UNAVAILABLE
    }

    override suspend fun acknowledge(token: String): Boolean {
        if (!ready()) return false
        val result = client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build())
        return result.responseCode == BillingClient.BillingResponseCode.OK
    }

    private fun toOwned(p: Purchase) = OwnedPurchase(
        productIds = p.products,
        completed = p.purchaseState == Purchase.PurchaseState.PURCHASED,
        acknowledged = p.isAcknowledged,
        token = p.purchaseToken,
    )

    private fun toEvent(result: BillingResult, purchases: List<Purchase>?): PurchaseEvent = when (result.responseCode) {
        BillingClient.BillingResponseCode.OK -> {
            val owned = purchases.orEmpty().map(::toOwned)
            when {
                owned.any { it.completed } -> PurchaseEvent.Purchased(owned)
                owned.isNotEmpty() -> PurchaseEvent.Pending
                else -> PurchaseEvent.Failed
            }
        }
        BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseEvent.Cancelled
        BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> PurchaseEvent.AlreadyOwned
        else -> PurchaseEvent.Failed
    }
}
