package com.rhythmcoders.riyasakhi.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.rhythmcoders.riyasakhi.BuildConfig
import com.rhythmcoders.riyasakhi.data.model.RidingConditions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.domain.ReminderFrequency
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit, onRemindersHelp: () -> Unit, onBackup: () -> Unit, onPro: () -> Unit, onEditBike: (Long) -> Unit, onAbout: () -> Unit) {
    val container = rememberContainer()
    val context = LocalContext.current
    val vm: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(container.settings, container.reminderScheduler, container.bikes) } },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    var showTimePicker by remember { mutableStateOf(false) }

    // The rider may turn notifications on or off in system settings and come back.
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (s.bikes.isNotEmpty()) {
                SectionTitle(stringResource(R.string.settings_bikes))
                s.bikes.forEach { bike ->
                    val conditions = stringResource(
                        if (bike.conditions == RidingConditions.SRI_LANKAN_CITY) R.string.conditions_city else R.string.conditions_normal,
                    )
                    OutlinedButton(onClick = { onEditBike(bike.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.settings_bike_row, bike.nickname, conditions))
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
            }

            Text(stringResource(R.string.settings_reminders_section), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })

            if (!notificationsOn) {
                Text(stringResource(R.string.settings_notifications_off), color = MaterialTheme.colorScheme.error)
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.settings_notifications_turn_on)) }
            }

            Text(stringResource(R.string.settings_frequency_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            listOf(
                ReminderFrequency.WEEKLY to R.string.frequency_weekly,
                ReminderFrequency.EVERY_3_DAYS to R.string.frequency_every_3_days,
                ReminderFrequency.DAILY to R.string.frequency_daily,
            ).forEach { (value, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = s.frequency == value, role = Role.RadioButton, onClick = { vm.setFrequency(value) }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = s.frequency == value, onClick = null)
                    Text(stringResource(label), modifier = Modifier.padding(start = 12.dp))
                }
            }

            val timeText = LocalTime.of(s.minutesOfDay / 60, s.minutesOfDay % 60)
                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
            OutlinedButton(
                onClick = { showTimePicker = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 8.dp),
            ) { Text(stringResource(R.string.settings_time_value, timeText)) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Button(onClick = onRemindersHelp, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.settings_reminders_not_working))
            }
            OutlinedButton(onClick = onPro, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.pro_open))
            }
            OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.backup_open))
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.settings_language))
            // The language Android is using for this app right now; changing it redraws the screen.
            val language = AppCompatDelegate.getApplicationLocales().get(0)?.language ?: BuildConfig.DEFAULT_LANGUAGE
            listOf(
                "si" to R.string.language_name_si,
                "ta" to R.string.language_name_ta,
                "en" to R.string.language_name_en,
            ).forEach { (tag, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = language == tag, role = Role.RadioButton, onClick = {
                            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
                        }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = language == tag, onClick = null)
                    Text(stringResource(label), modifier = Modifier.padding(start = 12.dp))
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedButton(onClick = onAbout, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.about_title))
            }
        }

        if (showTimePicker) {
            val picker = rememberTimePickerState(initialHour = s.minutesOfDay / 60, initialMinute = s.minutesOfDay % 60)
            AlertDialog(
                onDismissRequest = { showTimePicker = false },
                text = { TimePicker(state = picker) },
                confirmButton = {
                    TextButton(onClick = { vm.setTime(picker.hour * 60 + picker.minute); showTimePicker = false }) {
                        Text(stringResource(R.string.action_ok))
                    }
                },
                dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
