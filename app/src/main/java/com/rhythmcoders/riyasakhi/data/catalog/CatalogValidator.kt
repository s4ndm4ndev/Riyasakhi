package com.rhythmcoders.riyasakhi.data.catalog

import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType

/** Placeholder text used while a rule has no real source yet. */
const val SOURCE_TODO = "TODO"

object CatalogValidator {

    /** Returns human-readable problems; an empty list means the catalog is valid. */
    fun validate(catalog: Catalog): List<String> {
        val errors = mutableListOf<String>()

        if (catalog.version <= 0) errors += "version must be positive"
        if (catalog.genericOilSource.isBlank()) errors += "genericOilSource is blank"
        if (catalog.localPracticeSource.isBlank()) errors += "localPracticeSource is blank"
        errors += duplicates("item key", catalog.items.map { it.key })
        errors += duplicates("model key", catalog.models.map { it.key })
        errors += duplicates("oil product id", catalog.oilProducts.map { it.id })

        for (type in OilType.entries) {
            val limit = catalog.genericOilLimitsKm[type]
            if (limit == null) errors += "genericOilLimitsKm missing $type"
            else if (limit <= 0) errors += "genericOilLimitsKm $type must be positive"
        }

        for (product in catalog.oilProducts) {
            if (product.ratedKm <= 0) errors += "oil product ${product.id}: ratedKm must be positive"
            if (product.source.isBlank() || product.source == SOURCE_TODO) {
                errors += "oil product ${product.id}: needs a real source"
            }
        }

        for (model in catalog.models) {
            errors += validateRules("model ${model.key}", model.type, model.verified, model.rules, catalog)
        }
        for (generic in catalog.generic) {
            errors += validateRules("generic ${generic.type}", generic.type, generic.verified, generic.rules, catalog)
        }
        for (type in VehicleType.entries) {
            if (catalog.genericFor(type) == null) errors += "no generic rules for $type"
        }
        return errors
    }

    private fun validateRules(
        owner: String,
        type: VehicleType,
        verified: Boolean,
        rules: List<CatalogRule>,
        catalog: Catalog,
    ): List<String> {
        val errors = mutableListOf<String>()
        errors += duplicates("$owner: rule for item", rules.map { it.item })
        for (rule in rules) {
            val where = "$owner/${rule.item}"
            val item = catalog.item(rule.item)
            if (item == null) errors += "$where: unknown item"
            else if (type !in item.appliesTo) errors += "$where: item does not apply to $type"

            val numbers = listOf(rule.factoryKm, rule.factoryMonths, rule.localKm, rule.localMonths)
            if (numbers.any { it != null && it <= 0 }) errors += "$where: intervals must be positive"
            if (rule.source.isBlank()) errors += "$where: source is blank"
            if (verified && rule.source == SOURCE_TODO) errors += "$where: verified but source is TODO"
            if (verified && numbers.all { it == null }) errors += "$where: verified but has no interval"
        }
        return errors
    }

    private fun duplicates(label: String, values: List<String>): List<String> =
        values.groupBy { it }.filter { it.value.size > 1 }.map { "duplicate $label: ${it.key}" }
}
