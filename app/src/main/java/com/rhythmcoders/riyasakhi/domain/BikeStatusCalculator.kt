package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.catalog.Catalog
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import com.rhythmcoders.riyasakhi.data.model.ServiceLog
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import java.time.LocalDate

data class ItemState(
    val interval: EffectiveInterval,
    val lastDone: LastDone,
    val status: ItemStatus,
)

/** Ties catalog, bike, odometer and service log together. Pure function: safe to call on every app open. */
object BikeStatusCalculator {

    /** Continuous km: latest raw reading plus offset; falls back to the baseline. */
    fun currentKm(bike: Bike, latest: OdometerEntry?): Int =
        if (latest == null) bike.baselineKm else latest.km + bike.odometerOffsetKm

    fun lastDone(bike: Bike, kind: ItemKind, itemLogs: List<ServiceLog>): LastDone {
        val relevant = if (kind == ItemKind.REPLACE) {
            itemLogs.filter { it.outcome == ServiceOutcome.REPLACED }
        } else {
            itemLogs
        }
        val latest = relevant.maxWithOrNull(compareBy<ServiceLog>({ it.date }, { it.id }))
        return if (latest != null) {
            LastDone(latest.km, latest.date, latest.outcome)
        } else {
            LastDone(bike.baselineKm, bike.baselineDate, outcome = null)
        }
    }

    /** All visible items for the bike, most urgent first. */
    fun compute(
        catalog: Catalog,
        bike: Bike,
        latestOdometer: OdometerEntry?,
        logs: List<ServiceLog>,
        overrides: List<UserRuleOverride>,
        today: LocalDate,
    ): List<ItemState> {
        val km = currentKm(bike, latestOdometer)
        return IntervalEngine.resolveAll(catalog, bike, overrides)
            .map { interval ->
                val last = lastDone(bike, interval.kind, logs.filter { it.itemKey == interval.itemKey })
                ItemState(interval, last, StatusCalculator.calculate(interval, last, km, today))
            }
            .sortedByDescending { it.status.progress }
    }

    fun worst(states: List<ItemState>): Status? =
        states.maxByOrNull { it.status.status.ordinal }?.status?.status
}
