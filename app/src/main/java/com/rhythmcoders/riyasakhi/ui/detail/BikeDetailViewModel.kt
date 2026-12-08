package com.rhythmcoders.riyasakhi.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.model.ServiceOutcome
import android.content.ContentResolver
import android.net.Uri
import com.rhythmcoders.riyasakhi.data.pdf.HistoryPdfRepository
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.BikeStatus
import com.rhythmcoders.riyasakhi.data.repo.ServiceRepository
import com.rhythmcoders.riyasakhi.domain.EffectiveInterval
import com.rhythmcoders.riyasakhi.domain.IntervalOverrides
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BikeDetailViewModel(
    private val bikeId: Long,
    bikes: BikeRepository,
    private val service: ServiceRepository,
    private val pdf: HistoryPdfRepository,
) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val status: StateFlow<BikeStatus?> = today
        .flatMapLatest { bikes.observeBikeStatus(bikeId, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pdfSaved = MutableStateFlow<Boolean?>(null)

    /** null = nothing to say; true = saved; false = failed. */
    val pdfSaved: StateFlow<Boolean?> = _pdfSaved

    fun exportPdf(target: Uri, resolver: ContentResolver) {
        viewModelScope.launch {
            _pdfSaved.value = try {
                val out = resolver.openOutputStream(target)
                out != null && out.use { pdf.write(bikeId, it) }
            } catch (e: Exception) {
                false
            }
        }
    }

    fun dismissPdfMessage() {
        _pdfSaved.value = null
    }

    fun refresh() {
        today.value = LocalDate.now()
    }

    /** "Done", "Replaced" or "Still OK" on an item, at the bike's current km and today's date. */
    fun log(itemKey: String, outcome: ServiceOutcome, costLkr: Int?, note: String?) {
        val current = status.value ?: return
        viewModelScope.launch {
            service.log(bikeId, itemKey, outcome, current.currentKm, costLkr, note)
        }
    }

    fun changeInterval(interval: EffectiveInterval, km: Int?, months: Int?) {
        viewModelScope.launch {
            service.applyOverride(bikeId, interval.itemKey, IntervalOverrides.decide(interval, km, months))
        }
    }

    fun resetInterval(itemKey: String) {
        viewModelScope.launch { service.clearOverride(bikeId, itemKey) }
    }
}
