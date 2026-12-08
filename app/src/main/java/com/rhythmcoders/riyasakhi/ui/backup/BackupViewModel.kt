package com.rhythmcoders.riyasakhi.ui.backup

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.backup.BackupRepository
import com.rhythmcoders.riyasakhi.data.backup.BackupSummary
import com.rhythmcoders.riyasakhi.data.backup.ImportResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the screen should tell the rider after an action. */
sealed interface BackupOutcome {
    data class Saved(val summary: BackupSummary) : BackupOutcome
    data object SaveFailed : BackupOutcome
    data class Restored(val summary: BackupSummary) : BackupOutcome
    data object NotABackup : BackupOutcome
    data object TooNew : BackupOutcome
    data object Corrupt : BackupOutcome
    data object RestoreFailed : BackupOutcome
}

data class BackupUiState(val working: Boolean = false, val outcome: BackupOutcome? = null)

class BackupViewModel(
    private val backup: BackupRepository,
    private val resolver: ContentResolver,
) : ViewModel() {
    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    fun save(target: Uri) {
        run {
            try {
                val out = resolver.openOutputStream(target) ?: return@run BackupOutcome.SaveFailed
                BackupOutcome.Saved(out.use { backup.export(it) })
            } catch (e: Exception) {
                BackupOutcome.SaveFailed
            }
        }
    }

    fun restore(source: Uri) {
        run {
            try {
                val input = resolver.openInputStream(source) ?: return@run BackupOutcome.RestoreFailed
                when (val result = input.use { backup.import(it) }) {
                    is ImportResult.Success -> BackupOutcome.Restored(result.summary)
                    ImportResult.NotABackup -> BackupOutcome.NotABackup
                    ImportResult.TooNew -> BackupOutcome.TooNew
                    ImportResult.Corrupt -> BackupOutcome.Corrupt
                    ImportResult.Failed -> BackupOutcome.RestoreFailed
                }
            } catch (e: Exception) {
                BackupOutcome.RestoreFailed
            }
        }
    }

    fun dismissOutcome() = _state.update { it.copy(outcome = null) }

    private fun run(block: suspend () -> BackupOutcome) {
        if (_state.value.working) return
        _state.update { it.copy(working = true, outcome = null) }
        viewModelScope.launch {
            val outcome = block()
            _state.update { BackupUiState(working = false, outcome = outcome) }
        }
    }
}
