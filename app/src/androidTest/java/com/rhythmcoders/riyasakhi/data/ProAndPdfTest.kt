package com.rhythmcoders.riyasakhi.data

import android.app.Activity
import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.billing.BillingGateway
import com.rhythmcoders.riyasakhi.data.billing.LaunchResult
import com.rhythmcoders.riyasakhi.data.billing.ProManager
import com.rhythmcoders.riyasakhi.data.billing.ProMessage
import com.rhythmcoders.riyasakhi.data.billing.PurchaseEvent
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.pdf.HistoryPdfRepository
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.OwnedPurchase
import com.rhythmcoders.riyasakhi.domain.OwnedQuery
import com.rhythmcoders.riyasakhi.domain.PRO_PRODUCT_ID
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** A pretend Google Play, so purchase handling can be tested without a real purchase. */
private class FakeGateway : BillingGateway {
    var query: OwnedQuery = OwnedQuery.Unreachable
    var price: String? = "Rs 690.00"
    var launch = LaunchResult.STARTED
    val acknowledged = mutableListOf<String>()
    private var listener: (PurchaseEvent) -> Unit = {}

    override fun setListener(listener: (PurchaseEvent) -> Unit) { this.listener = listener }
    override suspend fun queryOwned() = query
    override suspend fun loadPrice() = price
    override suspend fun launchPurchase(activity: Activity) = launch
    override suspend fun acknowledge(token: String): Boolean { acknowledged += token; return true }
    fun emit(event: PurchaseEvent) = listener(event)
}

@RunWith(AndroidJUnit4::class)
class ProAndPdfTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsRepository
    private lateinit var gateway: FakeGateway
    private lateinit var pro: ProManager
    private lateinit var scope: CoroutineScope
    private val day = LocalDate.of(2026, 6, 1)

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val file = File(context.cacheDir, "pro-test-${System.nanoTime()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create { file })
        gateway = FakeGateway()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        pro = ProManager(settings, gateway, scope)
    }

    @After fun tearDown() = db.close()

    private fun purchase(completed: Boolean = true, acknowledged: Boolean = false) =
        OwnedPurchase(listOf(PRO_PRODUCT_ID), completed, acknowledged, "token-1")

    // --- Pro ---

    @Test fun startUpCheckUnlocksAndAcknowledgesAPurchase() = runBlocking {
        gateway.query = OwnedQuery.Reachable(listOf(purchase(acknowledged = false)))
        assertTrue(pro.refresh().isPro)
        assertTrue(settings.proUnlocked.first())
        assertEquals(listOf("token-1"), gateway.acknowledged)
    }

    @Test fun proStillWorksOfflineAfterBeingUnlocked() = runBlocking {
        gateway.query = OwnedQuery.Reachable(listOf(purchase(acknowledged = true)))
        pro.refresh()
        gateway.query = OwnedQuery.Unreachable // phone goes offline
        val outcome = pro.refresh()
        assertTrue(outcome.isPro)
        assertFalse(outcome.verified)
        assertTrue(settings.proUnlocked.first())
    }

    @Test fun aRefundSwitchesProOffWhenPlayIsReachable() = runBlocking {
        gateway.query = OwnedQuery.Reachable(listOf(purchase(acknowledged = true)))
        pro.refresh()
        gateway.query = OwnedQuery.Reachable(emptyList())
        assertFalse(pro.refresh().isPro)
        assertFalse(settings.proUnlocked.first())
    }

    @Test fun restoreReportsEachOutcome() = runBlocking {
        pro.restore() // Play unreachable
        assertEquals(ProMessage.UNAVAILABLE, pro.message.value)

        gateway.query = OwnedQuery.Reachable(emptyList())
        pro.restore()
        assertEquals(ProMessage.NOTHING_TO_RESTORE, pro.message.value)

        gateway.query = OwnedQuery.Reachable(listOf(purchase(completed = false)))
        pro.restore()
        assertEquals(ProMessage.PENDING, pro.message.value)

        gateway.query = OwnedQuery.Reachable(listOf(purchase(acknowledged = true)))
        pro.restore()
        assertEquals(ProMessage.RESTORED, pro.message.value)
        assertTrue(settings.proUnlocked.first())
    }

    @Test fun purchaseEventsUnlockOrExplain() = runBlocking {
        gateway.emit(PurchaseEvent.Purchased(listOf(purchase(acknowledged = false))))
        waitFor { settings.proUnlocked.first() }
        assertEquals(ProMessage.PURCHASED, waitForMessage())
        assertEquals(listOf("token-1"), gateway.acknowledged)

        pro.dismissMessage()
        gateway.emit(PurchaseEvent.Cancelled)
        delay(200)
        assertEquals(null, pro.message.value) // cancelling says nothing

        gateway.emit(PurchaseEvent.Failed)
        assertEquals(ProMessage.FAILED, waitForMessage())
    }

    @Test fun pendingEventDoesNotUnlock() = runBlocking {
        gateway.emit(PurchaseEvent.Pending)
        assertEquals(ProMessage.PENDING, waitForMessage())
        assertFalse(settings.proUnlocked.first())
    }

    @Test fun priceComesFromPlayNotFromTheApp() = runBlocking {
        gateway.price = "LKR 1,234.00"
        pro.loadPrice()
        assertEquals("LKR 1,234.00", pro.price.value)
        gateway.price = null
        pro.loadPrice()
        assertEquals(null, pro.price.value)
    }

    private suspend fun waitFor(check: suspend () -> Boolean) {
        repeat(50) { if (check()) return; delay(50) }
        assertTrue("condition not met in time", check())
    }

    private suspend fun waitForMessage(): ProMessage? {
        repeat(50) { pro.message.value?.let { return it }; delay(50) }
        return pro.message.value
    }

    // --- PDF ---

    private suspend fun seedBike(services: Int): Long {
        val id = db.bikeDao().insert(
            Bike(nickname = "Dio", modelKey = "honda_dio_110", type = VehicleType.SCOOTER, oilType = OilType.UNKNOWN, oilProductId = null,
                baselineKm = 12_000, baselineDate = day, createdAt = Instant.EPOCH),
        )
        repeat(services) { i ->
            db.serviceLogDao().insert(
                ServiceLog(bikeId = id, itemKey = if (i % 2 == 0) "engine_oil" else "brakes", km = 12_000 + i * 500, date = day.plusDays(i * 20L),
                    costLkr = 1_500 + i, note = if (i % 3 == 0) "Mobil Super Moto 20W-40, changed at the Colombo road garage together with the filter" else null,
                    outcome = if (i % 2 == 0) ServiceOutcome.REPLACED else ServiceOutcome.CHECKED_OK),
            )
        }
        return id
    }

    private fun pdfPages(bytes: ByteArray): Int {
        val file = File(context.cacheDir, "check-${System.nanoTime()}.pdf").apply { writeBytes(bytes) }
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                // Rendering every page proves the file is a valid PDF, not just bytes that start with %PDF.
                repeat(r.pageCount) { i -> r.openPage(i).use { it.width } }
                return r.pageCount
            }
        }
    }

    @Test fun pdfIsAValidOnePageDocumentForASmallHistory() = runBlocking {
        val id = seedBike(services = 3)
        val out = ByteArrayOutputStream()
        assertTrue(HistoryPdfRepository(context, db, CatalogRepository(context)).write(id, out, day.plusDays(100)))
        val bytes = out.toByteArray()
        assertTrue(String(bytes.copyOf(5)).startsWith("%PDF"))
        assertEquals(1, pdfPages(bytes))
    }

    @Test fun pdfFlowsOntoSeveralPagesForALongHistory() = runBlocking {
        val id = seedBike(services = 120)
        val out = ByteArrayOutputStream()
        HistoryPdfRepository(context, db, CatalogRepository(context)).write(id, out, day.plusDays(1000))
        val pages = pdfPages(out.toByteArray())
        assertTrue("expected several pages, got $pages", pages in 3..12)
    }

    @Test fun pdfForAnEmptyHistoryStillWorks() = runBlocking {
        val id = seedBike(services = 0)
        val out = ByteArrayOutputStream()
        HistoryPdfRepository(context, db, CatalogRepository(context)).write(id, out, day)
        assertEquals(1, pdfPages(out.toByteArray()))
    }

    @Test fun pdfForAMissingBikeReturnsFalse() = runBlocking {
        assertFalse(HistoryPdfRepository(context, db, CatalogRepository(context)).write(999, ByteArrayOutputStream(), day))
    }
}
