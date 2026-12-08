package com.rhythmcoders.riyasakhi.domain

sealed interface OverrideChange {
    /** Nothing to store (the rider just re-typed the defaults). */
    data object None : OverrideChange

    /** Remove the rider's custom interval for this item. */
    data object Clear : OverrideChange

    data class Set(val km: Int?, val months: Int?) : OverrideChange
}

object IntervalOverrides {

    /**
     * The rider typed [km] / [months] (null or 0 = left empty) in the "Change interval" dialog.
     * A dimension is stored only if it differs from what applies now, or was already the rider's own
     * setting, so merely opening and saving the dialog never marks defaults as "Your setting".
     */
    fun decide(current: EffectiveInterval, km: Int?, months: Int?): OverrideChange {
        val enteredKm = km?.takeIf { it > 0 }
        val enteredMonths = months?.takeIf { it > 0 }
        val kmWasUser = current.kmSource == SOURCE_USER_SETTING
        val monthsWasUser = current.monthsSource == SOURCE_USER_SETTING

        if (enteredKm == null && enteredMonths == null) {
            return if (kmWasUser || monthsWasUser) OverrideChange.Clear else OverrideChange.None
        }
        val storeKm = enteredKm?.takeIf { kmWasUser || it != current.km }
        val storeMonths = enteredMonths?.takeIf { monthsWasUser || it != current.months }
        return if (storeKm == null && storeMonths == null) OverrideChange.None
        else OverrideChange.Set(storeKm, storeMonths)
    }
}
