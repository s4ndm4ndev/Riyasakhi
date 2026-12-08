package com.rhythmcoders.riyasakhi.ui.debug

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.RiyasakhiApp
import com.rhythmcoders.riyasakhi.data.catalog.Catalog
import com.rhythmcoders.riyasakhi.data.catalog.CatalogValidator
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.domain.BikeStatusCalculator
import com.rhythmcoders.riyasakhi.domain.ItemState
import java.time.Instant
import java.time.LocalDate

private class DebugData(val catalog: Catalog, val errors: List<String>, val states: List<ItemState>)

/** Phase 1 only: shows catalog validation and the engine output for a made-up bike. Debug builds only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugScreen() {
    val container = (LocalContext.current.applicationContext as RiyasakhiApp).container
    val data by produceState<DebugData?>(null) {
        val catalog = container.catalog.get()
        val today = LocalDate.now()
        val sample = Bike(
            nickname = "sample", modelKey = null, type = VehicleType.SCOOTER, oilType = OilType.UNKNOWN,
            oilProductId = null, baselineKm = 10_000, baselineDate = today.minusMonths(2),
            createdAt = Instant.now(),
        )
        val states = BikeStatusCalculator.compute(catalog, sample, null, emptyList(), emptyList(), today)
        value = DebugData(catalog, CatalogValidator.validate(catalog), states)
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.debug_title)) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        ) {
            val d = data
            if (d == null) {
                Text(stringResource(R.string.debug_loading))
            } else {
                Text(stringResource(R.string.debug_catalog_summary, d.catalog.models.size, d.catalog.items.size))
                Text(stringResource(R.string.debug_validation_problems, d.errors.size))
                Text(
                    stringResource(R.string.debug_sample_header),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
                if (d.states.isEmpty()) Text(stringResource(R.string.debug_no_items))
                d.states.forEach { s ->
                    val i = s.interval
                    Text(
                        stringResource(
                            R.string.debug_item_line,
                            i.itemKey, i.km?.toString() ?: "-", i.months?.toString() ?: "-",
                            s.status.status.name, i.source,
                        ),
                    )
                    if (!i.verified) Text(stringResource(R.string.not_verified))
                }
            }
        }
    }
}
