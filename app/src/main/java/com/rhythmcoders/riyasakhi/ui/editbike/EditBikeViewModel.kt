package com.rhythmcoders.riyasakhi.ui.editbike

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.catalog.CatalogModel
import com.rhythmcoders.riyasakhi.data.catalog.CatalogRepository
import com.rhythmcoders.riyasakhi.data.model.OilType
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import com.rhythmcoders.riyasakhi.data.model.VehicleType
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.OdometerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditBikeState(
    val loaded: Boolean = false,
    val nickname: String = "",
    val type: VehicleType = VehicleType.SCOOTER,
    val modelKey: String? = null,
    val oilType: OilType = OilType.UNKNOWN,
    val conditions: RidingConditions = RidingConditions.SRI_LANKAN_CITY,
    val startKm: String = "",
    val savedStartKm: Int = 0,
    val allModels: List<CatalogModel> = emptyList(),
    val startKmError: Boolean = false,
    val saved: Boolean = false,
    val deleted: Boolean = false,
) {
    val models: List<CatalogModel> get() = allModels.filter { it.type == type }
    val model: CatalogModel? get() = models.firstOrNull { it.key == modelKey }
    val canSave: Boolean get() = nickname.isNotBlank() && startKm.toIntOrNull() != null
}

class EditBikeViewModel(
    private val bikeId: Long,
    private val bikes: BikeRepository,
    private val odometer: OdometerRepository,
    private val photos: DocumentPhotoStore,
    private val catalog: CatalogRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(EditBikeState())
    val state: StateFlow<EditBikeState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val bike = bikes.get(bikeId) ?: return@launch
            val models = catalog.get().models
            _state.update {
                it.copy(
                    loaded = true, nickname = bike.nickname, type = bike.type, modelKey = bike.modelKey,
                    oilType = bike.oilType, conditions = bike.conditions, startKm = bike.baselineKm.toString(),
                    savedStartKm = bike.baselineKm, allModels = models,
                )
            }
        }
    }

    fun setNickname(value: String) = _state.update { it.copy(nickname = value.take(30)) }
    fun setType(value: VehicleType) = _state.update {
        it.copy(type = value, modelKey = if (it.type == value) it.modelKey else null)
    }
    fun setModel(key: String?) = _state.update { it.copy(modelKey = key) }
    fun setOilType(value: OilType) = _state.update { it.copy(oilType = value) }
    fun setConditions(value: RidingConditions) = _state.update { it.copy(conditions = value) }
    fun setStartKm(value: String) = _state.update {
        it.copy(startKm = value.filter(Char::isDigit).take(7), startKmError = false)
    }

    fun save() {
        val s = _state.value
        val start = s.startKm.toIntOrNull() ?: return
        if (!s.canSave) return
        viewModelScope.launch {
            if (start != s.savedStartKm && !odometer.correctBaseline(bikeId, start)) {
                _state.update { it.copy(startKmError = true) }
                return@launch
            }
            bikes.update(bikeId, s.nickname, s.type, s.modelKey, s.oilType, s.conditions)
            _state.update { it.copy(saved = true) }
        }
    }

    fun delete() {
        viewModelScope.launch {
            bikes.delete(bikeId, photos)
            _state.update { it.copy(deleted = true) }
        }
    }
}
