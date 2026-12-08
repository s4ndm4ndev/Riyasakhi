package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.TestData
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.repo.BikeStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPlannerTest {
    private val today = LocalDate.of(2026, 6, 15)

    /** A bike with the real engine: 2,000 km oil limit, last done at baseline [lastOilKm], now at [currentKm]. */
    private fun status(
        id: Long = 1,
        currentKm: Int,
        lastOilKm: Int = 10_000,
        readingDate: LocalDate? = today,
    ): BikeStatus {
        val bike: Bike = TestData.bike(oilType = com.rhythmcoders.riyasakhi.data.model.OilType.UNKNOWN, baselineKm = lastOilKm, baselineDate = today.minusDays(30)).copy(id = id)
        val reading = readingDate?.let { OdometerEntry(1, id, currentKm - bike.odometerOffsetKm, it, ReadingSource.MANUAL) }
        val items = com.rhythmcoders.riyasakhi.domain.BikeStatusCalculator.compute(
            TestData.catalog, bike, reading, emptyList(), emptyList(), today,
        )
        return BikeStatus(bike, currentKm, items, reading)
    }

    private fun plan(
        bikes: List<BikeStatus>,
        state: ReminderState = ReminderState(),
        docs: List<VehicleDocument> = emptyList(),
        frequency: ReminderFrequency = ReminderFrequency.WEEKLY,
    ) = ReminderPlanner.plan(today, frequency, state, bikes, docs)

    // --- service alerts ---

    @Test fun okItemsProduceNoAlert() {
        val p = plan(listOf(status(currentKm = 10_100)))
        assertTrue(p.serviceAlerts.isEmpty())
        assertTrue(p.newState.notified.isEmpty())
    }

    @Test fun newlyDueSoonIsAnnouncedOnce() {
        val s = status(currentKm = 11_700) // 85% of 2,000 km
        val first = plan(listOf(s))
        assertEquals(listOf(Status.DUE_SOON), first.serviceAlerts.map { it.status })
        val second = plan(listOf(s), state = first.newState)
        assertTrue("same status must not be announced again", second.serviceAlerts.isEmpty())
    }

    @Test fun escalationToOverdueIsAnnouncedAgain() {
        val soon = plan(listOf(status(currentKm = 11_700)))
        val overdue = plan(listOf(status(currentKm = 12_100)), state = soon.newState)
        assertEquals(listOf(Status.OVERDUE), overdue.serviceAlerts.map { it.status })
    }

    @Test fun backToOkForgetsSoItCanBeAnnouncedAgain() {
        val soon = plan(listOf(status(currentKm = 11_700)))
        val fixed = plan(listOf(status(currentKm = 11_700, lastOilKm = 11_700)), state = soon.newState) // just serviced
        assertTrue(fixed.newState.notified.isEmpty())
        val again = plan(listOf(status(currentKm = 13_500, lastOilKm = 11_700)), state = fixed.newState)
        assertEquals(1, again.serviceAlerts.size)
    }

    @Test fun deEscalationDoesNotAnnounce() {
        val overdue = plan(listOf(status(currentKm = 12_100)))
        val soon = plan(listOf(status(currentKm = 11_700)), state = overdue.newState)
        assertTrue(soon.serviceAlerts.isEmpty())
    }

    // --- odometer prompts ---

    @Test fun promptWhenReadingIsOlderThanFrequency() {
        val old = status(currentKm = 10_100, readingDate = today.minusDays(7))
        assertEquals(1, plan(listOf(old)).odometerBikes.size)
        val recent = status(currentKm = 10_100, readingDate = today.minusDays(6))
        assertTrue(plan(listOf(recent)).odometerBikes.isEmpty())
    }

    @Test fun dailyFrequencyPromptsAfterOneDay() {
        val yesterday = status(currentKm = 10_100, readingDate = today.minusDays(1))
        assertEquals(1, plan(listOf(yesterday), frequency = ReminderFrequency.DAILY).odometerBikes.size)
        val todayReading = status(currentKm = 10_100, readingDate = today)
        assertTrue(plan(listOf(todayReading), frequency = ReminderFrequency.DAILY).odometerBikes.isEmpty())
    }

    @Test fun promptIsNotRepeatedWithinTheFrequency() {
        val old = status(currentKm = 10_100, readingDate = today.minusDays(20))
        val first = plan(listOf(old))
        assertEquals(today, first.newState.lastOdometerPrompt)
        assertTrue(plan(listOf(old), state = first.newState).odometerBikes.isEmpty())
        val nextWeek = ReminderPlanner.plan(today.plusDays(7), ReminderFrequency.WEEKLY, first.newState, listOf(old), emptyList())
        assertEquals(1, nextWeek.odometerBikes.size)
    }

    @Test fun bikeWithNoReadingIsPrompted() {
        assertEquals(1, plan(listOf(status(currentKm = 10_000, readingDate = null))).odometerBikes.size)
    }

    @Test fun noBikesMeansNothingToDo() {
        assertTrue(plan(emptyList()).isEmpty)
    }

    // --- documents ---

    private fun doc(id: Long, daysLeft: Int, bikeId: Long? = 1) =
        VehicleDocument(id, bikeId, DocType.INSURANCE, null, today.plusDays(daysLeft.toLong()))

    @Test fun thresholdsMapToTheSmallestReached() {
        assertNull(DocumentReminders.thresholdReached(31))
        assertEquals(30, DocumentReminders.thresholdReached(30))
        assertEquals(30, DocumentReminders.thresholdReached(8))
        assertEquals(7, DocumentReminders.thresholdReached(7))
        assertEquals(7, DocumentReminders.thresholdReached(2))
        assertEquals(1, DocumentReminders.thresholdReached(1))
        assertEquals(0, DocumentReminders.thresholdReached(0))
        assertEquals(0, DocumentReminders.thresholdReached(-5))
    }

    /** The same document (fixed expiry date) seen on a later day. */
    private fun planOn(day: LocalDate, state: ReminderState, vararg docs: VehicleDocument) =
        ReminderPlanner.plan(day, ReminderFrequency.WEEKLY, state, listOf(status(currentKm = 10_100)), docs.toList())

    @Test fun documentIsAnnouncedAtEachThresholdOnly() {
        val d = doc(1, 30) // expires 2026-07-15
        val d30 = planOn(today, ReminderState(), d)
        assertEquals(1, d30.docAlerts.size)

        // The next day, 29 days left: still the 30 day threshold, so quiet.
        val quiet = planOn(today.plusDays(1), d30.newState, d)
        assertTrue(quiet.docAlerts.isEmpty())

        // Seven days before expiry: announced.
        val d7 = planOn(d.expiryDate.minusDays(7), quiet.newState, d)
        assertEquals(7, d7.docAlerts.single().daysLeft)
        assertTrue(planOn(d.expiryDate.minusDays(6), d7.newState, d).docAlerts.isEmpty())

        // One day, then the day itself.
        val d1 = planOn(d.expiryDate.minusDays(1), d7.newState, d)
        assertEquals(1, d1.docAlerts.single().daysLeft)
        val d0 = planOn(d.expiryDate, d1.newState, d)
        assertEquals(0, d0.docAlerts.single().daysLeft)
        assertTrue(planOn(d.expiryDate.plusDays(1), d0.newState, d).docAlerts.isEmpty())
    }

    @Test fun documentAddedLateIsAnnouncedOnceNotThreeTimes() {
        val bikes = listOf(status(currentKm = 10_100))
        val p = ReminderPlanner.plan(today, ReminderFrequency.WEEKLY, ReminderState(), bikes, listOf(doc(1, 3)))
        assertEquals(1, p.docAlerts.size)
    }

    @Test fun expiredDocumentIsAnnouncedOnceAndRenewalStartsFresh() {
        val d = doc(1, -2)
        val expired = planOn(today, ReminderState(), d)
        assertEquals(1, expired.docAlerts.size)
        assertTrue(planOn(today.plusDays(1), expired.newState, d).docAlerts.isEmpty())
        // Renewed: a new expiry date is a new key, so the 30 day warning works again next year.
        val renewed = planOn(today, expired.newState, doc(1, 30))
        assertEquals(1, renewed.docAlerts.size)
    }

    @Test fun farAwayDocumentsAreIgnoredAndRiderLevelDocsStillCount() {
        val bikes = listOf(status(currentKm = 10_100))
        assertTrue(plan(bikes, docs = listOf(doc(1, 90))).docAlerts.isEmpty())
        val licence = plan(bikes, docs = listOf(doc(2, 5, bikeId = null))).docAlerts.single()
        assertNull(licence.bikeNickname)
    }

    @Test fun documentOfAnUnknownBikeIsSkipped() {
        assertTrue(plan(listOf(status(currentKm = 10_100)), docs = listOf(doc(3, 5, bikeId = 99))).docAlerts.isEmpty())
    }

    // --- timing ---

    private val colombo = ZoneId.of("Asia/Colombo")

    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0) =
        ZonedDateTime.of(2026, 6, day, hour, minute, second, 0, colombo)

    private fun next(now: ZonedDateTime, lastRun: LocalDate? = null) = ReminderTiming.nextTrigger(now, 20 * 60, lastRun)

    @Test fun nextTriggerIsTodayIfStillAhead() {
        assertEquals(at(15, 20, 0), next(at(15, 18, 0)))
        assertEquals(at(15, 20, 0), next(at(15, 19, 59, 30)))
    }

    @Test fun nextTriggerIsTomorrowOnceTheWindowHasPassed() {
        assertEquals(at(16, 20, 0), next(at(15, 20, 30)))
        assertEquals(at(16, 20, 0), next(at(15, 21, 0)))
    }

    @Test fun openingTheAppInsideTheWindowKeepsTodaysReminder() {
        assertEquals(at(15, 20, 0), next(at(15, 20, 10)))
        assertEquals(at(15, 20, 0), next(at(15, 20, 10), lastRun = LocalDate.of(2026, 6, 14)))
    }

    @Test fun afterTodaysCheckHasRunTheAlarmMovesToTomorrow() {
        assertEquals(at(16, 20, 0), next(at(15, 20, 10), lastRun = LocalDate.of(2026, 6, 15)))
    }

    @Test fun fallbackWorkerOnlyActsAfterTheReminderTime() {
        assertFalse(ReminderTiming.fallbackShouldRun(19 * 60, 20 * 60))
        assertTrue(ReminderTiming.fallbackShouldRun(20 * 60, 20 * 60))
        assertTrue(ReminderTiming.fallbackShouldRun(23 * 60, 20 * 60))
    }

    @Test fun defaultsMatchTheBrief() {
        assertEquals(ReminderFrequency.WEEKLY, ReminderDefaults.FREQUENCY)
        assertEquals(20 * 60, ReminderDefaults.MINUTES_OF_DAY)
        assertEquals(listOf(30, 7, 1, 0), ReminderDefaults.DOC_THRESHOLDS)
        assertEquals(30L * 60 * 1000, ReminderDefaults.ALARM_WINDOW_MS)
        assertEquals(listOf(7, 3, 1), ReminderFrequency.entries.map { it.days })
    }
}
