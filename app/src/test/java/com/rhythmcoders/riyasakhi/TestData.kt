package com.rhythmcoders.riyasakhi

import com.rhythmcoders.riyasakhi.data.catalog.Catalog
import com.rhythmcoders.riyasakhi.data.catalog.CatalogItem
import com.rhythmcoders.riyasakhi.data.catalog.CatalogModel
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRule
import com.rhythmcoders.riyasakhi.data.catalog.GenericRules
import com.rhythmcoders.riyasakhi.data.catalog.OilProduct
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import java.time.Instant
import java.time.LocalDate

/** Made-up numbers used ONLY to test the engine. They never ship in assets/catalog.json. */
object TestData {
    val today: LocalDate = LocalDate.of(2026, 6, 1)

    fun rule(
        item: String,
        factoryKm: Int? = null,
        factoryMonths: Int? = null,
        localKm: Int? = null,
        localMonths: Int? = null,
        source: String = "test factory source",
    ) = CatalogRule(item, factoryKm, factoryMonths, localKm, localMonths, source)

    val catalog = Catalog(
        version = 1,
        items = listOf(
            CatalogItem("engine_oil", ItemKind.REPLACE, listOf(VehicleType.SCOOTER, VehicleType.MOTORCYCLE)),
            CatalogItem("air_filter", ItemKind.REPLACE, listOf(VehicleType.SCOOTER, VehicleType.MOTORCYCLE)),
            CatalogItem("brakes", ItemKind.CHECK, listOf(VehicleType.SCOOTER, VehicleType.MOTORCYCLE)),
            CatalogItem("chain", ItemKind.CHECK, listOf(VehicleType.MOTORCYCLE)),
        ),
        genericOilLimitsKm = mapOf(
            OilType.MINERAL to 2000, OilType.SEMI_SYNTHETIC to 3000,
            OilType.FULLY_SYNTHETIC to 5000, OilType.UNKNOWN to 2000,
        ),
        genericOilSource = "test generic oil source",
        localPracticeSource = "test local source",
        models = listOf(
            CatalogModel(
                key = "test_model", make = "Test", model = "One", type = VehicleType.SCOOTER, verified = true,
                rules = listOf(
                    rule("engine_oil", factoryKm = 4000, factoryMonths = 6, localKm = 2500, localMonths = 4),
                    rule("brakes", factoryKm = 6000), // no months
                ),
            ),
            CatalogModel(
                key = "unverified_model", make = "Test", model = "Two", type = VehicleType.SCOOTER, verified = false,
                rules = listOf(rule("air_filter", factoryKm = 8000)),
            ),
        ),
        generic = listOf(
            GenericRules(
                VehicleType.SCOOTER, verified = true,
                rules = listOf(rule("engine_oil", factoryKm = 3500, source = "test generic scooter"), rule("air_filter", factoryMonths = 12)),
            ),
            GenericRules(
                VehicleType.MOTORCYCLE, verified = false,
                rules = listOf(rule("chain", factoryKm = 1000), rule("air_filter")),
            ),
        ),
        oilProducts = listOf(OilProduct("test_oil", "Test Oil", OilType.SEMI_SYNTHETIC, 6000, "test product source")),
    )

    fun bike(
        modelKey: String? = null,
        type: VehicleType = VehicleType.SCOOTER,
        oilType: OilType = OilType.FULLY_SYNTHETIC,
        oilProductId: String? = null,
        conditions: RidingConditions = RidingConditions.NORMAL_MANUFACTURER,
        baselineKm: Int = 10_000,
        baselineDate: LocalDate = today,
        offset: Int = 0,
    ) = Bike(
        id = 1, nickname = "t", modelKey = modelKey, type = type, oilType = oilType,
        oilProductId = oilProductId, conditions = conditions, baselineKm = baselineKm,
        baselineDate = baselineDate, odometerOffsetKm = offset, createdAt = Instant.EPOCH,
    )
}
