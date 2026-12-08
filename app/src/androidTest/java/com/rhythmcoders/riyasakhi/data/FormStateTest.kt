package com.rhythmcoders.riyasakhi.data

import android.app.Activity
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rhythmcoders.riyasakhi.data.billing.BillingGateway
import com.rhythmcoders.riyasakhi.data.billing.LaunchResult
import com.rhythmcoders.riyasakhi.data.billing.ProManager
import com.rhythmcoders.riyasakhi.data.billing.PurchaseEvent
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.DocumentRepository
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.OwnedQuery
import com.rhythmcoders.riyasakhi.ui.addbike.AddBikeStep
import com.rhythmcoders.riyasakhi.ui.addbike.AddBikeViewModel
import com.rhythmcoders.riyasakhi.ui.documents.DocumentEditorViewModel
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private class NoPlay : BillingGateway {
    override fun setListener(listener: (PurchaseEvent) -> Unit) = Unit
    override suspend fun queryOwned(): OwnedQuery = OwnedQuery.Unreachable
    override suspend fun loadPrice(): String? = null
    override suspend fun launchPurchase(activity: Activity) = LaunchResult.UNAVAILABLE
    override suspend fun acknowledge(token: String) = false
}

/** Forms must come back as the rider left them after Android kills the app (e.g. while the camera is open). */
@RunWith(AndroidJUnit4::class)
class FormStateTest {
    private lateinit var db: AppDatabase
    private lateinit var bikes: BikeRepository
    private lateinit var documents: DocumentRepository
    private lateinit var catalog: CatalogRepository
    private lateinit var pro: ProManager

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        catalog = CatalogRepository(context)
        bikes = BikeRepository(db, catalog)
        documents = DocumentRepository(db, DocumentPhotoStore(context))
        val file = File(context.cacheDir, "form-test-${System.nanoTime()}.preferences_pb")
        pro = ProManager(SettingsRepository(PreferenceDataStoreFactory.create { file }), NoPlay(), CoroutineScope(Dispatchers.Default))
    }

    @After fun tearDown() = db.close()

    private fun <T> onMain(block: () -> T): T {
        var result: T? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { result = block() }
        @Suppress("UNCHECKED_CAST")
        return result as T
    }

    /** What Android would hand to the recreated screen. */
    private fun SavedStateHandle.afterProcessDeath() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private suspend fun waitUntil(condition: () -> Boolean) {
        repeat(100) { if (condition()) return; delay(30) }
        throw AssertionError("timed out")
    }

    @Test fun documentFormSurvives() = runBlocking {
        val handle = SavedStateHandle()
        val first = onMain { DocumentEditorViewModel(null, bikes, documents, pro, handle) }
        waitUntil { first.state.value.loaded }
        onMain {
            first.setType(DocType.DRIVING_LICENCE)
            first.setLabel("B1234567")
            first.setExpiry(LocalDate.of(2030, 3, 4))
        }

        val restored = handle.afterProcessDeath()
        val second = onMain { DocumentEditorViewModel(null, bikes, documents, pro, restored) }
        waitUntil { second.state.value.loaded }
        val s = second.state.value
        assertEquals(DocType.DRIVING_LICENCE, s.type)
        assertEquals("B1234567", s.label)
        assertEquals(LocalDate.of(2030, 3, 4), s.expiry)
    }

    @Test fun addBikeFormSurvives() = runBlocking {
        val handle = SavedStateHandle()
        val first = onMain { AddBikeViewModel(bikes, catalog, pro, handle) }
        onMain {
            first.setNickname("Dio")
            first.nextFromNickname()
            first.chooseType(VehicleType.SCOOTER)
            first.chooseModel("honda_dio_110")
            first.setOdometer("12000")
            first.setOilType(OilType.MINERAL)
        }

        val second = onMain { AddBikeViewModel(bikes, catalog, pro, handle.afterProcessDeath()) }
        val s = second.state.value
        assertEquals(AddBikeStep.DETAILS, s.step)
        assertEquals("Dio", s.nickname)
        assertEquals(VehicleType.SCOOTER, s.type)
        assertEquals("honda_dio_110", s.modelKey)
        assertEquals("12000", s.odometer)
        assertEquals(OilType.MINERAL, s.oilType)
    }
}
