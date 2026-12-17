package com.example.ui.screens.onboarding

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.repository.SchoolRepository
import com.example.domain.card.CardBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PendingCropTarget {
    LOGO,
    SIGNATURE
}

data class SchoolSetupUiState(
    val profile: SchoolProfileEntity? = null,
    val classrooms: List<ClassroomEntity> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val previewBack: Boolean = false,
    val previewRectoBitmap: Bitmap? = null,
    val previewVersoBitmap: Bitmap? = null,
    val pendingCropBitmap: Bitmap? = null,
    val pendingCropTarget: PendingCropTarget? = null,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class SchoolSetupViewModel(
    private val repository: SchoolRepository,
    private val cardRenderer: CardBitmapRenderer,
    private val schoolId: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(SchoolSetupUiState())
    val uiState: StateFlow<SchoolSetupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeSchoolProfile(schoolId).collect { loaded ->
                val current = loaded ?: SchoolProfileEntity(schoolId = schoolId)
                _uiState.update { state ->
                    val effective = if (state.profile == null) {
                        current
                    } else if (!state.isSaving && current.lastSyncedAt > (state.profile.lastSyncedAt)) {
                        current
                    } else {
                        state.profile
                    }
                    state.copy(profile = effective, isLoading = false)
                }
                refreshPreview()
            }
        }
        viewModelScope.launch {
            repository.observeClassrooms(schoolId).collect { classes ->
                _uiState.update { it.copy(classrooms = classes) }
                refreshPreview()
            }
        }
    }

    fun updateProfile(transform: (SchoolProfileEntity) -> SchoolProfileEntity) {
        _uiState.update { state ->
            val current = state.profile ?: return@update state
            state.copy(
                profile = transform(current),
                errorMessage = null,
                successMessage = null
            )
        }
        refreshPreview()
    }

    fun togglePreviewSide() {
        _uiState.update { it.copy(previewBack = !it.previewBack) }
    }

    fun onImagePicked(uri: Uri, target: PendingCropTarget) {
        viewModelScope.launch {
            val bmp = repository.mediaStorage.decodeBitmapFromUri(uri, maxDimension = 1200)
            if (bmp == null) {
                _uiState.update { it.copy(errorMessage = "Impossible de charger l'image sélectionnée.") }
            } else {
                _uiState.update {
                    it.copy(
                        pendingCropBitmap = bmp,
                        pendingCropTarget = target,
                        errorMessage = null
                    )
                }
            }
        }
    }

    fun dismissCrop() {
        _uiState.update { it.copy(pendingCropBitmap = null, pendingCropTarget = null) }
    }

    fun confirmCrop(croppedBitmap: Bitmap) {
        val target = _uiState.value.pendingCropTarget ?: return
        val currentProfile = _uiState.value.profile ?: return
        viewModelScope.launch {
            val path = when (target) {
                PendingCropTarget.LOGO -> repository.mediaStorage.saveSchoolBitmap(
                    schoolId = schoolId,
                    subFolder = "school",
                    fileNamePrefix = "logo",
                    bitmap = croppedBitmap,
                    preserveTransparency = true,
                    previousPath = currentProfile.logoPath
                )
                PendingCropTarget.SIGNATURE -> repository.mediaStorage.saveSchoolBitmap(
                    schoolId = schoolId,
                    subFolder = "school",
                    fileNamePrefix = "signature",
                    bitmap = croppedBitmap,
                    preserveTransparency = true,
                    previousPath = currentProfile.signaturePath
                )
            }
            _uiState.update { state ->
                val updated = when (target) {
                    PendingCropTarget.LOGO -> currentProfile.copy(logoPath = path, driveLogoFileId = null)
                    PendingCropTarget.SIGNATURE -> currentProfile.copy(signaturePath = path, driveSignatureFileId = null)
                }
                state.copy(
                    profile = updated,
                    pendingCropBitmap = null,
                    pendingCropTarget = null,
                    errorMessage = null
                )
            }
            refreshPreview()
        }
    }

    fun removeSignature() {
        val current = _uiState.value.profile ?: return
        repository.mediaStorage.deleteFileIfOwned(current.signaturePath)
        updateProfile { it.copy(signaturePath = null, driveSignatureFileId = null) }
    }

    fun addClassroom(level: String, name: String) {
        viewModelScope.launch {
            repository.createClassroom(schoolId, level, name)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun renameClassroom(classroom: ClassroomEntity, newLevel: String, newName: String) {
        viewModelScope.launch {
            repository.renameClassroom(schoolId, classroom, newLevel, newName)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun deleteClassroom(classroom: ClassroomEntity) {
        viewModelScope.launch {
            repository.deleteClassroom(schoolId, classroom)
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun saveSchoolSetup(onSuccess: () -> Unit = {}) {
        val profile = _uiState.value.profile ?: return
        val classes = _uiState.value.classrooms

        val validationError = when {
            profile.name.isBlank() -> "Veuillez saisir le nom de l'établissement."
            profile.logoPath.isNullOrBlank() -> "Veuillez importer et recadrer le logo de votre école (obligatoire sur les cartes)."
            profile.cityAddress.isBlank() -> "Veuillez indiquer la ville et l'adresse de l'école."
            profile.phones.isBlank() -> "Veuillez saisir au moins un numéro de téléphone."
            profile.directorName.isBlank() -> "Veuillez indiquer le nom du directeur ou de la directrice."
            profile.academicYear.isBlank() -> "Veuillez renseigner l'année scolaire en cours (ex. ${AcademicYearDefaults.currentAcademicYear()})."
            classes.isEmpty() -> "Veuillez créer au moins une classe avant de continuer."
            else -> null
        }

        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }
            repository.saveSchoolProfile(profile.copy(isSetupComplete = true))
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            profile = profile.copy(isSetupComplete = true),
                            successMessage = "Paramètres enregistrés localement et mis en file pour Google Drive."
                        )
                    }
                    onSuccess()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = err.message ?: "Erreur lors de l'enregistrement."
                        )
                    }
                }
        }
    }

    fun logout(clearLocalData: Boolean = false) {
        viewModelScope.launch {
            repository.logout(clearLocalData)
        }
    }

    private fun refreshPreview() {
        val profile = _uiState.value.profile ?: return
        val sampleClass = _uiState.value.classrooms.firstOrNull()?.name ?: "Terminale S1"
        val sampleStudent = StudentEntity(
            id = "preview",
            schoolId = schoolId,
            classroomId = "preview",
            lastName = "KOUASSI",
            firstName = "Amina",
            sex = "F",
            birthDateAndPlace = "14/05/2009 à Lyon",
            matricule = "${profile.matriculePrefix.ifBlank { AcademicYearDefaults.defaultMatriculePrefix() }}0001",
            parentContact = "+33 6 12 34 56 78",
            photoPath = null
        )
        viewModelScope.launch {
            val (recto, verso) = withContext(Dispatchers.Default) {
                val r = cardRenderer.renderRecto(profile, sampleStudent, sampleClass, clipRoundedCorners = true)
                val v = cardRenderer.renderVerso(profile, sampleStudent, sampleClass, clipRoundedCorners = true)
                r to v
            }
            _uiState.update { it.copy(previewRectoBitmap = recto, previewVersoBitmap = verso) }
        }
    }
}
