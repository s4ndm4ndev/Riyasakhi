package com.rhythmcoders.riyasakhi.data.billing

import android.app.Activity
import com.rhythmcoders.riyasakhi.domain.OwnedPurchase
import com.rhythmcoders.riyasakhi.domain.OwnedQuery

/** What Google Play tells us after the rider tries to buy. */
sealed interface PurchaseEvent {
    data class Purchased(val purchases: List<OwnedPurchase>) : PurchaseEvent
    data object Pending : PurchaseEvent
    data object Cancelled : PurchaseEvent
    data object AlreadyOwned : PurchaseEvent
    data object Failed : PurchaseEvent
}

enum class LaunchResult { STARTED, UNAVAILABLE }

/** The only part of the app that touches the Play Billing library, so everything else can be tested with a fake. */
interface BillingGateway {
    /** Called for every purchase update (for example when the Play purchase sheet finishes). */
    fun setListener(listener: (PurchaseEvent) -> Unit)

    suspend fun queryOwned(): OwnedQuery

    /** The price text exactly as Play formats it for this rider's country, or null if unavailable. */
    suspend fun loadPrice(): String?

    suspend fun launchPurchase(activity: Activity): LaunchResult

    suspend fun acknowledge(token: String): Boolean
}
