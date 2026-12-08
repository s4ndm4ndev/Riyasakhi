package com.rhythmcoders.riyasakhi.data.repo

import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DocumentRepository(
    private val db: AppDatabase,
    val photos: DocumentPhotoStore,
) {
    fun observeAll(): Flow<List<VehicleDocument>> = db.vehicleDocumentDao().observeAll()

    suspend fun get(id: Long): VehicleDocument? = db.vehicleDocumentDao().get(id)

    /** Inserts or updates; the caller is responsible for deleting photo files it removed. */
    suspend fun save(doc: VehicleDocument): Long =
        if (doc.id == 0L) db.vehicleDocumentDao().insert(doc)
        else {
            db.vehicleDocumentDao().update(doc)
            doc.id
        }

    /**
     * Removes photo files no document uses (left behind when the app was killed during an edit).
     * Recent files are spared: an unfinished edit may still be waiting to save them.
     */
    suspend fun deleteOrphanPhotos(now: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val used = db.vehicleDocumentDao().getAll().flatMap { it.photoPaths }.toSet()
        photos.files()
            .filter { it.name !in used && now - it.lastModified() > ORPHAN_AGE_MS }
            .forEach { it.delete() }
    }

    /** Deleting a document also deletes its photo files. */
    suspend fun delete(doc: VehicleDocument) {
        db.vehicleDocumentDao().delete(doc)
        photos.delete(doc.photoPaths)
    }

    companion object {
        const val ORPHAN_AGE_MS = 24L * 60 * 60 * 1000
    }
}
