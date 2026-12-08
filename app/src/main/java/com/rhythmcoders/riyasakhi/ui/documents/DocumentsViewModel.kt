package com.rhythmcoders.riyasakhi.ui.documents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rhythmcoders.riyasakhi.data.model.VehicleDocument
import com.rhythmcoders.riyasakhi.data.repo.BikeRepository
import com.rhythmcoders.riyasakhi.data.repo.DocumentRepository
import com.rhythmcoders.riyasakhi.domain.DocStatus
import com.rhythmcoders.riyasakhi.domain.DocumentStatusCalculator
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DocItem(val doc: VehicleDocument, val daysLeft: Int, val status: DocStatus)

/** [bikeNickname] is null for the rider's own documents (driving licence). */
data class DocSection(val bikeNickname: String?, val items: List<DocItem>)

class DocumentsViewModel(bikes: BikeRepository, documents: DocumentRepository) : ViewModel() {
    private val today = MutableStateFlow(LocalDate.now())

    /** Null while loading. One section per bike that has documents, then the rider's own. */
    val sections: StateFlow<List<DocSection>?> =
        combine(bikes.observeActive(), documents.observeAll(), today) { bikeList, docs, day ->
            fun item(d: VehicleDocument): DocItem {
                val left = DocumentStatusCalculator.daysLeft(d.expiryDate, day)
                return DocItem(d, left, DocumentStatusCalculator.of(left))
            }
            val perBike = bikeList.mapNotNull { bike ->
                val items = docs.filter { it.bikeId == bike.id }.map(::item)
                if (items.isEmpty()) null else DocSection(bike.nickname, items)
            }
            val rider = docs.filter { it.bikeId == null }.map(::item)
            perBike + if (rider.isEmpty()) emptyList() else listOf(DocSection(null, rider))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Called when the app comes to the foreground, so statuses follow the calendar. */
    fun refresh() {
        today.value = LocalDate.now()
    }
}
