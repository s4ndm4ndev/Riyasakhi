package com.rhythmcoders.riyasakhi.ui.odometer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.ui.common.formatKm
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OdometerScreen(bikeId: Long, onClose: () -> Unit) {
    val container = rememberContainer()
    val vm: OdometerViewModel = viewModel(
        factory = viewModelFactory { initializer { OdometerViewModel(bikeId, container.bikes, container.odometer) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }

    LaunchedEffect(state.done) { if (state.done) onClose() }
    // Keyboard up straight away so entry takes seconds.
    LaunchedEffect(state.loaded) { if (state.loaded) runCatching { focus.requestFocus() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.odometer_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(state.nickname, style = MaterialTheme.typography.titleLarge)
            if (state.editingLatest) Text(stringResource(R.string.odometer_fixing_last), style = MaterialTheme.typography.labelLarge)

            OutlinedTextField(
                value = state.text,
                onValueChange = vm::setText,
                label = { Text(stringResource(R.string.odometer_field_label)) },
                suffix = { Text(stringResource(R.string.km_unit)) },
                isError = state.invalid,
                supportingText = if (state.invalid) {
                    { Text(stringResource(R.string.odometer_invalid)) }
                } else null,
                textStyle = TextStyle(fontSize = 40.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { vm.save() }),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = state.refuelled, role = Role.Switch, onValueChange = vm::setRefuelled),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.odometer_refuelled), modifier = Modifier.weight(1f))
                Switch(checked = state.refuelled, onCheckedChange = null)
            }

            Button(onClick = vm::save, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                Text(stringResource(R.string.odometer_save), style = MaterialTheme.typography.titleLarge)
            }

            if (state.hasReading && !state.editingLatest) {
                TextButton(onClick = vm::startFixingLatest, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.odometer_fix_last))
                }
            }
        }
    }

    when (val dialog = state.dialog) {
        is OdometerDialog.Lower -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.odometer_lower_title)) },
            text = {
                Text(
                    stringResource(
                        if (dialog.canReset) R.string.odometer_lower_body else R.string.odometer_lower_body_edit,
                        formatKm(dialog.previousKm),
                    ),
                )
            },
            confirmButton = {
                if (dialog.canReset) {
                    TextButton(onClick = { vm.confirmReset(dialog.enteredKm) }) {
                        Text(stringResource(R.string.odometer_lower_replaced))
                    }
                }
            },
            dismissButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.odometer_edit_number)) } },
        )

        is OdometerDialog.Jump -> AlertDialog(
            onDismissRequest = vm::dismissDialog,
            title = { Text(stringResource(R.string.odometer_jump_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.odometer_jump_body, formatKm(dialog.enteredKm)))
                    dialog.suggestedKm?.let {
                        Text(stringResource(R.string.odometer_jump_suggest, formatKm(it)))
                    }
                }
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    dialog.suggestedKm?.let {
                        TextButton(onClick = { vm.confirm(it) }) {
                            Text(stringResource(R.string.odometer_jump_use_suggested, formatKm(it)))
                        }
                    }
                    TextButton(onClick = { vm.confirm(dialog.enteredKm) }) {
                        Text(stringResource(R.string.odometer_jump_keep, formatKm(dialog.enteredKm)))
                    }
                }
            },
            dismissButton = { TextButton(onClick = vm::dismissDialog) { Text(stringResource(R.string.odometer_edit_number)) } },
        )

        null -> Unit
    }
}
