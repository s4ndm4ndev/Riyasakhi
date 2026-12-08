package com.rhythmcoders.riyasakhi.data

import com.rhythmcoders.riyasakhi.data.backup.BackupFile
import com.rhythmcoders.riyasakhi.data.backup.BackupValidator
import com.rhythmcoders.riyasakhi.data.backup.BikeDto
import com.rhythmcoders.riyasakhi.data.backup.DocumentDto
import com.rhythmcoders.riyasakhi.data.backup.OdometerDto
import com.rhythmcoders.riyasakhi.data.backup.OverrideDto
import com.rhythmcoders.riyasakhi.data.backup.ServiceLogDto
import com.rhythmcoders.riyasakhi.data.backup.toDto
import com.rhythmcoders.riyasakhi.data.backup.toEntity
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupModelsTest {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun bike(id: Long = 1) = BikeDto(
        id, "Dio", "honda_dio_110", VehicleType.SCOOTER, OilType.SEMI_SYNTHETIC, null, RidingConditions.SRI_LANKAN_CITY,
        12_000, "2026-06-01", 40_000, false, "2026-06-01T04:30:00Z",
    )

    private fun file(
        bikes: List<BikeDto> = listOf(bike()),
        odo: List<OdometerDto> = listOf(OdometerDto(1, 1, 12_000, "2026-06-01", ReadingSource.BASELINE)),
        logs: List<ServiceLogDto> = listOf(ServiceLogDto(1, 1, "engine_oil", 11_000, "2026-05-01", 1500, "fresh", ServiceOutcome.REPLACED)),
        overrides: List<OverrideDto> = listOf(OverrideDto(1, "engine_oil", 1500, null)),
        docs: List<DocumentDto> = listOf(DocumentDto(1, 1, DocType.INSURANCE, null, "2027-01-31", listOf("a.jpg"))),
    ) = BackupFile(exportedAt = "2026-06-01T00:00:00Z", appVersion = "0.1.0", bikes = bikes, odometerEntries = odo, serviceLogs = logs, overrides = overrides, documents = docs)

    @Test fun aGoodFileHasNoProblems() {
        assertEquals(emptyList<String>(), BackupValidator.validate(file()))
    }

    @Test fun jsonRoundTripKeepsEverything() {
        val original = file()
        val text = json.encodeToString(BackupFile.serializer(), original)
        assertEquals(original, json.decodeFromString(BackupFile.serializer(), text))
        assertTrue("readable format name is in the file", text.contains("riyasakhi-backup"))
    }

    @Test fun unknownFutureFieldsAreIgnored() {
        val text = json.encodeToString(BackupFile.serializer(), file()).replaceFirst("{", "{\"somethingNew\":123,")
        assertEquals(file(), json.decodeFromString(BackupFile.serializer(), text))
    }

    @Test fun entityDtoMappingIsLossless() {
        val entity = Bike(
            id = 7, nickname = "Pulsar", modelKey = null, type = VehicleType.MOTORCYCLE, oilType = OilType.UNKNOWN, oilProductId = "mobil_super_moto_20w40",
            conditions = RidingConditions.NORMAL_MANUFACTURER, baselineKm = 1, baselineDate = LocalDate.of(2025, 2, 28),
            odometerOffsetKm = 123, archived = true, createdAt = Instant.parse("2025-02-28T10:15:30.123Z"),
        )
        assertEquals(entity, entity.toDto().toEntity())
    }

    @Test fun documentsKeepOnlyPhotosThatWereInTheZip() {
        val doc = DocumentDto(1, null, DocType.DRIVING_LICENCE, "A1", "2030-01-01", listOf("a.jpg", "gone.jpg"))
        assertEquals(listOf("a.jpg"), doc.toEntity(setOf("a.jpg")).photoPaths)
        assertEquals(null, doc.toEntity(setOf("a.jpg")).bikeId)
    }

    @Test fun riderLevelDocumentsNeedNoBike() {
        assertEquals(emptyList<String>(), BackupValidator.validate(file(docs = listOf(DocumentDto(1, null, DocType.DRIVING_LICENCE, null, "2030-01-01", emptyList())))))
    }

    @Test fun childrenOfUnknownBikesAreRejected() {
        assertTrue(BackupValidator.validate(file(odo = listOf(OdometerDto(1, 99, 5, "2026-06-01", ReadingSource.MANUAL)))).isNotEmpty())
        assertTrue(BackupValidator.validate(file(logs = listOf(ServiceLogDto(1, 99, "x", 5, "2026-06-01", null, null, ServiceOutcome.REPLACED)))).isNotEmpty())
        assertTrue(BackupValidator.validate(file(overrides = listOf(OverrideDto(99, "x", 1, 1)))).isNotEmpty())
        assertTrue(BackupValidator.validate(file(docs = listOf(DocumentDto(1, 99, DocType.OTHER, null, "2030-01-01", emptyList())))).isNotEmpty())
    }

    @Test fun duplicatesAndNegativesAreRejected() {
        assertTrue(BackupValidator.validate(file(bikes = listOf(bike(1), bike(1)))).isNotEmpty())
        assertTrue(BackupValidator.validate(file(odo = listOf(OdometerDto(1, 1, -5, "2026-06-01", ReadingSource.MANUAL)))).isNotEmpty())
        assertTrue(BackupValidator.validate(file(bikes = listOf(bike().copy(nickname = " ")))).isNotEmpty())
    }

    @Test fun photoNamesCannotEscapeTheFolder() {
        assertTrue(BackupValidator.isSafePhotoName("3f2a-91.jpg"))
        assertFalse(BackupValidator.isSafePhotoName("../evil.jpg"))
        assertFalse(BackupValidator.isSafePhotoName("a/b.jpg"))
        assertFalse(BackupValidator.isSafePhotoName("..\\evil.jpg"))
        assertFalse(BackupValidator.isSafePhotoName("evil.sh"))
        assertFalse(BackupValidator.isSafePhotoName(".jpg"))
        assertFalse(BackupValidator.isSafePhotoName("a..b.jpg"))
        assertTrue(BackupValidator.validate(file(docs = listOf(DocumentDto(1, 1, DocType.OTHER, null, "2030-01-01", listOf("../x.jpg"))))).isNotEmpty())
    }
}
