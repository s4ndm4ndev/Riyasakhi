package com.rhythmcoders.riyasakhi.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentRulesTest {
    private val today = LocalDate.of(2026, 6, 1)

    @Test fun daysLeftCountsFromToday() {
        assertEquals(0, DocumentStatusCalculator.daysLeft(today, today))
        assertEquals(30, DocumentStatusCalculator.daysLeft(today.plusDays(30), today))
        assertEquals(-3, DocumentStatusCalculator.daysLeft(today.minusDays(3), today))
    }

    @Test fun statusByDaysRemaining() {
        assertEquals(DocStatus.VALID, DocumentStatusCalculator.of(31))
        assertEquals(DocStatus.EXPIRING, DocumentStatusCalculator.of(30))
        assertEquals(DocStatus.EXPIRING, DocumentStatusCalculator.of(0))
        assertEquals(DocStatus.EXPIRED, DocumentStatusCalculator.of(-1))
    }

    @Test fun statusUsesTheSameFirstThresholdAsTheReminder() {
        assertEquals(30, DocumentStatusCalculator.EXPIRING_DAYS)
    }

    // --- photos ---

    @Test fun sampleSizeKeepsAtLeastTheTargetResolution() {
        assertEquals(1, PhotoScaling.sampleSize(1200, 900, 1600)) // already small
        assertEquals(1, PhotoScaling.sampleSize(3000, 2000, 1600)) // halving would drop below 1600
        assertEquals(2, PhotoScaling.sampleSize(4000, 3000, 1600))
        assertEquals(4, PhotoScaling.sampleSize(8000, 6000, 1600))
        assertEquals(2, PhotoScaling.sampleSize(3000, 4000, 1600)) // portrait uses the long edge
    }

    @Test fun smallImagesAreNotEnlarged() {
        assertEquals(1000 to 800, PhotoScaling.scaledSize(1000, 800, 1600))
        assertEquals(1600 to 1200, PhotoScaling.scaledSize(1600, 1200, 1600))
    }

    @Test fun largeImagesScaleToTheLongEdge() {
        assertEquals(1600 to 1200, PhotoScaling.scaledSize(4000, 3000, 1600))
        assertEquals(1200 to 1600, PhotoScaling.scaledSize(3000, 4000, 1600))
        assertEquals(1600 to 1, PhotoScaling.scaledSize(100_000, 10, 1600)) // never 0
    }

    @Test fun freeTierAllowsOnePhotoProAllowsMany() {
        assertTrue(PhotoLimits.canAddMore(0, isPro = false))
        assertFalse(PhotoLimits.canAddMore(1, isPro = false))
        assertTrue(PhotoLimits.canAddMore(1, isPro = true))
        assertTrue(PhotoLimits.canAddMore(50, isPro = true))
    }
}
