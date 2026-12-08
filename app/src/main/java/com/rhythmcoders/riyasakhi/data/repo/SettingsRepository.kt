package com.rhythmcoders.riyasakhi.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rhythmcoders.riyasakhi.domain.ReminderDefaults
import com.rhythmcoders.riyasakhi.domain.ReminderFrequency
import com.rhythmcoders.riyasakhi.domain.ReminderState
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class SettingsRepository(private val store: DataStore<Preferences>) {

    /** False until the rider has picked a language on first launch. */
    val languageChosen: Flow<Boolean> = store.data.map { it[LANGUAGE_CHOSEN] ?: false }

    suspend fun setLanguageChosen() {
        store.edit { it[LANGUAGE_CHOSEN] = true }
    }

    /** True once we have shown the "allow notifications?" explanation (shown at most once). */
    val notificationPrimerShown: Flow<Boolean> = store.data.map { it[PRIMER_SHOWN] ?: false }

    suspend fun setNotificationPrimerShown() {
        store.edit { it[PRIMER_SHOWN] = true }
    }

    /** Cached result of the last Google Play check, so Pro keeps working offline. */
    val proUnlocked: Flow<Boolean> = store.data.map { it[PRO_UNLOCKED] ?: false }

    suspend fun setProUnlocked(value: Boolean) {
        store.edit { it[PRO_UNLOCKED] = value }
    }

    val reminderFrequency: Flow<ReminderFrequency> = store.data.map { prefs ->
        prefs[FREQUENCY]?.let { name -> ReminderFrequency.entries.firstOrNull { it.name == name } }
            ?: ReminderDefaults.FREQUENCY
    }

    suspend fun setReminderFrequency(value: ReminderFrequency) {
        store.edit { it[FREQUENCY] = value.name }
    }

    /** Time of the daily reminder, as minutes after midnight. */
    val reminderMinutes: Flow<Int> = store.data.map { it[MINUTES] ?: ReminderDefaults.MINUTES_OF_DAY }

    suspend fun setReminderMinutes(value: Int) {
        store.edit { it[MINUTES] = value.coerceIn(0, 24 * 60 - 1) }
    }

    /** The last day the daily check ran, so a re-armed alarm is not set for a day already handled. */
    val lastReminderRun: Flow<LocalDate?> = store.data.map { it[LAST_RUN]?.let(LocalDate::ofEpochDay) }

    suspend fun setLastReminderRun(day: LocalDate) {
        store.edit { it[LAST_RUN] = day.toEpochDay() }
    }

    /** What reminders have already been shown (so nothing is repeated). */
    suspend fun reminderState(): ReminderState {
        val prefs = store.data.first()
        val notified = prefs[NOTIFIED]?.let { runCatching { json.decodeFromString(notifiedSerializer, it) }.getOrNull() }
        return ReminderState(
            lastOdometerPrompt = prefs[LAST_PROMPT]?.let(LocalDate::ofEpochDay),
            notified = notified.orEmpty(),
        )
    }

    suspend fun saveReminderState(state: ReminderState) {
        store.edit { prefs ->
            val day = state.lastOdometerPrompt
            if (day == null) prefs.remove(LAST_PROMPT) else prefs[LAST_PROMPT] = day.toEpochDay()
            prefs[NOTIFIED] = json.encodeToString(notifiedSerializer, state.notified)
        }
    }

    private companion object {
        val LANGUAGE_CHOSEN = booleanPreferencesKey("language_chosen")
        val PRIMER_SHOWN = booleanPreferencesKey("notification_primer_shown")
        val PRO_UNLOCKED = booleanPreferencesKey("pro_unlocked")
        val FREQUENCY = stringPreferencesKey("reminder_frequency")
        val MINUTES = intPreferencesKey("reminder_minutes")
        val LAST_PROMPT = longPreferencesKey("last_odometer_prompt_day")
        val NOTIFIED = stringPreferencesKey("notified_state")
        val LAST_RUN = longPreferencesKey("last_reminder_run_day")

        val json = Json
        val notifiedSerializer = MapSerializer(String.serializer(), String.serializer())
    }
}
