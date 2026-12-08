package com.rhythmcoders.riyasakhi.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.NewBike
import com.rhythmcoders.riyasakhi.data.repo.OdometerRepository
import com.rhythmcoders.riyasakhi.data.repo.ServiceRepository
import com.rhythmcoders.riyasakhi.domain.OdometerCheck
import com.rhythmcoders.riyasakhi.domain.Status
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Fixing mistakes: wrong odometer numbers, wrong bike details, deleting a bike. */
@RunWith(AndroidJUnit4::class)
class CorrectionsTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var bikes: BikeRepository
    private lateinit var odometer: OdometerRepository
    private lateinit var service: ServiceRepository
    private lateinit var photos: DocumentPhotoStore
    private val day = LocalDate.of(2026, 6, 1)

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        bikes = BikeRepository(db, CatalogRepository(context))
        odometer = OdometerRepository(db)
        service = ServiceRepository(db)
        photos = DocumentPhotoStore(context)
    }

    @After fun tearDown() = db.close()

    private suspend fun newBike(km: Int, lastOilKm: Int? = null, type: VehicleType = VehicleType.SCOOTER, model: String? = null) =
        bikes.create(NewBike("Dio", type, model, OilType.UNKNOWN, km, lastOilKm, null), day)

    private suspend fun oil(id: Long) =
        bikes.observeBikeStatus(id, day.plusDays(30)).first().items.first { it.interval.itemKey == "engine_oil" }

    @Test fun fixingASetupTypoMovesTheStartingKmSoRemindersStillWork() = runBlocking {
        val id = newBike(km = 120_000) // meant 12,000
        assertEquals(OdometerCheck.Ok, odometer.check(id, 12_000, day, editingLatest = true))
        odometer.editLatest(id, 12_000)
        assertEquals(12_000, bikes.get(id)!!.baselineKm)

        odometer.add(id, 14_100, ReadingSource.MANUAL, day.plusDays(20)) // 2,100 km later: past the 2,000 oil limit
        assertEquals(Status.OVERDUE, oil(id).status.status)
    }

    @Test fun fixingAReadingAlsoMovesServicesLoggedAtTheWrongNumber() = runBlocking {
        val id = newBike(km = 12_000)
        odometer.add(id, 12_900, ReadingSource.MANUAL, day.plusDays(1)) // meant 12,090
        service.log(id, "engine_oil", ServiceOutcome.REPLACED, 12_900, null, null, day.plusDays(1))
        odometer.editLatest(id, 12_090)
        assertEquals(12_090, db.serviceLogDao().getForBike(id).single().km)
        assertEquals(12_000, bikes.get(id)!!.baselineKm) // the start was right, so it stays
    }

    @Test fun theReadingMadeAtAnOdometerReplacementCanBeCorrected() = runBlocking {
        val id = newBike(km = 12_000)
        odometer.addAfterReset(id, 15, ReadingSource.MANUAL, day.plusDays(5)) // dash really says 25
        assertEquals(OdometerCheck.Ok, odometer.check(id, 25, day.plusDays(5), editingLatest = true))
        odometer.editLatest(id, 25)
        val bike = bikes.get(id)!!
        assertEquals(11_975, bike.odometerOffsetKm)
        assertEquals(12_000, bikes.observeBikeStatus(id, day.plusDays(6)).first().currentKm) // total unchanged
        // The next reading continues from the corrected one.
        assertEquals(OdometerCheck.LowerThanPrevious(25), odometer.check(id, 20, day.plusDays(7), editingLatest = false))
    }

    @Test fun startingKmCanBeCorrectedAfterLaterReadings() = runBlocking {
        val id = newBike(km = 1_200, lastOilKm = 1_200) // meant 12,000
        odometer.add(id, 12_050, ReadingSource.MANUAL, day.plusDays(1))
        assertEquals(Status.OVERDUE, oil(id).status.status) // wrongly, because of the typo

        assertTrue(odometer.correctBaseline(id, 12_000))
        assertEquals(12_000, bikes.get(id)!!.baselineKm)
        assertEquals(12_000, db.odometerDao().getBaseline(id)!!.km)
        assertEquals(12_000, db.serviceLogDao().getForBike(id).single().km)
        assertEquals(Status.OK, oil(id).status.status)
    }

    @Test fun startingKmCannotExceedTheOdometerNow() = runBlocking {
        val id = newBike(km = 12_000)
        odometer.add(id, 12_500, ReadingSource.MANUAL, day.plusDays(1))
        assertFalse(odometer.correctBaseline(id, 13_000))
        assertFalse(odometer.correctBaseline(id, -1))
        assertEquals(12_000, bikes.get(id)!!.baselineKm)
    }

    @Test fun bikeDetailsCanBeChangedAndAWrongTypeModelIsDropped() = runBlocking {
        val id = newBike(km = 12_000, model = "honda_dio_110")
        bikes.update(id, "  Red one ", VehicleType.SCOOTER, "honda_dio_110", OilType.FULLY_SYNTHETIC, RidingConditions.NORMAL_MANUFACTURER)
        var bike = bikes.get(id)!!
        assertEquals("Red one", bike.nickname)
        assertEquals("honda_dio_110", bike.modelKey)
        assertEquals(RidingConditions.NORMAL_MANUFACTURER, bike.conditions)
        assertEquals(5_000, oil(id).interval.km) // fully synthetic generic limit now applies

        bikes.update(id, "Red one", VehicleType.MOTORCYCLE, "honda_dio_110", OilType.MINERAL, bike.conditions)
        bike = bikes.get(id)!!
        assertEquals(VehicleType.MOTORCYCLE, bike.type)
        assertNull(bike.modelKey)
    }

    @Test fun deletingABikeRemovesItsDataAndPhotosButKeepsTheDrivingLicence() = runBlocking {
        val id = newBike(km = 12_000, lastOilKm = 11_000)
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).mkdirs()
        photos.file("bike-doc.jpg").writeBytes(byteArrayOf(1))
        photos.file("licence.jpg").writeBytes(byteArrayOf(2))
        db.vehicleDocumentDao().insert(VehicleDocument(bikeId = id, type = DocType.INSURANCE, label = null, expiryDate = day, photoPaths = listOf("bike-doc.jpg")))
        db.vehicleDocumentDao().insert(VehicleDocument(bikeId = null, type = DocType.DRIVING_LICENCE, label = null, expiryDate = day, photoPaths = listOf("licence.jpg")))

        bikes.delete(id, photos)

        assertNull(bikes.get(id))
        assertEquals(0, bikes.countActive()) // a free rider can add a bike again
        assertTrue(db.odometerDao().getAllEntries().isEmpty())
        assertTrue(db.serviceLogDao().getAll().isEmpty())
        assertEquals(listOf(DocType.DRIVING_LICENCE), db.vehicleDocumentDao().getAll().map { it.type })
        assertFalse(photos.file("bike-doc.jpg").exists())
        assertTrue(photos.file("licence.jpg").exists())
        photos.file("licence.jpg").delete()
        Unit
    }
}
