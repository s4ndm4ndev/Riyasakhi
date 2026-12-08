package com.rhythmcoders.riyasakhi.data.catalog

import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import kotlinx.serialization.Serializable

/** Shape of assets/catalog.json. Intervals are null until the developer fills them from manuals. */
@Serializable
data class Catalog(
    val version: Int,
    val items: List<CatalogItem>,
    val genericOilLimitsKm: Map<OilType, Int>,
    val genericOilSource: String,
    val localPracticeSource: String,
    val models: List<CatalogModel>,
    val generic: List<GenericRules>,
    val oilProducts: List<OilProduct>,
) {
    fun item(key: String): CatalogItem? = items.firstOrNull { it.key == key }
    fun model(key: String?): CatalogModel? = key?.let { k -> models.firstOrNull { it.key == k } }
    fun genericFor(type: VehicleType): GenericRules? = generic.firstOrNull { it.type == type }
    fun oilProduct(id: String?): OilProduct? = id?.let { i -> oilProducts.firstOrNull { it.id == i } }
}

@Serializable
data class CatalogItem(val key: String, val kind: ItemKind, val appliesTo: List<VehicleType>)

@Serializable
data class CatalogRule(
    val item: String,
    val factoryKm: Int? = null,
    val factoryMonths: Int? = null,
    val localKm: Int? = null,
    val localMonths: Int? = null,
    val source: String,
)

@Serializable
data class CatalogModel(
    val key: String,
    val make: String,
    val model: String,
    val type: VehicleType,
    val verified: Boolean = false,
    val rules: List<CatalogRule>,
)

@Serializable
data class GenericRules(
    val type: VehicleType,
    val verified: Boolean = false,
    val rules: List<CatalogRule>,
)

@Serializable
data class OilProduct(
    val id: String,
    val name: String,
    val oilType: OilType,
    val ratedKm: Int,
    val source: String,
)
