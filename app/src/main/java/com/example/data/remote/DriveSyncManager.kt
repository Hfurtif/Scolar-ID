package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDao
import com.example.data.local.SessionManager
import com.example.data.model.DriveSyncConflict
import com.example.data.model.DriveSyncStatus
import com.example.data.model.DriveSyncUiState
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.SyncConflictResolution
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/**
 * Orchestre la synchronisation hors-ligne / en ligne entre la base locale Room (copie locale)
 * et le Google Drive de l'utilisateur (dossier `Cartes scolaires`), avec file de suppressions,
 * détection de conflits avant écrasement et gestion distincte du quota Drive (403).
 */
class DriveSyncManager(
    private val appContext: Context,
    private val dao: ScolarIdDao,
    private val sessionManager: SessionManager,
    private val mediaStorage: MediaStorageManager,
    val authHelper: GoogleAuthAndDriveHelper,
    private val driveClient: GoogleDriveClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _syncState = MutableStateFlow(
        DriveSyncUiState(isOnline = checkIsOnline())
    )
    val syncState: StateFlow<DriveSyncUiState> = _syncState.asStateFlow()

    @Volatile
    private var currentSchoolId: String? = null

    init {
        registerNetworkObserver()
        observeActiveSessionAndPendingQueue()
    }

    private fun observeActiveSessionAndPendingQueue() {
        scope.launch {
            sessionManager.currentSession.collectLatest { session ->
                currentSchoolId = session?.schoolId
                if (session == null) {
                    _syncState.value = DriveSyncUiState(isOnline = checkIsOnline())
                    return@collectLatest
                }

                _syncState.update { it.copy(accountEmail = session.email) }

                combine(
                    dao.observeSchoolProfile(session.schoolId),
                    dao.observePendingUploads(session.schoolId),
                    dao.observePendingDeletions(session.schoolId)
                ) { profile, uploads, deletions ->
                    Triple(profile, uploads.size, deletions.size)
                }.collect { (profile, uploadsCount, deletionsCount) ->
                    refreshDisplayedStatus(profile, uploadsCount + deletionsCount)
                }
            }
        }
    }

    private fun refreshDisplayedStatus(profile: SchoolProfileEntity?, pendingCount: Int) {
        val current = _syncState.value
        if (current.status == DriveSyncStatus.SYNCING) return

        val hasPending = (profile?.pendingSync == true) || pendingCount > 0
        val newStatus = when {
            current.status == DriveSyncStatus.NEEDS_REAUTH -> DriveSyncStatus.NEEDS_REAUTH
            current.status == DriveSyncStatus.QUOTA_EXCEEDED -> DriveSyncStatus.QUOTA_EXCEEDED
            current.status == DriveSyncStatus.CONFLICT && current.conflict != null -> DriveSyncStatus.CONFLICT
            hasPending -> DriveSyncStatus.PENDING
            profile?.lastSyncedAt != null && profile.lastSyncedAt > 0L -> DriveSyncStatus.SYNCED
            else -> DriveSyncStatus.PENDING
        }

        _syncState.update {
            it.copy(
                status = newStatus,
                pendingUploadsCount = pendingCount,
                lastSyncedAt = profile?.lastSyncedAt ?: it.lastSyncedAt,
                isOnline = checkIsOnline()
            )
        }
    }

    private fun registerNetworkObserver() {
        runCatching {
            connectivityManager.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _syncState.update { it.copy(isOnline = true) }
                    val schoolId = currentSchoolId
                    if (!schoolId.isNullOrBlank()) {
                        triggerBackgroundSync(schoolId)
                    }
                }

                override fun onLost(network: Network) {
                    val online = checkIsOnline()
                    _syncState.update { state ->
                        state.copy(
                            isOnline = online,
                            status = if (!online && state.status == DriveSyncStatus.SYNCING) {
                                DriveSyncStatus.PENDING
                            } else {
                                state.status
                            }
                        )
                    }
                }
            })
        }
    }

    private fun checkIsOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun triggerBackgroundSync(schoolId: String) {
        scope.launch {
            syncNow(schoolId = schoolId, explicitAccessToken = null, isInitialLoginRestore = false)
        }
    }

    suspend fun resolveConflict(
        schoolId: String,
        resolution: SyncConflictResolution,
        explicitAccessToken: String? = null
    ): Result<Unit> {
        return syncNow(
            schoolId = schoolId,
            explicitAccessToken = explicitAccessToken,
            isInitialLoginRestore = false,
            conflictResolution = resolution
        )
    }

    suspend fun syncNow(
        schoolId: String,
        explicitAccessToken: String? = null,
        isInitialLoginRestore: Boolean = false,
        conflictResolution: SyncConflictResolution? = null
    ): Result<Unit> = syncMutex.withLock {
        val online = checkIsOnline()
        val pendingQueue = dao.getPendingUploads(schoolId)
        val pendingDeletions = dao.getPendingDeletions(schoolId)
        val totalPending = pendingQueue.size + pendingDeletions.size
        val localProfile = dao.getSchoolProfile(schoolId)

        if (!online) {
            _syncState.update {
                it.copy(
                    status = DriveSyncStatus.PENDING,
                    isOnline = false,
                    pendingUploadsCount = totalPending,
                    errorMessage = "Connexion Internet indisponible. Vos données restent sauvegardées localement."
                )
            }
            return@withLock Result.failure(IllegalStateException("Hors ligne — En attente de synchronisation."))
        }

        val accessToken = if (!explicitAccessToken.isNullOrBlank()) {
            explicitAccessToken
        } else {
            when (val auth = authHelper.requestDriveAccess(null)) {
                is DriveAuthorizationOutcome.Authorized -> auth.accessToken
                is DriveAuthorizationOutcome.NeedsResolution -> {
                    _syncState.update {
                        it.copy(
                            status = DriveSyncStatus.NEEDS_REAUTH,
                            pendingUploadsCount = totalPending,
                            errorMessage = "Autorisation Google Drive requise pour synchroniser."
                        )
                    }
                    return@withLock Result.failure(IllegalStateException("Autorisation Google Drive requise."))
                }
                is DriveAuthorizationOutcome.Error -> {
                    _syncState.update {
                        it.copy(
                            status = DriveSyncStatus.PENDING,
                            pendingUploadsCount = totalPending,
                            errorMessage = auth.message
                        )
                    }
                    return@withLock Result.failure(IllegalStateException(auth.message))
                }
            }
        }

        _syncState.update {
            it.copy(
                status = DriveSyncStatus.SYNCING,
                isOnline = true,
                errorMessage = null,
                conflict = null
            )
        }

        return@withLock try {
            // 1) Créer ou retrouver l'arborescence visible « Cartes scolaires » et ses 5 sous-dossiers
            val hierarchy = driveClient.ensureFolderHierarchy(accessToken)
            val session = sessionManager.currentSession.firstOrNull()
            val email = session?.email ?: localProfile?.googleEmail.orEmpty()

            var workingProfile = (localProfile ?: SchoolProfileEntity(
                schoolId = schoolId,
                googleEmail = email,
                email = email
            )).copy(
                googleEmail = email.ifBlank { localProfile?.googleEmail.orEmpty() },
                driveRootFolderId = hierarchy.rootFolderId
            )

            // 2) Vérifier la présence et l'horodatage du fichier JSON sur Drive
            val existingJsonFileId = workingProfile.driveJsonFileId
                ?: driveClient.findFileInFolder(
                    accessToken = accessToken,
                    parentFolderId = hierarchy.rootFolderId,
                    fileName = SchoolJsonSerializer.MASTER_JSON_FILE_NAME
                )

            var restoredFromCloud = false
            if (!existingJsonFileId.isNullOrBlank()) {
                val remoteRaw = runCatching {
                    driveClient.downloadText(accessToken, existingJsonFileId)
                }.getOrNull()

                val remoteBackup = if (!remoteRaw.isNullOrBlank()) {
                    SchoolJsonSerializer.deserializeSchoolBackup(
                        rawJson = remoteRaw,
                        targetSchoolId = schoolId,
                        googleEmail = workingProfile.googleEmail,
                        driveRootFolderId = hierarchy.rootFolderId,
                        driveJsonFileId = existingJsonFileId
                    )
                } else null

                if (conflictResolution == SyncConflictResolution.LOAD_DRIVE_OVERWRITE_LOCAL && remoteBackup != null) {
                    dao.deleteAllPendingUploads(schoolId)
                    dao.deleteAllPendingDeletions(schoolId)
                    restoreBackupWithMedia(accessToken, remoteBackup)
                    restoredFromCloud = true
                } else if (conflictResolution == null && remoteBackup != null) {
                    val hasLocalChanges = (localProfile?.pendingSync == true) ||
                        pendingQueue.isNotEmpty() ||
                        pendingDeletions.isNotEmpty()

                    val shouldRestoreFromDrive = localProfile == null ||
                        (!localProfile.isSetupComplete &&
                            (remoteBackup.profile.isSetupComplete ||
                                remoteBackup.classrooms.isNotEmpty() ||
                                remoteBackup.students.isNotEmpty() ||
                                remoteBackup.teachers.isNotEmpty())) ||
                        (isInitialLoginRestore && !hasLocalChanges && remoteBackup.updatedAt >= localProfile.updatedAt)

                    if (shouldRestoreFromDrive) {
                        restoreBackupWithMedia(accessToken, remoteBackup)
                        restoredFromCloud = true
                    } else if (
                        hasLocalChanges &&
                        localProfile != null &&
                        localProfile.lastRemoteUpdatedAt > 0L &&
                        remoteBackup.updatedAt > localProfile.lastRemoteUpdatedAt
                    ) {
                        // Conflit détecté : avertir l'utilisateur avant d'écraser les données Drive
                        val conflictInfo = DriveSyncConflict(
                            schoolId = schoolId,
                            localUpdatedAt = localProfile.updatedAt,
                            remoteUpdatedAt = remoteBackup.updatedAt
                        )
                        _syncState.update {
                            it.copy(
                                status = DriveSyncStatus.CONFLICT,
                                pendingUploadsCount = totalPending,
                                errorMessage = "Conflit détecté : Google Drive a été modifié plus récemment depuis un autre appareil.",
                                conflict = conflictInfo
                            )
                        }
                        return@withLock Result.failure(IllegalStateException("Conflit de synchronisation détecté."))
                    } else {
                        workingProfile = workingProfile.copy(driveJsonFileId = existingJsonFileId)
                    }
                } else {
                    workingProfile = workingProfile.copy(driveJsonFileId = existingJsonFileId)
                }
            }

            if (!restoredFromCloud) {
                dao.upsertSchoolProfile(workingProfile)

                // 3) Exécuter d'abord les suppressions de fichiers en attente sur Drive
                processPendingDeletions(accessToken, schoolId)

                // 4) Envoyer tous les fichiers binaires en attente en streaming
                processPendingUploads(accessToken, schoolId, hierarchy)

                // 5) Recharger les données à jour et générer les fichiers JSON par classe dans `Élèves`
                val latestProfile = dao.getSchoolProfile(schoolId) ?: workingProfile
                val classrooms = dao.getClassrooms(schoolId)
                val students = dao.getStudentsBySchool(schoolId)
                val teachers = dao.getTeachersBySchool(schoolId)
                val studentsByClass = students.groupBy { it.classroomId }

                for (classroom in classrooms) {
                    val classStudents = studentsByClass[classroom.id].orEmpty()
                    val safeClassName = sanitizeFileComponent(classroom.name)
                    val classJson = SchoolJsonSerializer.serializeClassroomStudentsSnapshot(
                        schoolName = latestProfile.name,
                        academicYear = latestProfile.academicYear,
                        classroom = classroom,
                        students = classStudents
                    )
                    val snapshotId = driveClient.upsertJsonFile(
                        accessToken = accessToken,
                        existingFileId = classroom.driveSnapshotFileId,
                        parentFolderId = hierarchy.studentsFolderId,
                        fileName = "eleves_$safeClassName.json",
                        jsonContent = classJson
                    )
                    if (snapshotId != classroom.driveSnapshotFileId) {
                        dao.updateClassroom(classroom.copy(driveSnapshotFileId = snapshotId))
                    }
                }

                // Générer/mettre à jour enseignants.json dans `Enseignants`
                val teachersJson = SchoolJsonSerializer.serializeTeachersSnapshot(
                    schoolName = latestProfile.name,
                    academicYear = latestProfile.academicYear,
                    teachers = teachers
                )
                driveClient.upsertJsonFile(
                    accessToken = accessToken,
                    existingFileId = null,
                    parentFolderId = hierarchy.teachersFolderId,
                    fileName = SchoolJsonSerializer.TEACHERS_SNAPSHOT_FILE_NAME,
                    jsonContent = teachersJson
                )

                // 6) Mettre à jour le fichier JSON principal `scolarid_donnees.json` dans `Cartes scolaires`
                val refreshedClasses = dao.getClassrooms(schoolId)
                val refreshedStudents = dao.getStudentsBySchool(schoolId)
                val refreshedTeachers = dao.getTeachersBySchool(schoolId)
                val syncTimestamp = System.currentTimeMillis()
                val masterJson = SchoolJsonSerializer.serializeSchoolBackup(
                    profile = latestProfile,
                    classrooms = refreshedClasses,
                    students = refreshedStudents,
                    teachers = refreshedTeachers,
                    updatedAt = syncTimestamp
                )
                val masterFileId = driveClient.upsertJsonFile(
                    accessToken = accessToken,
                    existingFileId = latestProfile.driveJsonFileId ?: existingJsonFileId,
                    parentFolderId = hierarchy.rootFolderId,
                    fileName = SchoolJsonSerializer.MASTER_JSON_FILE_NAME,
                    jsonContent = masterJson
                )

                dao.upsertSchoolProfile(
                    latestProfile.copy(
                        driveRootFolderId = hierarchy.rootFolderId,
                        driveJsonFileId = masterFileId,
                        pendingSync = false,
                        lastSyncedAt = syncTimestamp,
                        lastRemoteUpdatedAt = syncTimestamp
                    )
                )
            }

            val finalProfile = dao.getSchoolProfile(schoolId)
            val remainingQueue = dao.getPendingUploads(schoolId).size + dao.getPendingDeletions(schoolId).size
            _syncState.update {
                it.copy(
                    status = if (remainingQueue == 0) DriveSyncStatus.SYNCED else DriveSyncStatus.PENDING,
                    isOnline = true,
                    pendingUploadsCount = remainingQueue,
                    lastSyncedAt = finalProfile?.lastSyncedAt ?: System.currentTimeMillis(),
                    errorMessage = null,
                    conflict = null
                )
            }
            Result.success(Unit)
        } catch (quotaEx: DriveQuotaExceededException) {
            val remaining = dao.getPendingUploads(schoolId).size + dao.getPendingDeletions(schoolId).size
            _syncState.update {
                it.copy(
                    status = DriveSyncStatus.QUOTA_EXCEEDED,
                    pendingUploadsCount = remaining,
                    errorMessage = quotaEx.message ?: "Quota Google Drive atteint. Libérez de l'espace puis réessayez."
                )
            }
            Result.failure(quotaEx)
        } catch (authEx: DriveUnauthorizedException) {
            _syncState.update {
                it.copy(
                    status = DriveSyncStatus.NEEDS_REAUTH,
                    errorMessage = authEx.message
                )
            }
            Result.failure(authEx)
        } catch (ex: Exception) {
            val remaining = dao.getPendingUploads(schoolId).size + dao.getPendingDeletions(schoolId).size
            _syncState.update {
                it.copy(
                    status = DriveSyncStatus.PENDING,
                    pendingUploadsCount = remaining,
                    errorMessage = ex.message ?: "Synchronisation différée — En attente de synchronisation."
                )
            }
            Result.failure(ex)
        }
    }

    private suspend fun processPendingDeletions(accessToken: String, schoolId: String) {
        val deletions = dao.getPendingDeletions(schoolId)
        for (item in deletions) {
            driveClient.deleteFile(accessToken, item.driveFileId)
            dao.deletePendingDeletion(item.id)
        }
    }

    private suspend fun processPendingUploads(
        accessToken: String,
        schoolId: String,
        hierarchy: DriveFolderHierarchy
    ) {
        val queue = dao.getPendingUploads(schoolId)
        for (item in queue) {
            val localFile = File(item.localFilePath)
            if (!localFile.exists() || !localFile.isFile) {
                dao.deletePendingUpload(item.id)
                continue
            }

            val folderId = hierarchy.folderIdForSubfolder(item.driveSubfolder)
            val uploadedId = driveClient.uploadLocalFile(
                accessToken = accessToken,
                existingFileId = item.existingDriveFileId,
                parentFolderId = folderId,
                remoteFileName = item.remoteFileName,
                mimeType = item.mimeType,
                localFile = localFile
            )

            when (item.entityType) {
                PendingUploadTypes.LOGO -> {
                    dao.getSchoolProfile(schoolId)?.let { prof ->
                        dao.upsertSchoolProfile(prof.copy(driveLogoFileId = uploadedId))
                    }
                }
                PendingUploadTypes.SIGNATURE -> {
                    dao.getSchoolProfile(schoolId)?.let { prof ->
                        dao.upsertSchoolProfile(prof.copy(driveSignatureFileId = uploadedId))
                    }
                }
                PendingUploadTypes.STUDENT_PHOTO -> {
                    dao.getStudentById(schoolId, item.entityId)?.let { student ->
                        dao.updateStudent(student.copy(drivePhotoFileId = uploadedId))
                    }
                }
                PendingUploadTypes.TEACHER_PHOTO -> {
                    dao.getTeacherById(schoolId, item.entityId)?.let { teacher ->
                        dao.updateTeacher(teacher.copy(drivePhotoFileId = uploadedId))
                    }
                }
                PendingUploadTypes.CLASS_IMPORT_LIST,
                PendingUploadTypes.CARD_PDF,
                PendingUploadTypes.TEACHER_IMPORT_LIST,
                PendingUploadTypes.TEACHER_PDF -> {
                    if (item.localFilePath.contains("/drive_queue/")) {
                        mediaStorage.deleteFileIfOwned(item.localFilePath)
                    }
                }
            }

            dao.deletePendingUpload(item.id)
        }
    }

    private suspend fun restoreBackupWithMedia(
        accessToken: String,
        backup: CloudSchoolBackup
    ) {
        val schoolId = backup.profile.schoolId
        var restoredProfile = backup.profile

        val driveLogoId = restoredProfile.driveLogoFileId
        if (!driveLogoId.isNullOrBlank()) {
            val logoDest = mediaStorage.getSchoolMediaFile(schoolId, "school", "logo_drive.png")
            val downloaded = runCatching {
                driveClient.downloadToFile(accessToken, driveLogoId, logoDest)
            }.getOrDefault(false)
            if (downloaded) {
                restoredProfile = restoredProfile.copy(logoPath = logoDest.absolutePath)
            }
        }

        val driveSigId = restoredProfile.driveSignatureFileId
        if (!driveSigId.isNullOrBlank()) {
            val sigDest = mediaStorage.getSchoolMediaFile(schoolId, "school", "signature_drive.png")
            val downloaded = runCatching {
                driveClient.downloadToFile(accessToken, driveSigId, sigDest)
            }.getOrDefault(false)
            if (downloaded) {
                restoredProfile = restoredProfile.copy(signaturePath = sigDest.absolutePath)
            }
        }

        val restoredStudents = backup.students.map { student ->
            val photoId = student.drivePhotoFileId
            if (!photoId.isNullOrBlank()) {
                val safeMat = sanitizeFileComponent(student.matricule)
                val photoDest = mediaStorage.getSchoolMediaFile(schoolId, "students", "stu_${safeMat}_drive.jpg")
                val downloaded = runCatching {
                    driveClient.downloadToFile(accessToken, photoId, photoDest)
                }.getOrDefault(false)
                if (downloaded) {
                    student.copy(photoPath = photoDest.absolutePath)
                } else {
                    student
                }
            } else {
                student
            }
        }

        val restoredTeachers = backup.teachers.map { teacher ->
            val photoId = teacher.drivePhotoFileId
            if (!photoId.isNullOrBlank()) {
                val safeMat = sanitizeFileComponent(teacher.matricule)
                val photoDest = mediaStorage.getSchoolMediaFile(schoolId, "teachers", "ens_${safeMat}_drive.jpg")
                val downloaded = runCatching {
                    driveClient.downloadToFile(accessToken, photoId, photoDest)
                }.getOrDefault(false)
                if (downloaded) {
                    teacher.copy(photoPath = photoDest.absolutePath)
                } else {
                    teacher
                }
            } else {
                teacher
            }
        }

        val now = System.currentTimeMillis()
        dao.replaceSchoolDataFromCloud(
            profile = restoredProfile.copy(
                pendingSync = false,
                lastSyncedAt = now,
                lastRemoteUpdatedAt = backup.updatedAt
            ),
            classrooms = backup.classrooms,
            students = restoredStudents,
            teachers = restoredTeachers
        )
    }

    private fun sanitizeFileComponent(raw: String): String {
        return raw.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "fichier" }
    }
}

object PendingUploadTypes {
    const val LOGO = "LOGO"
    const val SIGNATURE = "SIGNATURE"
    const val STUDENT_PHOTO = "STUDENT_PHOTO"
    const val CLASS_IMPORT_LIST = "CLASS_IMPORT_LIST"
    const val CARD_PDF = "CARD_PDF"
    const val TEACHER_PHOTO = "TEACHER_PHOTO"
    const val TEACHER_IMPORT_LIST = "TEACHER_IMPORT_LIST"
    const val TEACHER_PDF = "TEACHER_PDF"
}
