package com.rhythmcoders.riyasakhi.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.ReminderFrequency
import com.rhythmcoders.riyasakhi.reminders.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsState(val frequency: ReminderFrequency, val minutesOfDay: Int, val bikes: List<Bike>)

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val scheduler: ReminderScheduler,
    bikes: BikeRepository,
) : ViewModel() {

    val state: StateFlow<SettingsState?> =
        combine(settings.reminderFrequency, settings.reminderMinutes, bikes.observeActive()) { f, m, b -> SettingsState(f, m, b) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFrequency(value: ReminderFrequency) {
        viewModelScope.launch { settings.setReminderFrequency(value) }
    }

    /** A new time moves the daily alarm. */
    fun setTime(minutesOfDay: Int) {
        viewModelScope.launch {
            settings.setReminderMinutes(minutesOfDay)
            scheduler.scheduleNext()
        }
    }
}
