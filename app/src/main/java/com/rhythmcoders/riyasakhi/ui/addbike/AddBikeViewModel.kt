package com.rhythmcoders.riyasakhi.ui.addbike

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.catalog.CatalogModel
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.billing.ProManager
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.NewBike
import com.rhythmcoders.riyasakhi.domain.ProRules
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val ADD_BIKE_STEPS = 4
private const val MAX_KM_DIGITS = 7

enum class AddBikeStep { NICKNAME, TYPE, MODEL, DETAILS }

data class AddBikeState(
    val step: AddBikeStep = AddBikeStep.NICKNAME,
    val nickname: String = "",
    val type: VehicleType? = null,
    val modelKey: String? = null,
    val query: String = "",
    val odometer: String = "",
    val oilType: OilType = OilType.UNKNOWN,
    val lastOilKm: String = "",
    val lastOilDate: LocalDate? = null,
    val allModels: List<CatalogModel> = emptyList(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    /** Free tier already has its one bike: send the rider to the Pro screen instead of saving. */
    val limitReached: Boolean = false,
) {
    val stepNumber: Int get() = step.ordinal + 1
    val canContinueFromNickname: Boolean get() = nickname.isNotBlank()
    val odometerKm: Int? get() = odometer.toIntOrNull()
    val lastOilKmValue: Int? get() = lastOilKm.toIntOrNull()

    /** The optional last-oil-change odometer is wrong if it is higher than the odometer now. */
    val lastOilError: Boolean
        get() {
            val oil = lastOilKmValue ?: return false
            val now = odometerKm ?: return false
            return oil > now
        }

    val canSave: Boolean get() = odometerKm != null && !lastOilError && !saving

    /** Models for the chosen vehicle type that match the search box. */
    val visibleModels: List<CatalogModel>
        get() = allModels.filter { m ->
            m.type == type && "${m.make} ${m.model}".contains(query.trim(), ignoreCase = true)
        }
}

class AddBikeViewModel(
    private val bikes: BikeRepository,
    catalog: CatalogRepository,
    private val pro: ProManager,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(restore())
    val state: StateFlow<AddBikeState> = _state.asStateFlow()

    init {
        // Keeps the entered values if Android kills the app halfway through the four steps.
        viewModelScope.launch { _state.collect(::keep) }
        viewModelScope.launch {
            val models = catalog.get().models
            _state.update { it.copy(allModels = models) }
        }
    }

    fun setNickname(value: String) = _state.update { it.copy(nickname = value.take(30)) }
    fun setQuery(value: String) = _state.update { it.copy(query = value) }
    fun setOdometer(value: String) = _state.update { it.copy(odometer = value.filter(Char::isDigit).take(MAX_KM_DIGITS)) }
    fun setLastOilKm(value: String) = _state.update { it.copy(lastOilKm = value.filter(Char::isDigit).take(MAX_KM_DIGITS)) }
    fun setOilType(value: OilType) = _state.update { it.copy(oilType = value) }
    fun setLastOilDate(value: LocalDate) = _state.update { it.copy(lastOilDate = minOf(value, LocalDate.now())) }

    fun nextFromNickname() {
        if (_state.value.canContinueFromNickname) _state.update { it.copy(step = AddBikeStep.TYPE) }
    }

    fun chooseType(type: VehicleType) = _state.update {
        // Changing type invalidates a previously picked model.
        it.copy(type = type, modelKey = if (it.type == type) it.modelKey else null, step = AddBikeStep.MODEL)
    }

    /** [key] null means "My model isn't listed" (generic rules). */
    fun chooseModel(key: String?) = _state.update { it.copy(modelKey = key, step = AddBikeStep.DETAILS) }

    /** Returns false when already on the first step (caller should leave the screen). */
    fun back(): Boolean {
        val s = _state.value.step
        if (s == AddBikeStep.NICKNAME) return false
        _state.update { it.copy(step = AddBikeStep.entries[s.ordinal - 1]) }
        return true
    }

    fun save() {
        val s = _state.value
        val type = s.type ?: return
        val km = s.odometerKm ?: return
        if (!s.canSave) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            if (!ProRules.canAddBike(bikes.countActive(), pro.isProNow())) {
                _state.update { it.copy(saving = false, limitReached = true) }
                return@launch
            }
            bikes.create(
                NewBike(
                    nickname = s.nickname, type = type, modelKey = s.modelKey, oilType = s.oilType,
                    currentKm = km, lastOilKm = s.lastOilKmValue, lastOilDate = s.lastOilDate,
                ),
            )
            _state.update { it.copy(saving = false, saved = true) }
        }
    }

    private fun restore(): AddBikeState {
        val step = saved.get<String>(KEY_STEP) ?: return AddBikeState()
        return AddBikeState(
            step = AddBikeStep.valueOf(step),
            nickname = saved.get<String>("nickname").orEmpty(),
            type = saved.get<String>("type")?.let(VehicleType::valueOf),
            modelKey = saved.get<String>("modelKey"),
            query = saved.get<String>("query").orEmpty(),
            odometer = saved.get<String>("odometer").orEmpty(),
            oilType = saved.get<String>("oilType")?.let(OilType::valueOf) ?: OilType.UNKNOWN,
            lastOilKm = saved.get<String>("lastOilKm").orEmpty(),
            lastOilDate = saved.get<Long>("lastOilDate")?.let(LocalDate::ofEpochDay),
        )
    }

    private fun keep(s: AddBikeState) {
        saved[KEY_STEP] = s.step.name
        saved["nickname"] = s.nickname
        saved["type"] = s.type?.name
        saved["modelKey"] = s.modelKey
        saved["query"] = s.query
        saved["odometer"] = s.odometer
        saved["oilType"] = s.oilType.name
        saved["lastOilKm"] = s.lastOilKm
        saved["lastOilDate"] = s.lastOilDate?.toEpochDay()
    }

    private companion object {
        const val KEY_STEP = "step"
    }
}
