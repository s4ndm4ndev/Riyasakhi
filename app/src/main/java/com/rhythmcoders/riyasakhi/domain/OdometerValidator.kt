package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.model.OdometerEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit

sealed interface OdometerCheck {
    /** Reading is fine to save. */
    data object Ok : OdometerCheck

    /** Not a usable number (negative or absurdly large). */
    data object Invalid : OdometerCheck

    /** Lower than the previous reading: block, and offer the "odometer replaced/reset" flow. */
    data class LowerThanPrevious(val previousKm: Int) : OdometerCheck

    /**
     * Implausibly far in the time since the last reading: ask "Are you sure?".
     * [suggestedKm] is the entry with its last digit dropped when that would be a sensible reading
     * (12,500 -> 1,250), else null.
     */
    data class SuspiciousJump(val enteredKm: Int, val suggestedKm: Int?) : OdometerCheck
}

object OdometerValidator {
    const val MAX_KM_PER_DAY = 1_000
    const val MAX_READING_KM = 9_999_999

    /** [last] is the latest raw reading (null for the very first entry). */
    fun validate(newKm: Int, newDate: LocalDate, last: OdometerEntry?): OdometerCheck {
        if (newKm < 0 || newKm > MAX_READING_KM) return OdometerCheck.Invalid
        if (last == null) return OdometerCheck.Ok
        if (newKm < last.km) return OdometerCheck.LowerThanPrevious(last.km)

        val days = ChronoUnit.DAYS.between(last.date, newDate).coerceAtLeast(1)
        val jump = newKm - last.km
        if (jump > days * MAX_KM_PER_DAY) {
            val tenth = newKm / 10
            val plausible = tenth >= last.km && (tenth - last.km) <= days * MAX_KM_PER_DAY
            return OdometerCheck.SuspiciousJump(newKm, if (plausible) tenth else null)
        }
        return OdometerCheck.Ok
    }

    /**
     * The rider says the odometer was replaced or reset and now reads [newRawKm].
     * Returns the new Bike.odometerOffsetKm so total mileage stays continuous:
     * currentKm = newRawKm + offset = the mileage before the reset.
     */
    fun offsetAfterReset(continuousKmBeforeReset: Int, newRawKm: Int): Int =
        continuousKmBeforeReset - newRawKm
}
