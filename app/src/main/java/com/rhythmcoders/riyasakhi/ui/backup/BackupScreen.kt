package com.rhythmcoders.riyasakhi.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.net.toUri
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val container = rememberContainer()
    val resolver = LocalContext.current.contentResolver
    val vm: BackupViewModel = viewModel(
        factory = viewModelFactory { initializer { BackupViewModel(container.backup, resolver) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    // The file chosen to restore waits here until the rider confirms.
    var pendingRestore by rememberSaveable { mutableStateOf<String?>(null) }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.save(uri)
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri.toString()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.backup_auto_info))
            Text(stringResource(R.string.backup_file_info))

            Button(
                onClick = { saver.launch("riyasakhi-backup-${LocalDate.now()}.riyasakhi") },
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_save)) }

            OutlinedButton(
                onClick = { opener.launch(arrayOf("*/*")) },
                enabled = !state.working,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.backup_restore)) }

            if (state.working) CircularProgressIndicator()
        }
    }

    pendingRestore?.let { uriText ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = { Text(stringResource(R.string.backup_restore_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { pendingRestore = null; vm.restore(uriText.toUri()) }) {
                    Text(stringResource(R.string.backup_restore_confirm))
                }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    state.outcome?.let { outcome ->
        val (title, body) = outcomeText(outcome)
        AlertDialog(
            onDismissRequest = vm::dismissOutcome,
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            text = { Text(body) },
            confirmButton = { TextButton(onClick = vm::dismissOutcome) { Text(stringResource(R.string.action_ok)) } },
        )
    }
}

@Composable
private fun summaryText(s: com.rhythmcoders.riyasakhi.data.backup.BackupSummary): String = stringResource(
    R.string.backup_summary,
    pluralStringResource(R.plurals.backup_bikes, s.bikes, s.bikes),
    pluralStringResource(R.plurals.backup_documents, s.documents, s.documents),
    pluralStringResource(R.plurals.backup_photos, s.photos, s.photos),
)

@Composable
private fun outcomeText(outcome: BackupOutcome): Pair<String, String> = when (outcome) {
    is BackupOutcome.Saved -> stringResource(R.string.backup_saved_title) to summaryText(outcome.summary)
    BackupOutcome.SaveFailed -> stringResource(R.string.backup_failed_title) to stringResource(R.string.backup_save_failed)
    is BackupOutcome.Restored -> stringResource(R.string.backup_restored_title) to summaryText(outcome.summary)
    BackupOutcome.NotABackup -> stringResource(R.string.backup_failed_title) to stringResource(R.string.backup_not_a_backup)
    BackupOutcome.TooNew -> stringResource(R.string.backup_failed_title) to stringResource(R.string.backup_too_new)
    BackupOutcome.Corrupt -> stringResource(R.string.backup_failed_title) to stringResource(R.string.backup_corrupt)
    BackupOutcome.RestoreFailed -> stringResource(R.string.backup_failed_title) to stringResource(R.string.backup_restore_failed)
}
