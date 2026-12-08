package com.rhythmcoders.riyasakhi.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProRulesTest {
    private fun owned(completed: Boolean = true, acknowledged: Boolean = true, id: String = PRO_PRODUCT_ID, token: String = "t") =
        OwnedPurchase(listOf(id), completed, acknowledged, token)

    // --- bike limit ---

    @Test fun freeTierHasExactlyOneBike() {
        assertTrue(ProRules.canAddBike(activeBikes = 0, isPro = false))
        assertFalse(ProRules.canAddBike(activeBikes = 1, isPro = false))
        assertFalse(ProRules.canAddBike(activeBikes = 3, isPro = false)) // e.g. restored from a backup
    }

    @Test fun proHasNoLimit() {
        assertTrue(ProRules.canAddBike(1, isPro = true))
        assertTrue(ProRules.canAddBike(50, isPro = true))
    }

    // --- entitlement decisions ---

    @Test fun completedAcknowledgedPurchaseUnlocksPro() {
        val d = EntitlementRules.decide(OwnedQuery.Reachable(listOf(owned())), cachedPro = false)
        assertTrue(d.isPro)
        assertTrue(d.verified)
        assertNull(d.toAcknowledge)
    }

    @Test fun unacknowledgedPurchaseUnlocksProAndMustBeAcknowledged() {
        val d = EntitlementRules.decide(OwnedQuery.Reachable(listOf(owned(acknowledged = false, token = "abc"))), cachedPro = false)
        assertTrue(d.isPro)
        assertEquals("abc", d.toAcknowledge?.token)
    }

    @Test fun pendingPurchaseDoesNotUnlock() {
        val d = EntitlementRules.decide(OwnedQuery.Reachable(listOf(owned(completed = false, acknowledged = false))), cachedPro = false)
        assertFalse(d.isPro)
        assertTrue(d.pending)
        assertNull(d.toAcknowledge)
    }

    @Test fun otherProductsDoNotUnlock() {
        val d = EntitlementRules.decide(OwnedQuery.Reachable(listOf(owned(id = "something_else"))), cachedPro = false)
        assertFalse(d.isPro)
        assertFalse(d.pending)
    }

    @Test fun offlineKeepsTheCachedAnswerEitherWay() {
        val on = EntitlementRules.decide(OwnedQuery.Unreachable, cachedPro = true)
        assertTrue(on.isPro)
        assertFalse(on.verified)
        assertFalse(EntitlementRules.decide(OwnedQuery.Unreachable, cachedPro = false).isPro)
    }

    @Test fun playAnsweringWithNothingOwnedRevokesPro() {
        // A refund, or another Google account on this phone.
        val d = EntitlementRules.decide(OwnedQuery.Reachable(emptyList()), cachedPro = true)
        assertFalse(d.isPro)
        assertTrue(d.verified)
        assertNotNull(d)
    }

    @Test fun productIdIsTheOneInThePlanAndNeverEmpty() {
        assertEquals("riyasakhi_pro", PRO_PRODUCT_ID)
    }

    // --- PDF pagination ---

    @Test fun smallContentFitsOnOnePage() {
        assertEquals(listOf(listOf(0, 1, 2)), PdfPaginator.paginate(listOf(100f, 100f, 100f), 700f))
    }

    @Test fun contentFlowsOntoNewPages() {
        val pages = PdfPaginator.paginate(List(10) { 100f }, 350f)
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8), listOf(9)), pages)
    }

    @Test fun everyBlockAppearsExactlyOnceInOrder() {
        val heights = List(37) { 20f + (it % 5) * 13f }
        val flat = PdfPaginator.paginate(heights, 300f).flatten()
        assertEquals(heights.indices.toList(), flat)
    }

    @Test fun aBlockTallerThanAPageIsKeptNotDropped() {
        val pages = PdfPaginator.paginate(listOf(50f, 900f, 50f), 700f)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), pages)
    }

    @Test fun emptyContentStillMakesOnePage() {
        assertEquals(listOf(emptyList<Int>()), PdfPaginator.paginate(emptyList(), 700f))
    }

    @Test fun exactFitStaysOnThePage() {
        assertEquals(listOf(listOf(0, 1)), PdfPaginator.paginate(listOf(350f, 350f), 700f))
    }
}
