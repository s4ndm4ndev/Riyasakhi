package com.rhythmcoders.riyasakhi.ui.documents

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.domain.DocStatus
import com.rhythmcoders.riyasakhi.domain.Status
import com.rhythmcoders.riyasakhi.ui.common.StatusBadge
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

@StringRes
fun docTypeLabelRes(type: DocType): Int = when (type) {
    DocType.REVENUE_LICENCE -> R.string.doc_revenue_licence
    DocType.INSURANCE -> R.string.doc_insurance
    DocType.EMISSION_TEST -> R.string.doc_emission_test
    DocType.DRIVING_LICENCE -> R.string.doc_driving_licence
    DocType.OTHER -> R.string.doc_other
}

fun formatDate(date: LocalDate): String =
    DateFormat.getDateInstance().format(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()))

/** Documents status badge: colour + icon + words ("Expires in 12 days"). */
@Composable
fun DocStatusBadge(status: DocStatus, daysLeft: Int, modifier: Modifier = Modifier) {
    val label = when {
        daysLeft < 0 -> pluralStringResource(R.plurals.doc_expired_ago, -daysLeft, -daysLeft)
        daysLeft == 0 -> stringResource(R.string.doc_expires_today)
        status == DocStatus.VALID -> stringResource(R.string.doc_status_valid)
        else -> pluralStringResource(R.plurals.doc_days_left, daysLeft, daysLeft)
    }
    val mapped = when (status) {
        DocStatus.VALID -> Status.OK
        DocStatus.EXPIRING -> Status.DUE_SOON
        DocStatus.EXPIRED -> Status.OVERDUE
    }
    StatusBadge(mapped, modifier, label)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsScreen(onOpenSettings: () -> Unit, onAdd: () -> Unit, onOpen: (docId: Long) -> Unit) {
    val container = rememberContainer()
    val vm: DocumentsViewModel = viewModel(
        factory = viewModelFactory { initializer { DocumentsViewModel(container.bikes, container.documents) } },
    )
    val sections by vm.sections.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.refresh() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.documents_title)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_open))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.documents_add)) },
            )
        },
    ) { padding ->
        val list = sections ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            // Room below the last card, so the add button never covers it.
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (list.isEmpty()) item { Text(stringResource(R.string.documents_empty)) }
            list.forEach { section ->
                item(key = "h-${section.bikeNickname}") {
                    Text(
                        section.bikeNickname ?: stringResource(R.string.documents_rider_section),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                    )
                }
                items(section.items, key = { it.doc.id }) { DocCard(it, onClick = { onOpen(it.doc.id) }) }
            }
        }
    }
}

@Composable
private fun DocCard(item: DocItem, onClick: () -> Unit) {
    val doc = item.doc
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(docTypeLabelRes(doc.type)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            doc.label?.takeIf { it.isNotBlank() }?.let { Text(it) }
            DocStatusBadge(item.status, item.daysLeft)
            Text(stringResource(R.string.documents_expires_on, formatDate(doc.expiryDate)), style = MaterialTheme.typography.bodyMedium)
            if (doc.photoPaths.isNotEmpty()) {
                Text(pluralStringResource(R.plurals.documents_photo_count, doc.photoPaths.size, doc.photoPaths.size), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
