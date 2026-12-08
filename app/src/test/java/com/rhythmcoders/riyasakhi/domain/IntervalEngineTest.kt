package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.TestData
import com.rhythmcoders.riyasakhi.TestData.bike
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalEngineTest {
    private val catalog = TestData.catalog

    private fun resolve(b: com.rhythmcoders.riyasakhi.data.model.Bike, item: String, o: UserRuleOverride? = null) =
        IntervalEngine.resolve(catalog, b, item, o)

    @Test fun modelRuleUsesFactoryValuesOutsideCity() {
        val r = resolve(bike(modelKey = "test_model"), "engine_oil")!!
        assertEquals(4000, r.km)
        assertEquals(6, r.months)
        assertEquals("test factory source", r.source)
        assertTrue(r.verified)
    }

    @Test fun cityConditionsUseLocalValuesAndSource() {
        val r = resolve(bike(modelKey = "test_model", conditions = RidingConditions.SRI_LANKAN_CITY), "engine_oil")!!
        assertEquals(2500, r.km)
        assertEquals(4, r.months)
        assertEquals("test local source", r.source)
    }

    @Test fun cityFallsBackToFactoryWhenNoLocalValue() {
        val r = resolve(bike(modelKey = "test_model", conditions = RidingConditions.SRI_LANKAN_CITY), "brakes")!!
        assertEquals(6000, r.km)
        assertNull(r.months)
        assertEquals("test factory source", r.source)
    }

    @Test fun unknownModelUsesGenericRuleForType() {
        val r = resolve(bike(modelKey = null), "engine_oil")!!
        assertEquals(3500, r.km)
        assertEquals("test generic scooter", r.source)
    }

    @Test fun modelWithoutRuleForItemFallsBackToGeneric() {
        val r = resolve(bike(modelKey = "test_model"), "air_filter")!!
        assertEquals(12, r.months)
        assertNull(r.km)
    }

    @Test fun userOverrideWinsAndIsLabelled() {
        val o = UserRuleOverride(1, "engine_oil", intervalKm = 1500, intervalMonths = null)
        val r = resolve(bike(modelKey = "test_model"), "engine_oil", o)!!
        assertEquals(1500, r.km)
        assertEquals(6, r.months) // not overridden, so still from the model
        assertEquals("$SOURCE_USER_SETTING; test factory source", r.source)
    }

    @Test fun userOverrideIsNotCappedByOilLimit() {
        val o = UserRuleOverride(1, "engine_oil", intervalKm = 9000, intervalMonths = null)
        val r = resolve(bike(oilType = OilType.MINERAL), "engine_oil", o)!!
        assertEquals(9000, r.km)
    }

    @Test fun oilLimitWinsWhenLowerThanBase() {
        // base 4000, mineral oil limit 2000
        val r = resolve(bike(modelKey = "test_model", oilType = OilType.MINERAL), "engine_oil")!!
        assertEquals(2000, r.km)
        assertEquals("test generic oil source", r.kmSource)
        assertEquals("test factory source", r.monthsSource)
    }

    @Test fun baseWinsWhenLowerThanOilLimit() {
        // base 4000, fully synthetic limit 5000
        val r = resolve(bike(modelKey = "test_model", oilType = OilType.FULLY_SYNTHETIC), "engine_oil")!!
        assertEquals(4000, r.km)
        assertEquals("test factory source", r.kmSource)
    }

    @Test fun oilProductRatingReplacesGenericLimit() {
        // product rated 6000 > base 4000 -> base wins; with a bigger base the product shows up
        val b = bike(modelKey = null, oilProductId = "test_oil", oilType = OilType.MINERAL)
        val r = resolve(b, "engine_oil")!!
        assertEquals(3500, r.km) // generic scooter 3500 < product 6000 (the mineral 2000 limit is ignored)
        val tight = catalog.copy(generic = catalog.generic.map {
            it.copy(rules = it.rules.map { rule -> if (rule.item == "engine_oil") rule.copy(factoryKm = 9000) else rule })
        })
        val r2 = IntervalEngine.resolve(tight, b, "engine_oil", null)!!
        assertEquals(6000, r2.km)
        assertEquals("test product source", r2.kmSource)
    }

    @Test fun engineOilWithNoBaseNumberUsesOilLimitAlone() {
        val noBase = catalog.copy(generic = catalog.generic.map {
            it.copy(rules = it.rules.filterNot { rule -> rule.item == "engine_oil" })
        })
        val r = IntervalEngine.resolve(noBase, bike(oilType = OilType.SEMI_SYNTHETIC), "engine_oil", null)!!
        assertEquals(3000, r.km)
        assertNull(r.months)
        assertEquals("test generic oil source", r.source)
    }

    @Test fun itemWithNoNumbersIsHidden() {
        assertNull(resolve(bike(type = VehicleType.MOTORCYCLE), "air_filter")) // placeholder rule, all null
    }

    @Test fun itemNotApplicableToTypeIsHidden() {
        assertNull(resolve(bike(type = VehicleType.SCOOTER), "chain"))
        assertNotNull(resolve(bike(type = VehicleType.MOTORCYCLE), "chain"))
    }

    @Test fun unknownItemIsHidden() {
        assertNull(resolve(bike(), "nope"))
    }

    @Test fun unverifiedModelMarksIntervalUnverified() {
        val r = resolve(bike(modelKey = "unverified_model"), "air_filter")!!
        assertFalse(r.verified)
    }

    @Test fun unverifiedGenericMarksIntervalUnverified() {
        val r = resolve(bike(type = VehicleType.MOTORCYCLE), "chain")!!
        assertFalse(r.verified)
    }

    @Test fun resolveAllSkipsHiddenItems() {
        val keys = IntervalEngine.resolveAll(catalog, bike(type = VehicleType.MOTORCYCLE), emptyList()).map { it.itemKey }
        assertEquals(listOf("engine_oil", "chain"), keys) // engine_oil via generic oil limit only
    }
}
