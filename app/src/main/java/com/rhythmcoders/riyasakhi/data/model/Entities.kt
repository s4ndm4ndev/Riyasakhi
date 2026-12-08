package com.rhythmcoders.riyasakhi.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.Instant
import java.time.LocalDate

/**
 * All km values stored here are "continuous" km: the number the rider's total mileage reads,
 * even after an odometer replacement. [OdometerEntry.km] is the raw dashboard reading;
 * continuous km = raw reading + [Bike.odometerOffsetKm].
 * Computed status is never stored; it is always derived.
 */
@Entity(tableName = "bike")
data class Bike(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nickname: String,
    val modelKey: String?, // null = generic model
    val type: VehicleType,
    val oilType: OilType,
    val oilProductId: String?,
    val conditions: RidingConditions = RidingConditions.SRI_LANKAN_CITY,
    val baselineKm: Int,
    val baselineDate: LocalDate,
    val odometerOffsetKm: Int = 0,
    val archived: Boolean = false,
    val createdAt: Instant,
)

@Entity(
    tableName = "odometer_entry",
    foreignKeys = [ForeignKey(Bike::class, ["id"], ["bikeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bikeId")],
)
data class OdometerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bikeId: Long,
    val km: Int, // raw dashboard reading
    val date: LocalDate,
    val source: ReadingSource,
)

@Entity(
    tableName = "service_log",
    foreignKeys = [ForeignKey(Bike::class, ["id"], ["bikeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bikeId")],
)
data class ServiceLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bikeId: Long,
    val itemKey: String,
    val km: Int, // continuous km
    val date: LocalDate,
    val costLkr: Int?,
    val note: String?,
    val outcome: ServiceOutcome,
)

@Entity(
    tableName = "user_rule_override",
    primaryKeys = ["bikeId", "itemKey"],
    foreignKeys = [ForeignKey(Bike::class, ["id"], ["bikeId"], onDelete = ForeignKey.CASCADE)],
)
data class UserRuleOverride(
    val bikeId: Long,
    val itemKey: String,
    val intervalKm: Int?,
    val intervalMonths: Int?,
)

@Entity(
    tableName = "vehicle_document",
    foreignKeys = [ForeignKey(Bike::class, ["id"], ["bikeId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("bikeId")],
)
data class VehicleDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bikeId: Long?, // null for the rider's driving licence
    val type: DocType,
    val label: String?,
    val expiryDate: LocalDate,
    val photoPaths: List<String> = emptyList(),
)
