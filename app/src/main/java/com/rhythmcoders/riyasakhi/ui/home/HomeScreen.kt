package com.rhythmcoders.riyasakhi.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.BuildConfig
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.repo.BikeStatus
import com.rhythmcoders.riyasakhi.domain.ProRules
import com.rhythmcoders.riyasakhi.ui.common.StatusBadge
import com.rhythmcoders.riyasakhi.ui.common.formatKm
import com.rhythmcoders.riyasakhi.ui.common.itemLabel
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import com.rhythmcoders.riyasakhi.ui.common.remainingText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddBike: () -> Unit,
    onOpenBike: (bikeId: Long) -> Unit,
    autoOpenSingle: Boolean,
    onAutoOpened: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPro: () -> Unit,
    onOpenDebug: () -> Unit,
) {
    val container = rememberContainer()
    val vm: HomeViewModel = viewModel(factory = viewModelFactory { initializer { HomeViewModel(container.bikes) } })
    val bikes by vm.bikes.collectAsStateWithLifecycle()
    val isPro by container.pro.isPro.collectAsStateWithLifecycle()

    // Status is recomputed every time the app opens; nothing depends on a notification having fired.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.refresh() }

    LaunchedEffect(bikes) {
        val only = bikes?.singleOrNull()
        if (autoOpenSingle && only != null) {
            onAutoOpened()
            onOpenBike(only.bike.id)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.home_title)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_open))
                    }
                },
            )
        },
        // Secondary actions stay at the bottom, however few bikes there are.
        bottomBar = {
            val list = bikes
            if (!list.isNullOrEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TextButton(
                        onClick = { if (ProRules.canAddBike(list.size, isPro)) onAddBike() else onOpenPro() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.home_add_bike))
                    }
                    if (BuildConfig.DEBUG) {
                        OutlinedButton(onClick = onOpenDebug, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.debug_open))
                        }
                    }
                }
            }
        },
    ) { padding ->
        val list = bikes
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyState(Modifier.padding(padding))
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(list, key = { it.bike.id }) { BikeCard(it, onOpenBike) }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_nav_bike),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(96.dp),
        )
        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.home_empty_body), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BikeCard(status: BikeStatus, onOpenBike: (Long) -> Unit) {
    Card(onClick = { onOpenBike(status.bike.id) }, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(status.bike.nickname, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.home_current_km, formatKm(status.currentKm)),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            val next = status.next
            if (next == null) {
                Text(stringResource(R.string.home_nothing_due))
            } else {
                StatusBadge(next.status.status)
                Text(
                    stringResource(
                        R.string.home_item_with_remaining,
                        itemLabel(next.interval.itemKey), remainingText(next),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
