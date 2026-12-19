package com.example.ui.screens.onboarding

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupPasswordRequiredException
import com.example.data.backup.BackupWrongPasswordException
import com.example.data.drive.DriveAuthHelper
import com.example.data.drive.DriveAuthOutcome
import com.example.data.drive.DriveSyncCoordinator
import com.example.data.drive.DriveSyncStatusInfo
import com.example.data.drive.SyncExecutionResult
import com.example.data.local.AppSecurityPreferences
import com.example.data.local.Card3dPreferences
import com.example.data.local.SessionManager
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupSummary
import com.example.data.model.CardValidityUtils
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
    SIGNATURE,
    BUILDING
}

data class SchoolSetupUiState(
    val profile: SchoolProfileEntity? = null,
    val classrooms: List<ClassroomEntity> = emptyList(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isBackupBusy: Boolean = false,
    val lastBackupAt: Long = 0L,
    val driveSyncState: DriveSyncStatusInfo = DriveSyncStatusInfo(),
    val isDriveConnecting: Boolean = false,
    val pendingBackupUri: Uri? = null,
    val pendingBackupSummary: BackupSummary? = null,
    val pendingBackupPassword: String? = null,
    val passwordPromptUri: Uri? = null,
    val passwordPromptError: String? = null,
    val securityPrefs: AppSecurityPreferences = AppSecurityPreferences(),
    val card3dPrefs: Card3dPreferences = Card3dPreferences(),
    val showReplaceConfirmDialog: Boolean = false,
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
    private val schoolId: String,
    private val driveSyncCoordinator: DriveSyncCoordinator? = null,
    private val sessionManager: SessionManager? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(SchoolSetupUiState())
    val uiState: StateFlow<SchoolSetupUiState> = _uiState.asStateFlow()

    private var lastObservedDbUpdatedAt: Long = -1L

    init {
        viewModelScope.launch {
            repository.observeSchoolProfile(schoolId).collect { loaded ->
                val current = loaded ?: SchoolProfileEntity(schoolId = schoolId)
                _uiState.update { state ->
                    val shouldReplaceDraft = state.profile == null ||
                        (!state.isSaving && current.updatedAt > lastObservedDbUpdatedAt)
                    if (shouldReplaceDraft) {
                        lastObservedDbUpdatedAt = current.updatedAt
                        state.copy(profile = current, isLoading = false)
                    } else {
                        state.copy(isLoading = false)
                    }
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
        viewModelScope.launch {
            repository.lastBackupAt.collect { timestamp ->
                _uiState.update { it.copy(lastBackupAt = timestamp) }
            }
        }
        driveSyncCoordinator?.let { coordinator ->
            viewModelScope.launch {
                coordinator.driveSyncState.collect { driveState ->
                    _uiState.update { it.copy(driveSyncState = driveState) }
                }
            }
        }
        sessionManager?.let { sm ->
            viewModelScope.launch {
                sm.securityPreferences.collect { prefs ->
                    _uiState.update { it.copy(securityPrefs = prefs) }
                }
            }
            viewModelScope.launch {
                sm.card3dPreferences.collect { prefs ->
                    _uiState.update { it.copy(card3dPrefs = prefs) }
                }
            }
        }
    }

    // --- Préférences de sécurité & Effets 3D ---

    fun setAppLockEnabled(enabled: Boolean) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setAppLockEnabled(enabled) }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setFlagSecureEnabled(enabled) }
    }

    fun setDriveBackupPassword(password: String?) {
        val sm = sessionManager ?: return
        viewModelScope.launch {
            sm.setDriveBackupPassword(password)
            _uiState.update {
                it.copy(
                    successMessage = if (password.isNullOrEmpty()) {
                        "Mot de passe de sauvegarde Google Drive retiré."
                    } else {
                        "Les prochaines sauvegardes Google Drive seront chiffrées en AES-256."
                    }
                )
            }
        }
    }

    fun setEffects3dEnabled(enabled: Boolean) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setEffects3dEnabled(enabled) }
    }

    fun setSensorTiltEnabled(enabled: Boolean) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setSensorTiltEnabled(enabled) }
    }

    fun setGlossSheenEnabled(enabled: Boolean) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setGlossSheenEnabled(enabled) }
    }

    fun setEffects3dSensitivity(value: Float) {
        val sm = sessionManager ?: return
        viewModelScope.launch { sm.setEffects3dSensitivity(value) }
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
                PendingCropTarget.BUILDING -> repository.mediaStorage.saveSchoolBitmap(
                    schoolId = schoolId,
                    subFolder = "school",
                    fileNamePrefix = "building",
                    bitmap = croppedBitmap,
                    preserveTransparency = false,
                    previousPath = currentProfile.buildingPhotoPath
                )
            }
            _uiState.update { state ->
                val updated = when (target) {
                    PendingCropTarget.LOGO -> currentProfile.copy(logoPath = path)
                    PendingCropTarget.SIGNATURE -> currentProfile.copy(signaturePath = path)
                    PendingCropTarget.BUILDING -> currentProfile.copy(buildingPhotoPath = path)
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
        updateProfile { it.copy(signaturePath = null) }
    }

    fun removeBuildingPhoto() {
        val current = _uiState.value.profile ?: return
        repository.mediaStorage.deleteFileIfOwned(current.buildingPhotoPath)
        updateProfile { it.copy(buildingPhotoPath = null) }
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
            profile.studentCardValidityYears !in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS ->
                "La durée de validité des cartes élèves doit être comprise entre ${CardValidityUtils.MIN_VALIDITY_YEARS} et ${CardValidityUtils.MAX_VALIDITY_YEARS} ans."
            profile.teacherCardValidityYears !in CardValidityUtils.MIN_VALIDITY_YEARS..CardValidityUtils.MAX_VALIDITY_YEARS ->
                "La durée de validité des cartes enseignants doit être comprise entre ${CardValidityUtils.MIN_VALIDITY_YEARS} et ${CardValidityUtils.MAX_VALIDITY_YEARS} ans."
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
                            successMessage = "Paramètres enregistrés localement avec succès."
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

    // --- Sauvegarde et restauration manuelle (ZIP) ---

    fun suggestedBackupFileName(): String {
        val name = _uiState.value.profile?.name.orEmpty()
        return repository.buildSuggestedBackupFileName(name)
    }

    fun exportBackup(targetUri: Uri, password: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true, errorMessage = null, successMessage = null) }
            repository.exportBackupToUri(schoolId, targetUri, password = password)
                .onSuccess {
                    val label = if (!password.isNullOrEmpty()) {
                        "Sauvegarde ZIP chiffrée (AES-256) exportée avec succès."
                    } else {
                        "Sauvegarde ZIP exportée (non chiffrée)."
                    }
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            successMessage = label
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            errorMessage = err.message ?: "Impossible d'exporter la sauvegarde ZIP."
                        )
                    }
                }
        }
    }

    fun onBackupFilePicked(sourceUri: Uri, password: String? = null) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBackupBusy = true,
                    errorMessage = null,
                    successMessage = null,
                    passwordPromptError = null
                )
            }
            repository.inspectBackupZip(sourceUri, password = password)
                .onSuccess { summary ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            pendingBackupUri = sourceUri,
                            pendingBackupSummary = summary,
                            pendingBackupPassword = password,
                            passwordPromptUri = null,
                            passwordPromptError = null,
                            showReplaceConfirmDialog = false
                        )
                    }
                }
                .onFailure { err ->
                    when (err) {
                        is BackupPasswordRequiredException -> {
                            _uiState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    passwordPromptUri = sourceUri,
                                    passwordPromptError = null
                                )
                            }
                        }
                        is BackupWrongPasswordException -> {
                            _uiState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    passwordPromptUri = sourceUri,
                                    passwordPromptError = "Mot de passe incorrect. Veuillez réessayer."
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    pendingBackupUri = null,
                                    pendingBackupSummary = null,
                                    pendingBackupPassword = null,
                                    passwordPromptUri = null,
                                    passwordPromptError = null,
                                    errorMessage = err.message ?: "Impossible de lire ce fichier de sauvegarde."
                                )
                            }
                        }
                    }
                }
        }
    }

    fun submitImportPassword(password: String) {
        val uri = _uiState.value.passwordPromptUri ?: return
        onBackupFilePicked(uri, password = password)
    }

    fun dismissImportPasswordPrompt() {
        _uiState.update { it.copy(passwordPromptUri = null, passwordPromptError = null) }
    }

    fun dismissPendingBackup() {
        _uiState.update {
            it.copy(
                pendingBackupUri = null,
                pendingBackupSummary = null,
                pendingBackupPassword = null,
                showReplaceConfirmDialog = false
            )
        }
    }

    fun requestReplaceRestore() {
        _uiState.update { it.copy(showReplaceConfirmDialog = true) }
    }

    fun dismissReplaceConfirm() {
        _uiState.update { it.copy(showReplaceConfirmDialog = false) }
    }

    fun confirmRestore(mode: BackupRestoreMode) {
        val uri = _uiState.value.pendingBackupUri ?: return
        val password = _uiState.value.pendingBackupPassword
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBackupBusy = true,
                    showReplaceConfirmDialog = false,
                    errorMessage = null,
                    successMessage = null
                )
            }
            repository.restoreBackupFromZip(schoolId, uri, mode, password = password)
                .onSuccess { report ->
                    val summaryMsg = when (report.mode) {
                        BackupRestoreMode.REPLACE ->
                            "Sauvegarde restaurée : ${report.importedClassrooms} classe(s), " +
                                "${report.importedStudents} élève(s), ${report.importedTeachers} enseignant(s)."
                        BackupRestoreMode.MERGE ->
                            "Fusion terminée : +${report.importedClassrooms} classe(s), " +
                                "+${report.importedStudents} élève(s), +${report.importedTeachers} enseignant(s) " +
                                "(${report.skippedStudents + report.skippedTeachers} doublon(s) ignoré(s))."
                    }
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            pendingBackupUri = null,
                            pendingBackupSummary = null,
                            pendingBackupPassword = null,
                            successMessage = summaryMsg
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            pendingBackupUri = null,
                            pendingBackupSummary = null,
                            pendingBackupPassword = null,
                            errorMessage = err.message ?: "Erreur lors de la restauration de la sauvegarde."
                        )
                    }
                }
        }
    }

    // --- Google Drive (synchronisation optionnelle) ---

    fun connectGoogleDrive(
        activity: Activity?,
        onNeedsResolution: (PendingIntent) -> Unit
    ) {
        val coordinator = driveSyncCoordinator ?: return
        if (activity == null) {
            viewModelScope.launch {
                coordinator.recordAuthFailure(
                    rawError = "No host Activity available",
                    frenchExplanation = "Impossible d'ouvrir la fenêtre de sélection du compte Google depuis cet écran."
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDriveConnecting = true, errorMessage = null, successMessage = null) }
            when (val outcome = DriveAuthHelper.requestInteractiveAuthorization(activity)) {
                is DriveAuthOutcome.NeedsResolution -> {
                    _uiState.update { it.copy(isDriveConnecting = false) }
                    onNeedsResolution(outcome.pendingIntent)
                }
                is DriveAuthOutcome.Authorized -> {
                    val syncRes = coordinator.onAuthorizationGranted(outcome)
                    _uiState.update { state ->
                        state.copy(
                            isDriveConnecting = false,
                            successMessage = if (syncRes is SyncExecutionResult.Success) {
                                "Google Drive connecté et synchronisé."
                            } else state.successMessage
                        )
                    }
                }
                is DriveAuthOutcome.Failure -> {
                    coordinator.recordAuthFailure(outcome.rawErrorMessage, outcome.frenchExplanation)
                    _uiState.update { it.copy(isDriveConnecting = false) }
                }
                DriveAuthOutcome.Cancelled -> {
                    _uiState.update { it.copy(isDriveConnecting = false) }
                }
            }
        }
    }

    fun onDriveAuthorizationIntentResult(context: Context, intentData: Intent?) {
        val coordinator = driveSyncCoordinator ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDriveConnecting = true) }
            when (val outcome = DriveAuthHelper.handleAuthorizationIntentResult(context, intentData)) {
                is DriveAuthOutcome.Authorized -> {
                    val syncRes = coordinator.onAuthorizationGranted(outcome)
                    _uiState.update { state ->
                        state.copy(
                            isDriveConnecting = false,
                            successMessage = if (syncRes is SyncExecutionResult.Success) {
                                "Google Drive connecté et synchronisé."
                            } else state.successMessage
                        )
                    }
                }
                is DriveAuthOutcome.Failure -> {
                    coordinator.recordAuthFailure(outcome.rawErrorMessage, outcome.frenchExplanation)
                    _uiState.update { it.copy(isDriveConnecting = false) }
                }
                DriveAuthOutcome.Cancelled -> {
                    _uiState.update { it.copy(isDriveConnecting = false) }
                }
                is DriveAuthOutcome.NeedsResolution -> {
                    coordinator.recordAuthFailure(
                        rawError = "Additional authorization resolution needed",
                        frenchExplanation = "L'autorisation Google Drive n'a pas pu être finalisée. Réessayez."
                    )
                    _uiState.update { it.copy(isDriveConnecting = false) }
                }
            }
        }
    }

    fun syncDriveNow() {
        val coordinator = driveSyncCoordinator ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null, successMessage = null) }
            when (coordinator.syncNowFromUser()) {
                SyncExecutionResult.Success -> {
                    _uiState.update {
                        it.copy(successMessage = "Synchronisation Google Drive terminée avec succès.")
                    }
                }
                SyncExecutionResult.Skipped -> Unit
                is SyncExecutionResult.RetryableFailure,
                is SyncExecutionResult.PermanentFailure -> Unit
            }
        }
    }

    fun disconnectGoogleDrive() {
        val coordinator = driveSyncCoordinator ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDriveConnecting = true, errorMessage = null, successMessage = null) }
            coordinator.disconnectDrive()
            _uiState.update {
                it.copy(
                    isDriveConnecting = false,
                    successMessage = "Google Drive déconnecté. Toutes vos données locales restent conservées."
                )
            }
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
