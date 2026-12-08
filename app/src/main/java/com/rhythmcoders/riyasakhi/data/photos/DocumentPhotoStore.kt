package com.rhythmcoders.riyasakhi.data.photos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.rhythmcoders.riyasakhi.domain.PhotoScaling
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Document photos live in the app's private storage (nobody else can read them) as JPEGs no bigger
 * than [PhotoScaling.MAX_EDGE] px. The database stores only the file name.
 */
class DocumentPhotoStore(private val context: Context) {
    private val dir = File(context.filesDir, DIR_NAME)

    fun file(name: String): File = File(dir, name)

    /** Every photo file currently stored. */
    fun files(): List<File> = dir.listFiles()?.toList().orEmpty()

    /** Copies, rotates and shrinks the picked/captured image. Returns the new file name, or null on failure. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

            val options = BitmapFactory.Options().apply {
                inSampleSize = PhotoScaling.sampleSize(bounds.outWidth, bounds.outHeight, PhotoScaling.MAX_EDGE)
            }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: return@withContext null
            val rotation = resolver.openInputStream(uri)?.use(::exifRotation) ?: 0

            val (w, h) = PhotoScaling.scaledSize(decoded.width, decoded.height, PhotoScaling.MAX_EDGE)
            val matrix = Matrix().apply {
                postScale(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
                postRotate(rotation.toFloat())
            }
            val finalBitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

            dir.mkdirs()
            val name = "${UUID.randomUUID()}.jpg"
            file(name).outputStream().use { finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            if (finalBitmap !== decoded) decoded.recycle()
            name
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    /** A bitmap whose long edge is roughly [maxEdge] px, for thumbnails and the full-screen viewer. */
    suspend fun load(name: String, maxEdge: Int): Bitmap? = withContext(Dispatchers.IO) {
        val f = file(name)
        if (!f.exists()) return@withContext null
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.path, bounds)
            val options = BitmapFactory.Options().apply {
                inSampleSize = PhotoScaling.sampleSize(bounds.outWidth, bounds.outHeight, maxEdge)
            }
            BitmapFactory.decodeFile(f.path, options)
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    suspend fun delete(names: Collection<String>) = withContext(Dispatchers.IO) {
        names.forEach { file(it).delete() }
    }

    private fun exifRotation(stream: InputStream): Int =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    companion object {
        const val DIR_NAME = "documents"
        private const val JPEG_QUALITY = 85
    }
}
