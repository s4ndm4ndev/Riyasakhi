package com.rhythmcoders.riyasakhi.data.repo

import androidx.room.withTransaction
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.domain.BikeStatusCalculator
import com.rhythmcoders.riyasakhi.domain.ENGINE_OIL_KEY
import com.rhythmcoders.riyasakhi.domain.ItemState
import com.rhythmcoders.riyasakhi.domain.Status
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf

/** What the add-bike flow collects. */
data class NewBike(
    val nickname: String,
    val type: VehicleType,
    val modelKey: String?,
    val oilType: OilType,
    val currentKm: Int,
    val lastOilKm: Int?,
    val lastOilDate: LocalDate?,
)

/** Everything a screen needs to show one bike, derived fresh each time (never stored). */
data class BikeStatus(
    val bike: Bike,
    val currentKm: Int,
    val items: List<ItemState>, // most urgent first
    val latestReading: OdometerEntry?,
) {
    val worst: Status? get() = BikeStatusCalculator.worst(items)
    val next: ItemState? get() = items.firstOrNull()
}

class BikeRepository(
    private val db: AppDatabase,
    private val catalog: CatalogRepository,
) {
    fun observeActive(): Flow<List<Bike>> = db.bikeDao().observeActive()

    suspend fun get(id: Long): Bike? = db.bikeDao().get(id)

    suspend fun countActive(): Int = db.bikeDao().countActive()

    /** Changes the details a rider can edit. A model of the wrong type is dropped (generic rules apply). */
    suspend fun update(
        bikeId: Long,
        nickname: String,
        type: VehicleType,
        modelKey: String?,
        oilType: OilType,
        conditions: RidingConditions,
    ) {
        val model = catalog.get().model(modelKey)?.takeIf { it.type == type }
        db.withTransaction {
            val bike = db.bikeDao().get(bikeId) ?: return@withTransaction
            db.bikeDao().update(
                bike.copy(
                    nickname = nickname.trim().ifEmpty { bike.nickname },
                    type = type,
                    modelKey = model?.key,
                    oilType = oilType,
                    // A chosen oil product no longer applies once the rider picks a different oil type.
                    oilProductId = bike.oilProductId.takeIf { oilType == bike.oilType },
                    conditions = conditions,
                ),
            )
        }
    }

    /** Removes the bike with its readings, history, overrides, documents and document photos. */
    suspend fun delete(bikeId: Long, photos: DocumentPhotoStore) {
        val files = db.withTransaction {
            val names = db.vehicleDocumentDao().getAll().filter { it.bikeId == bikeId }.flatMap { it.photoPaths }
            db.bikeDao().delete(bikeId)
            names
        }
        photos.delete(files)
    }

    /** Creates the bike, its baseline odometer reading and (optionally) the last oil change, atomically. */
    suspend fun create(new: NewBike, today: LocalDate = LocalDate.now()): Long = db.withTransaction {
        val id = db.bikeDao().insert(
            Bike(
                nickname = new.nickname.trim(),
                modelKey = new.modelKey,
                type = new.type,
                oilType = new.oilType,
                oilProductId = null,
                baselineKm = new.currentKm,
                baselineDate = today,
                createdAt = Instant.now(),
            ),
        )
        db.odometerDao().insert(OdometerEntry(bikeId = id, km = new.currentKm, date = today, source = ReadingSource.BASELINE))
        if (new.lastOilKm != null) {
            db.serviceLogDao().insert(
                ServiceLog(
                    bikeId = id, itemKey = ENGINE_OIL_KEY, km = new.lastOilKm,
                    date = minOf(new.lastOilDate ?: today, today),
                    costLkr = null, note = null, outcome = ServiceOutcome.REPLACED,
                ),
            )
        }
        id
    }

    fun observeStatus(bike: Bike, today: LocalDate): Flow<BikeStatus> = flow {
        val cat = catalog.get()
        emitAll(
            combine(
                db.odometerDao().observeLatest(bike.id),
                db.serviceLogDao().observeForBike(bike.id),
                db.userRuleOverrideDao().observeForBike(bike.id),
            ) { latest, logs, overrides ->
                BikeStatus(
                    bike = bike,
                    currentKm = BikeStatusCalculator.currentKm(bike, latest),
                    items = BikeStatusCalculator.compute(cat, bike, latest, logs, overrides, today),
                    latestReading = latest,
                )
            },
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeBikeStatus(bikeId: Long, today: LocalDate): Flow<BikeStatus> =
        db.bikeDao().observe(bikeId).filterNotNull().flatMapLatest { observeStatus(it, today) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStatuses(today: LocalDate): Flow<List<BikeStatus>> =
        observeActive().flatMapLatest { bikes ->
            if (bikes.isEmpty()) flowOf(emptyList())
            else combine(bikes.map { observeStatus(it, today) }) { it.toList() }
        }
}
