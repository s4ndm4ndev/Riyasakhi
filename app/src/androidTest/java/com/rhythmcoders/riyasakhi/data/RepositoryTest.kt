package com.rhythmcoders.riyasakhi.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.NewBike
import com.rhythmcoders.riyasakhi.data.repo.OdometerRepository
import com.rhythmcoders.riyasakhi.data.repo.ServiceRepository
import com.rhythmcoders.riyasakhi.domain.OverrideChange
import com.rhythmcoders.riyasakhi.domain.SOURCE_USER_SETTING
import com.rhythmcoders.riyasakhi.domain.OdometerCheck
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var bikes: BikeRepository
    private lateinit var odometer: OdometerRepository
    private lateinit var service: ServiceRepository
    private val today = LocalDate.of(2026, 6, 1)

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        bikes = BikeRepository(db, CatalogRepository(context))
        odometer = OdometerRepository(db)
        service = ServiceRepository(db)
    }

    @After fun tearDown() = db.close()

    private suspend fun newBike(lastOilKm: Int? = null) = bikes.create(
        NewBike("Dio", VehicleType.SCOOTER, null, OilType.UNKNOWN, currentKm = 12_000, lastOilKm = lastOilKm, lastOilDate = null),
        today,
    )

    @Test fun createWritesBaselineReadingAndOptionalOilLog() = runBlocking {
        val id = newBike(lastOilKm = 11_000)
        val latest = odometer.latest(id)!!
        assertEquals(12_000, latest.km)
        assertEquals(ReadingSource.BASELINE, latest.source)
        val log = db.serviceLogDao().getForBike(id).single()
        assertEquals("engine_oil", log.itemKey)
        assertEquals(11_000, log.km)
        assertEquals(ServiceOutcome.REPLACED, log.outcome)
        assertEquals(today, log.date)
    }

    @Test fun createWithoutOilKmWritesNoLog() = runBlocking {
        val id = newBike()
        assertTrue(db.serviceLogDao().getForBike(id).isEmpty())
    }

    @Test fun statusesUseRealCatalogAndLastOilChange() = runBlocking {
        newBike(lastOilKm = 11_000) // driven 1,000 of the generic 2,000 km oil limit
        val status = bikes.observeStatuses(today).first().single()
        assertEquals(12_000, status.currentKm)
        val oil = status.items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(1_000, oil.status.kmRemaining)
    }

    @Test fun lowerReadingThenResetKeepsTotalContinuous() = runBlocking {
        val id = newBike()
        val check = odometer.check(id, 15, today, editingLatest = false)
        assertEquals(OdometerCheck.LowerThanPrevious(12_000), check)
        odometer.addAfterReset(id, 15, ReadingSource.MANUAL, today.plusDays(1))
        val bike = bikes.get(id)!!
        assertEquals(11_985, bike.odometerOffsetKm)
        val status = bikes.observeStatuses(today).first().single()
        assertEquals(12_000, status.currentKm) // 15 + 11,985
        // Next normal reading is compared with the new raw scale.
        assertEquals(OdometerCheck.Ok, odometer.check(id, 215, today.plusDays(5), editingLatest = false))
    }

    @Test fun editLatestChangesOnlyTheLatestReading() = runBlocking {
        val id = newBike()
        odometer.add(id, 12_050, ReadingSource.MANUAL, today.plusDays(1))
        assertEquals(OdometerCheck.Ok, odometer.check(id, 12_040, today.plusDays(1), editingLatest = true))
        odometer.editLatest(id, 12_040)
        assertEquals(12_040, odometer.latest(id)!!.km)
        assertEquals(2, db.odometerDao().observeAll(id).first().size)
        // Cannot "fix" it below the reading before it.
        assertEquals(OdometerCheck.LowerThanPrevious(12_000), odometer.check(id, 11_000, today.plusDays(1), editingLatest = true))
    }

    @Test fun doneResetsTheReminderAndDeleteUndoesIt() = runBlocking {
        val id = newBike(lastOilKm = 10_000) // 2,000 driven of the 2,000 generic limit: overdue
        val before = bikes.observeStatuses(today).first().single().items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(com.rhythmcoders.riyasakhi.domain.Status.OVERDUE, before.status.status)

        service.log(id, "engine_oil", ServiceOutcome.REPLACED, km = 12_000, costLkr = 1_500, note = " fresh oil ", date = today)
        val after = bikes.observeStatuses(today).first().single().items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(com.rhythmcoders.riyasakhi.domain.Status.OK, after.status.status)
        val log = service.observeHistory(id).first().first()
        assertEquals("fresh oil", log.note)
        assertEquals(1_500, log.costLkr)

        service.delete(log)
        val undone = bikes.observeStatuses(today).first().single().items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(com.rhythmcoders.riyasakhi.domain.Status.OVERDUE, undone.status.status)
    }

    @Test fun overrideChangesIntervalAndClears() = runBlocking {
        val id = newBike(lastOilKm = 11_000)
        service.applyOverride(id, "engine_oil", OverrideChange.Set(500, null))
        val item = bikes.observeBikeStatus(id, today).first().items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(500, item.interval.km)
        assertEquals(SOURCE_USER_SETTING, item.interval.kmSource)
        assertEquals(com.rhythmcoders.riyasakhi.domain.Status.OVERDUE, item.status.status) // 1,000 driven of 500

        service.applyOverride(id, "engine_oil", OverrideChange.Clear)
        val back = bikes.observeBikeStatus(id, today).first().items.first { it.interval.itemKey == "engine_oil" }
        assertEquals(2_000, back.interval.km)
    }

    @Test fun stillOkOnCheckItemWritesCheckedOkLog() = runBlocking {
        val id = newBike()
        service.log(id, "brakes", ServiceOutcome.CHECKED_OK, km = 12_000, costLkr = null, note = null, date = today)
        assertEquals(ServiceOutcome.CHECKED_OK, service.observeHistory(id).first().single().outcome)
    }
}
