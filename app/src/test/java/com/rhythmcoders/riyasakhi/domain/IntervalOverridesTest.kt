package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.model.ItemKind
import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalOverridesTest {
    private fun interval(km: Int? = 2000, months: Int? = 6, kmUser: Boolean = false, monthsUser: Boolean = false) =
        EffectiveInterval(
            "engine_oil", ItemKind.REPLACE, km, months,
            kmSource = if (km == null) null else if (kmUser) SOURCE_USER_SETTING else "factory",
            monthsSource = if (months == null) null else if (monthsUser) SOURCE_USER_SETTING else "factory",
            verified = true,
        )

    @Test fun savingUntouchedDefaultsStoresNothing() {
        assertEquals(OverrideChange.None, IntervalOverrides.decide(interval(), 2000, 6))
    }

    @Test fun changingOnlyKmStoresOnlyKm() {
        assertEquals(OverrideChange.Set(1500, null), IntervalOverrides.decide(interval(), 1500, 6))
    }

    @Test fun changingBothStoresBoth() {
        assertEquals(OverrideChange.Set(1500, 3), IntervalOverrides.decide(interval(), 1500, 3))
    }

    @Test fun emptyBoxesWithNoOverrideDoNothing() {
        assertEquals(OverrideChange.None, IntervalOverrides.decide(interval(), null, null))
        assertEquals(OverrideChange.None, IntervalOverrides.decide(interval(), 0, 0))
    }

    @Test fun emptyBoxesClearAnExistingOverride() {
        assertEquals(OverrideChange.Clear, IntervalOverrides.decide(interval(kmUser = true), null, null))
    }

    @Test fun existingUserValueIsKeptEvenIfUnchanged() {
        assertEquals(OverrideChange.Set(1500, null), IntervalOverrides.decide(interval(km = 1500, kmUser = true), 1500, 6))
    }

    @Test fun addingKmWhereOnlyMonthsExists() {
        val monthsOnly = interval(km = null, months = 12)
        assertEquals(OverrideChange.Set(3000, null), IntervalOverrides.decide(monthsOnly, 3000, 12))
    }
}
