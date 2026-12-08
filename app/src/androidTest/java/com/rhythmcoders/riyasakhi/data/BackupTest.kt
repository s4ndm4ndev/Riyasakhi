package com.rhythmcoders.riyasakhi.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.backup.BackupFile
import com.rhythmcoders.riyasakhi.data.backup.BackupRepository
import com.rhythmcoders.riyasakhi.data.backup.ImportResult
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
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.ReminderFrequency
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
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

@RunWith(AndroidJUnit4::class)
class BackupTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var store: DocumentPhotoStore
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupRepository
    private val day = LocalDate.of(2026, 6, 1)

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).deleteRecursively()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        store = DocumentPhotoStore(context)
        val prefs = File(context.cacheDir, "backup-test-${System.nanoTime()}.preferences_pb")
        settings = SettingsRepository(PreferenceDataStoreFactory.create { prefs })
        backup = BackupRepository(context, db, settings, store, scheduler = null)
    }

    @After fun tearDown() {
        db.close()
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).deleteRecursively()
        File(context.filesDir, BackupRepository.IMPORT_DIR).deleteRecursively()
    }

    /** Bike with offset, odometer, a log with cost and note, an override, a bike document with a photo and a rider-level one. */
    private suspend fun seed(photoBytes: ByteArray = byteArrayOf(1, 2, 3, 4)): Long {
        val bikeId = db.bikeDao().insert(
            Bike(nickname = "Dio", modelKey = "honda_dio_110", type = VehicleType.SCOOTER, oilType = OilType.SEMI_SYNTHETIC, oilProductId = null,
                baselineKm = 12_000, baselineDate = day, odometerOffsetKm = 40_000, createdAt = Instant.parse("2026-06-01T04:30:00Z")),
        )
        db.odometerDao().insert(OdometerEntry(bikeId = bikeId, km = 12_000, date = day, source = ReadingSource.BASELINE))
        db.serviceLogDao().insert(ServiceLog(bikeId = bikeId, itemKey = "engine_oil", km = 11_500, date = day, costLkr = 1500, note = "Mobil", outcome = ServiceOutcome.REPLACED))
        db.userRuleOverrideDao().upsert(UserRuleOverride(bikeId, "engine_oil", 1500, null))
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).mkdirs()
        store.file("photo1.jpg").writeBytes(photoBytes)
        db.vehicleDocumentDao().insert(VehicleDocument(bikeId = bikeId, type = DocType.INSURANCE, label = "Policy 42", expiryDate = LocalDate.of(2027, 1, 31), photoPaths = listOf("photo1.jpg")))
        db.vehicleDocumentDao().insert(VehicleDocument(bikeId = null, type = DocType.DRIVING_LICENCE, label = null, expiryDate = LocalDate.of(2030, 5, 5)))
        settings.setReminderFrequency(ReminderFrequency.DAILY)
        settings.setReminderMinutes(7 * 60 + 15)
        return bikeId
    }

    private suspend fun export(): ByteArray = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()

    private suspend fun wipe() {
        db.bikeDao().deleteAll()
        db.vehicleDocumentDao().getAll().forEach { db.vehicleDocumentDao().delete(it) }
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).deleteRecursively()
        settings.setReminderFrequency(ReminderFrequency.WEEKLY)
        settings.setReminderMinutes(20 * 60)
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> entries.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    @Test fun exportThenRestoreRebuildsEverythingExactly() = runBlocking {
        val bikeId = seed(photoBytes = ByteArray(5000) { it.toByte() })
        val before = Snapshot.of(db)
        val file = export()
        wipe()
        assertTrue(db.bikeDao().getAll().isEmpty())

        val result = backup.import(ByteArrayInputStream(file))
        assertTrue(result is ImportResult.Success)
        val summary = (result as ImportResult.Success).summary
        assertEquals(1, summary.bikes)
        assertEquals(2, summary.documents)
        assertEquals(1, summary.photos)

        assertEquals(before, Snapshot.of(db)) // ids, dates, offsets, costs, notes, overrides, photo names
        assertEquals(40_000, db.bikeDao().get(bikeId)!!.odometerOffsetKm)
        assertTrue(ByteArray(5000) { it.toByte() }.contentEquals(store.file("photo1.jpg").readBytes()))
        assertEquals(ReminderFrequency.DAILY, settings.reminderFrequency.first())
        assertEquals(7 * 60 + 15, settings.reminderMinutes.first())
        assertFalse(File(context.filesDir, BackupRepository.IMPORT_DIR).exists())
    }

    @Test fun restoreReplacesWhatIsOnThePhone() = runBlocking {
        seed()
        val file = export()
        // Different data now on the phone, including a photo that is not in the backup.
        db.bikeDao().insert(Bike(nickname = "Extra", modelKey = null, type = VehicleType.MOTORCYCLE, oilType = OilType.UNKNOWN, oilProductId = null, baselineKm = 1, baselineDate = day, createdAt = Instant.EPOCH))
        store.file("stray.jpg").writeBytes(byteArrayOf(9))

        assertTrue(backup.import(ByteArrayInputStream(file)) is ImportResult.Success)
        assertEquals(listOf("Dio"), db.bikeDao().getAll().map { it.nickname })
        assertFalse(store.file("stray.jpg").exists())
        assertEquals(2, db.vehicleDocumentDao().getAll().size)
    }

    @Test fun backupFileIsAZipWithJsonFirstAndPhotosAfter() = runBlocking {
        seed()
        val names = java.util.zip.ZipInputStream(ByteArrayInputStream(export())).use { z ->
            generateSequence { z.nextEntry }.map { it.name }.toList()
        }
        assertEquals(listOf("backup.json", "photos/photo1.jpg"), names)
    }

    @Test fun garbageIsRejectedAndNothingChanges() = runBlocking {
        seed()
        val before = Snapshot.of(db)
        assertEquals(ImportResult.NotABackup, backup.import(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5))))
        assertEquals(ImportResult.NotABackup, backup.import(ByteArrayInputStream(zip("hello.txt" to "hi".toByteArray()))))
        assertEquals(ImportResult.NotABackup, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to "{not json".toByteArray()))))
        assertEquals(ImportResult.NotABackup, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to "{\"format\":\"other\"}".toByteArray()))))
        assertEquals(before, Snapshot.of(db))
        assertTrue(store.file("photo1.jpg").exists())
    }

    @Test fun backupFromANewerAppVersionIsRefused() = runBlocking {
        seed()
        val before = Snapshot.of(db)
        val newer = String(export().let { unzipJson(it) }).replace("\"schemaVersion\":1", "\"schemaVersion\":99")
        assertEquals(ImportResult.TooNew, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to newer.toByteArray()))))
        assertEquals(before, Snapshot.of(db))
    }

    @Test fun inconsistentBackupIsRefusedBeforeAnythingIsReplaced() = runBlocking {
        seed()
        val before = Snapshot.of(db)
        val broken = String(unzipJson(export())).replace("\"bikeId\":1,\"km\":12000", "\"bikeId\":77,\"km\":12000")
        assertEquals(ImportResult.Corrupt, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to broken.toByteArray()))))
        val badDate = String(unzipJson(export())).replace("2027-01-31", "not-a-date")
        assertEquals(ImportResult.Corrupt, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to badDate.toByteArray()))))
        assertEquals(before, Snapshot.of(db))
    }

    @Test fun photoNamesPointingOutsideTheFolderNeverTouchTheDisk() = runBlocking {
        seed()
        val json = unzipJson(export())
        val canary = File(context.filesDir, "canary.jpg").apply { writeText("keep me") }
        val evil = zip(
            BackupFile.JSON_ENTRY to json,
            "photos/../../canary.jpg" to byteArrayOf(6, 6, 6),
            "photos/sub/evil.jpg" to byteArrayOf(6),
            "photos/notjpg.sh" to byteArrayOf(6),
            "elsewhere/x.jpg" to byteArrayOf(6),
        )
        val before = Snapshot.of(db)
        val result = backup.import(ByteArrayInputStream(evil))
        // Android 14+ rejects ".." entry names outright (Corrupt, nothing changed); older versions skip the bad
        // entries (Success without photos). Either way nothing is written outside the photo folder.
        assertEquals("keep me", canary.readText())
        when (result) {
            is ImportResult.Success -> {
                assertEquals(0, result.summary.photos)
                assertTrue(db.vehicleDocumentDao().getAll().first { it.bikeId != null }.photoPaths.isEmpty())
            }
            ImportResult.Corrupt -> assertEquals(before, Snapshot.of(db))
            else -> throw AssertionError("unexpected result $result")
        }
        canary.delete()
        Unit
    }

    @Test fun anOversizedEntryIsRefused() = runBlocking {
        seed()
        val json = unzipJson(export())
        val huge = ByteArray(BackupRepository.MAX_PHOTO_BYTES.toInt() + 1024)
        val before = Snapshot.of(db)
        assertEquals(ImportResult.Corrupt, backup.import(ByteArrayInputStream(zip(BackupFile.JSON_ENTRY to json, "photos/photo1.jpg" to huge))))
        assertEquals(before, Snapshot.of(db))
        assertTrue(store.file("photo1.jpg").exists())
    }

    @Test fun emptyDatabaseExportsAndRestoresCleanly() = runBlocking {
        val file = export()
        seed()
        assertTrue(backup.import(ByteArrayInputStream(file)) is ImportResult.Success)
        assertTrue(db.bikeDao().getAll().isEmpty())
        assertTrue(db.vehicleDocumentDao().getAll().isEmpty())
        assertNull(db.odometerDao().getLatest(1))
    }

    private fun unzipJson(file: ByteArray): ByteArray = java.util.zip.ZipInputStream(ByteArrayInputStream(file)).use { z ->
        z.nextEntry
        z.readBytes()
    }

    /** Everything in the database, for exact before/after comparison. */
    private data class Snapshot(
        val bikes: List<Bike>,
        val odo: List<OdometerEntry>,
        val logs: List<ServiceLog>,
        val overrides: List<UserRuleOverride>,
        val docs: List<VehicleDocument>,
    ) {
        companion object {
            suspend fun of(db: AppDatabase) = Snapshot(
                db.bikeDao().getAll(), db.odometerDao().getAllEntries(), db.serviceLogDao().getAll(),
                db.userRuleOverrideDao().getAll(), db.vehicleDocumentDao().getAll(),
            )
        }
    }
}
