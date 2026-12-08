package com.rhythmcoders.riyasakhi.domain

/** The one in-app product. Its price is set in Play Console and is never hardcoded in the app. */
const val PRO_PRODUCT_ID = "riyasakhi_pro"

object ProRules {
    /** Free tier: one bike. Existing bikes are never taken away (for example after a restore or a refund). */
    const val FREE_BIKE_LIMIT = 1

    fun canAddBike(activeBikes: Int, isPro: Boolean): Boolean = isPro || activeBikes < FREE_BIKE_LIMIT
}

/** One purchase as Google Play reports it (reduced to what the decision needs). */
data class OwnedPurchase(
    val productIds: List<String>,
    /** True for PURCHASED. False for PENDING (for example a cash payment not yet completed). */
    val completed: Boolean,
    val acknowledged: Boolean,
    val token: String,
)

sealed interface OwnedQuery {
    data class Reachable(val purchases: List<OwnedPurchase>) : OwnedQuery

    /** Play could not be reached (offline, no Play Store). Nothing can be concluded. */
    data object Unreachable : OwnedQuery
}

data class EntitlementDecision(
    val isPro: Boolean,
    /** A purchase that must be acknowledged within 3 days or Google refunds it. */
    val toAcknowledge: OwnedPurchase?,
    val pending: Boolean,
    /** False when Play was unreachable, so [isPro] is just the cached value. */
    val verified: Boolean,
)

object EntitlementRules {
    /**
     * Decides Pro from Play's answer. If Play is unreachable the cached value stands, so Pro keeps
     * working offline. If Play answers and there is no completed purchase, Pro is switched off
     * (a refund, or a different Google account).
     */
    fun decide(query: OwnedQuery, cachedPro: Boolean, productId: String = PRO_PRODUCT_ID): EntitlementDecision =
        when (query) {
            OwnedQuery.Unreachable -> EntitlementDecision(cachedPro, null, pending = false, verified = false)
            is OwnedQuery.Reachable -> {
                val mine = query.purchases.filter { productId in it.productIds }
                val done = mine.firstOrNull { it.completed }
                EntitlementDecision(
                    isPro = done != null,
                    toAcknowledge = done?.takeIf { !it.acknowledged },
                    pending = done == null && mine.any { !it.completed },
                    verified = true,
                )
            }
        }
}

object PdfPaginator {
    /**
     * Splits blocks of the given heights into pages of [pageContentHeight]. Returns, per page, the
     * block indexes. A block taller than a page gets a page of its own (it is never dropped).
     */
    fun paginate(heights: List<Float>, pageContentHeight: Float): List<List<Int>> {
        val pages = mutableListOf<MutableList<Int>>()
        var used = 0f
        for ((index, h) in heights.withIndex()) {
            if (pages.isEmpty() || (used + h > pageContentHeight && pages.last().isNotEmpty())) {
                pages.add(mutableListOf())
                used = 0f
            }
            pages.last().add(index)
            used += h
        }
        return if (pages.isEmpty()) listOf(emptyList()) else pages
    }
}
