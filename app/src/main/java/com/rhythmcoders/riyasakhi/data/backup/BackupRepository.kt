package com.rhythmcoders.riyasakhi.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.rhythmcoders.riyasakhi.BuildConfig
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.ReminderFrequency
import com.rhythmcoders.riyasakhi.domain.ReminderState
import com.rhythmcoders.riyasakhi.reminders.ReminderScheduler
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class BackupSummary(val bikes: Int, val documents: Int, val photos: Int)

sealed interface ImportResult {
    data class Success(val summary: BackupSummary) : ImportResult

    /** Not a Riyasakhi backup at all (wrong or unreadable file). */
    data object NotABackup : ImportResult

    /** Made by a newer version of the app than this one. */
    data object TooNew : ImportResult

    /** Looks like a backup but the contents are damaged or inconsistent. Nothing was changed. */
    data object Corrupt : ImportResult

    data object Failed : ImportResult
}

/**
 * Writes and restores the `.riyasakhi` file. A restore is all-or-nothing: the whole file is read
 * and checked first, photos go to a temporary folder, the database is replaced in ONE transaction,
 * and only then is the photo folder swapped. A bad file never changes anything.
 */
class BackupRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val photos: DocumentPhotoStore,
    private val scheduler: ReminderScheduler?,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val photoDir get() = File(context.filesDir, DocumentPhotoStore.DIR_NAME)
    private val importDir get() = File(context.filesDir, IMPORT_DIR)

    suspend fun export(out: OutputStream): BackupSummary = withContext(Dispatchers.IO) {
        val file = db.withTransaction {
            BackupFile(
                exportedAt = Instant.now().toString(),
                appVersion = BuildConfig.VERSION_NAME,
                bikes = db.bikeDao().getAll().map { it.toDto() },
                odometerEntries = db.odometerDao().getAllEntries().map { it.toDto() },
                serviceLogs = db.serviceLogDao().getAll().map { it.toDto() },
                overrides = db.userRuleOverrideDao().getAll().map { it.toDto() },
                documents = db.vehicleDocumentDao().getAll().map { it.toDto() },
                reminders = ReminderSettingsDto(settings.reminderFrequency.first().name, settings.reminderMinutes.first()),
            )
        }
        val photoNames = file.documents.flatMap { it.photoFiles }.distinct().filter { photos.file(it).exists() }

        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(BackupFile.JSON_ENTRY))
            zip.write(json.encodeToString(BackupFile.serializer(), file).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (name in photoNames) {
                zip.putNextEntry(ZipEntry(BackupFile.PHOTO_PREFIX + name))
                photos.file(name).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        BackupSummary(file.bikes.size, file.documents.size, photoNames.size)
    }

    suspend fun import(input: InputStream): ImportResult = withContext(Dispatchers.IO) {
        importDir.deleteRecursively()
        try {
            val parsed = readAndStage(input)
            when (parsed) {
                is Staged.Rejected -> parsed.result
                is Staged.Ready -> commit(parsed)
            }
        } catch (e: java.util.zip.ZipException) {
            // Includes Android 14+, which refuses zip entries whose path contains "..". Nothing was changed.
            ImportResult.Corrupt
        } catch (e: Exception) {
            ImportResult.Failed
        } finally {
            importDir.deleteRecursively()
        }
    }

    private sealed interface Staged {
        class Rejected(val result: ImportResult) : Staged
        class Ready(val file: BackupFile, val photoNames: Set<String>) : Staged
    }

    /** Reads the zip once: checks backup.json first, then unpacks photos into [importDir]. */
    private fun readAndStage(input: InputStream): Staged {
        ZipInputStream(input.buffered()).use { zip ->
            val first = zip.nextEntry
            if (first == null || first.name != BackupFile.JSON_ENTRY) return Staged.Rejected(ImportResult.NotABackup)
            val bytes = readLimited(zip, MAX_JSON_BYTES) ?: return Staged.Rejected(ImportResult.NotABackup)
            val file = try {
                json.decodeFromString(BackupFile.serializer(), bytes.toString(Charsets.UTF_8))
            } catch (e: Exception) {
                return Staged.Rejected(ImportResult.NotABackup)
            }
            if (file.format != BackupFile.FORMAT || file.schemaVersion < 1) return Staged.Rejected(ImportResult.NotABackup)
            if (file.schemaVersion > BackupFile.SCHEMA_VERSION) return Staged.Rejected(ImportResult.TooNew)
            if (BackupValidator.validate(file).isNotEmpty()) return Staged.Rejected(ImportResult.Corrupt)
            // Dates must parse; check now, before anything is touched.
            try {
                file.bikes.forEach { it.toEntity() }
                file.odometerEntries.forEach { it.toEntity() }
                file.serviceLogs.forEach { it.toEntity() }
                file.documents.forEach { it.toEntity(emptySet()) }
            } catch (e: Exception) {
                return Staged.Rejected(ImportResult.Corrupt)
            }

            importDir.mkdirs()
            val extracted = mutableSetOf<String>()
            var entries = 0
            var total = 0L
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > MAX_ENTRIES) return Staged.Rejected(ImportResult.Corrupt)
                val name = entry.name.removePrefix(BackupFile.PHOTO_PREFIX)
                if (entry.isDirectory || !entry.name.startsWith(BackupFile.PHOTO_PREFIX) || !BackupValidator.isSafePhotoName(name)) continue
                val bytesRead = copyLimited(zip, File(importDir, name), MAX_PHOTO_BYTES) ?: return Staged.Rejected(ImportResult.Corrupt)
                total += bytesRead
                if (total > MAX_TOTAL_PHOTO_BYTES) return Staged.Rejected(ImportResult.Corrupt)
                extracted += name
            }
            return Staged.Ready(file, extracted)
        }
    }

    private suspend fun commit(staged: Staged.Ready): ImportResult {
        val file = staged.file
        db.withTransaction {
            db.bikeDao().deleteAll() // cascades to every child table
            file.bikes.forEach { db.bikeDao().insert(it.toEntity()) }
            file.odometerEntries.forEach { db.odometerDao().insert(it.toEntity()) }
            file.serviceLogs.forEach { db.serviceLogDao().insert(it.toEntity()) }
            file.overrides.forEach { db.userRuleOverrideDao().upsert(it.toEntity()) }
            // Rider-level documents are not tied to a bike, so they are cleared explicitly.
            db.vehicleDocumentDao().getAll().forEach { db.vehicleDocumentDao().delete(it) }
            file.documents.forEach { db.vehicleDocumentDao().insert(it.toEntity(staged.photoNames)) }
        }

        // The database now matches the backup. Swap in its photos.
        photoDir.deleteRecursively()
        if (!importDir.renameTo(photoDir)) {
            photoDir.mkdirs()
            importDir.listFiles()?.forEach { it.copyTo(File(photoDir, it.name), overwrite = true) }
        }

        file.reminders?.let { r ->
            ReminderFrequency.entries.firstOrNull { it.name == r.frequency }?.let { settings.setReminderFrequency(it) }
            settings.setReminderMinutes(r.minutesOfDay)
        }
        // Forget what was announced on the old data, and re-arm the alarm at the restored time.
        settings.saveReminderState(ReminderState())
        scheduler?.scheduleNext()

        return ImportResult.Success(BackupSummary(file.bikes.size, file.documents.size, staged.photoNames.size))
    }

    /** Reads at most [limit] bytes; null if the entry is bigger (a zip bomb, or not our file). */
    private fun readLimited(zip: ZipInputStream, limit: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val n = zip.read(buffer)
            if (n < 0) break
            if (out.size() + n > limit) return null
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /** Copies the current zip entry to [target], giving up if it passes [limit] bytes. */
    private fun copyLimited(zip: ZipInputStream, target: File, limit: Long): Long? {
        var written = 0L
        target.outputStream().use { out ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = zip.read(buffer)
                if (n < 0) break
                written += n
                if (written > limit) return null
                out.write(buffer, 0, n)
            }
        }
        return written
    }

    companion object {
        const val IMPORT_DIR = "documents_import"
        const val MAX_JSON_BYTES = 10 * 1024 * 1024
        const val MAX_PHOTO_BYTES = 15L * 1024 * 1024
        const val MAX_TOTAL_PHOTO_BYTES = 500L * 1024 * 1024
        const val MAX_ENTRIES = 5_000
    }
}
