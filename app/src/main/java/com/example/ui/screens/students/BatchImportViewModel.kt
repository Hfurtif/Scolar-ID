package com.example.ui.screens.students

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ImportCandidate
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
    val errorMessage: String? = null,
    val importedCount: Int? = null
) {
    val issueCount: Int get() = candidates.count { it.hasIssues }
    val duplicateCount: Int get() = candidates.count { it.isDuplicateInBatch || it.isDuplicateInSchool }
    val missingCount: Int get() = candidates.count { it.missingFields.isNotEmpty() }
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
    private var selectedFileUri: Uri? = null

    init {
        viewModelScope.launch {
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            repository.observeClassroom(schoolId, classroomId).collect { classroom ->
                _uiState.update { it.copy(classroomName = classroom?.name.orEmpty()) }
            }
        }
    }

    fun onFileSelected(uri: Uri) {
        selectedFileUri = uri
        viewModelScope.launch {
            val fileName = parser.queryDisplayName(uri)
            _uiState.update { it.copy(isParsing = true, selectedFileName = fileName, errorMessage = null, importedCount = null) }
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            parser.parseUri(uri, existingSchoolMatricules)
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
                candidates = parser.revalidateCandidates(replaced, existingSchoolMatricules),
                errorMessage = null
            )
        }
    }

    fun removeCandidate(tempId: String) {
        _uiState.update { state ->
            val remaining = state.candidates.filterNot { it.tempId == tempId }
            state.copy(
                candidates = parser.revalidateCandidates(remaining, existingSchoolMatricules),
                errorMessage = null
            )
        }
    }

    fun autoFillMissingMatricules() {
        viewModelScope.launch {
            val profile = repository.getSchoolProfile(schoolId)
            val prefix = profile?.matriculePrefix?.ifBlank { "EL-2026-" } ?: "EL-2026-"
            existingSchoolMatricules = repository.getAllExistingMatricules(schoolId)
            val used = existingSchoolMatricules.toMutableSet()
            _uiState.value.candidates.forEach {
                if (it.matricule.isNotBlank() && !it.isDuplicateInBatch && !it.isDuplicateInSchool) {
                    used.add(it.matricule.trim().uppercase(Locale.ROOT))
                }
            }
            var counter = used.size + 1
            val updated = _uiState.value.candidates.map { item ->
                if (item.matricule.isBlank() || item.isDuplicateInBatch || item.isDuplicateInSchool) {
                    var candidateMat: String
                    do {
                        candidateMat = "$prefix${String.format(Locale.ROOT, "%04d", counter)}"
                        counter++
                    } while (!used.add(candidateMat.uppercase(Locale.ROOT)))
                    item.copy(matricule = candidateMat)
                } else {
                    used.add(item.matricule.trim().uppercase(Locale.ROOT))
                    item
                }
            }
            _uiState.update {
                it.copy(
                    candidates = parser.revalidateCandidates(updated, existingSchoolMatricules),
                    errorMessage = null
                )
            }
        }
    }

    fun confirmImport(onSuccess: () -> Unit) {
        val list = _uiState.value.candidates
        if (list.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Aucun élève à importer.") }
            return
        }
        if (list.any { it.hasIssues }) {
            _uiState.update {
                it.copy(errorMessage = "Veuillez corriger ou supprimer les lignes signalées (champs manquants ou doublons) avant de valider.")
            }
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
