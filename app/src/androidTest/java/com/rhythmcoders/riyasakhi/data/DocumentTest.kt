package com.rhythmcoders.riyasakhi.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.DocumentRepository
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentTest {
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var store: DocumentPhotoStore
    private lateinit var repo: DocumentRepository

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        store = DocumentPhotoStore(context)
        repo = DocumentRepository(db, store)
    }

    @After fun tearDown() {
        db.close()
        File(context.filesDir, DocumentPhotoStore.DIR_NAME).deleteRecursively()
    }

    /** A solid-colour JPEG of the given size, written somewhere the store can read it. */
    private fun sourceImage(width: Int, height: Int): Uri {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val file = File(context.cacheDir, "src-$width-$height.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }

    private fun dims(name: String): Pair<Int, Int> {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(store.file(name).path, o)
        return o.outWidth to o.outHeight
    }

    @Test fun bigPhotoIsShrunkToTheLongEdge() = runBlocking {
        val name = store.import(sourceImage(4000, 3000))!!
        val (w, h) = dims(name)
        assertEquals(1600, maxOf(w, h))
        assertEquals(1200, minOf(w, h))
        assertTrue("backup budget: a photo should be well under 1 MB", store.file(name).length() < 1_000_000)
    }

    @Test fun smallPhotoKeepsItsSize() = runBlocking {
        val name = store.import(sourceImage(800, 600))!!
        assertEquals(800 to 600, dims(name))
    }

    @Test fun unreadableImageIsRejectedNotCrashed() = runBlocking {
        val junk = File(context.cacheDir, "junk.jpg").apply { writeText("not an image") }
        assertNull(store.import(Uri.fromFile(junk)))
    }

    @Test fun thumbnailLoadsSmall() = runBlocking {
        val name = store.import(sourceImage(4000, 3000))!!
        val thumb = store.load(name, 300)!!
        assertTrue(maxOf(thumb.width, thumb.height) in 300..600)
    }

    @Test fun documentRoundTripKeepsPhotoNamesAndDates() = runBlocking {
        val id = repo.save(VehicleDocument(bikeId = null, type = DocType.DRIVING_LICENCE, label = "A1", expiryDate = LocalDate.of(2027, 1, 31), photoPaths = listOf("a.jpg")))
        val doc = repo.get(id)!!
        assertEquals(LocalDate.of(2027, 1, 31), doc.expiryDate)
        assertEquals(listOf("a.jpg"), doc.photoPaths)
        assertNull(doc.bikeId)

        repo.save(doc.copy(expiryDate = LocalDate.of(2028, 1, 31)))
        assertEquals(1, repo.observeAll().first().size)
        assertEquals(LocalDate.of(2028, 1, 31), repo.get(id)!!.expiryDate)
    }

    @Test fun deletingADocumentDeletesItsPhotoFiles() = runBlocking {
        val a = store.import(sourceImage(800, 600))!!
        val b = store.import(sourceImage(640, 480))!!
        val id = repo.save(VehicleDocument(bikeId = null, type = DocType.OTHER, label = null, expiryDate = LocalDate.of(2027, 1, 1), photoPaths = listOf(a, b)))
        assertTrue(store.file(a).exists())
        repo.delete(repo.get(id)!!)
        assertNull(repo.get(id))
        assertFalse(store.file(a).exists())
        assertFalse(store.file(b).exists())
    }

    @Test fun oldUnusedPhotosAreSweptButUsedAndRecentOnesStay() = runBlocking {
        val used = store.import(sourceImage(800, 600))!!
        val orphan = store.import(sourceImage(640, 480))!!
        repo.save(VehicleDocument(bikeId = null, type = DocType.OTHER, label = null, expiryDate = LocalDate.of(2027, 1, 1), photoPaths = listOf(used)))

        repo.deleteOrphanPhotos() // just created: an unfinished edit might still save it
        assertTrue(store.file(orphan).exists())

        repo.deleteOrphanPhotos(now = System.currentTimeMillis() + DocumentRepository.ORPHAN_AGE_MS + 1_000)
        assertFalse(store.file(orphan).exists())
        assertTrue(store.file(used).exists())
    }

    @Test fun photosAreStoredInPrivateAppStorage() = runBlocking {
        val name = store.import(sourceImage(800, 600))!!
        assertNotNull(name)
        assertTrue(store.file(name).path.startsWith(context.filesDir.path))
    }
}
