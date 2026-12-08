package com.rhythmcoders.riyasakhi.ui

import com.rhythmcoders.riyasakhi.TestData
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.ui.addbike.AddBikeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AddBikeStateTest {
    @Test fun nicknameMustNotBeBlank() {
        assertFalse(AddBikeState(nickname = "   ").canContinueFromNickname)
        assertTrue(AddBikeState(nickname = "Red Dio").canContinueFromNickname)
    }

    @Test fun cannotSaveWithoutOdometer() {
        assertFalse(AddBikeState(odometer = "").canSave)
        assertTrue(AddBikeState(odometer = "12000").canSave)
    }

    @Test fun lastOilChangeCannotBeAboveOdometer() {
        val bad = AddBikeState(odometer = "12000", lastOilKm = "12001")
        assertTrue(bad.lastOilError)
        assertFalse(bad.canSave)
        assertTrue(AddBikeState(odometer = "12000", lastOilKm = "12000").canSave)
        assertTrue(AddBikeState(odometer = "12000", lastOilKm = "").canSave) // optional
    }

    @Test fun modelListFiltersByTypeAndSearch() {
        val models = TestData.catalog.models // test_model + unverified_model, both scooters
        val s = AddBikeState(type = VehicleType.SCOOTER, allModels = models)
        assertEquals(2, s.visibleModels.size)
        assertEquals(1, s.copy(query = "two").visibleModels.size)
        assertEquals(0, s.copy(type = VehicleType.MOTORCYCLE).visibleModels.size)
    }
}
