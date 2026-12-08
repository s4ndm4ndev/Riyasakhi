package com.rhythmcoders.riyasakhi.data.model

import kotlinx.serialization.Serializable

// Serializable because the catalog JSON uses VehicleType, OilType and ItemKind.

@Serializable
enum class VehicleType { SCOOTER, MOTORCYCLE }

@Serializable
enum class OilType { MINERAL, SEMI_SYNTHETIC, FULLY_SYNTHETIC, UNKNOWN }

enum class RidingConditions { SRI_LANKAN_CITY, NORMAL_MANUFACTURER }

@Serializable
enum class ItemKind { REPLACE, CHECK }

enum class ReadingSource { MANUAL, REFUEL, BASELINE }

enum class DocType { REVENUE_LICENCE, INSURANCE, EMISSION_TEST, DRIVING_LICENCE, OTHER }

/** Stored by name, so on disk it is the same "REPLACED" / "CHECKED_OK" text the brief describes. */
enum class ServiceOutcome { REPLACED, CHECKED_OK }
