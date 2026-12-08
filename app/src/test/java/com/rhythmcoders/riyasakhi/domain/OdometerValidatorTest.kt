package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OdometerValidatorTest {
    private val day0 = LocalDate.of(2026, 5, 1)
    private val last = OdometerEntry(1, 1, km = 1_000, date = day0, source = ReadingSource.MANUAL)

    private fun check(km: Int, daysLater: Long, prev: OdometerEntry? = last) =
        OdometerValidator.validate(km, day0.plusDays(daysLater), prev)

    @Test fun firstReadingIsAlwaysFine() {
        assertEquals(OdometerCheck.Ok, check(50_000, 0, prev = null))
    }

    @Test fun normalReadingIsFine() {
        assertEquals(OdometerCheck.Ok, check(1_250, 7))
    }

    @Test fun sameReadingIsFine() {
        assertEquals(OdometerCheck.Ok, check(1_000, 3))
    }

    @Test fun lowerReadingIsBlocked() {
        assertEquals(OdometerCheck.LowerThanPrevious(1_000), check(999, 5))
    }

    @Test fun negativeOrHugeIsInvalid() {
        assertEquals(OdometerCheck.Invalid, check(-1, 1))
        assertEquals(OdometerCheck.Invalid, check(OdometerValidator.MAX_READING_KM + 1, 1))
    }

    @Test fun jumpAtLimitIsAllowed() {
        assertEquals(OdometerCheck.Ok, check(2_000, 1)) // exactly 1,000 km in 1 day
        assertEquals(OdometerCheck.Ok, check(6_000, 5))
    }

    @Test fun jumpOverLimitAsksToConfirm() {
        assertEquals(OdometerCheck.SuspiciousJump(2_001, null), check(2_001, 1))
    }

    @Test fun sameDayCountsAsOneDay() {
        assertEquals(OdometerCheck.Ok, check(2_000, 0))
        assertEquals(OdometerCheck.SuspiciousJump(2_001, null), check(2_001, 0))
    }

    @Test fun suggestsOneDigitFewerWhenThatIsPlausible() {
        // 1,000 -> typed 12,500 a week later; 1,250 would be sensible
        assertEquals(OdometerCheck.SuspiciousJump(12_500, 1_250), check(12_500, 7))
    }

    @Test fun noSuggestionWhenTenthIsStillWrong() {
        val r = check(9_000, 1) as OdometerCheck.SuspiciousJump
        assertNull(r.suggestedKm) // 900 < previous reading
    }

    @Test fun offsetKeepsTotalContinuousAfterReset() {
        // Rider was at 41,200 total, new odometer reads 15.
        val offset = OdometerValidator.offsetAfterReset(continuousKmBeforeReset = 41_200, newRawKm = 15)
        assertEquals(41_185, offset)
        assertEquals(41_200, 15 + offset)
        assertEquals(41_300, 115 + offset)
    }
}
