package com.rhythmcoders.riyasakhi.ui.documents

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.model.Bike
import com.rhythmcoders.riyasakhi.data.model.DocType
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.DocumentRepository
import com.rhythmcoders.riyasakhi.data.billing.ProManager
import com.rhythmcoders.riyasakhi.domain.PhotoLimits
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DocumentEditorState(
    val loaded: Boolean = false,
    val isNew: Boolean = true,
    val type: DocType = DocType.REVENUE_LICENCE,
    val bikeId: Long? = null,
    val label: String = "",
    val expiry: LocalDate? = null,
    val photos: List<String> = emptyList(),
    val bikes: List<Bike> = emptyList(),
    val expiryMissing: Boolean = false,
    val photoFailed: Boolean = false,
    val showPhotoLimit: Boolean = false,
    val saving: Boolean = false,
    val finished: Boolean = false,
) {
    /** The driving licence belongs to the rider, every other document to a bike. */
    val needsBike: Boolean get() = type != DocType.DRIVING_LICENCE
}

/**
 * Edits one document. Photos are copied into private storage as soon as they are picked, but a
 * file is only kept if the document is saved: [addedThisSession] is deleted on [discard],
 * [removedExisting] only on save.
 *
 * What the rider has entered is kept in [SavedStateHandle], because low-memory phones often kill the
 * app while the camera is open. Files left behind by an edit that never finishes are removed later
 * by DocumentRepository.deleteOrphanPhotos.
 */
class DocumentEditorViewModel(
    private val docId: Long?,
    private val bikes: BikeRepository,
    private val documents: DocumentRepository,
    private val pro: ProManager,
    private val saved: SavedStateHandle,
) : ViewModel() {

    private val _state = MutableStateFlow(DocumentEditorState())
    val state: StateFlow<DocumentEditorState> = _state.asStateFlow()

    private var original: VehicleDocument? = null
    private val addedThisSession = mutableSetOf<String>()
    private val removedExisting = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val bikeList = bikes.observeActive().first()
            val doc = docId?.let { documents.get(it) }
            original = doc
            val start = if (doc != null) {
                DocumentEditorState(
                    loaded = true, isNew = false, type = doc.type, bikeId = doc.bikeId, label = doc.label.orEmpty(),
                    expiry = doc.expiryDate, photos = doc.photoPaths, bikes = bikeList,
                )
            } else {
                DocumentEditorState(loaded = true, bikes = bikeList, bikeId = bikeList.firstOrNull()?.id)
            }
            _state.value = restore(start)
            _state.collect(::keep)
        }
    }

    /** Overlays what was entered before the app was killed, if anything. */
    private fun restore(start: DocumentEditorState): DocumentEditorState {
        val type = saved.get<String>(KEY_TYPE) ?: return start
        addedThisSession += saved.get<ArrayList<String>>(KEY_ADDED).orEmpty()
        removedExisting += saved.get<ArrayList<String>>(KEY_REMOVED).orEmpty()
        return start.copy(
            type = DocType.valueOf(type),
            bikeId = saved.get<Long>(KEY_BIKE),
            label = saved.get<String>(KEY_LABEL).orEmpty(),
            expiry = saved.get<Long>(KEY_EXPIRY)?.let(LocalDate::ofEpochDay),
            photos = saved.get<ArrayList<String>>(KEY_PHOTOS).orEmpty(),
        )
    }

    private fun keep(s: DocumentEditorState) {
        saved[KEY_TYPE] = s.type.name
        saved[KEY_BIKE] = s.bikeId
        saved[KEY_LABEL] = s.label
        saved[KEY_EXPIRY] = s.expiry?.toEpochDay()
        saved[KEY_PHOTOS] = ArrayList(s.photos)
        saved[KEY_ADDED] = ArrayList(addedThisSession)
        saved[KEY_REMOVED] = ArrayList(removedExisting)
    }

    fun setType(type: DocType) = _state.update {
        val bikeId = if (type == DocType.DRIVING_LICENCE) null else it.bikeId ?: it.bikes.firstOrNull()?.id
        it.copy(type = type, bikeId = bikeId)
    }

    fun setBike(id: Long) = _state.update { it.copy(bikeId = id) }
    fun setLabel(value: String) = _state.update { it.copy(label = value.take(40)) }
    fun setExpiry(date: LocalDate) = _state.update { it.copy(expiry = date, expiryMissing = false) }
    fun dismissPhotoLimit() = _state.update { it.copy(showPhotoLimit = false) }
    fun dismissPhotoFailed() = _state.update { it.copy(photoFailed = false) }

    /** True if another photo may be added now; otherwise shows the "Pro" message. */
    fun canAddPhoto(): Boolean = allowed(pro.isPro.value)

    private fun allowed(isPro: Boolean): Boolean {
        val ok = PhotoLimits.canAddMore(_state.value.photos.size, isPro)
        if (!ok) _state.update { it.copy(showPhotoLimit = true) }
        return ok
    }

    /** [tempFile] is a camera capture to delete once it has been imported. */
    fun addPhoto(uri: Uri, tempFile: File? = null) {
        viewModelScope.launch {
            // Read the stored flag: right after the app is recreated the in-memory one may not be loaded yet.
            if (!allowed(pro.isProNow())) {
                tempFile?.delete()
                return@launch
            }
            val name = documents.photos.import(uri)
            tempFile?.delete()
            if (name == null) {
                _state.update { it.copy(photoFailed = true) }
            } else {
                addedThisSession += name
                _state.update { it.copy(photos = it.photos + name) }
            }
        }
    }

    fun removePhoto(name: String) {
        val addedNow = addedThisSession.remove(name)
        if (!addedNow) removedExisting += name
        _state.update { it.copy(photos = it.photos - name) }
        if (addedNow) viewModelScope.launch { documents.photos.delete(listOf(name)) }
    }

    fun save() {
        val s = _state.value
        val expiry = s.expiry
        if (expiry == null) {
            _state.update { it.copy(expiryMissing = true) }
            return
        }
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            documents.save(
                VehicleDocument(
                    id = original?.id ?: 0,
                    bikeId = if (s.needsBike) s.bikeId else null,
                    type = s.type,
                    label = s.label.trim().ifEmpty { null },
                    expiryDate = expiry,
                    photoPaths = s.photos,
                ),
            )
            documents.photos.delete(removedExisting)
            _state.update { it.copy(saving = false, finished = true) }
        }
    }

    fun delete() {
        val doc = original ?: return
        viewModelScope.launch {
            documents.delete(doc)
            documents.photos.delete(addedThisSession)
            _state.update { it.copy(finished = true) }
        }
    }

    /**
     * The rider left without saving: forget the photos copied in during this edit. Called from the
     * back button only, never because Android destroyed the screen.
     */
    fun discard() {
        addedThisSession.forEach { documents.photos.file(it).delete() }
        addedThisSession.clear()
    }

    private companion object {
        const val KEY_TYPE = "type"
        const val KEY_BIKE = "bikeId"
        const val KEY_LABEL = "label"
        const val KEY_EXPIRY = "expiry"
        const val KEY_PHOTOS = "photos"
        const val KEY_ADDED = "added"
        const val KEY_REMOVED = "removed"
    }
}
