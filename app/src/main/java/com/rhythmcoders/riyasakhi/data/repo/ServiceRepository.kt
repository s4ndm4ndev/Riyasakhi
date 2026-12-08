package com.rhythmcoders.riyasakhi.data.repo

import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.domain.OverrideChange
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

class ServiceRepository(private val db: AppDatabase) {

    fun observeHistory(bikeId: Long): Flow<List<ServiceLog>> = db.serviceLogDao().observeForBike(bikeId)

    /** [km] is the bike's continuous km at the time of the service. */
    suspend fun log(
        bikeId: Long,
        itemKey: String,
        outcome: ServiceOutcome,
        km: Int,
        costLkr: Int?,
        note: String?,
        date: LocalDate = LocalDate.now(),
    ) {
        db.serviceLogDao().insert(
            ServiceLog(
                bikeId = bikeId, itemKey = itemKey, km = km, date = date,
                costLkr = costLkr, note = note?.trim()?.ifEmpty { null }, outcome = outcome,
            ),
        )
    }

    suspend fun delete(log: ServiceLog) = db.serviceLogDao().delete(log)

    suspend fun applyOverride(bikeId: Long, itemKey: String, change: OverrideChange) {
        when (change) {
            OverrideChange.None -> Unit
            OverrideChange.Clear -> db.userRuleOverrideDao().delete(bikeId, itemKey)
            is OverrideChange.Set ->
                db.userRuleOverrideDao().upsert(UserRuleOverride(bikeId, itemKey, change.km, change.months))
        }
    }

    suspend fun clearOverride(bikeId: Long, itemKey: String) = db.userRuleOverrideDao().delete(bikeId, itemKey)
}
