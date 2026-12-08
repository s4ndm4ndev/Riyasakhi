package com.rhythmcoders.riyasakhi.data.repo

import androidx.room.withTransaction
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.domain.OdometerCheck
import com.rhythmcoders.riyasakhi.domain.OdometerValidator
import java.time.LocalDate

class OdometerRepository(private val db: AppDatabase) {

    suspend fun latest(bikeId: Long): OdometerEntry? = db.odometerDao().getLatest(bikeId)

    /**
     * Checks a reading against the previous one. When [editingLatest] is true the reading being
     * corrected is the latest one, so it is compared with the one before it. A reading made right after
     * an odometer replacement belongs to the new dashboard, so it is not compared with the old one.
     */
    suspend fun check(bikeId: Long, km: Int, date: LocalDate, editingLatest: Boolean): OdometerCheck {
        val latest = db.odometerDao().getLatest(bikeId)
        var previous = latest
        if (editingLatest && latest != null) {
            previous = db.odometerDao().getPrevious(bikeId, latest.id)?.takeUnless { isFirstAfterReset(latest, it) }
        }
        return OdometerValidator.validate(km, date, previous)
    }

    /** A lower reading can only be saved through the "odometer replaced" flow, so this identifies it. */
    private fun isFirstAfterReset(entry: OdometerEntry, previous: OdometerEntry): Boolean = entry.km < previous.km

    suspend fun add(bikeId: Long, km: Int, source: ReadingSource, date: LocalDate) {
        db.odometerDao().insert(OdometerEntry(bikeId = bikeId, km = km, date = date, source = source))
    }

    /**
     * Fixes a typo in the latest reading (date and source stay as they were), and everything that was
     * worked out from the wrong number:
     * - first reading after an odometer replacement: the offset is recalculated, total mileage is unchanged;
     * - the reading made when the bike was added: the bike's starting km moves with it;
     * - services logged at the wrong number move to the corrected one.
     */
    suspend fun editLatest(bikeId: Long, km: Int) {
        db.withTransaction {
            val bike = db.bikeDao().get(bikeId) ?: return@withTransaction
            val latest = db.odometerDao().getLatest(bikeId) ?: return@withTransaction
            val previous = db.odometerDao().getPrevious(bikeId, latest.id)
            db.odometerDao().update(latest.copy(km = km))

            if (previous != null && isFirstAfterReset(latest, previous)) {
                val totalAtReset = latest.km + bike.odometerOffsetKm
                db.bikeDao().update(bike.copy(odometerOffsetKm = OdometerValidator.offsetAfterReset(totalAtReset, km)))
                return@withTransaction
            }

            val wrong = latest.km + bike.odometerOffsetKm
            val right = km + bike.odometerOffsetKm
            if (latest.source == ReadingSource.BASELINE) db.bikeDao().update(bike.copy(baselineKm = right))
            moveServiceLogs(bikeId, from = wrong, to = right, since = latest.date)
        }
    }

    /**
     * Corrects the odometer the rider typed when adding the bike, even after later readings exist.
     * Returns false (and changes nothing) if the value is impossible.
     */
    suspend fun correctBaseline(bikeId: Long, km: Int): Boolean = db.withTransaction {
        val bike = db.bikeDao().get(bikeId) ?: return@withTransaction false
        if (km < 0 || km > OdometerValidator.MAX_READING_KM) return@withTransaction false
        val latest = db.odometerDao().getLatest(bikeId)
        val hasLaterReadings = db.odometerDao().countForBike(bikeId) > 1
        if (hasLaterReadings && latest != null && km > latest.km + bike.odometerOffsetKm) return@withTransaction false

        val old = bike.baselineKm
        db.bikeDao().update(bike.copy(baselineKm = km))
        // The first reading was taken before any replacement, so its raw value equals the total.
        db.odometerDao().getBaseline(bikeId)?.let { db.odometerDao().update(it.copy(km = km)) }
        moveServiceLogs(bikeId, from = old, to = km, since = bike.baselineDate)
        true
    }

    private suspend fun moveServiceLogs(bikeId: Long, from: Int, to: Int, since: LocalDate) {
        if (from == to) return
        db.serviceLogDao().getForBike(bikeId)
            .filter { it.km == from && !it.date.isBefore(since) }
            .forEach { db.serviceLogDao().update(it.copy(km = to)) }
    }

    /**
     * The rider's odometer was replaced or reset and now reads [newKm]. Stores a new offset on the
     * bike so total mileage stays continuous, then records the reading.
     */
    suspend fun addAfterReset(bikeId: Long, newKm: Int, source: ReadingSource, date: LocalDate) {
        db.withTransaction {
            val bike = db.bikeDao().get(bikeId) ?: return@withTransaction
            val latest = db.odometerDao().getLatest(bikeId)
            val continuousBefore = latest?.let { it.km + bike.odometerOffsetKm } ?: bike.baselineKm
            val offset = OdometerValidator.offsetAfterReset(continuousBefore, newKm)
            db.bikeDao().update(bike.copy(odometerOffsetKm = offset))
            db.odometerDao().insert(OdometerEntry(bikeId = bikeId, km = newKm, date = date, source = source))
        }
    }
}
