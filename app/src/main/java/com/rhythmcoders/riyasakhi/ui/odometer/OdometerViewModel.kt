package com.rhythmcoders.riyasakhi.ui.odometer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.model.ReadingSource
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.OdometerRepository
import com.rhythmcoders.riyasakhi.domain.OdometerCheck
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface OdometerDialog {
    /** Lower than before. [canReset] is false while correcting the latest reading. */
    data class Lower(val previousKm: Int, val enteredKm: Int, val canReset: Boolean) : OdometerDialog
    data class Jump(val enteredKm: Int, val suggestedKm: Int?) : OdometerDialog
}

data class OdometerState(
    val loaded: Boolean = false,
    val nickname: String = "",
    val text: String = "",
    val refuelled: Boolean = false,
    val editingLatest: Boolean = false,
    val hasReading: Boolean = false,
    val invalid: Boolean = false,
    val dialog: OdometerDialog? = null,
    val done: Boolean = false,
)

class OdometerViewModel(
    private val bikeId: Long,
    private val bikes: BikeRepository,
    private val odometer: OdometerRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OdometerState())
    val state: StateFlow<OdometerState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val bike = bikes.get(bikeId)
            if (bike == null) {
                // An old reminder for a bike that has since been deleted: nothing to enter, just close.
                _state.update { it.copy(done = true) }
                return@launch
            }
            val latest = odometer.latest(bikeId)
            _state.update {
                it.copy(loaded = true, nickname = bike.nickname, text = latest?.km?.toString().orEmpty(), hasReading = latest != null)
            }
        }
    }

    fun setText(value: String) = _state.update { it.copy(text = value.filter(Char::isDigit).take(7), invalid = false) }
    fun setRefuelled(value: Boolean) = _state.update { it.copy(refuelled = value) }
    fun dismissDialog() = _state.update { it.copy(dialog = null) }

    fun startFixingLatest() {
        viewModelScope.launch {
            val latest = odometer.latest(bikeId) ?: return@launch
            _state.update { it.copy(editingLatest = true, text = latest.km.toString(), invalid = false) }
        }
    }

    fun save() {
        val km = _state.value.text.toIntOrNull()
        if (km == null) {
            _state.update { it.copy(invalid = true) }
            return
        }
        viewModelScope.launch {
            val editing = _state.value.editingLatest
            when (val check = odometer.check(bikeId, km, LocalDate.now(), editing)) {
                OdometerCheck.Ok -> commit(km)
                OdometerCheck.Invalid -> _state.update { it.copy(invalid = true) }
                is OdometerCheck.LowerThanPrevious ->
                    _state.update { it.copy(dialog = OdometerDialog.Lower(check.previousKm, km, canReset = !editing)) }
                is OdometerCheck.SuspiciousJump ->
                    _state.update { it.copy(dialog = OdometerDialog.Jump(km, check.suggestedKm)) }
            }
        }
    }

    /** Rider confirmed this number (either a big jump they really meant, or the suggested fix). */
    fun confirm(km: Int) {
        _state.update { it.copy(dialog = null) }
        viewModelScope.launch { commit(km) }
    }

    /** Rider said the odometer was replaced or reset. */
    fun confirmReset(km: Int) {
        _state.update { it.copy(dialog = null) }
        viewModelScope.launch {
            odometer.addAfterReset(bikeId, km, source(), LocalDate.now())
            _state.update { it.copy(done = true) }
        }
    }

    private suspend fun commit(km: Int) {
        if (_state.value.editingLatest) odometer.editLatest(bikeId, km)
        else odometer.add(bikeId, km, source(), LocalDate.now())
        _state.update { it.copy(done = true) }
    }

    private fun source() = if (_state.value.refuelled) ReadingSource.REFUEL else ReadingSource.MANUAL
}
