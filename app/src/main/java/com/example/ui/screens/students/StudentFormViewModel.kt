package com.example.ui.screens.students

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.CardValidityUtils
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.repository.SchoolRepository
import com.example.domain.card.CardBitmapRenderer
import com.example.domain.card.CardExportManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class GeneratedCardPreview(
    val student: StudentEntity,
    val classroomName: String,
    val rectoBitmap: Bitmap,
    val versoBitmap: Bitmap,
    val isBackShown: Boolean = false
)

data class StudentFormUiState(
    val isEditMode: Boolean = false,
    val studentId: String = "",
    val classrooms: List<ClassroomEntity> = emptyList(),
    val selectedClassroomId: String? = null,
    val lastName: String = "",
    val firstName: String = "",
    val birthDateAndPlace: String = "",
    val matricule: String = "",
    val autoMatriculeEnabled: Boolean = true,
    val matriculePrefix: String = AcademicYearDefaults.defaultMatriculePrefix(),
    val parentContact: String = "",
    val sex: String = "",
    val issueDate: String = CardValidityUtils.todayFormatted(),
    val expiryDate: String = CardValidityUtils.computeExpiryDate(
        CardValidityUtils.todayFormatted(),
        CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
    ),
    val validityYears: Int = CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
    val photoPath: String? = null,
    val pendingCropBitmap: Bitmap? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val generatedPreview: GeneratedCardPreview? = null,
    val pendingSaveFile: Pair<File, String>? = null
)

class StudentFormViewModel(
    private val repository: SchoolRepository,
    private val cardRenderer: CardBitmapRenderer,
    private val cardExportManager: CardExportManager,
    private val schoolId: String,
    private val initialClassroomId: String?,
    private val editingStudentId: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        StudentFormUiState(
            isEditMode = !editingStudentId.isNullOrBlank(),
            studentId = editingStudentId.orEmpty(),
            selectedClassroomId = initialClassroomId
        )
    )
    val uiState: StateFlow<StudentFormUiState> = _uiState.asStateFlow()

    private var schoolProfile: SchoolProfileEntity? = null
    private var existingCreatedAt: Long = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            schoolProfile = repository.getSchoolProfile(schoolId)
            val prefix = schoolProfile?.matriculePrefix?.ifBlank { AcademicYearDefaults.defaultMatriculePrefix() }
                ?: AcademicYearDefaults.defaultMatriculePrefix()
            val validityYears = CardValidityUtils.clampValidityYears(
                schoolProfile?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
            )
            _uiState.update { state ->
                val defaultIssue = if (CardValidityUtils.isValidDateString(state.issueDate)) state.issueDate else CardValidityUtils.todayFormatted()
                val updatedExpiry = if (!state.isEditMode) {
                    CardValidityUtils.computeExpiryDate(defaultIssue, validityYears)
                } else {
                    state.expiryDate
                }
                state.copy(
                    matriculePrefix = prefix,
                    validityYears = validityYears,
                    issueDate = defaultIssue,
                    expiryDate = updatedExpiry
                )
            }

            if (!editingStudentId.isNullOrBlank()) {
                val student = repository.getStudentById(schoolId, editingStudentId)
                if (student != null) {
                    existingCreatedAt = student.createdAt
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = student.issueDate,
                        expiryDate = student.expiryDate,
                        createdAtMillis = student.createdAt,
                        validityYears = validityYears
                    )
                    _uiState.update {
                        it.copy(
                            studentId = student.id,
                            selectedClassroomId = student.classroomId,
                            lastName = student.lastName,
                            firstName = student.firstName,
                            birthDateAndPlace = student.birthDateAndPlace,
                            matricule = student.matricule,
                            autoMatriculeEnabled = false,
                            parentContact = student.parentContact,
                            sex = student.sex,
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
                            photoPath = student.photoPath
                        )
                    }
                }
            } else {
                regenerateMatricule()
            }

            repository.observeClassrooms(schoolId).collect { classes ->
                _uiState.update { state ->
                    val chosenId = state.selectedClassroomId?.takeIf { id -> classes.any { it.id == id } }
                        ?: classes.firstOrNull()?.id
                    state.copy(classrooms = classes, selectedClassroomId = chosenId)
                }
            }
        }
    }

    fun onLastNameChanged(value: String) = _uiState.update { it.copy(lastName = value, errorMessage = null) }
    fun onFirstNameChanged(value: String) = _uiState.update { it.copy(firstName = value, errorMessage = null) }
    fun onBirthChanged(value: String) = _uiState.update { it.copy(birthDateAndPlace = value, errorMessage = null) }
    fun onClassroomSelected(id: String) = _uiState.update { it.copy(selectedClassroomId = id, errorMessage = null) }
    fun onParentContactChanged(value: String) = _uiState.update { it.copy(parentContact = value, errorMessage = null) }
    fun onSexChanged(value: String) = _uiState.update { it.copy(sex = value, errorMessage = null) }

    fun onIssueDateChanged(value: String) {
        _uiState.update { state ->
            val newExpiry = if (CardValidityUtils.isValidDateString(value)) {
                CardValidityUtils.computeExpiryDate(value, state.validityYears)
            } else {
                state.expiryDate
            }
            state.copy(issueDate = value, expiryDate = newExpiry, errorMessage = null)
        }
    }

    fun onExpiryDateChanged(value: String) = _uiState.update { it.copy(expiryDate = value, errorMessage = null) }

    fun onMatriculeChanged(value: String) {
        _uiState.update { it.copy(matricule = value, autoMatriculeEnabled = false, errorMessage = null) }
    }

    fun onPrefixChanged(value: String) {
        _uiState.update { it.copy(matriculePrefix = value, errorMessage = null) }
        if (_uiState.value.autoMatriculeEnabled) {
            regenerateMatricule(value)
        }
    }

    fun toggleAutoMatricule(enabled: Boolean) {
        _uiState.update { it.copy(autoMatriculeEnabled = enabled, errorMessage = null) }
        if (enabled) regenerateMatricule(_uiState.value.matriculePrefix)
    }

    fun regenerateMatricule(prefixOverride: String? = null) {
        viewModelScope.launch {
            val prefix = prefixOverride ?: _uiState.value.matriculePrefix
            val generated = repository.generateNextMatricule(schoolId, prefix)
            _uiState.update { it.copy(matricule = generated, errorMessage = null) }
        }
    }

    fun createCameraUri() = repository.mediaStorage.createCameraCaptureUri()

    fun onPhotoPicked(uri: Uri) {
        viewModelScope.launch {
            val bmp = repository.mediaStorage.decodeBitmapFromUri(uri, maxDimension = 1400)
            if (bmp == null) {
                _uiState.update { it.copy(errorMessage = "Impossible de lire la photo sélectionnée.") }
            } else {
                _uiState.update { it.copy(pendingCropBitmap = bmp, errorMessage = null) }
            }
        }
    }

    fun dismissCrop() {
        _uiState.update { it.copy(pendingCropBitmap = null) }
    }

    fun confirmPhotoCrop(cropped: Bitmap) {
        val prev = _uiState.value.photoPath
        viewModelScope.launch {
            val savedPath = repository.mediaStorage.saveSchoolBitmap(
                schoolId = schoolId,
                subFolder = "students",
                fileNamePrefix = "stu",
                bitmap = cropped,
                preserveTransparency = false,
                previousPath = prev
            )
            _uiState.update { it.copy(photoPath = savedPath, pendingCropBitmap = null, errorMessage = null) }
        }
    }

    fun saveAndGenerateCard() {
        val state = _uiState.value
        val classId = state.selectedClassroomId
        if (classId.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Veuillez sélectionner une classe.") }
            return
        }
        if (!CardValidityUtils.isValidDateString(state.issueDate)) {
            _uiState.update { it.copy(errorMessage = "La date d'émission doit être au format JJ/MM/AAAA.") }
            return
        }
        if (!CardValidityUtils.isValidDateString(state.expiryDate)) {
            _uiState.update { it.copy(errorMessage = "La date de validité doit être au format JJ/MM/AAAA.") }
            return
        }
        val classroomName = state.classrooms.firstOrNull { it.id == classId }?.name.orEmpty()
        val student = StudentEntity(
            id = state.studentId,
            schoolId = schoolId,
            classroomId = classId,
            lastName = state.lastName,
            firstName = state.firstName,
            birthDateAndPlace = state.birthDateAndPlace,
            matricule = state.matricule,
            parentContact = state.parentContact,
            sex = state.sex,
            photoPath = state.photoPath,
            issueDate = state.issueDate.trim(),
            expiryDate = state.expiryDate.trim(),
            createdAt = existingCreatedAt
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.saveStudent(student)
                .onSuccess { savedId ->
                    val persisted = repository.getStudentById(schoolId, savedId) ?: student.copy(id = savedId)
                    val profile = repository.getSchoolProfile(schoolId) ?: schoolProfile ?: SchoolProfileEntity(schoolId = schoolId)
                    val (recto, verso) = withContext(Dispatchers.Default) {
                        cardRenderer.renderRecto(profile, persisted, classroomName, true) to
                            cardRenderer.renderVerso(profile, persisted, classroomName, true)
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            studentId = savedId,
                            generatedPreview = GeneratedCardPreview(
                                student = persisted,
                                classroomName = classroomName,
                                rectoBitmap = recto,
                                versoBitmap = verso
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Impossible d'enregistrer cet élève."
                        )
                    }
                }
        }
    }

    fun toggleGeneratedCardSide() {
        _uiState.update { state ->
            val current = state.generatedPreview ?: return@update state
            state.copy(generatedPreview = current.copy(isBackShown = !current.isBackShown))
        }
    }

    fun shareGeneratedPdf() {
        val preview = _uiState.value.generatedPreview ?: return
        viewModelScope.launch {
            val profile = repository.getSchoolProfile(schoolId) ?: return@launch
            val pdfFile = cardExportManager.generateSingleStudentPdf(profile, preview.student, preview.classroomName)
            cardExportManager.shareFile(pdfFile, "application/pdf", "Partager la carte PDF")
        }
    }

    fun prepareSaveGeneratedPdf(onReady: (File, String) -> Unit) {
        val preview = _uiState.value.generatedPreview ?: return
        viewModelScope.launch {
            val profile = repository.getSchoolProfile(schoolId) ?: return@launch
            val pdfFile = cardExportManager.generateSingleStudentPdf(profile, preview.student, preview.classroomName)
            onReady(pdfFile, pdfFile.name)
        }
    }

    fun copyExportToUri(file: File, uri: Uri) {
        viewModelScope.launch {
            cardExportManager.copyFileToUri(file, uri)
        }
    }

    fun resetForAnotherStudent() {
        val today = CardValidityUtils.todayFormatted()
        _uiState.update { state ->
            state.copy(
                isEditMode = false,
                studentId = "",
                lastName = "",
                firstName = "",
                birthDateAndPlace = "",
                parentContact = "",
                sex = "",
                issueDate = today,
                expiryDate = CardValidityUtils.computeExpiryDate(today, state.validityYears),
                photoPath = null,
                autoMatriculeEnabled = true,
                generatedPreview = null,
                errorMessage = null
            )
        }
        regenerateMatricule()
    }

    fun dismissGeneratedPreview() {
        _uiState.update { it.copy(generatedPreview = null) }
    }
}
