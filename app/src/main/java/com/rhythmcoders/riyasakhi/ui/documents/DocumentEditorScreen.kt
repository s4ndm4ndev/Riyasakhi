package com.rhythmcoders.riyasakhi.ui.documents

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rhythmcoders.riyasakhi.R
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.photos.DocumentPhotoStore
import com.rhythmcoders.riyasakhi.ui.common.rememberContainer
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditorScreen(docId: Long?, onClose: () -> Unit, onOpenPro: () -> Unit) {
    val container = rememberContainer()
    val vm: DocumentEditorViewModel = viewModel(
        factory = viewModelFactory {
            initializer { DocumentEditorViewModel(docId, container.bikes, container.documents, container.pro, createSavedStateHandle()) }
        },
    )
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    val leave = {
        vm.discard()
        onClose()
    }
    BackHandler(onBack = leave)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.doc_editor_add_title else R.string.doc_editor_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = leave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        EditorForm(state, vm, container.documents.photos, onOpenPro, Modifier.padding(padding))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorForm(state: DocumentEditorState, vm: DocumentEditorViewModel, store: DocumentPhotoStore, onOpenPro: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    // Typed text lives in local state (a StateFlow round trip drops letters on some keyboards).
    var label by rememberSaveable { mutableStateOf(state.label) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) vm.addPhoto(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val file = cameraPath?.let(::File)
        cameraPath = null
        if (file == null) return@rememberLauncherForActivityResult
        if (success) vm.addPhoto(Uri.fromFile(file), tempFile = file) else file.delete()
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.doc_editor_type), style = MaterialTheme.typography.titleMedium)
        DocType.entries.forEach { type ->
            RadioRow(selected = state.type == type, text = stringResource(docTypeLabelRes(type)), onClick = { vm.setType(type) })
        }

        if (state.needsBike && state.bikes.size > 1) {
            Text(stringResource(R.string.doc_editor_bike), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            state.bikes.forEach { bike ->
                RadioRow(selected = state.bikeId == bike.id, text = bike.nickname, onClick = { vm.setBike(bike.id) })
            }
        }

        OutlinedTextField(
            value = label,
            onValueChange = { label = it.take(40); vm.setLabel(label) },
            label = { Text(stringResource(R.string.doc_editor_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        OutlinedButton(
            onClick = { showDatePicker = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Text(
                state.expiry?.let { stringResource(R.string.doc_editor_expiry_value, formatDate(it)) }
                    ?: stringResource(R.string.doc_editor_expiry_pick),
            )
        }
        if (state.expiryMissing) Text(stringResource(R.string.doc_editor_expiry_required), color = MaterialTheme.colorScheme.error)

        Text(stringResource(R.string.doc_editor_photos), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (state.photos.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.photos, key = { it }) { name -> PhotoThumb(name, store, onClick = { viewing = name }) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    if (vm.canAddPhoto()) picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.doc_editor_choose_photo)) }
            OutlinedButton(
                onClick = {
                    if (vm.canAddPhoto()) {
                        val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "${System.currentTimeMillis()}.jpg")
                        cameraPath = file.path
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        runCatching { camera.launch(uri) }.onFailure { cameraPath = null; file.delete() }
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.doc_editor_take_photo)) }
        }

        Button(
            onClick = vm::save,
            enabled = !state.saving,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.action_save)) }
        if (!state.isNew) {
            TextButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.doc_editor_delete), color = MaterialTheme.colorScheme.error)
            }
        }
        Box(Modifier.size(24.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (state.expiry ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { vm.setExpiry(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    showDatePicker = false
                }) { Text(stringResource(R.string.action_ok)) }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.doc_editor_delete_title)) },
            text = { Text(stringResource(R.string.doc_editor_delete_body)) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; vm.delete() }) { Text(stringResource(R.string.doc_editor_delete)) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (state.showPhotoLimit) {
        AlertDialog(
            onDismissRequest = vm::dismissPhotoLimit,
            title = { Text(stringResource(R.string.doc_photo_limit_title)) },
            text = { Text(stringResource(R.string.doc_photo_limit_body)) },
            confirmButton = {
                TextButton(onClick = { vm.dismissPhotoLimit(); onOpenPro() }) { Text(stringResource(R.string.pro_see)) }
            },
            dismissButton = { TextButton(onClick = vm::dismissPhotoLimit) { Text(stringResource(R.string.action_ok)) } },
        )
    }

    if (state.photoFailed) {
        AlertDialog(
            onDismissRequest = vm::dismissPhotoFailed,
            text = { Text(stringResource(R.string.doc_photo_failed)) },
            confirmButton = { TextButton(onClick = vm::dismissPhotoFailed) { Text(stringResource(R.string.action_ok)) } },
        )
    }

    viewing?.let { name ->
        PhotoViewer(
            name = name,
            store = store,
            onDismiss = { viewing = null },
            onRemove = { vm.removePhoto(name); viewing = null },
        )
    }
}

@Composable
private fun RadioRow(selected: Boolean, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun PhotoThumb(name: String, store: DocumentPhotoStore, onClick: () -> Unit) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) {
        value = store.load(name, 300)?.asImageBitmap()
    }
    Box(Modifier.size(96.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick)) {
        bitmap?.let { Image(it, contentDescription = stringResource(R.string.doc_photo_description), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun PhotoViewer(name: String, store: DocumentPhotoStore, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) {
        value = store.load(name, 1400)?.asImageBitmap()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                bitmap?.let { Image(it, contentDescription = stringResource(R.string.doc_photo_description), contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.doc_photo_remove))
                }
                Button(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.doc_photo_close))
                }
            }
        }
    }
}
