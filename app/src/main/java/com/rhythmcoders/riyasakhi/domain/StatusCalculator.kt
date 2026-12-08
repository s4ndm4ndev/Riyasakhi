package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** After a "Still OK" check, remind again after this much distance or time, whichever comes first. */
object ServiceConstants {
    const val RECHECK_KM = 1_000
    const val RECHECK_MONTHS = 1
    const val DUE_SOON_THRESHOLD = 0.8
}

enum class Status { OK, DUE_SOON, OVERDUE }

/** Which dimension is closest to its limit (the one the UI should show first). */
enum class Dimension { KM, TIME }

/** When the item was last done. [outcome] is null when this is only the bike's starting baseline. */
data class LastDone(val km: Int, val date: LocalDate, val outcome: ServiceOutcome?)

data class ItemStatus(
    val status: Status,
    val progress: Double,
    /** Negative = overdue by that many km. Null when the interval has no km part. */
    val kmRemaining: Int?,
    /** Negative = overdue by that many days. Null when the interval has no months part. */
    val daysRemaining: Int?,
    /** Null only if the interval has neither part (cannot happen for a resolved interval). */
    val nearest: Dimension?,
)

object StatusCalculator {

    fun calculate(
        interval: EffectiveInterval,
        lastDone: LastDone,
        currentKm: Int,
        today: LocalDate,
    ): ItemStatus {
        var km = interval.km
        var months = interval.months
        if (lastDone.outcome == ServiceOutcome.CHECKED_OK) {
            // "Still OK" restarts a short re-check window, never longer than the normal interval.
            km = minOf(km ?: Int.MAX_VALUE, ServiceConstants.RECHECK_KM)
            months = minOf(months ?: Int.MAX_VALUE, ServiceConstants.RECHECK_MONTHS)
        }

        var kmProgress: Double? = null
        var kmRemaining: Int? = null
        if (km != null) {
            val driven = (currentKm - lastDone.km).coerceAtLeast(0)
            kmProgress = driven.toDouble() / km
            kmRemaining = km - driven
        }

        var monthsProgress: Double? = null
        var daysRemaining: Int? = null
        if (months != null) {
            val due = lastDone.date.plusMonths(months.toLong())
            val span = ChronoUnit.DAYS.between(lastDone.date, due).toDouble()
            val elapsed = ChronoUnit.DAYS.between(lastDone.date, today).coerceAtLeast(0).toDouble()
            monthsProgress = elapsed / span
            daysRemaining = ChronoUnit.DAYS.between(today, due).toInt()
        }

        val progress = listOfNotNull(kmProgress, monthsProgress).maxOrNull() ?: 0.0
        val status = when {
            progress >= 1.0 -> Status.OVERDUE
            progress >= ServiceConstants.DUE_SOON_THRESHOLD -> Status.DUE_SOON
            else -> Status.OK
        }
        val nearest = when {
            kmProgress == null && monthsProgress == null -> null
            monthsProgress == null -> Dimension.KM
            kmProgress == null -> Dimension.TIME
            kmProgress >= monthsProgress -> Dimension.KM
            else -> Dimension.TIME
        }
        return ItemStatus(status, progress, kmRemaining, daysRemaining, nearest)
    }
}
