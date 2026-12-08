package com.rhythmcoders.riyasakhi.ui.nav

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer

/**
 * Bottom bar of the main screens: Bikes, a raised centre button, Documents.
 * The centre button adds the first bike; after that it enters an odometer reading
 * for [currentBikeId], the only bike, or the one picked from a list.
 */
@Composable
fun MainBottomBar(
    documentsSelected: Boolean,
    currentBikeId: Long?,
    onBikes: () -> Unit,
    onDocuments: () -> Unit,
    onAddBike: () -> Unit,
    onAddOdometer: (bikeId: Long) -> Unit,
) {
    val container = rememberContainer()
    val bikesFlow = remember { container.bikes.observeActive() }
    val bikes by bikesFlow.collectAsStateWithLifecycle(initialValue = null)
    var picking by rememberSaveable { mutableStateOf(false) }
    val noBikes = bikes?.isEmpty() == true

    Box(Modifier.fillMaxWidth()) {
        // The bar starts a little lower than the button, so the button stands out above it.
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shadowElevation = 8.dp,
            modifier = Modifier.matchParentSize().padding(top = 24.dp),
        ) {}
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Tab(R.drawable.ic_nav_bike, R.string.nav_bikes, !documentsSelected, onBikes, Modifier.weight(1f))
            val label = stringResource(if (noBikes) R.string.home_add_bike else R.string.nav_odometer)
            val onCentre = {
                val list = bikes
                val bikeId = currentBikeId ?: list?.singleOrNull()?.id
                when {
                    list == null -> Unit // still loading
                    list.isEmpty() -> onAddBike()
                    bikeId != null -> onAddOdometer(bikeId)
                    else -> picking = true
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                FloatingActionButton(
                    onClick = onCentre,
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(64.dp),
                ) { Icon(Icons.Filled.Add, contentDescription = label, modifier = Modifier.size(32.dp)) }
                // The button already says this to a screen reader.
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {},
                )
            }
            Tab(R.drawable.ic_nav_documents, R.string.documents_title, documentsSelected, onDocuments, Modifier.weight(1f))
        }
    }

    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(R.string.nav_pick_bike)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    bikes.orEmpty().forEach { bike ->
                        TextButton(
                            onClick = { picking = false; onAddOdometer(bike.id) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                        ) { Text(bike.nickname, style = MaterialTheme.typography.titleMedium) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun Tab(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.heightIn(min = 56.dp).selectable(selected = selected, onClick = onClick, role = Role.Tab),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).size(24.dp))
        }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = color,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
