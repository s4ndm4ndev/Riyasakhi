package com.rhythmcoders.riyasakhi.domain

import com.rhythmcoders.riyasakhi.data.catalog.Catalog
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRule
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.UserRuleOverride

/**
 * Sources that the app itself writes are stored as tokens (starting with "@") and turned into text in the
 * rider's language by the UI (see sourceRes). Anything else is a real citation from the catalog (a manual,
 * a product page) and is shown as written.
 */
const val SOURCE_USER_SETTING = "@user_setting"
const val SOURCE_GENERIC_OIL = "@generic_oil"
const val SOURCE_LOCAL_PRACTICE = "@local_practice"

const val ENGINE_OIL_KEY = "engine_oil"

/**
 * The interval that applies to one bike + item. [km] and [months] are resolved independently;
 * either may be null (that dimension is ignored). [verified] is false if any contributing
 * number comes from an unverified catalog rule (the UI shows "Not yet verified").
 */
data class EffectiveInterval(
    val itemKey: String,
    val kind: ItemKind,
    val km: Int?,
    val months: Int?,
    val kmSource: String?,
    val monthsSource: String?,
    val verified: Boolean,
) {
    /** Human-readable source, combining the km and months sources when they differ. */
    val source: String
        get() = listOfNotNull(kmSource, monthsSource).distinct().joinToString("; ")
}

object IntervalEngine {

    /** Intervals for every item that applies to this bike and has at least one number. */
    fun resolveAll(
        catalog: Catalog,
        bike: Bike,
        overrides: List<UserRuleOverride>,
    ): List<EffectiveInterval> = catalog.items.mapNotNull { item ->
        resolve(catalog, bike, item.key, overrides.firstOrNull { it.itemKey == item.key })
    }

    /** Null means: item does not apply to this vehicle type, or no interval is known (hidden). */
    fun resolve(
        catalog: Catalog,
        bike: Bike,
        itemKey: String,
        override: UserRuleOverride?,
    ): EffectiveInterval? {
        val item = catalog.item(itemKey) ?: return null
        if (bike.type !in item.appliesTo) return null

        val (rule, ruleVerified) = findRule(catalog, bike, itemKey)
        val city = bike.conditions == RidingConditions.SRI_LANKAN_CITY

        fun pick(user: Int?, local: Int?, factory: Int?): Pick? = when {
            user != null -> Pick(user, SOURCE_USER_SETTING, verified = true)
            rule == null -> null
            city && local != null -> Pick(local, catalog.localPracticeSource, ruleVerified)
            factory != null -> Pick(factory, rule.source, ruleVerified)
            else -> null
        }

        var km = pick(override?.intervalKm, rule?.localKm, rule?.factoryKm)
        val months = pick(override?.intervalMonths, rule?.localMonths, rule?.factoryMonths)

        // Engine oil can never go past what the oil itself is rated for (unless the user said so).
        if (itemKey == ENGINE_OIL_KEY && km?.source != SOURCE_USER_SETTING) {
            val oil = oilLimit(catalog, bike)
            if (oil != null && (km == null || oil.value < km.value)) km = oil
        }

        if (km == null && months == null) return null
        return EffectiveInterval(
            itemKey = itemKey,
            kind = item.kind,
            km = km?.value,
            months = months?.value,
            kmSource = km?.source,
            monthsSource = months?.source,
            verified = (km?.verified ?: true) && (months?.verified ?: true),
        )
    }

    private fun oilLimit(catalog: Catalog, bike: Bike): Pick? {
        catalog.oilProduct(bike.oilProductId)?.let {
            return Pick(it.ratedKm, it.source, verified = true)
        }
        val generic = catalog.genericOilLimitsKm[bike.oilType] ?: return null
        return Pick(generic, catalog.genericOilSource, verified = true)
    }

    /** Model rule if the bike's model has one for this item, otherwise the generic rule for its type. */
    private fun findRule(catalog: Catalog, bike: Bike, itemKey: String): Pair<CatalogRule?, Boolean> {
        val model = catalog.model(bike.modelKey)
        model?.rules?.firstOrNull { it.item == itemKey }?.let { return it to model.verified }
        val generic = catalog.genericFor(bike.type)
        val rule = generic?.rules?.firstOrNull { it.item == itemKey }
        return rule to (generic?.verified ?: false)
    }

    private data class Pick(val value: Int, val source: String, val verified: Boolean)
}
