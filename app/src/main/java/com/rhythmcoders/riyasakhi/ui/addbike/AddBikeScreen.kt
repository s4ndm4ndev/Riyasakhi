package com.rhythmcoders.riyasakhi.ui.addbike

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBikeScreen(onClose: () -> Unit, onSaved: () -> Unit, onLimitReached: () -> Unit) {
    val container = rememberContainer()
    val vm: AddBikeViewModel = viewModel(
        factory = viewModelFactory { initializer { AddBikeViewModel(container.bikes, container.catalog, container.pro, createSavedStateHandle()) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(state.saved) { if (state.saved) onSaved() }
    LaunchedEffect(state.limitReached) { if (state.limitReached) onLimitReached() }
    BackHandler { if (!vm.back()) onClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.add_bike_title)) },
                navigationIcon = {
                    IconButton(onClick = { if (!vm.back()) onClose() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Text(
                stringResource(R.string.add_bike_step, state.stepNumber, ADD_BIKE_STEPS),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            when (state.step) {
                AddBikeStep.NICKNAME -> NicknameStep(state, vm)
                AddBikeStep.TYPE -> TypeStep(vm)
                AddBikeStep.MODEL -> ModelStep(state, vm)
                AddBikeStep.DETAILS -> DetailsStep(state, vm)
            }
        }
    }
}

@Composable
private fun StepTitle(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 8.dp).semantics { heading() })

@Composable
private fun NicknameStep(state: AddBikeState, vm: AddBikeViewModel) {
    StepTitle(stringResource(R.string.add_bike_nickname_title))
    // Text typed with a letter keyboard must live in local Compose state: round-tripping it through
    // a StateFlow lags behind the keyboard and drops characters.
    var nickname by rememberSaveable { mutableStateOf(state.nickname) }
    OutlinedTextField(
        value = nickname,
        onValueChange = { nickname = it.take(30); vm.setNickname(nickname) },
        label = { Text(stringResource(R.string.add_bike_nickname_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        onClick = vm::nextFromNickname,
        enabled = state.canContinueFromNickname,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.action_next)) }
}

@Composable
private fun TypeStep(vm: AddBikeViewModel) {
    StepTitle(stringResource(R.string.add_bike_type_title))
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { vm.chooseType(VehicleType.SCOOTER) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        ) { Text(stringResource(R.string.vehicle_scooter), style = MaterialTheme.typography.titleLarge) }
        Button(
            onClick = { vm.chooseType(VehicleType.MOTORCYCLE) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        ) { Text(stringResource(R.string.vehicle_motorcycle), style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun ColumnScope.ModelStep(state: AddBikeState, vm: AddBikeViewModel) {
    StepTitle(stringResource(R.string.add_bike_model_title))
    var query by rememberSaveable { mutableStateOf(state.query) }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it; vm.setQuery(it) },
        label = { Text(stringResource(R.string.add_bike_model_search)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    LazyColumn(Modifier.weight(1f)) {
        items(state.visibleModels, key = { it.key }) { model ->
            Text(
                "${model.make} ${model.model}",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { vm.chooseModel(model.key) }
                    .heightIn(min = 56.dp)
                    .padding(vertical = 16.dp),
            )
            HorizontalDivider()
        }
    }
    OutlinedButton(
        onClick = { vm.chooseModel(null) },
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.add_bike_model_not_listed)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailsStep(state: AddBikeState, vm: AddBikeViewModel) {
    var showDatePicker by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StepTitle(stringResource(R.string.add_bike_odometer_title))
        OutlinedTextField(
            value = state.odometer,
            onValueChange = vm::setOdometer,
            label = { Text(stringResource(R.string.add_bike_odometer_label)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(stringResource(R.string.add_bike_oil_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        listOf(
            OilType.MINERAL to R.string.oil_mineral,
            OilType.SEMI_SYNTHETIC to R.string.oil_semi_synthetic,
            OilType.FULLY_SYNTHETIC to R.string.oil_fully_synthetic,
            OilType.UNKNOWN to R.string.oil_unknown,
        ).forEach { (type, label) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .selectable(selected = state.oilType == type, role = Role.RadioButton, onClick = { vm.setOilType(type) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = state.oilType == type, onClick = null)
                Text(stringResource(label), modifier = Modifier.padding(start = 12.dp))
            }
        }

        OutlinedTextField(
            value = state.lastOilKm,
            onValueChange = vm::setLastOilKm,
            label = { Text(stringResource(R.string.add_bike_last_oil_label)) },
            isError = state.lastOilError,
            supportingText = if (state.lastOilError) {
                { Text(stringResource(R.string.add_bike_last_oil_error)) }
            } else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        if (state.lastOilKm.isNotEmpty()) {
            val shown = state.lastOilDate ?: LocalDate.now()
            val dateText = DateFormat.getDateInstance().format(Date.from(shown.atStartOfDay(ZoneId.systemDefault()).toInstant()))
            TextButton(onClick = { showDatePicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.add_bike_last_oil_date, dateText))
            }
        }

        Button(
            onClick = vm::save,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.add_bike_save)) }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (state.lastOilDate ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        vm.setLastOilDate(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}
