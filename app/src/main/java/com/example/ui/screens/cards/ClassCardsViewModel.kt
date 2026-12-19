package com.example.ui.screens.cards

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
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

data class StudentCardDetail(
    val student: StudentEntity,
    val rectoBitmap: Bitmap,
    val versoBitmap: Bitmap,
    val isBackShown: Boolean = false
)

data class ClassCardsUiState(
    val school: SchoolProfileEntity? = null,
    val classroom: ClassroomEntity? = null,
    val allStudents: List<StudentEntity> = emptyList(),
    val filteredStudents: List<StudentEntity> = emptyList(),
    val searchQuery: String = "",
    val onlyMissingPhotos: Boolean = false,
    val selectedCardDetail: StudentCardDetail? = null,
    val isExporting: Boolean = false,
    val statusMessage: String? = null,
    val batchPhotoReport: BatchPhotoImportReport? = null
)

class ClassCardsViewModel(
    private val repository: SchoolRepository,
    val cardRenderer: CardBitmapRenderer,
    private val cardExportManager: CardExportManager,
    private val parser: StudentImportParser,
    private val schoolId: String,
    private val classroomId: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _onlyMissingPhotos = MutableStateFlow(false)
    private val _localState = MutableStateFlow(LocalOverlayState())

    private data class LocalOverlayState(
        val selectedCardDetail: StudentCardDetail? = null,
        val isExporting: Boolean = false,
        val statusMessage: String? = null,
        val batchPhotoReport: BatchPhotoImportReport? = null
    )

    val uiState: StateFlow<ClassCardsUiState> = combine(
        repository.observeSchoolProfile(schoolId),
        repository.observeClassroom(schoolId, classroomId),
        repository.observeStudentsByClassroom(schoolId, classroomId),
        _searchQuery,
        _onlyMissingPhotos,
        _localState
    ) { values ->
        val school = values[0] as SchoolProfileEntity?
        val classroom = values[1] as ClassroomEntity?
        @Suppress("UNCHECKED_CAST")
        val students = values[2] as List<StudentEntity>
        val query = values[3] as String
        val missingOnly = values[4] as Boolean
        val overlay = values[5] as LocalOverlayState

        val filtered = students.filter { student ->
            val matchesQuery = query.isBlank() ||
                student.lastName.contains(query, ignoreCase = true) ||
                student.firstName.contains(query, ignoreCase = true) ||
                student.matricule.contains(query, ignoreCase = true)
            val matchesMissing = !missingOnly || student.photoPath.isNullOrBlank()
            matchesQuery && matchesMissing
        }

        ClassCardsUiState(
            school = school,
            classroom = classroom,
            allStudents = students,
            filteredStudents = filtered,
            searchQuery = query,
            onlyMissingPhotos = missingOnly,
            selectedCardDetail = overlay.selectedCardDetail,
            isExporting = overlay.isExporting,
            statusMessage = overlay.statusMessage,
            batchPhotoReport = overlay.batchPhotoReport
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ClassCardsUiState()
    )

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun toggleMissingPhotosFilter() {
        _onlyMissingPhotos.value = !_onlyMissingPhotos.value
    }

    fun openStudentDetail(student: StudentEntity) {
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name.orEmpty()
        viewModelScope.launch {
            val (recto, verso) = withContext(Dispatchers.Default) {
                cardRenderer.renderRecto(school, student, className, true) to
                    cardRenderer.renderVerso(school, student, className, true)
            }
            _localState.update {
                it.copy(
                    selectedCardDetail = StudentCardDetail(
                        student = student,
                        rectoBitmap = recto,
                        versoBitmap = verso
                    )
                )
            }
        }
    }

    fun dismissStudentDetail() {
        _localState.update { it.copy(selectedCardDetail = null) }
    }

    fun toggleDetailFlip() {
        _localState.update { state ->
            val detail = state.selectedCardDetail ?: return@update state
            state.copy(selectedCardDetail = detail.copy(isBackShown = !detail.isBackShown))
        }
    }

    fun deleteStudent(student: StudentEntity) {
        viewModelScope.launch {
            repository.deleteStudent(schoolId, student)
            _localState.update {
                it.copy(
                    selectedCardDetail = null,
                    statusMessage = "Élève ${student.lastName} ${student.firstName} supprimé."
                )
            }
        }
    }

    fun renewStudentCard(student: StudentEntity, issueDate: String, expiryDate: String) {
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name.orEmpty()
        viewModelScope.launch {
            repository.renewStudentCard(schoolId, student, issueDate, expiryDate)
                .onSuccess {
                    val refreshed = repository.getStudentById(schoolId, student.id)
                        ?: student.copy(issueDate = issueDate, expiryDate = expiryDate)
                    val (recto, verso) = withContext(Dispatchers.Default) {
                        cardRenderer.renderRecto(school, refreshed, className, true) to
                            cardRenderer.renderVerso(school, refreshed, className, true)
                    }
                    _localState.update { state ->
                        state.copy(
                            selectedCardDetail = state.selectedCardDetail?.takeIf { it.student.id == student.id }?.copy(
                                student = refreshed,
                                rectoBitmap = recto,
                                versoBitmap = verso
                            ) ?: state.selectedCardDetail,
                            statusMessage = "Carte renouvelée — valable jusqu'au $expiryDate."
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

    fun updateClassroomIssueDate(issueDate: String, expiryDate: String) {
        viewModelScope.launch {
            repository.updateClassroomCardDates(schoolId, classroomId, issueDate, expiryDate)
                .onSuccess { updatedCount ->
                    _localState.update {
                        it.copy(
                            statusMessage = "Dates mises à jour pour $updatedCount élève(s) — valables jusqu'au $expiryDate."
                        )
                    }
                }
                .onFailure { err ->
                    _localState.update {
                        it.copy(statusMessage = err.message ?: "Impossible de mettre à jour les dates de la classe.")
                    }
                }
        }
    }

    fun exportSingleStudentPdf(saveToDevice: ((File, String) -> Unit)? = null) {
        val detail = _localState.value.selectedCardDetail ?: return
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name.orEmpty()
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val pdfFile = cardExportManager.generateSingleStudentPdf(school, detail.student, className)
            _localState.update {
                it.copy(
                    isExporting = false,
                    statusMessage = "PDF généré avec succès."
                )
            }
            if (saveToDevice != null) {
                saveToDevice(pdfFile, pdfFile.name)
            } else {
                cardExportManager.shareFile(pdfFile, "application/pdf", "Carte scolaire PDF")
            }
        }
    }

    fun exportSingleStudentPngs() {
        val detail = _localState.value.selectedCardDetail ?: return
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name.orEmpty()
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val (rectoFile, versoFile) = cardExportManager.generateSingleStudentPngs(school, detail.student, className)
            _localState.update { it.copy(isExporting = false) }
            cardExportManager.shareMultipleFiles(
                listOf(rectoFile, versoFile),
                "image/png",
                "Images PNG de la carte"
            )
        }
    }

    fun exportAllClassPdf(saveToDevice: ((File, String) -> Unit)? = null) {
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name ?: "Classe"
        val students = uiState.value.allStudents
        if (students.isEmpty()) {
            _localState.update { it.copy(statusMessage = "Aucun élève dans cette classe à exporter.") }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val pdfFile = cardExportManager.generateClassroomPdf(school, className, students)
            _localState.update {
                it.copy(
                    isExporting = false,
                    statusMessage = "PDF de la classe généré avec succès."
                )
            }
            if (saveToDevice != null) {
                saveToDevice(pdfFile, pdfFile.name)
            } else {
                cardExportManager.shareFile(pdfFile, "application/pdf", "Cartes de la classe $className (PDF A4)")
            }
        }
    }

    fun exportAllClassPngZip(saveToDevice: ((File, String) -> Unit)? = null) {
        val school = uiState.value.school ?: return
        val className = uiState.value.classroom?.name ?: "Classe"
        val students = uiState.value.allStudents
        if (students.isEmpty()) {
            _localState.update { it.copy(statusMessage = "Aucun élève dans cette classe à exporter.") }
            return
        }
        viewModelScope.launch {
            _localState.update { it.copy(isExporting = true) }
            val zipFile = cardExportManager.generateClassroomPngZip(school, className, students)
            _localState.update { it.copy(isExporting = false) }
            if (saveToDevice != null) {
                saveToDevice(zipFile, zipFile.name)
            } else {
                cardExportManager.shareFile(zipFile, "application/zip", "Cartes PNG de la classe $className")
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
            val report = repository.matchAndSaveBatchPhotos(schoolId, classroomId, pairs)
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
