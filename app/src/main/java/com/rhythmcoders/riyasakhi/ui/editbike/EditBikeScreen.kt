package com.rhythmcoders.riyasakhi.ui.editbike

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditBikeScreen(bikeId: Long, onBack: () -> Unit, onDeleted: () -> Unit) {
    val container = rememberContainer()
    val vm: EditBikeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                EditBikeViewModel(bikeId, container.bikes, container.odometer, container.documents.photos, container.catalog)
            }
        },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) { if (state.saved) onBack() }
    LaunchedEffect(state.deleted) { if (state.deleted) onDeleted() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_bike_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        EditBikeForm(state, vm, Modifier.padding(padding))
    }
}

@Composable
private fun EditBikeForm(state: EditBikeState, vm: EditBikeViewModel, modifier: Modifier) {
    // Typed text lives in local state (a StateFlow round trip drops letters on some keyboards).
    var nickname by rememberSaveable { mutableStateOf(state.nickname) }
    var showModels by rememberSaveable { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it.take(30); vm.setNickname(nickname) },
            label = { Text(stringResource(R.string.add_bike_nickname_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle(stringResource(R.string.add_bike_type_title))
        Choice(state.type == VehicleType.SCOOTER, stringResource(R.string.vehicle_scooter)) { vm.setType(VehicleType.SCOOTER) }
        Choice(state.type == VehicleType.MOTORCYCLE, stringResource(R.string.vehicle_motorcycle)) { vm.setType(VehicleType.MOTORCYCLE) }

        SectionTitle(stringResource(R.string.add_bike_model_title))
        OutlinedButton(onClick = { showModels = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(state.model?.let { "${it.make} ${it.model}" } ?: stringResource(R.string.add_bike_model_not_listed))
        }

        SectionTitle(stringResource(R.string.add_bike_oil_title))
        Choice(state.oilType == OilType.MINERAL, stringResource(R.string.oil_mineral)) { vm.setOilType(OilType.MINERAL) }
        Choice(state.oilType == OilType.SEMI_SYNTHETIC, stringResource(R.string.oil_semi_synthetic)) { vm.setOilType(OilType.SEMI_SYNTHETIC) }
        Choice(state.oilType == OilType.FULLY_SYNTHETIC, stringResource(R.string.oil_fully_synthetic)) { vm.setOilType(OilType.FULLY_SYNTHETIC) }
        Choice(state.oilType == OilType.UNKNOWN, stringResource(R.string.oil_unknown)) { vm.setOilType(OilType.UNKNOWN) }

        SectionTitle(stringResource(R.string.edit_bike_conditions))
        Choice(state.conditions == RidingConditions.SRI_LANKAN_CITY, stringResource(R.string.conditions_city)) {
            vm.setConditions(RidingConditions.SRI_LANKAN_CITY)
        }
        Choice(state.conditions == RidingConditions.NORMAL_MANUFACTURER, stringResource(R.string.conditions_normal)) {
            vm.setConditions(RidingConditions.NORMAL_MANUFACTURER)
        }

        OutlinedTextField(
            value = state.startKm,
            onValueChange = vm::setStartKm,
            label = { Text(stringResource(R.string.edit_bike_start_km)) },
            isError = state.startKmError,
            supportingText = {
                Text(stringResource(if (state.startKmError) R.string.edit_bike_start_km_error else R.string.edit_bike_start_km_hint))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        Button(onClick = vm::save, enabled = state.canSave, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(stringResource(R.string.action_save))
        }
        TextButton(onClick = { showDelete = true }, modifier = Modifier.heightIn(min = 48.dp).padding(bottom = 16.dp)) {
            Text(stringResource(R.string.edit_bike_delete), color = MaterialTheme.colorScheme.error)
        }
    }

    if (showModels) {
        ModelPicker(state, onPick = { vm.setModel(it); showModels = false }, onDismiss = { showModels = false })
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text(stringResource(R.string.edit_bike_delete_title, state.nickname)) },
            text = { Text(stringResource(R.string.edit_bike_delete_body)) },
            confirmButton = {
                TextButton(onClick = { showDelete = false; vm.delete() }) { Text(stringResource(R.string.edit_bike_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun ModelPicker(state: EditBikeState, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val shown = state.models.filter { "${it.make} ${it.model}".contains(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_bike_model_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.add_bike_model_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(shown, key = { it.key }) { model ->
                        Text(
                            "${model.make} ${model.model}",
                            modifier = Modifier.fillMaxWidth().clickable { onPick(model.key) }.padding(vertical = 14.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(R.string.add_bike_model_not_listed)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SectionTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
)

@Composable
private fun Choice(selected: Boolean, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 12.dp))
    }
}
