package com.rhythmcoders.riyasakhi.data.backup

import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * What a `.riyasakhi` file contains. It is a zip: `backup.json` (this class, always the first entry)
 * and `photos/<name>.jpg` for every document photo.
 *
 * [schemaVersion] is the version of THIS file format, independent of the Room database version.
 * Bump it whenever the shape changes, and teach the importer to read the older versions.
 */
@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val schemaVersion: Int = SCHEMA_VERSION,
    val exportedAt: String,
    val appVersion: String,
    val bikes: List<BikeDto>,
    val odometerEntries: List<OdometerDto>,
    val serviceLogs: List<ServiceLogDto>,
    val overrides: List<OverrideDto>,
    val documents: List<DocumentDto>,
    val reminders: ReminderSettingsDto? = null,
) {
    companion object {
        const val FORMAT = "riyasakhi-backup"
        const val SCHEMA_VERSION = 1
        const val JSON_ENTRY = "backup.json"
        const val PHOTO_PREFIX = "photos/"
    }
}

/** Dates are ISO text (2026-06-01) so the file is readable and does not depend on the database. */
@Serializable
data class BikeDto(
    val id: Long,
    val nickname: String,
    val modelKey: String?,
    val type: VehicleType,
    val oilType: OilType,
    val oilProductId: String?,
    val conditions: RidingConditions,
    val baselineKm: Int,
    val baselineDate: String,
    val odometerOffsetKm: Int,
    val archived: Boolean,
    val createdAt: String,
)

@Serializable
data class OdometerDto(val id: Long, val bikeId: Long, val km: Int, val date: String, val source: ReadingSource)

@Serializable
data class ServiceLogDto(
    val id: Long,
    val bikeId: Long,
    val itemKey: String,
    val km: Int,
    val date: String,
    val costLkr: Int?,
    val note: String?,
    val outcome: ServiceOutcome,
)

@Serializable
data class OverrideDto(val bikeId: Long, val itemKey: String, val intervalKm: Int?, val intervalMonths: Int?)

@Serializable
data class DocumentDto(
    val id: Long,
    val bikeId: Long?,
    val type: DocType,
    val label: String?,
    val expiryDate: String,
    val photoFiles: List<String>,
)

@Serializable
data class ReminderSettingsDto(val frequency: String, val minutesOfDay: Int)

fun Bike.toDto() = BikeDto(
    id, nickname, modelKey, type, oilType, oilProductId, conditions, baselineKm,
    baselineDate.toString(), odometerOffsetKm, archived, createdAt.toString(),
)

fun BikeDto.toEntity() = Bike(
    id, nickname, modelKey, type, oilType, oilProductId, conditions, baselineKm,
    LocalDate.parse(baselineDate), odometerOffsetKm, archived, Instant.parse(createdAt),
)

fun OdometerEntry.toDto() = OdometerDto(id, bikeId, km, date.toString(), source)
fun OdometerDto.toEntity() = OdometerEntry(id, bikeId, km, LocalDate.parse(date), source)

fun ServiceLog.toDto() = ServiceLogDto(id, bikeId, itemKey, km, date.toString(), costLkr, note, outcome)
fun ServiceLogDto.toEntity() = ServiceLog(id, bikeId, itemKey, km, LocalDate.parse(date), costLkr, note, outcome)

fun UserRuleOverride.toDto() = OverrideDto(bikeId, itemKey, intervalKm, intervalMonths)
fun OverrideDto.toEntity() = UserRuleOverride(bikeId, itemKey, intervalKm, intervalMonths)

fun VehicleDocument.toDto() = DocumentDto(id, bikeId, type, label, expiryDate.toString(), photoPaths)

/** [availablePhotos] are the photo files that really came out of the zip; others are dropped. */
fun DocumentDto.toEntity(availablePhotos: Set<String>) = VehicleDocument(
    id = id, bikeId = bikeId, type = type, label = label, expiryDate = LocalDate.parse(expiryDate),
    photoPaths = photoFiles.filter { it in availablePhotos },
)

object BackupValidator {
    /** Photo files are always `<id>.jpg`; anything else in a zip entry name is rejected (zip-slip). */
    private val SAFE_PHOTO_NAME = Regex("^[A-Za-z0-9._-]{1,100}\\.jpg$")

    fun isSafePhotoName(name: String): Boolean = SAFE_PHOTO_NAME.matches(name) && !name.contains("..")

    /** Returns problems that make the file unusable. An empty list means safe to restore. */
    fun validate(file: BackupFile): List<String> {
        val errors = mutableListOf<String>()
        val bikeIds = file.bikes.map { it.id }
        if (bikeIds.size != bikeIds.toSet().size) errors += "duplicate bike ids"
        val known = bikeIds.toSet()

        if (file.odometerEntries.map { it.id }.let { it.size != it.toSet().size }) errors += "duplicate odometer ids"
        if (file.serviceLogs.map { it.id }.let { it.size != it.toSet().size }) errors += "duplicate service log ids"
        if (file.documents.map { it.id }.let { it.size != it.toSet().size }) errors += "duplicate document ids"
        val overrideKeys = file.overrides.map { it.bikeId to it.itemKey }
        if (overrideKeys.size != overrideKeys.toSet().size) errors += "duplicate overrides"

        if (file.odometerEntries.any { it.bikeId !in known }) errors += "odometer entry for an unknown bike"
        if (file.serviceLogs.any { it.bikeId !in known }) errors += "service log for an unknown bike"
        if (file.overrides.any { it.bikeId !in known }) errors += "override for an unknown bike"
        if (file.documents.any { it.bikeId != null && it.bikeId !in known }) errors += "document for an unknown bike"

        if (file.bikes.any { it.baselineKm < 0 } || file.odometerEntries.any { it.km < 0 } || file.serviceLogs.any { it.km < 0 }) {
            errors += "negative kilometres"
        }
        if (file.bikes.any { it.nickname.isBlank() }) errors += "bike without a name"
        if (file.documents.any { doc -> doc.photoFiles.any { !isSafePhotoName(it) } }) errors += "unsafe photo name"
        return errors
    }
}
