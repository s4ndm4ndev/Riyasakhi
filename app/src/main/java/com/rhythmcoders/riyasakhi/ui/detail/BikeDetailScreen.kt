package com.rhythmcoders.riyasakhi.ui.detail

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.ItemKind
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import com.rhythmcoders.riyasakhi.domain.EffectiveInterval
import com.rhythmcoders.riyasakhi.domain.ItemState
import com.rhythmcoders.riyasakhi.ui.common.StatusBadge
import com.rhythmcoders.riyasakhi.ui.common.formatKm
import com.rhythmcoders.riyasakhi.ui.common.itemLabel
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import com.rhythmcoders.riyasakhi.ui.common.remainingText
import com.rhythmcoders.riyasakhi.ui.common.sourceLine
import com.rhythmcoders.riyasakhi.ui.common.sourceText
import com.rhythmcoders.riyasakhi.ui.common.statusColor

/** Which dialog is open: the item it is about. Stored by key so it survives recomposition. */
private enum class DialogKind { ACTIONS, SOURCE, INTERVAL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BikeDetailScreen(
    bikeId: Long,
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPro: () -> Unit,
    onEdit: () -> Unit,
) {
    val container = rememberContainer()
    val vm: BikeDetailViewModel = viewModel(
        factory = viewModelFactory { initializer { BikeDetailViewModel(bikeId, container.bikes, container.service, container.historyPdf) } },
    )
    val status by vm.status.collectAsStateWithLifecycle()
    val isPro by container.pro.isPro.collectAsStateWithLifecycle()
    val pdfSaved by vm.pdfSaved.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) vm.exportPdf(uri, resolver)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.refresh() }

    var dialogItem by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogKind by rememberSaveable { mutableStateOf(DialogKind.ACTIONS) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(status?.bike?.nickname.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit_bike_open))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_open))
                    }
                },
            )
        },
    ) { padding ->
        val s = status ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        stringResource(R.string.home_current_km, formatKm(s.currentKm)),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(onClick = onOpenHistory, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.detail_open_history), textAlign = TextAlign.Center)
                        }
                        FilledTonalButton(
                            onClick = {
                                // Pro feature: only the paywall is shown if it is not unlocked.
                                if (isPro) pdfLauncher.launch("${s.bike.nickname}-service-history.pdf") else onOpenPro()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(stringResource(R.string.pdf_export), textAlign = TextAlign.Center) }
                    }
                }
            }
            if (s.items.isEmpty()) item { Text(stringResource(R.string.home_nothing_due)) }
            items(s.items, key = { it.interval.itemKey }) { state ->
                ItemCard(
                    state,
                    onClick = { dialogItem = state.interval.itemKey; dialogKind = DialogKind.ACTIONS },
                    onSource = { dialogItem = state.interval.itemKey; dialogKind = DialogKind.SOURCE },
                )
            }
        }

        pdfSaved?.let { ok ->
            AlertDialog(
                onDismissRequest = vm::dismissPdfMessage,
                title = { Text(stringResource(if (ok) R.string.pdf_saved_title else R.string.backup_failed_title)) },
                text = { Text(stringResource(if (ok) R.string.pdf_saved_body else R.string.pdf_failed)) },
                confirmButton = { TextButton(onClick = vm::dismissPdfMessage) { Text(stringResource(R.string.action_ok)) } },
            )
        }

        val open = s.items.firstOrNull { it.interval.itemKey == dialogItem }
        if (open != null) {
            val close = { dialogItem = null }
            when (dialogKind) {
                DialogKind.ACTIONS -> ActionsDialog(
                    state = open,
                    onDismiss = close,
                    onLog = { outcome, cost, note -> vm.log(open.interval.itemKey, outcome, cost, note); close() },
                    onChangeInterval = { dialogKind = DialogKind.INTERVAL },
                )
                DialogKind.SOURCE -> SourceDialog(open.interval, onDismiss = close)
                DialogKind.INTERVAL -> IntervalDialog(
                    interval = open.interval,
                    onDismiss = close,
                    onSave = { km, months -> vm.changeInterval(open.interval, km, months); close() },
                    onReset = { vm.resetInterval(open.interval.itemKey); close() },
                )
            }
        }
    }
}

@Composable
private fun ItemCard(state: ItemState, onClick: () -> Unit, onSource: () -> Unit) {
    val i = state.interval
    val st = state.status
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(itemLabel(i.itemKey), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusBadge(st.status)
            }
            LinearProgressIndicator(
                progress = { st.progress.toFloat().coerceIn(0f, 1f) },
                color = statusColor(st.status),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(remainingText(state), style = MaterialTheme.typography.bodyLarge)
            Text(intervalSummary(i), style = MaterialTheme.typography.bodyMedium)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onSource),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.source_line, sourceLine(i)),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
            }
            if (!i.verified) Text(stringResource(R.string.not_verified), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** "Every 2,000 km or 6 months". */
@Composable
private fun intervalSummary(i: EffectiveInterval): String {
    val km = i.km?.let { stringResource(R.string.km_count, formatKm(it)) }
    val months = i.months?.let { pluralStringResource(R.plurals.months_count, it, it) }
    val joined = when {
        km != null && months != null -> stringResource(R.string.interval_or, km, months)
        else -> km ?: months ?: ""
    }
    return stringResource(R.string.interval_every, joined)
}

@Composable
private fun ActionsDialog(
    state: ItemState,
    onDismiss: () -> Unit,
    onLog: (ServiceOutcome, Int?, String?) -> Unit,
    onChangeInterval: () -> Unit,
) {
    var cost by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val isCheck = state.interval.kind == ItemKind.CHECK
    val costValue = cost.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(itemLabel(state.interval.itemKey)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = cost,
                    onValueChange = { cost = it.filter(Char::isDigit).take(7) },
                    label = { Text(stringResource(R.string.action_cost_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text(stringResource(R.string.action_note_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onChangeInterval, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_change_interval))
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                Button(
                    onClick = { onLog(ServiceOutcome.REPLACED, costValue, note) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(if (isCheck) R.string.action_replaced else R.string.action_done)) }
                if (isCheck) {
                    OutlinedButton(
                        onClick = { onLog(ServiceOutcome.CHECKED_OK, costValue, note) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_still_ok)) }
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SourceDialog(interval: EffectiveInterval, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.source_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(itemLabel(interval.itemKey), fontWeight = FontWeight.Bold)
                interval.kmSource?.let {
                    Text(stringResource(R.string.source_distance, stringResource(R.string.km_count, formatKm(interval.km ?: 0)), sourceText(it)))
                }
                interval.monthsSource?.let {
                    val m = interval.months ?: 0
                    Text(stringResource(R.string.source_time, pluralStringResource(R.plurals.months_count, m, m), sourceText(it)))
                }
                if (!interval.verified) {
                    Text(stringResource(R.string.not_verified), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

@Composable
private fun IntervalDialog(
    interval: EffectiveInterval,
    onDismiss: () -> Unit,
    onSave: (km: Int?, months: Int?) -> Unit,
    onReset: () -> Unit,
) {
    var km by rememberSaveable { mutableStateOf(interval.km?.toString().orEmpty()) }
    var months by rememberSaveable { mutableStateOf(interval.months?.toString().orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.interval_dialog_title, itemLabel(interval.itemKey))) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = km,
                    onValueChange = { km = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.interval_km_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = months,
                    onValueChange = { months = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.interval_months_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.interval_dialog_hint), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = onReset, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.interval_use_default))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(km.toIntOrNull(), months.toIntOrNull()) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
