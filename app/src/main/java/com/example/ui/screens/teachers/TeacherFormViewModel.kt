package com.example.ui.screens.teachers

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.CardValidityUtils
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.TeacherEntity
import com.example.data.model.TeacherRolePresets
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

data class GeneratedTeacherCardPreview(
    val teacher: TeacherEntity,
    val rectoBitmap: Bitmap,
    val versoBitmap: Bitmap,
    val isBackShown: Boolean = false
)

data class TeacherFormUiState(
    val isEditMode: Boolean = false,
    val teacherId: String = "",
    val lastName: String = "",
    val firstName: String = "",
    val birthDateAndPlace: String = "",
    val selectedRolePreset: String = TeacherRolePresets.roles.first(),
    val customRoleText: String = "",
    val subjects: String = "",
    val matricule: String = "",
    val autoMatriculeEnabled: Boolean = true,
    val matriculePrefix: String = AcademicYearDefaults.defaultTeacherMatriculePrefix(),
    val phone: String = "",
    val sex: String = "",
    val startDate: String = "",
    val issueDate: String = CardValidityUtils.todayFormatted(),
    val expiryDate: String = CardValidityUtils.computeExpiryDate(
        CardValidityUtils.todayFormatted(),
        CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
    ),
    val validityYears: Int = CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
    val photoPath: String? = null,
    val pendingCropBitmap: Bitmap? = null,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val generatedPreview: GeneratedTeacherCardPreview? = null
) {
    val effectiveRole: String
        get() = if (selectedRolePreset.equals("Autre", ignoreCase = true)) {
            customRoleText.trim().ifBlank { "Autre" }
        } else {
            selectedRolePreset
        }
}

class TeacherFormViewModel(
    private val repository: SchoolRepository,
    private val cardRenderer: CardBitmapRenderer,
    private val cardExportManager: CardExportManager,
    private val schoolId: String,
    private val editingTeacherId: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TeacherFormUiState(
            isEditMode = !editingTeacherId.isNullOrBlank(),
            teacherId = editingTeacherId.orEmpty()
        )
    )
    val uiState: StateFlow<TeacherFormUiState> = _uiState.asStateFlow()

    private var schoolProfile: SchoolProfileEntity? = null
    private var existingCreatedAt: Long = System.currentTimeMillis()

    init {
        viewModelScope.launch {
            schoolProfile = repository.getSchoolProfile(schoolId)
            val prefix = schoolProfile?.teacherMatriculePrefix
                ?.ifBlank { AcademicYearDefaults.defaultTeacherMatriculePrefix() }
                ?: AcademicYearDefaults.defaultTeacherMatriculePrefix()
            val validityYears = CardValidityUtils.clampValidityYears(
                schoolProfile?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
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

            if (!editingTeacherId.isNullOrBlank()) {
                val teacher = repository.getTeacherById(schoolId, editingTeacherId)
                if (teacher != null) {
                    existingCreatedAt = teacher.createdAt
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = teacher.issueDate,
                        expiryDate = teacher.expiryDate,
                        createdAtMillis = teacher.createdAt,
                        validityYears = validityYears
                    )
                    val matchedPreset = TeacherRolePresets.roles.firstOrNull {
                        it.equals(teacher.role.trim(), ignoreCase = true)
                    }
                    _uiState.update {
                        it.copy(
                            teacherId = teacher.id,
                            lastName = teacher.lastName,
                            firstName = teacher.firstName,
                            birthDateAndPlace = teacher.birthDateAndPlace,
                            selectedRolePreset = matchedPreset ?: "Autre",
                            customRoleText = if (matchedPreset == null) teacher.role else "",
                            subjects = teacher.subjects,
                            matricule = teacher.matricule,
                            autoMatriculeEnabled = false,
                            phone = teacher.phone,
                            sex = teacher.sex,
                            startDate = teacher.startDate,
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
                            photoPath = teacher.photoPath
                        )
                    }
                }
            } else {
                regenerateMatricule()
            }
        }
    }

    fun onLastNameChanged(value: String) = _uiState.update { it.copy(lastName = value, errorMessage = null) }
    fun onFirstNameChanged(value: String) = _uiState.update { it.copy(firstName = value, errorMessage = null) }
    fun onBirthChanged(value: String) = _uiState.update { it.copy(birthDateAndPlace = value, errorMessage = null) }
    fun onRolePresetSelected(role: String) = _uiState.update { it.copy(selectedRolePreset = role, errorMessage = null) }
    fun onCustomRoleChanged(value: String) = _uiState.update { it.copy(customRoleText = value, errorMessage = null) }
    fun onSubjectsChanged(value: String) = _uiState.update { it.copy(subjects = value, errorMessage = null) }
    fun onPhoneChanged(value: String) = _uiState.update { it.copy(phone = value, errorMessage = null) }
    fun onSexChanged(value: String) = _uiState.update { it.copy(sex = value, errorMessage = null) }
    fun onStartDateChanged(value: String) = _uiState.update { it.copy(startDate = value, errorMessage = null) }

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
            val generated = repository.generateNextTeacherMatricule(schoolId, prefix)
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
                subFolder = "teachers",
                fileNamePrefix = "ens",
                bitmap = cropped,
                preserveTransparency = false,
                previousPath = prev
            )
            _uiState.update { it.copy(photoPath = savedPath, pendingCropBitmap = null, errorMessage = null) }
        }
    }

    fun saveAndGenerateCard() {
        val state = _uiState.value
        if (!CardValidityUtils.isValidDateString(state.issueDate)) {
            _uiState.update { it.copy(errorMessage = "La date d'émission doit être au format JJ/MM/AAAA.") }
            return
        }
        if (!CardValidityUtils.isValidDateString(state.expiryDate)) {
            _uiState.update { it.copy(errorMessage = "La date de validité doit être au format JJ/MM/AAAA.") }
            return
        }
        val teacher = TeacherEntity(
            id = state.teacherId,
            schoolId = schoolId,
            lastName = state.lastName,
            firstName = state.firstName,
            birthDateAndPlace = state.birthDateAndPlace,
            role = state.effectiveRole,
            subjects = state.subjects,
            matricule = state.matricule,
            phone = state.phone,
            sex = state.sex,
            startDate = state.startDate,
            photoPath = state.photoPath,
            issueDate = state.issueDate.trim(),
            expiryDate = state.expiryDate.trim(),
            createdAt = existingCreatedAt
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            repository.saveTeacher(teacher)
                .onSuccess { savedId ->
                    val persisted = repository.getTeacherById(schoolId, savedId) ?: teacher.copy(id = savedId)
                    val profile = repository.getSchoolProfile(schoolId) ?: schoolProfile ?: SchoolProfileEntity(schoolId = schoolId)
                    val (recto, verso) = withContext(Dispatchers.Default) {
                        cardRenderer.renderTeacherRecto(profile, persisted, clipRoundedCorners = true) to
                            cardRenderer.renderTeacherVerso(profile, persisted, clipRoundedCorners = true)
                    }
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            teacherId = savedId,
                            generatedPreview = GeneratedTeacherCardPreview(
                                teacher = persisted,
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
                            errorMessage = err.message ?: "Impossible d'enregistrer cet enseignant."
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
            val pdfFile = cardExportManager.generateSingleTeacherPdf(profile, preview.teacher)
            cardExportManager.shareFile(pdfFile, "application/pdf", "Partager la carte professionnelle PDF")
        }
    }

    fun prepareSaveGeneratedPdf(onReady: (File, String) -> Unit) {
        val preview = _uiState.value.generatedPreview ?: return
        viewModelScope.launch {
            val profile = repository.getSchoolProfile(schoolId) ?: return@launch
            val pdfFile = cardExportManager.generateSingleTeacherPdf(profile, preview.teacher)
            onReady(pdfFile, pdfFile.name)
        }
    }

    fun copyExportToUri(file: File, uri: Uri) {
        viewModelScope.launch {
            cardExportManager.copyFileToUri(file, uri)
        }
    }

    fun resetForAnotherTeacher() {
        val today = CardValidityUtils.todayFormatted()
        _uiState.update { state ->
            state.copy(
                isEditMode = false,
                teacherId = "",
                lastName = "",
                firstName = "",
                birthDateAndPlace = "",
                selectedRolePreset = TeacherRolePresets.roles.first(),
                customRoleText = "",
                subjects = "",
                phone = "",
                sex = "",
                startDate = "",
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
