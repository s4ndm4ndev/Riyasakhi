package com.rhythmcoders.riyasakhi.data.pdf

import android.content.Context
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.db.AppDatabase
import com.rhythmcoders.riyasakhi.domain.BikeStatusCalculator
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gathers one bike's data and writes the printable service history (a Pro feature). */
class HistoryPdfRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val catalog: CatalogRepository,
) {
    /** False if the bike does not exist. */
    suspend fun write(bikeId: Long, out: OutputStream, today: LocalDate = LocalDate.now()): Boolean {
        val bike = db.bikeDao().get(bikeId) ?: return false
        val latest = db.odometerDao().getLatest(bikeId)
        val logs = db.serviceLogDao().getForBike(bikeId).sortedWith(compareBy({ it.date }, { it.id }))
        val model = catalog.get().model(bike.modelKey)
        val report = HistoryReport(
            nickname = bike.nickname,
            modelName = model?.let { "${it.make} ${it.model}" },
            vehicleType = bike.type,
            baselineKm = bike.baselineKm,
            baselineDate = bike.baselineDate,
            currentKm = BikeStatusCalculator.currentKm(bike, latest),
            currentDate = latest?.date ?: bike.baselineDate,
            logs = logs,
            generatedOn = today,
        )
        withContext(Dispatchers.IO) { ServiceHistoryPdf(context).write(report, out) }
        return true
    }
}
