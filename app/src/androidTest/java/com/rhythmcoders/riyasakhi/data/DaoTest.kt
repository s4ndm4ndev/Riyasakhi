package com.rhythmcoders.riyasakhi.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DaoTest {
    private lateinit var db: AppDatabase
    private val d = LocalDate.of(2026, 5, 1)

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    @After fun tearDown() = db.close()

    private suspend fun newBike(name: String = "b"): Long = db.bikeDao().insert(
        Bike(
            nickname = name, modelKey = null, type = VehicleType.SCOOTER, oilType = OilType.UNKNOWN,
            oilProductId = null, baselineKm = 1000, baselineDate = d, createdAt = Instant.EPOCH,
        ),
    )

    @Test fun bikeRoundTripAndArchive() = runBlocking {
        val id = newBike()
        val bike = db.bikeDao().get(id)!!
        assertEquals(d, bike.baselineDate)
        assertEquals(1, db.bikeDao().countActive())
        db.bikeDao().update(bike.copy(archived = true))
        assertEquals(0, db.bikeDao().countActive())
        assertEquals(emptyList<Bike>(), db.bikeDao().observeActive().first())
    }

    @Test fun latestOdometerIsNewestDateNotHighestKm() = runBlocking {
        val id = newBike()
        val dao = db.odometerDao()
        dao.insert(OdometerEntry(bikeId = id, km = 41_000, date = d, source = ReadingSource.MANUAL))
        // Odometer was replaced: later date, lower raw reading.
        dao.insert(OdometerEntry(bikeId = id, km = 15, date = d.plusDays(10), source = ReadingSource.MANUAL))
        assertEquals(15, dao.getLatest(id)!!.km)
        assertEquals(2, dao.observeAll(id).first().size)
    }

    @Test fun sameDayReadingsUseNewestInsert() = runBlocking {
        val id = newBike()
        val dao = db.odometerDao()
        dao.insert(OdometerEntry(bikeId = id, km = 1_100, date = d, source = ReadingSource.MANUAL))
        dao.insert(OdometerEntry(bikeId = id, km = 1_150, date = d, source = ReadingSource.REFUEL))
        assertEquals(1_150, dao.getLatest(id)!!.km)
    }

    @Test fun serviceLogOrderedNewestFirst() = runBlocking {
        val id = newBike()
        val dao = db.serviceLogDao()
        dao.insert(ServiceLog(bikeId = id, itemKey = "engine_oil", km = 1, date = d, costLkr = 1500, note = null, outcome = ServiceOutcome.REPLACED))
        dao.insert(ServiceLog(bikeId = id, itemKey = "brakes", km = 2, date = d.plusDays(1), costLkr = null, note = "ok", outcome = ServiceOutcome.CHECKED_OK))
        val logs = dao.getForBike(id)
        assertEquals(listOf("brakes", "engine_oil"), logs.map { it.itemKey })
        assertEquals(ServiceOutcome.CHECKED_OK, logs.first().outcome)
        assertEquals(1500, logs.last().costLkr)
    }

    @Test fun overrideUpsertReplacesAndDeletes() = runBlocking {
        val id = newBike()
        val dao = db.userRuleOverrideDao()
        dao.upsert(UserRuleOverride(id, "engine_oil", 1500, null))
        dao.upsert(UserRuleOverride(id, "engine_oil", 1800, 3))
        val list = dao.observeForBike(id).first()
        assertEquals(1, list.size)
        assertEquals(1800, list.first().intervalKm)
        dao.delete(id, "engine_oil")
        assertEquals(0, dao.observeForBike(id).first().size)
    }

    @Test fun documentsSplitByBikeAndRiderLevel() = runBlocking {
        val id = newBike()
        val dao = db.vehicleDocumentDao()
        dao.insert(VehicleDocument(bikeId = id, type = DocType.INSURANCE, label = null, expiryDate = d, photoPaths = listOf("a.jpg", "b.jpg")))
        dao.insert(VehicleDocument(bikeId = null, type = DocType.DRIVING_LICENCE, label = null, expiryDate = d))
        assertEquals(listOf("a.jpg", "b.jpg"), dao.observeForBike(id).first().single().photoPaths)
        assertEquals(DocType.DRIVING_LICENCE, dao.observeRiderLevel().first().single().type)
    }

    @Test fun deletingBikeCascades() = runBlocking {
        val id = newBike()
        db.odometerDao().insert(OdometerEntry(bikeId = id, km = 1, date = d, source = ReadingSource.BASELINE))
        db.serviceLogDao().insert(ServiceLog(bikeId = id, itemKey = "x", km = 1, date = d, costLkr = null, note = null, outcome = ServiceOutcome.REPLACED))
        db.openHelper.writableDatabase.execSQL("DELETE FROM bike WHERE id = $id")
        assertNull(db.odometerDao().getLatest(id))
        assertEquals(0, db.serviceLogDao().getForBike(id).size)
    }
}
