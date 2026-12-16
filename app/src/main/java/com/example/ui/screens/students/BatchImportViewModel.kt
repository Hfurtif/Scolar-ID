package com.example.ui.screens.students

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.ExistingStudentAction
import com.example.data.model.ImportCandidate
import com.example.data.model.StudentEntity
import com.example.data.repository.SchoolRepository
import com.example.domain.importer.StudentImportParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class BatchImportUiState(
    val classroomName: String = "",
    val selectedFileName: String? = null,
    val candidates: List<ImportCandidate> = emptyList(),
    val isParsing: Boolean = false,
    val isImporting: Boolean = false,
    val showExistingConflictDialog: Boolean = false,
    val errorMessage: String? = null,
    val importedCount: Int? = null
) {
    val blockingDuplicateCount: Int get() = candidates.count { it.hasBlockingDuplicates }
    val existingMatchCount: Int get() = candidates.count { it.isExistingIdentityMatch }
    val incompleteCount: Int get() = candidates.count { it.isIncomplete }
    val noNameCount: Int get() = candidates.count { it.lastName.isBlank() && it.firstName.isBlank() }
    val hasBlockingErrors: Boolean get() = blockingDuplicateCount > 0 || noNameCount > 0
}

class BatchImportViewModel(
    private val repository: SchoolRepository,
    private val parser: StudentImportParser,
    private val schoolId: String,
    private val classroomId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(BatchImportUiState())
    val uiState: StateFlow<BatchImportUiState> = _uiState.asStateFlow()

    private var existingSchoolMatricules: Set<String> = emptySet()
    private var existingStudents: List<StudentEntity> = emptyList()
    private var selectedFileUri: Uri? = null

    init {
        viewModelScope.launch {
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            existingStudents = repository.getAllStudentsList(schoolId)
            repository.observeClassroom(schoolId, classroomId).collect { classroom ->
                _uiState.update { it.copy(classroomName = classroom?.name.orEmpty()) }
            }
        }
    }

    fun onFileSelected(uri: Uri) {
        selectedFileUri = uri
        viewModelScope.launch {
            val fileName = parser.queryDisplayName(uri)
            _uiState.update {
                it.copy(
                    isParsing = true,
                    selectedFileName = fileName,
                    showExistingConflictDialog = false,
                    errorMessage = null,
                    importedCount = null
                )
            }
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            existingStudents = repository.getAllStudentsList(schoolId)
            parser.parseUri(uri, existingSchoolMatricules, existingStudents)
                .onSuccess { list ->
                    _uiState.update { it.copy(isParsing = false, candidates = list) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            candidates = emptyList(),
                            errorMessage = err.message ?: "Erreur lors de la lecture du fichier."
                        )
                    }
                }
        }
    }

    fun updateCandidate(updated: ImportCandidate) {
        _uiState.update { state ->
            val replaced = state.candidates.map { if (it.tempId == updated.tempId) updated else it }
            state.copy(
                candidates = parser.revalidateCandidates(replaced, existingSchoolMatricules, existingStudents),
                errorMessage = null
            )
        }
    }

    fun removeCandidate(tempId: String) {
        _uiState.update { state ->
            val remaining = state.candidates.filterNot { it.tempId == tempId }
            state.copy(
                candidates = parser.revalidateCandidates(remaining, existingSchoolMatricules, existingStudents),
                errorMessage = null
            )
        }
    }

    fun setExistingAction(tempId: String, action: ExistingStudentAction) {
        _uiState.update { state ->
            val updated = state.candidates.map {
                if (it.tempId == tempId) it.copy(existingAction = action) else it
            }
            state.copy(candidates = updated, errorMessage = null)
        }
    }

    fun dismissExistingConflictDialog() {
        _uiState.update { it.copy(showExistingConflictDialog = false) }
    }

    fun applyActionToAllExistingAndImport(action: ExistingStudentAction, onSuccess: () -> Unit) {
        _uiState.update { state ->
            val updated = state.candidates.map {
                if (it.isExistingIdentityMatch) it.copy(existingAction = action) else it
            }
            state.copy(candidates = updated, showExistingConflictDialog = false)
        }
        confirmImport(bypassExistingDialog = true, onSuccess = onSuccess)
    }

    fun autoFillMissingMatricules() {
        viewModelScope.launch {
            val profile = repository.getSchoolProfile(schoolId)
            val prefix = profile?.matriculePrefix?.ifBlank { AcademicYearDefaults.defaultMatriculePrefix() }
                ?: AcademicYearDefaults.defaultMatriculePrefix()
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            existingStudents = repository.getAllStudentsList(schoolId)

            val used = existingSchoolMatricules.toMutableSet()
            _uiState.value.candidates.forEach {
                if (it.matricule.isNotBlank() && !it.isDuplicateInBatch && !it.isDuplicateInSchool) {
                    used.add(it.matricule.trim().uppercase(Locale.ROOT))
                }
            }
            var counter = used.size + 1
            val updated = _uiState.value.candidates.map { item ->
                if (!item.isExistingIdentityMatch &&
                    (item.matricule.isBlank() || item.isDuplicateInBatch || item.isDuplicateInSchool)
                ) {
                    var candidateMat: String
                    do {
                        candidateMat = "$prefix${String.format(Locale.ROOT, "%04d", counter)}"
                        counter++
                    } while (!used.add(candidateMat.uppercase(Locale.ROOT)))
                    item.copy(matricule = candidateMat)
                } else {
                    if (item.matricule.isNotBlank()) {
                        used.add(item.matricule.trim().uppercase(Locale.ROOT))
                    }
                    item
                }
            }
            _uiState.update {
                it.copy(
                    candidates = parser.revalidateCandidates(updated, existingSchoolMatricules, existingStudents),
                    errorMessage = null
                )
            }
        }
    }

    fun confirmImport(bypassExistingDialog: Boolean = false, onSuccess: () -> Unit) {
        val state = _uiState.value
        val list = state.candidates
        if (list.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Aucun élève à importer.") }
            return
        }
        if (state.noNameCount > 0) {
            _uiState.update {
                it.copy(errorMessage = "Veuillez renseigner au moins le nom ou le prénom sur chaque ligne (ou supprimer les lignes vides).")
            }
            return
        }
        if (state.blockingDuplicateCount > 0) {
            _uiState.update {
                it.copy(errorMessage = "Des matricules en doublon bloquent l'importation. Corrigez-les ou utilisez « Auto-matricules ».")
            }
            return
        }
        if (!bypassExistingDialog && state.existingMatchCount > 0) {
            _uiState.update { it.copy(showExistingConflictDialog = true) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true, errorMessage = null) }
            repository.importValidatedStudents(schoolId, classroomId, list)
                .onSuccess { count ->
                    val fileUri = selectedFileUri
                    val fileName = _uiState.value.selectedFileName
                    if (fileUri != null && !fileName.isNullOrBlank()) {
                        repository.enqueueImportedClassListUpload(
                            schoolId = schoolId,
                            classroomName = _uiState.value.classroomName,
                            sourceUri = fileUri,
                            displayName = fileName
                        )
                    }
                    _uiState.update { it.copy(isImporting = false, importedCount = count) }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            errorMessage = err.message ?: "Erreur lors de l'importation."
                        )
                    }
                }
        }
    }
}
