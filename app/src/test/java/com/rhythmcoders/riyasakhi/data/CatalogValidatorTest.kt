package com.rhythmcoders.riyasakhi.data

import com.rhythmcoders.riyasakhi.TestData
import com.rhythmcoders.riyasakhi.data.catalog.Catalog
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.catalog.CatalogValidator
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogValidatorTest {

    /** The real shipped file must always be valid. */
    @Test fun shippedCatalogIsValid() {
        val file = File("src/main/assets/${CatalogRepository.ASSET_NAME}")
        val catalog = CatalogRepository.parse(file.readText())
        assertEquals(emptyList<String>(), CatalogValidator.validate(catalog))
    }

    @Test fun shippedCatalogHasNoInventedNumbers() {
        // Developer fills real values later and flips verified=true. Until then every rule
        // must be an unverified TODO placeholder (brief rule 2).
        val file = File("src/main/assets/${CatalogRepository.ASSET_NAME}")
        val catalog = CatalogRepository.parse(file.readText())
        val rules = catalog.models.flatMap { it.rules } + catalog.generic.flatMap { it.rules }
        val filled = rules.filter { it.source == "TODO" && listOf(it.factoryKm, it.factoryMonths, it.localKm, it.localMonths).any { n -> n != null } }
        assertEquals("TODO rules must not carry numbers", emptyList<Any>(), filled)
    }

    @Test fun testCatalogIsValid() {
        assertEquals(emptyList<String>(), CatalogValidator.validate(TestData.catalog))
    }

    private fun errors(c: Catalog) = CatalogValidator.validate(c)

    @Test fun verifiedRuleWithTodoSourceFails() {
        val c = TestData.catalog.let { cat ->
            cat.copy(models = cat.models.map {
                if (it.key == "test_model") it.copy(rules = it.rules.map { r -> r.copy(source = "TODO") }) else it
            })
        }
        assertTrue(errors(c).any { "verified but source is TODO" in it })
    }

    @Test fun unverifiedTodoRuleIsAllowed() {
        val c = TestData.catalog.let { cat ->
            cat.copy(models = cat.models.map {
                if (it.key == "unverified_model") it.copy(rules = it.rules.map { r -> r.copy(source = "TODO") }) else it
            })
        }
        assertEquals(emptyList<String>(), errors(c))
    }

    @Test fun nonPositiveIntervalFails() {
        val c = TestData.catalog.let { cat ->
            cat.copy(generic = cat.generic.map {
                if (it.type == VehicleType.SCOOTER) it.copy(rules = it.rules + TestData.rule("brakes", factoryKm = 0)) else it
            })
        }
        assertTrue(errors(c).any { "must be positive" in it })
    }

    @Test fun verifiedRuleWithoutAnyIntervalFails() {
        val c = TestData.catalog.let { cat ->
            cat.copy(models = cat.models.map {
                if (it.key == "test_model") it.copy(rules = it.rules + TestData.rule("air_filter")) else it
            })
        }
        assertTrue(errors(c).any { "no interval" in it })
    }

    @Test fun unknownItemAndWrongTypeFail() {
        val c = TestData.catalog.let { cat ->
            cat.copy(models = cat.models.map {
                if (it.key == "test_model") it.copy(rules = it.rules + TestData.rule("nope", factoryKm = 1) + TestData.rule("chain", factoryKm = 1)) else it
            })
        }
        val e = errors(c)
        assertTrue(e.any { "unknown item" in it })
        assertTrue(e.any { "does not apply" in it })
    }

    @Test fun duplicateModelKeyFails() {
        val c = TestData.catalog.let { it.copy(models = it.models + it.models.first()) }
        assertTrue(errors(c).any { "duplicate model key" in it })
    }

    @Test fun oilProductNeedsRealSource() {
        val c = TestData.catalog.let { it.copy(oilProducts = it.oilProducts.map { p -> p.copy(source = "TODO") }) }
        assertTrue(errors(c).any { "needs a real source" in it })
    }

    @Test fun missingGenericOilLimitFails() {
        val c = TestData.catalog.let { it.copy(genericOilLimitsKm = it.genericOilLimitsKm - com.rhythmcoders.riyasakhi.data.model.OilType.MINERAL) }
        assertTrue(errors(c).any { "missing MINERAL" in it })
    }
}
