package com.example.ui.screens.teachers

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.TeacherEntity
import com.example.data.repository.BatchPhotoImportReport
import com.example.data.repository.SchoolRepository
import com.example.domain.card.CardBitmapRenderer
import com.example.domain.card.CardExportManager
import com.example.domain.importer.StudentImportParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class TeacherCardDetail(
    val teacher: TeacherEntity,
    val rectoBitmap: Bitmap,
    val versoBitmap: Bitmap,
    val isBackShown: Boolean = false
)

data class TeachersUiState(
    val school: SchoolProfileEntity? = null,
    val allTeachers: List<TeacherEntity> = emptyList(),
    val filteredTeachers: List<TeacherEntity> = emptyList(),
    val searchQuery: String = "",
    val onlyIncompleteOrMissingPhoto: Boolean = false,
    val selectedCardDetail: TeacherCardDetail? = null,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val batchPhotoReport: BatchPhotoImportReport? = null
)

class TeachersViewModel(
    private val repository: SchoolRepository,
    val cardRenderer: CardBitmapRenderer,
    private val cardExportManager: CardExportManager,
    private val parser: StudentImportParser,
    private val schoolId: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _onlyIncomplete = MutableStateFlow(false)
    private val _localState = MutableStateFlow(LocalOverlayState())

    private data class LocalOverlayState(
        val selectedCardDetail: TeacherCardDetail? = null,
        val isExporting: Boolean = false,
        val statusMessage: String? = null,
        val batchPhotoReport: BatchPhotoImportReport? = null
    )

    val uiState: StateFlow<TeachersUiState> = combine(
        repository.observeSchoolProfile(schoolId),
        repository.observeTeachers(schoolId),
        _searchQuery,
        _onlyIncomplete,
        _localState
    ) { school, teachers, query, incompleteOnly, overlay ->
        val filtered = teachers.filter { teacher ->
            val matchesQuery = query.isBlank() ||
                teacher.lastName.contains(query, ignoreCase = true) ||
                teacher.firstName.contains(query, ignoreCase = true) ||
                teacher.matricule.contains(query, ignoreCase = true) ||
                teacher.role.contains(query, ignoreCase = true) ||
                teacher.subjects.contains(query, ignoreCase = true)
            val matchesFilter = !incompleteOnly || !teacher.isCardComplete
            matchesQuery && matchesFilter
        }

        TeachersUiState(
            school = school,
            allTeachers = teachers,
            filteredTeachers = filtered,
            searchQuery = query,
            onlyIncompleteOrMissingPhoto = incompleteOnly,
            selectedCardDetail = overlay.selectedCardDetail,
            isExporting = overlay.isExporting,
            statusMessage = overlay.statusMessage,
            batchPhotoReport = overlay.batchPhotoReport
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = TeachersUiState()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun toggleIncompleteFilter() {
        _onlyIncomplete.value = !_onlyIncomplete.value
    }

    fun updateTeacherAccentColor(hexColor: String) {
        viewModelScope.launch {
            repository.updateTeacherAccentColor(schoolId, hexColor)
            _localState.update {
                it.copy(statusMessage = "Couleur d'accent des cartes professionnelles mise à jour.")
            }
        }
    }

    fun openTeacherDetail(teacher: TeacherEntity) {
        val school = uiState.value.school ?: return
        viewModelScope.launch {
            val (recto, verso) = withContext(Dispatchers.Default) {
                cardRenderer.renderTeacherRecto(school, teacher, clipRoundedCorners = true) to
                    cardRenderer.renderTeacherVerso(school, teacher, clipRoundedCorners = true)
            }
            _localState.update {
                it.copy(
                    selectedCardDetail = TeacherCardDetail(
                        teacher = teacher,
                        rectoBitmap = recto,
                        versoBitmap = verso
                    )
                )
            }
        }
    }

    fun dismissTeacherDetail() {
        _localState.update { it.copy(selectedCardDetail = null) }
    }

    fun toggleDetailFlip() {
        _localState.update { state ->
            val detail = state.selectedCardDetail ?: return@update state
            state.copy(selectedCardDetail = detail.copy(isBackShown = !detail.isBackShown))
        }
    }

    fun deleteTeacher(teacher: TeacherEntity) {
        viewModelScope.launch {
            repository.deleteTeacher(schoolId, teacher)
            _localState.update {
                it.copy(
                    selectedCardDetail = null,
                    statusMessage = "Enseignant ${teacher.lastName} ${teacher.firstName} supprimé."
                )
            }
        }
    }

    fun renewTeacherCard(teacher: TeacherEntity, issueDate: String, expiryDate: String) {
        val school = uiState.value.school ?: return
        viewModelScope.launch {
            repository.renewTeacherCard(schoolId, teacher, issueDate, expiryDate)
                .onSuccess {
                    val refreshed = repository.getTeacherById(schoolId, teacher.id)
                        ?: teacher.copy(issueDate = issueDate, expiryDate = expiryDate)
                    val (recto, verso) = withContext(Dispatchers.Default) {
                        cardRenderer.renderTeacherRecto(school, refreshed, clipRoundedCorners = true) to
                            cardRenderer.renderTeacherVerso(school, refreshed, clipRoundedCorners = true)
                    }
                    _localState.update { state ->
                        state.copy(
                            selectedCardDetail = state.selectedCardDetail?.takeIf { it.teacher.id == teacher.id }?.copy(
                                teacher = refreshed,
                                rectoBitmap = recto,
                                versoBitmap = verso
                            ) ?: state.selectedCardDetail,
                            statusMessage = "Carte professionnelle renouvelée — valable jusqu'au $expiryDate."
                        )
                    }
                }
                .onFailure { err ->
                    _localState.update {
                        it.copy(statusMessage = err.message ?: "Impossible de renouveler la carte.")
                    }
                }
        }
    }

    fun exportSingleTeacherPdf(saveToDevice: ((File, String) -> Unit)? = null) {
        val detail = _localState.value.selectedCardDetail ?: return
        val school = uiState.value.school ?: return
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val pdfFile = cardExportManager.generateSingleTeacherPdf(school, detail.teacher)
            _localState.update {
                it.copy(
                    isExporting = false,
                    statusMessage = "PDF généré avec succès."
                )
            }
            if (saveToDevice != null) {
                saveToDevice(pdfFile, pdfFile.name)
            } else {
                cardExportManager.shareFile(pdfFile, "application/pdf", "Carte professionnelle PDF")
            }
        }
    }

    fun exportSingleTeacherPngs() {
        val detail = _localState.value.selectedCardDetail ?: return
        val school = uiState.value.school ?: return
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val (rectoFile, versoFile) = cardExportManager.generateSingleTeacherPngs(school, detail.teacher)
            _localState.update { it.copy(isExporting = false) }
            cardExportManager.shareMultipleFiles(
                listOf(rectoFile, versoFile),
                "image/png",
                "Images PNG de la carte professionnelle"
            )
        }
    }

    fun exportAllTeachersPdf(saveToDevice: ((File, String) -> Unit)? = null) {
        val school = uiState.value.school ?: return
        val teachers = uiState.value.allTeachers
        if (teachers.isEmpty()) {
            _localState.update { it.copy(statusMessage = "Aucun enseignant à exporter.") }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val pdfFile = cardExportManager.generateAllTeachersPdf(school, teachers)
            _localState.update {
                it.copy(
                    isExporting = false,
                    statusMessage = "PDF des enseignants généré avec succès."
                )
            }
            if (saveToDevice != null) {
                saveToDevice(pdfFile, pdfFile.name)
            } else {
                cardExportManager.shareFile(pdfFile, "application/pdf", "Cartes professionnelles enseignants (PDF A4)")
            }
        }
    }

    fun exportAllTeachersPngZip(saveToDevice: ((File, String) -> Unit)? = null) {
        val school = uiState.value.school ?: return
        val teachers = uiState.value.allTeachers
        if (teachers.isEmpty()) {
            _localState.update { it.copy(statusMessage = "Aucun enseignant à exporter.") }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val zipFile = cardExportManager.generateAllTeachersPngZip(school, teachers)
            _localState.update { it.copy(isExporting = false) }
            if (saveToDevice != null) {
                saveToDevice(zipFile, zipFile.name)
            } else {
                cardExportManager.shareFile(zipFile, "application/zip", "Cartes PNG enseignants (ZIP)")
            }
        }
    }

    fun copyFileToUri(source: File, targetUri: Uri) {
        viewModelScope.launch {
            cardExportManager.copyFileToUri(source, targetUri)
                .onSuccess {
                    _localState.update { it.copy(statusMessage = "Fichier enregistré avec succès.") }
                }
                .onFailure { err ->
                    _localState.update { it.copy(statusMessage = err.message ?: "Échec de l'enregistrement.") }
                }
        }
    }

    fun onBatchPhotosPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val pairs = uris.map { uri -> parser.queryDisplayName(uri) to uri }
            val report = repository.matchAndSaveBatchTeacherPhotos(schoolId, pairs)
            _localState.update {
                it.copy(
                    isExporting = false,
                    batchPhotoReport = report
                )
            }
        }
    }

    fun dismissBatchPhotoReport() {
        _localState.update { it.copy(batchPhotoReport = null) }
    }

    fun clearStatusMessage() {
        _localState.update { it.copy(statusMessage = null) }
    }
}
