package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.TestData
import com.rhythmcoders.riyasakhi.TestData.bike
import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatusCalculatorTest {
    private val today = TestData.today // 2026-06-01
    private val done = LastDone(10_000, today, ServiceOutcome.REPLACED)

    private fun interval(km: Int? = null, months: Int? = null, kind: ItemKind = ItemKind.REPLACE) =
        EffectiveInterval("x", kind, km, months, "s", "s", verified = true)

    private fun status(i: EffectiveInterval, last: LastDone, currentKm: Int, now: LocalDate = today) =
        StatusCalculator.calculate(i, last, currentKm, now)

    @Test fun kmThresholds() {
        val i = interval(km = 1000)
        assertEquals(Status.OK, status(i, done, 10_799).status)
        assertEquals(Status.DUE_SOON, status(i, done, 10_800).status)
        assertEquals(Status.DUE_SOON, status(i, done, 10_999).status)
        assertEquals(Status.OVERDUE, status(i, done, 11_000).status)
        assertEquals(Status.OVERDUE, status(i, done, 12_000).status)
    }

    @Test fun kmRemainingGoesNegativeWhenOverdue() {
        val i = interval(km = 1000)
        assertEquals(340, status(i, done, 10_660).kmRemaining)
        assertEquals(-200, status(i, done, 11_200).kmRemaining)
    }

    @Test fun monthsAreOverdueExactlyOnDueDate() {
        val i = interval(months = 6)
        val due = today.plusMonths(6)
        assertEquals(Status.DUE_SOON, status(i, done, 10_000, due.minusDays(1)).status)
        assertEquals(Status.OVERDUE, status(i, done, 10_000, due).status)
        assertEquals(0, status(i, done, 10_000, due).daysRemaining)
        assertEquals(-3, status(i, done, 10_000, due.plusDays(3)).daysRemaining)
    }

    @Test fun monthsThresholdAt80Percent() {
        val i = interval(months = 10) // 2026-06-01 -> 2027-04-01 = 304 days; 80% = 243.2
        assertEquals(Status.OK, status(i, done, 10_000, today.plusDays(243)).status)
        assertEquals(Status.DUE_SOON, status(i, done, 10_000, today.plusDays(244)).status)
    }

    @Test fun worstOfKmAndMonthsDecidesStatus() {
        val i = interval(km = 1000, months = 6)
        val s = status(i, done, 10_100, today.plusMonths(6)) // km fine, time due
        assertEquals(Status.OVERDUE, s.status)
        assertEquals(Dimension.TIME, s.nearest)
        val s2 = status(i, done, 11_000, today.plusDays(1)) // km due, time fine
        assertEquals(Status.OVERDUE, s2.status)
        assertEquals(Dimension.KM, s2.nearest)
    }

    @Test fun missingDimensionIsIgnored() {
        val s = status(interval(km = 1000), done, 10_100, today.plusYears(5))
        assertEquals(Status.OK, s.status)
        assertNull(s.daysRemaining)
        assertEquals(Dimension.KM, s.nearest)
    }

    @Test fun readingBelowLastDoneDoesNotGoNegative() {
        val s = status(interval(km = 1000), done, 9_000)
        assertEquals(0.0, s.progress, 0.0)
        assertEquals(1000, s.kmRemaining)
    }

    @Test fun stillOkRestartsShortRecheckWindow() {
        val i = interval(km = 6000, months = 12, kind = ItemKind.CHECK)
        val checked = LastDone(20_000, today, ServiceOutcome.CHECKED_OK)
        // Normal interval would say OK for ages; re-check window is 1,000 km / 1 month.
        assertEquals(Status.OK, status(i, checked, 20_700).status)
        assertEquals(Status.DUE_SOON, status(i, checked, 20_800).status)
        assertEquals(Status.OVERDUE, status(i, checked, 21_000).status)
        assertEquals(Status.OVERDUE, status(i, checked, 20_000, today.plusMonths(1)).status)
    }

    @Test fun recheckNeverLongerThanNormalInterval() {
        val i = interval(km = 500, kind = ItemKind.CHECK)
        val checked = LastDone(20_000, today, ServiceOutcome.CHECKED_OK)
        assertEquals(Status.OVERDUE, status(i, checked, 20_500).status)
    }

    // --- BikeStatusCalculator ---

    private fun log(id: Long, item: String, km: Int, date: LocalDate, outcome: ServiceOutcome) =
        ServiceLog(id, 1, item, km, date, null, null, outcome)

    @Test fun lastDoneFallsBackToBaseline() {
        val b = bike(baselineKm = 12_345, baselineDate = LocalDate.of(2026, 1, 2))
        val l = BikeStatusCalculator.lastDone(b, ItemKind.REPLACE, emptyList())
        assertEquals(LastDone(12_345, LocalDate.of(2026, 1, 2), null), l)
    }

    @Test fun replaceItemsIgnoreStillOkLogs() {
        val logs = listOf(
            log(1, "x", 5_000, LocalDate.of(2026, 2, 1), ServiceOutcome.REPLACED),
            log(2, "x", 6_000, LocalDate.of(2026, 3, 1), ServiceOutcome.CHECKED_OK),
        )
        val l = BikeStatusCalculator.lastDone(bike(), ItemKind.REPLACE, logs)
        assertEquals(5_000, l.km)
    }

    @Test fun checkItemsUseLatestOfEitherOutcome() {
        val logs = listOf(
            log(1, "x", 5_000, LocalDate.of(2026, 2, 1), ServiceOutcome.REPLACED),
            log(2, "x", 6_000, LocalDate.of(2026, 3, 1), ServiceOutcome.CHECKED_OK),
        )
        val l = BikeStatusCalculator.lastDone(bike(), ItemKind.CHECK, logs)
        assertEquals(LastDone(6_000, LocalDate.of(2026, 3, 1), ServiceOutcome.CHECKED_OK), l)
    }

    @Test fun currentKmAddsOffsetToLatestReading() {
        val entry = OdometerEntry(1, 1, km = 300, date = today, source = ReadingSource.MANUAL)
        assertEquals(40_300, BikeStatusCalculator.currentKm(bike(offset = 40_000), entry))
        assertEquals(10_000, BikeStatusCalculator.currentKm(bike(baselineKm = 10_000), null))
    }

    @Test fun computeSortsMostUrgentFirstAndFindsWorst() {
        val b = bike(type = com.rhythmcoders.riyasakhi.data.model.VehicleType.MOTORCYCLE, baselineKm = 10_000)
        val entry = OdometerEntry(1, 1, km = 11_100, date = today, source = ReadingSource.MANUAL)
        // engine_oil: fully synthetic limit 5000 -> 22% ; chain: 1000 km -> 110% overdue
        val states = BikeStatusCalculator.compute(TestData.catalog, b, entry, emptyList(), emptyList(), today)
        assertEquals(listOf("chain", "engine_oil"), states.map { it.interval.itemKey })
        assertEquals(Status.OVERDUE, BikeStatusCalculator.worst(states))
    }

    @Test fun worstOfNothingIsNull() {
        assertNull(BikeStatusCalculator.worst(emptyList()))
    }
}
