package com.rhythmcoders.riyasakhi.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.BikeStatus
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(bikes: BikeRepository) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())

    /** Null while loading. Statuses are recomputed whenever data changes or the day changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val bikes: StateFlow<List<BikeStatus>?> = today
        .flatMapLatest { bikes.observeStatuses(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Called every time the app comes to the foreground. */
    fun refresh() {
        today.value = LocalDate.now()
    }
}
