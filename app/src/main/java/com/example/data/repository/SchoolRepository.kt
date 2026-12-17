package com.example.data.repository

import android.net.Uri
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDao
import com.example.data.local.SessionManager
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.ClassroomEntity
import com.example.data.model.ClassroomSummary
import com.example.data.model.DashboardStats
import com.example.data.model.DriveSyncUiState
import com.example.data.model.ExistingStudentAction
import com.example.data.model.GoogleUserSession
import com.example.data.model.ImportCandidate
import com.example.data.model.PendingDriveDeletionEntity
import com.example.data.model.PendingDriveUploadEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.SexUtils
import com.example.data.model.StudentEntity
import com.example.data.model.SyncConflictResolution
import com.example.data.model.TeacherEntity
import com.example.data.remote.DriveFolderHierarchy
import com.example.data.remote.DriveSyncManager
import com.example.data.remote.GoogleSignInAccountInfo
import com.example.data.remote.PendingUploadTypes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import java.io.File
import java.util.Locale
import java.util.UUID

data class BatchPhotoImportReport(
    val matchedCount: Int,
    val unmatchedNames: List<String>
)

/**
 * Référentiel centralisé offline-first gérant la session Google, la copie locale Room
 * et la synchronisation automatique avec Google Drive (dossier `Cartes scolaires`).
 */
class SchoolRepository(
    private val dao: ScolarIdDao,
    private val sessionManager: SessionManager,
    val mediaStorage: MediaStorageManager,
    val driveSyncManager: DriveSyncManager
) {
    val activeSchoolId: Flow<String?> = sessionManager.currentSchoolId
    val syncState: StateFlow<DriveSyncUiState> = driveSyncManager.syncState

    // --- Authentification Google & Synchronisation initiale Drive ---

    suspend fun completeGoogleLogin(
        account: GoogleSignInAccountInfo,
        driveAccessToken: String?
    ): Result<String> {
        val existingProfile = dao.getSchoolProfile(account.schoolId)
        if (existingProfile == null) {
            dao.upsertSchoolProfile(
                SchoolProfileEntity(
                    schoolId = account.schoolId,
                    googleEmail = account.email,
                    email = account.email,
                    isSetupComplete = false,
                    pendingSync = true
                )
            )
        } else if (existingProfile.googleEmail != account.email) {
            dao.upsertSchoolProfile(existingProfile.copy(googleEmail = account.email))
        }

        sessionManager.setSession(
            GoogleUserSession(
                schoolId = account.schoolId,
                email = account.email,
                displayName = account.displayName
            )
        )

        // Créer l'arborescence « Cartes scolaires » ou restaurer les données existantes depuis Drive
        driveSyncManager.syncNow(
            schoolId = account.schoolId,
            explicitAccessToken = driveAccessToken,
            isInitialLoginRestore = true
        )
        return Result.success(account.schoolId)
    }

    suspend fun syncWithDriveNow(schoolId: String, explicitAccessToken: String? = null): Result<Unit> {
        return driveSyncManager.syncNow(
            schoolId = schoolId,
            explicitAccessToken = explicitAccessToken,
            isInitialLoginRestore = false
        )
    }

    suspend fun resolveDriveConflict(
        schoolId: String,
        resolution: SyncConflictResolution,
        explicitAccessToken: String? = null
    ): Result<Unit> {
        return driveSyncManager.resolveConflict(
            schoolId = schoolId,
            resolution = resolution,
            explicitAccessToken = explicitAccessToken
        )
    }

    suspend fun logout(clearLocalData: Boolean = false) {
        val activeId = sessionManager.currentSchoolId.firstOrNull()
        if (clearLocalData && !activeId.isNullOrBlank()) {
            dao.wipeLocalSchoolData(activeId)
            mediaStorage.deleteSchoolDirectory(activeId)
        }
        driveSyncManager.authHelper.signOut()
        sessionManager.clearSession()
    }

    // --- Profil École ---

    fun observeSchoolProfile(schoolId: String): Flow<SchoolProfileEntity?> =
        dao.observeSchoolProfile(schoolId)

    suspend fun getSchoolProfile(schoolId: String): SchoolProfileEntity? =
        dao.getSchoolProfile(schoolId)

    suspend fun saveSchoolProfile(profile: SchoolProfileEntity): Result<Unit> {
        if (profile.name.isBlank()) {
            return Result.failure(IllegalArgumentException("Le nom de l'établissement est obligatoire."))
        }
        if (profile.logoPath.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Le logo de l'établissement est obligatoire pour générer les cartes."))
        }

        val existing = dao.getSchoolProfile(profile.schoolId)
        val now = System.currentTimeMillis()
        val updatedProfile = profile.copy(
            pendingSync = true,
            updatedAt = now
        )
        dao.upsertSchoolProfile(updatedProfile)

        // Si le logo a changé ou n'a pas encore été envoyé sur Drive, le mettre en file d'attente dans `Logo`
        val logoChanged = existing?.logoPath != updatedProfile.logoPath || updatedProfile.driveLogoFileId.isNullOrBlank()
        if (logoChanged && !updatedProfile.logoPath.isNullOrBlank()) {
            val ext = updatedProfile.logoPath.substringAfterLast('.', "png")
            enqueueFileUpload(
                schoolId = updatedProfile.schoolId,
                localFilePath = updatedProfile.logoPath,
                driveSubfolder = DriveFolderHierarchy.SUBFOLDER_LOGO,
                remoteFileName = "logo_ecole.$ext",
                mimeType = if (ext.equals("png", true)) "image/png" else "image/jpeg",
                entityType = PendingUploadTypes.LOGO,
                entityId = updatedProfile.schoolId,
                existingDriveFileId = updatedProfile.driveLogoFileId
            )
        }

        // Si la signature a changé, la mettre en file d'attente dans `Logo`
        val signatureChanged =
            (existing?.signaturePath != updatedProfile.signaturePath || updatedProfile.driveSignatureFileId.isNullOrBlank()) &&
                !updatedProfile.signaturePath.isNullOrBlank()
        if (signatureChanged && !updatedProfile.signaturePath.isNullOrBlank()) {
            val ext = updatedProfile.signaturePath.substringAfterLast('.', "png")
            enqueueFileUpload(
                schoolId = updatedProfile.schoolId,
                localFilePath = updatedProfile.signaturePath,
                driveSubfolder = DriveFolderHierarchy.SUBFOLDER_LOGO,
                remoteFileName = "signature_direction.$ext",
                mimeType = if (ext.equals("png", true)) "image/png" else "image/jpeg",
                entityType = PendingUploadTypes.SIGNATURE,
                entityId = updatedProfile.schoolId,
                existingDriveFileId = updatedProfile.driveSignatureFileId
            )
        }

        driveSyncManager.triggerBackgroundSync(updatedProfile.schoolId)
        return Result.success(Unit)
    }

    // --- Classes ---

    fun observeClassrooms(schoolId: String): Flow<List<ClassroomEntity>> =
        dao.observeClassrooms(schoolId)

    fun observeClassroom(schoolId: String, classroomId: String): Flow<ClassroomEntity?> =
        dao.observeClassroom(schoolId, classroomId)

    fun observeClassroomSummaries(schoolId: String): Flow<List<ClassroomSummary>> {
        return combine(
            dao.observeClassrooms(schoolId),
            dao.observeStudentsBySchool(schoolId)
        ) { classrooms, students ->
            val byClass = students.groupBy { it.classroomId }
            classrooms.map { classroom ->
                val classStudents = byClass[classroom.id].orEmpty()
                ClassroomSummary(
                    classroom = classroom,
                    studentCount = classStudents.size,
                    completeCardsCount = classStudents.count { it.isCardComplete },
                    missingPhotosCount = classStudents.count { it.photoPath.isNullOrBlank() },
                    boysCount = classStudents.count { it.sex.equals("M", ignoreCase = true) },
                    girlsCount = classStudents.count { it.sex.equals("F", ignoreCase = true) }
                )
            }
        }
    }

    fun observeDashboardStats(schoolId: String): Flow<DashboardStats> {
        return combine(
            dao.observeClassrooms(schoolId),
            dao.observeStudentsBySchool(schoolId),
            dao.observeTeachersBySchool(schoolId)
        ) { classrooms, students, teachers ->
            val generated = students.count { it.isCardComplete }
            val completeTeachers = teachers.count { it.isCardComplete }
            DashboardStats(
                totalStudents = students.size,
                totalClasses = classrooms.size,
                generatedCardsCount = generated,
                incompleteCardsCount = students.size - generated,
                totalBoys = students.count { it.sex.equals("M", ignoreCase = true) },
                totalGirls = students.count { it.sex.equals("F", ignoreCase = true) },
                totalTeachers = teachers.size,
                completeTeacherCardsCount = completeTeachers,
                incompleteTeacherCardsCount = teachers.size - completeTeachers
            )
        }
    }

    suspend fun createClassroom(schoolId: String, level: String, name: String): Result<String> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Le nom de la classe ne peut pas être vide."))
        }
        val existing = dao.getClassrooms(schoolId)
        if (existing.any { it.name.equals(cleanName, ignoreCase = true) }) {
            return Result.failure(IllegalStateException("Une classe portant ce nom existe déjà."))
        }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        dao.insertClassroom(
            ClassroomEntity(
                id = id,
                schoolId = schoolId,
                level = level.trim(),
                name = cleanName,
                createdAt = now,
                updatedAt = now
            )
        )
        dao.markProfilePendingSync(schoolId, true, now)
        driveSyncManager.triggerBackgroundSync(schoolId)
        return Result.success(id)
    }

    suspend fun renameClassroom(
        schoolId: String,
        classroom: ClassroomEntity,
        newLevel: String,
        newName: String
    ): Result<Unit> {
        if (classroom.schoolId != schoolId) {
            return Result.failure(SecurityException("Accès refusé à cette classe."))
        }
        val cleanName = newName.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Le nom de la classe ne peut pas être vide."))
        }
        val existing = dao.getClassrooms(schoolId)
        if (existing.any { it.id != classroom.id && it.name.equals(cleanName, ignoreCase = true) }) {
            return Result.failure(IllegalStateException("Une autre classe porte déjà ce nom."))
        }
        val now = System.currentTimeMillis()
        dao.updateClassroom(
            classroom.copy(
                level = newLevel.trim(),
                name = cleanName,
                updatedAt = now
            )
        )
        dao.markProfilePendingSync(schoolId, true, now)
        driveSyncManager.triggerBackgroundSync(schoolId)
        return Result.success(Unit)
    }

    suspend fun deleteClassroom(schoolId: String, classroom: ClassroomEntity): Result<Unit> {
        if (classroom.schoolId != schoolId) {
            return Result.failure(SecurityException("Accès refusé à cette classe."))
        }
        val students = dao.getStudentsByClassroom(schoolId, classroom.id)
        students.forEach { st ->
            mediaStorage.deleteFileIfOwned(st.photoPath)
            dao.deletePendingUploadsForEntity(schoolId, PendingUploadTypes.STUDENT_PHOTO, st.id)
            if (!st.drivePhotoFileId.isNullOrBlank()) {
                dao.upsertPendingDeletion(
                    PendingDriveDeletionEntity(
                        schoolId = schoolId,
                        driveFileId = st.drivePhotoFileId
                    )
                )
            }
        }
        if (!classroom.driveSnapshotFileId.isNullOrBlank()) {
            dao.upsertPendingDeletion(
                PendingDriveDeletionEntity(
                    schoolId = schoolId,
                    driveFileId = classroom.driveSnapshotFileId
                )
            )
        }
        dao.deleteStudentsByClassroom(schoolId, classroom.id)
        dao.deleteClassroom(classroom)
        dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
        driveSyncManager.triggerBackgroundSync(schoolId)
        return Result.success(Unit)
    }

    // --- Élèves ---

    fun observeStudentsByClassroom(schoolId: String, classroomId: String): Flow<List<StudentEntity>> =
        dao.observeStudentsByClassroom(schoolId, classroomId)

    fun observeAllStudents(schoolId: String): Flow<List<StudentEntity>> =
        dao.observeStudentsBySchool(schoolId)

    suspend fun getAllStudentsList(schoolId: String): List<StudentEntity> =
        dao.getStudentsBySchool(schoolId)

    suspend fun getStudentById(schoolId: String, studentId: String): StudentEntity? =
        dao.getStudentById(schoolId, studentId)

    suspend fun getAllExistingMatricules(schoolId: String): Set<String> =
        dao.getAllMatricules(schoolId).map { it.trim().uppercase(Locale.ROOT) }.toSet()

    /**
     * Génère un matricule unique avec le préfixe configuré par l'école (calculé selon l'année en cours).
     */
    suspend fun generateNextMatricule(schoolId: String, customPrefix: String? = null): String {
        val profile = dao.getSchoolProfile(schoolId)
        val prefix = (customPrefix ?: profile?.matriculePrefix ?: AcademicYearDefaults.defaultMatriculePrefix()).trim()
        val existing = getAllExistingMatricules(schoolId)
        var counter = existing.size + 1
        while (true) {
            val candidate = "$prefix${String.format(Locale.ROOT, "%04d", counter)}"
            if (!existing.contains(candidate.uppercase(Locale.ROOT))) {
                return candidate
            }
            counter++
        }
    }

    suspend fun saveStudent(student: StudentEntity): Result<String> {
        val cleanLast = student.lastName.trim().uppercase(Locale.FRENCH)
        val cleanFirst = student.firstName.trim()
        val cleanBirth = student.birthDateAndPlace.trim()
        val cleanMatricule = student.matricule.trim().uppercase(Locale.ROOT)
        val cleanParent = student.parentContact.trim()

        if ((cleanLast.isBlank() && cleanFirst.isBlank()) || cleanMatricule.isBlank()) {
            return Result.failure(IllegalArgumentException("Veuillez renseigner au minimum le nom (ou prénom) et le matricule de l'élève."))
        }

        val existing = if (student.id.isNotBlank()) {
            dao.getStudentById(student.schoolId, student.id)
        } else null

        val duplicate = dao.getStudentByMatricule(student.schoolId, cleanMatricule)
        if (duplicate != null && duplicate.id != existing?.id) {
            return Result.failure(IllegalStateException("Le matricule « $cleanMatricule » est déjà attribué à un autre élève."))
        }

        val now = System.currentTimeMillis()
        val studentId = existing?.id ?: student.id.ifBlank { UUID.randomUUID().toString() }
        val normalized = student.copy(
            id = studentId,
            lastName = cleanLast,
            firstName = cleanFirst,
            birthDateAndPlace = cleanBirth,
            matricule = cleanMatricule,
            parentContact = cleanParent,
            sex = SexUtils.normalizeSex(student.sex),
            drivePhotoFileId = existing?.drivePhotoFileId ?: student.drivePhotoFileId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )

        if (existing == null) {
            dao.insertStudent(normalized)
        } else {
            dao.updateStudent(normalized)
        }

        // Mettre la photo de l'élève en file d'attente Drive dans `Photos` si nouvelle/modifiée
        val photoChanged = (existing?.photoPath != normalized.photoPath || normalized.drivePhotoFileId.isNullOrBlank()) &&
            !normalized.photoPath.isNullOrBlank()
        if (photoChanged && !normalized.photoPath.isNullOrBlank()) {
            val safeMat = sanitizeFilename(cleanMatricule)
            val ext = normalized.photoPath.substringAfterLast('.', "jpg")
            enqueueFileUpload(
                schoolId = normalized.schoolId,
                localFilePath = normalized.photoPath,
                driveSubfolder = DriveFolderHierarchy.SUBFOLDER_PHOTOS,
                remoteFileName = "$safeMat.$ext",
                mimeType = if (ext.equals("png", true)) "image/png" else "image/jpeg",
                entityType = PendingUploadTypes.STUDENT_PHOTO,
                entityId = normalized.id,
                existingDriveFileId = normalized.drivePhotoFileId
            )
        }

        dao.markProfilePendingSync(normalized.schoolId, true, now)
        driveSyncManager.triggerBackgroundSync(normalized.schoolId)
        return Result.success(normalized.id)
    }

    suspend fun deleteStudent(schoolId: String, student: StudentEntity) {
        if (student.schoolId == schoolId) {
            mediaStorage.deleteFileIfOwned(student.photoPath)
            dao.deletePendingUploadsForEntity(schoolId, PendingUploadTypes.STUDENT_PHOTO, student.id)
            if (!student.drivePhotoFileId.isNullOrBlank()) {
                dao.upsertPendingDeletion(
                    PendingDriveDeletionEntity(
                        schoolId = schoolId,
                        driveFileId = student.drivePhotoFileId
                    )
                )
            }
            dao.deleteStudent(schoolId, student.id)
            dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
    }

    suspend fun importValidatedStudents(
        schoolId: String,
        classroomId: String,
        candidates: List<ImportCandidate>
    ): Result<Int> {
        if (candidates.isEmpty()) {
            return Result.failure(IllegalArgumentException("Aucun élève à importer."))
        }

        val profile = dao.getSchoolProfile(schoolId)
        val prefix = (profile?.matriculePrefix ?: AcademicYearDefaults.defaultMatriculePrefix()).trim()
        val existingMatricules = getAllExistingMatricules(schoolId).toMutableSet()
        val batchSeen = mutableSetOf<String>()
        val toInsert = mutableListOf<StudentEntity>()
        val toUpdate = mutableListOf<StudentEntity>()
        val now = System.currentTimeMillis()
        var autoCounter = existingMatricules.size + 1

        for (candidate in candidates) {
            val cleanLast = candidate.lastName.trim().uppercase(Locale.FRENCH)
            val cleanFirst = candidate.firstName.trim()
            if (cleanLast.isBlank() && cleanFirst.isBlank()) {
                return Result.failure(IllegalArgumentException("Certaines lignes n'ont ni nom ni prénom."))
            }

            // Élève déjà présent (même Nom + Prénom + Date de naissance)
            val existingId = candidate.existingStudentId
            if (!existingId.isNullOrBlank()) {
                if (candidate.existingAction == ExistingStudentAction.IGNORE) {
                    continue
                }
                val current = dao.getStudentById(schoolId, existingId)
                if (current != null) {
                    val requestedMat = candidate.matricule.trim().uppercase(Locale.ROOT)
                    val targetMat = if (requestedMat.isNotBlank()) requestedMat else current.matricule
                    if (!targetMat.equals(current.matricule, ignoreCase = true) &&
                        existingMatricules.contains(targetMat)
                    ) {
                        return Result.failure(IllegalStateException("Doublon sur le matricule « $targetMat »."))
                    }
                    if (!batchSeen.add(targetMat)) {
                        return Result.failure(IllegalStateException("Doublon dans le fichier sur le matricule « $targetMat »."))
                    }
                    existingMatricules.add(targetMat)
                    val cleanSex = SexUtils.normalizeSex(candidate.sex)
                    toUpdate.add(
                        current.copy(
                            classroomId = classroomId,
                            lastName = cleanLast.ifBlank { current.lastName },
                            firstName = cleanFirst.ifBlank { current.firstName },
                            birthDateAndPlace = candidate.birthDateAndPlace.trim().ifBlank { current.birthDateAndPlace },
                            matricule = targetMat,
                            parentContact = candidate.parentContact.trim().ifBlank { current.parentContact },
                            sex = cleanSex.ifBlank { current.sex },
                            updatedAt = now
                        )
                    )
                    continue
                }
            }

            var mat = candidate.matricule.trim().uppercase(Locale.ROOT)
            if (mat.isBlank()) {
                do {
                    mat = "$prefix${String.format(Locale.ROOT, "%04d", autoCounter)}"
                    autoCounter++
                } while (existingMatricules.contains(mat) || batchSeen.contains(mat))
            } else {
                if (!batchSeen.add(mat) || existingMatricules.contains(mat)) {
                    return Result.failure(IllegalStateException("Doublon détecté sur le matricule « $mat »."))
                }
            }
            batchSeen.add(mat)
            existingMatricules.add(mat)

            toInsert.add(
                StudentEntity(
                    id = UUID.randomUUID().toString(),
                    schoolId = schoolId,
                    classroomId = classroomId,
                    lastName = cleanLast,
                    firstName = cleanFirst,
                    birthDateAndPlace = candidate.birthDateAndPlace.trim(),
                    matricule = mat,
                    parentContact = candidate.parentContact.trim(),
                    sex = SexUtils.normalizeSex(candidate.sex),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        if (toInsert.isNotEmpty()) dao.insertStudents(toInsert)
        toUpdate.forEach { dao.updateStudent(it) }

        val processedCount = toInsert.size + toUpdate.size
        if (processedCount > 0) {
            dao.markProfilePendingSync(schoolId, true, now)
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
        return Result.success(processedCount)
    }

    /**
     * Enregistre une copie de la liste importée (PDF / Excel / CSV) dans le sous-dossier
     * Google Drive `Classes` afin qu'elle soit visible et téléchargeable depuis le Drive.
     */
    suspend fun enqueueImportedClassListUpload(
        schoolId: String,
        classroomName: String,
        sourceUri: Uri,
        displayName: String
    ) {
        val copiedPath = mediaStorage.copyUriToPersistentQueueFile(
            schoolId = schoolId,
            uri = sourceUri,
            subFolder = "drive_queue/classes",
            targetFileName = displayName
        ) ?: return

        val safeClass = sanitizeFilename(classroomName.ifBlank { "classe" })
        val safeName = sanitizeFilename(displayName)
        val mime = when {
            displayName.endsWith(".pdf", true) -> "application/pdf"
            displayName.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            displayName.endsWith(".csv", true) -> "text/csv"
            else -> "application/octet-stream"
        }

        enqueueFileUpload(
            schoolId = schoolId,
            localFilePath = copiedPath,
            driveSubfolder = DriveFolderHierarchy.SUBFOLDER_CLASSES,
            remoteFileName = "${safeClass}_$safeName",
            mimeType = mime,
            entityType = PendingUploadTypes.CLASS_IMPORT_LIST,
            entityId = "${safeClass}_${System.currentTimeMillis()}",
            existingDriveFileId = null
        )
        dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
        driveSyncManager.triggerBackgroundSync(schoolId)
    }

    /**
     * Met en file d'attente un PDF de carte (élève individuel ou planche de classe) pour envoi
     * dans le sous-dossier Google Drive `Cartes PDF`.
     */
    suspend fun enqueueGeneratedPdfUpload(
        schoolId: String,
        pdfFile: File,
        remoteFileName: String
    ) {
        val copiedPath = mediaStorage.copyFileToPersistentQueueFile(
            schoolId = schoolId,
            sourceFile = pdfFile,
            subFolder = "drive_queue/cards_pdf",
            targetFileName = remoteFileName
        ) ?: return

        enqueueFileUpload(
            schoolId = schoolId,
            localFilePath = copiedPath,
            driveSubfolder = DriveFolderHierarchy.SUBFOLDER_CARDS_PDF,
            remoteFileName = remoteFileName,
            mimeType = "application/pdf",
            entityType = PendingUploadTypes.CARD_PDF,
            entityId = remoteFileName,
            existingDriveFileId = null
        )
        dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
        driveSyncManager.triggerBackgroundSync(schoolId)
    }

    /**
     * Associe en lot des photos dont le nom de fichier correspond au matricule de l'élève
     * (ex. EL-2026-0001.jpg -> élève ayant le matricule EL-2026-0001).
     */
    suspend fun matchAndSaveBatchPhotos(
        schoolId: String,
        classroomId: String,
        filesWithNames: List<Pair<String, Uri>>
    ): BatchPhotoImportReport {
        val classStudents = dao.getStudentsByClassroom(schoolId, classroomId)
        val byMatricule = classStudents.associateBy {
            it.matricule.trim().uppercase(Locale.ROOT)
        }
        var matched = 0
        val unmatched = mutableListOf<String>()
        val now = System.currentTimeMillis()

        for ((displayName, uri) in filesWithNames) {
            val baseName = displayName.substringBeforeLast('.').trim().uppercase(Locale.ROOT)
            // Association stricte : le nom du fichier (sans extension) doit être exactement égal au matricule
            val student = byMatricule[baseName]
            if (student == null) {
                unmatched.add(displayName)
                continue
            }
            val savedPath = mediaStorage.saveBatchStudentPhoto(
                schoolId = schoolId,
                matricule = student.matricule,
                uri = uri,
                previousPath = student.photoPath
            )
            if (savedPath != null) {
                dao.updateStudent(
                    student.copy(
                        photoPath = savedPath,
                        updatedAt = now
                    )
                )
                val safeMat = sanitizeFilename(student.matricule)
                enqueueFileUpload(
                    schoolId = schoolId,
                    localFilePath = savedPath,
                    driveSubfolder = DriveFolderHierarchy.SUBFOLDER_PHOTOS,
                    remoteFileName = "$safeMat.jpg",
                    mimeType = "image/jpeg",
                    entityType = PendingUploadTypes.STUDENT_PHOTO,
                    entityId = student.id,
                    existingDriveFileId = student.drivePhotoFileId
                )
                matched++
            } else {
                unmatched.add(displayName)
            }
        }

        if (matched > 0) {
            dao.markProfilePendingSync(schoolId, true, now)
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
        return BatchPhotoImportReport(matchedCount = matched, unmatchedNames = unmatched)
    }

    // --- Enseignants (Cartes professionnelles) ---

    fun observeTeachers(schoolId: String): Flow<List<TeacherEntity>> =
        dao.observeTeachersBySchool(schoolId)

    suspend fun getAllTeachersList(schoolId: String): List<TeacherEntity> =
        dao.getTeachersBySchool(schoolId)

    suspend fun getTeacherById(schoolId: String, teacherId: String): TeacherEntity? =
        dao.getTeacherById(schoolId, teacherId)

    suspend fun getAllExistingTeacherMatricules(schoolId: String): Set<String> =
        dao.getAllTeacherMatricules(schoolId).map { it.trim().uppercase(Locale.ROOT) }.toSet()

    suspend fun generateNextTeacherMatricule(schoolId: String, customPrefix: String? = null): String {
        val profile = dao.getSchoolProfile(schoolId)
        val prefix = (customPrefix ?: profile?.teacherMatriculePrefix ?: AcademicYearDefaults.defaultTeacherMatriculePrefix()).trim()
        val existing = getAllExistingTeacherMatricules(schoolId)
        var counter = existing.size + 1
        while (true) {
            val candidate = "$prefix${String.format(Locale.ROOT, "%04d", counter)}"
            if (!existing.contains(candidate.uppercase(Locale.ROOT))) {
                return candidate
            }
            counter++
        }
    }

    suspend fun updateTeacherAccentColor(schoolId: String, hexColor: String) {
        val current = dao.getSchoolProfile(schoolId) ?: return
        val now = System.currentTimeMillis()
        dao.upsertSchoolProfile(
            current.copy(
                teacherAccentColorHex = hexColor,
                pendingSync = true,
                updatedAt = now
            )
        )
        driveSyncManager.triggerBackgroundSync(schoolId)
    }

    suspend fun saveTeacher(teacher: TeacherEntity): Result<String> {
        val cleanLast = teacher.lastName.trim().uppercase(Locale.FRENCH)
        val cleanFirst = teacher.firstName.trim()
        val cleanMatricule = teacher.matricule.trim().uppercase(Locale.ROOT)

        if ((cleanLast.isBlank() && cleanFirst.isBlank()) || cleanMatricule.isBlank()) {
            return Result.failure(IllegalArgumentException("Veuillez renseigner au minimum le nom (ou prénom) et le matricule professionnel."))
        }

        val existing = if (teacher.id.isNotBlank()) {
            dao.getTeacherById(teacher.schoolId, teacher.id)
        } else null

        val duplicate = dao.getTeacherByMatricule(teacher.schoolId, cleanMatricule)
        if (duplicate != null && duplicate.id != existing?.id) {
            return Result.failure(IllegalStateException("Le matricule « $cleanMatricule » est déjà attribué à un autre enseignant."))
        }

        val now = System.currentTimeMillis()
        val teacherId = existing?.id ?: teacher.id.ifBlank { UUID.randomUUID().toString() }
        val normalized = teacher.copy(
            id = teacherId,
            lastName = cleanLast,
            firstName = cleanFirst,
            birthDateAndPlace = teacher.birthDateAndPlace.trim(),
            role = teacher.role.trim().ifBlank { "Enseignant" },
            subjects = teacher.subjects.trim(),
            matricule = cleanMatricule,
            phone = teacher.phone.trim(),
            sex = SexUtils.normalizeSex(teacher.sex),
            startDate = teacher.startDate.trim(),
            drivePhotoFileId = existing?.drivePhotoFileId ?: teacher.drivePhotoFileId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )

        if (existing == null) {
            dao.insertTeacher(normalized)
        } else {
            dao.updateTeacher(normalized)
        }

        val photoChanged = (existing?.photoPath != normalized.photoPath || normalized.drivePhotoFileId.isNullOrBlank()) &&
            !normalized.photoPath.isNullOrBlank()
        if (photoChanged && !normalized.photoPath.isNullOrBlank()) {
            val safeMat = sanitizeFilename(cleanMatricule)
            val ext = normalized.photoPath.substringAfterLast('.', "jpg")
            enqueueFileUpload(
                schoolId = normalized.schoolId,
                localFilePath = normalized.photoPath,
                driveSubfolder = DriveFolderHierarchy.SUBFOLDER_TEACHERS,
                remoteFileName = "ens_$safeMat.$ext",
                mimeType = if (ext.equals("png", true)) "image/png" else "image/jpeg",
                entityType = PendingUploadTypes.TEACHER_PHOTO,
                entityId = normalized.id,
                existingDriveFileId = normalized.drivePhotoFileId
            )
        }

        dao.markProfilePendingSync(normalized.schoolId, true, now)
        driveSyncManager.triggerBackgroundSync(normalized.schoolId)
        return Result.success(normalized.id)
    }

    suspend fun deleteTeacher(schoolId: String, teacher: TeacherEntity) {
        if (teacher.schoolId == schoolId) {
            mediaStorage.deleteFileIfOwned(teacher.photoPath)
            dao.deletePendingUploadsForEntity(schoolId, PendingUploadTypes.TEACHER_PHOTO, teacher.id)
            if (!teacher.drivePhotoFileId.isNullOrBlank()) {
                dao.upsertPendingDeletion(
                    PendingDriveDeletionEntity(
                        schoolId = schoolId,
                        driveFileId = teacher.drivePhotoFileId
                    )
                )
            }
            dao.deleteTeacher(schoolId, teacher.id)
            dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
    }

    suspend fun importValidatedTeachers(
        schoolId: String,
        candidates: List<ImportCandidate>
    ): Result<Int> {
        if (candidates.isEmpty()) {
            return Result.failure(IllegalArgumentException("Aucun enseignant à importer."))
        }

        val profile = dao.getSchoolProfile(schoolId)
        val prefix = (profile?.teacherMatriculePrefix ?: AcademicYearDefaults.defaultTeacherMatriculePrefix()).trim()
        val existingMatricules = getAllExistingTeacherMatricules(schoolId).toMutableSet()
        val batchSeen = mutableSetOf<String>()
        val toInsert = mutableListOf<TeacherEntity>()
        val toUpdate = mutableListOf<TeacherEntity>()
        val now = System.currentTimeMillis()
        var autoCounter = existingMatricules.size + 1

        for (candidate in candidates) {
            val cleanLast = candidate.lastName.trim().uppercase(Locale.FRENCH)
            val cleanFirst = candidate.firstName.trim()
            if (cleanLast.isBlank() && cleanFirst.isBlank()) {
                return Result.failure(IllegalArgumentException("Certaines lignes n'ont ni nom ni prénom."))
            }

            val existingId = candidate.existingStudentId
            if (!existingId.isNullOrBlank()) {
                if (candidate.existingAction == ExistingStudentAction.IGNORE) {
                    continue
                }
                val current = dao.getTeacherById(schoolId, existingId)
                if (current != null) {
                    val requestedMat = candidate.matricule.trim().uppercase(Locale.ROOT)
                    val targetMat = if (requestedMat.isNotBlank()) requestedMat else current.matricule
                    if (!targetMat.equals(current.matricule, ignoreCase = true) &&
                        existingMatricules.contains(targetMat)
                    ) {
                        return Result.failure(IllegalStateException("Doublon sur le matricule « $targetMat »."))
                    }
                    if (!batchSeen.add(targetMat)) {
                        return Result.failure(IllegalStateException("Doublon dans le fichier sur le matricule « $targetMat »."))
                    }
                    existingMatricules.add(targetMat)
                    val cleanSex = SexUtils.normalizeSex(candidate.sex)
                    toUpdate.add(
                        current.copy(
                            lastName = cleanLast.ifBlank { current.lastName },
                            firstName = cleanFirst.ifBlank { current.firstName },
                            birthDateAndPlace = candidate.birthDateAndPlace.trim().ifBlank { current.birthDateAndPlace },
                            role = candidate.role.trim().ifBlank { current.role },
                            subjects = candidate.subjects.trim().ifBlank { current.subjects },
                            matricule = targetMat,
                            phone = candidate.parentContact.trim().ifBlank { current.phone },
                            sex = cleanSex.ifBlank { current.sex },
                            startDate = candidate.startDate.trim().ifBlank { current.startDate },
                            updatedAt = now
                        )
                    )
                    continue
                }
            }

            var mat = candidate.matricule.trim().uppercase(Locale.ROOT)
            if (mat.isBlank()) {
                do {
                    mat = "$prefix${String.format(Locale.ROOT, "%04d", autoCounter)}"
                    autoCounter++
                } while (existingMatricules.contains(mat) || batchSeen.contains(mat))
            } else {
                if (!batchSeen.add(mat) || existingMatricules.contains(mat)) {
                    return Result.failure(IllegalStateException("Doublon détecté sur le matricule « $mat »."))
                }
            }
            batchSeen.add(mat)
            existingMatricules.add(mat)

            toInsert.add(
                TeacherEntity(
                    id = UUID.randomUUID().toString(),
                    schoolId = schoolId,
                    lastName = cleanLast,
                    firstName = cleanFirst,
                    birthDateAndPlace = candidate.birthDateAndPlace.trim(),
                    role = candidate.role.trim().ifBlank { "Enseignant" },
                    subjects = candidate.subjects.trim(),
                    matricule = mat,
                    phone = candidate.parentContact.trim(),
                    sex = SexUtils.normalizeSex(candidate.sex),
                    startDate = candidate.startDate.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        if (toInsert.isNotEmpty()) dao.insertTeachers(toInsert)
        toUpdate.forEach { dao.updateTeacher(it) }

        val processedCount = toInsert.size + toUpdate.size
        if (processedCount > 0) {
            dao.markProfilePendingSync(schoolId, true, now)
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
        return Result.success(processedCount)
    }

    suspend fun enqueueImportedTeachersListUpload(
        schoolId: String,
        sourceUri: Uri,
        displayName: String
    ) {
        val copiedPath = mediaStorage.copyUriToPersistentQueueFile(
            schoolId = schoolId,
            uri = sourceUri,
            subFolder = "drive_queue/teachers",
            targetFileName = displayName
        ) ?: return

        val safeName = sanitizeFilename(displayName)
        val mime = when {
            displayName.endsWith(".pdf", true) -> "application/pdf"
            displayName.endsWith(".xlsx", true) -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            displayName.endsWith(".csv", true) -> "text/csv"
            else -> "application/octet-stream"
        }

        enqueueFileUpload(
            schoolId = schoolId,
            localFilePath = copiedPath,
            driveSubfolder = DriveFolderHierarchy.SUBFOLDER_TEACHERS,
            remoteFileName = "liste_enseignants_$safeName",
            mimeType = mime,
            entityType = PendingUploadTypes.TEACHER_IMPORT_LIST,
            entityId = "teachers_list_${System.currentTimeMillis()}",
            existingDriveFileId = null
        )
        dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
        driveSyncManager.triggerBackgroundSync(schoolId)
    }

    suspend fun enqueueGeneratedTeacherPdfUpload(
        schoolId: String,
        pdfFile: File,
        remoteFileName: String
    ) {
        val copiedPath = mediaStorage.copyFileToPersistentQueueFile(
            schoolId = schoolId,
            sourceFile = pdfFile,
            subFolder = "drive_queue/teachers_pdf",
            targetFileName = remoteFileName
        ) ?: return

        enqueueFileUpload(
            schoolId = schoolId,
            localFilePath = copiedPath,
            driveSubfolder = DriveFolderHierarchy.SUBFOLDER_TEACHERS,
            remoteFileName = remoteFileName,
            mimeType = "application/pdf",
            entityType = PendingUploadTypes.TEACHER_PDF,
            entityId = remoteFileName,
            existingDriveFileId = null
        )
        dao.markProfilePendingSync(schoolId, true, System.currentTimeMillis())
        driveSyncManager.triggerBackgroundSync(schoolId)
    }

    suspend fun matchAndSaveBatchTeacherPhotos(
        schoolId: String,
        filesWithNames: List<Pair<String, Uri>>
    ): BatchPhotoImportReport {
        val teachers = dao.getTeachersBySchool(schoolId)
        val byMatricule = teachers.associateBy {
            it.matricule.trim().uppercase(Locale.ROOT)
        }
        var matched = 0
        val unmatched = mutableListOf<String>()
        val now = System.currentTimeMillis()

        for ((displayName, uri) in filesWithNames) {
            val baseName = displayName.substringBeforeLast('.').trim().uppercase(Locale.ROOT)
            val teacher = byMatricule[baseName]
            if (teacher == null) {
                unmatched.add(displayName)
                continue
            }
            val savedPath = mediaStorage.saveBatchStudentPhoto(
                schoolId = schoolId,
                matricule = teacher.matricule,
                uri = uri,
                previousPath = teacher.photoPath
            )
            if (savedPath != null) {
                dao.updateTeacher(
                    teacher.copy(
                        photoPath = savedPath,
                        updatedAt = now
                    )
                )
                val safeMat = sanitizeFilename(teacher.matricule)
                enqueueFileUpload(
                    schoolId = schoolId,
                    localFilePath = savedPath,
                    driveSubfolder = DriveFolderHierarchy.SUBFOLDER_TEACHERS,
                    remoteFileName = "ens_$safeMat.jpg",
                    mimeType = "image/jpeg",
                    entityType = PendingUploadTypes.TEACHER_PHOTO,
                    entityId = teacher.id,
                    existingDriveFileId = teacher.drivePhotoFileId
                )
                matched++
            } else {
                unmatched.add(displayName)
            }
        }

        if (matched > 0) {
            dao.markProfilePendingSync(schoolId, true, now)
            driveSyncManager.triggerBackgroundSync(schoolId)
        }
        return BatchPhotoImportReport(matchedCount = matched, unmatchedNames = unmatched)
    }

    private suspend fun enqueueFileUpload(
        schoolId: String,
        localFilePath: String,
        driveSubfolder: String,
        remoteFileName: String,
        mimeType: String,
        entityType: String,
        entityId: String,
        existingDriveFileId: String?
    ) {
        if (entityType == PendingUploadTypes.LOGO ||
            entityType == PendingUploadTypes.SIGNATURE ||
            entityType == PendingUploadTypes.STUDENT_PHOTO ||
            entityType == PendingUploadTypes.CARD_PDF ||
            entityType == PendingUploadTypes.TEACHER_PHOTO ||
            entityType == PendingUploadTypes.TEACHER_PDF
        ) {
            dao.deletePendingUploadsForEntity(schoolId, entityType, entityId)
        }
        dao.upsertPendingUpload(
            PendingDriveUploadEntity(
                id = UUID.randomUUID().toString(),
                schoolId = schoolId,
                localFilePath = localFilePath,
                driveSubfolder = driveSubfolder,
                remoteFileName = remoteFileName,
                mimeType = mimeType,
                entityType = entityType,
                entityId = entityId,
                existingDriveFileId = existingDriveFileId
            )
        )
    }

    private fun sanitizeFilename(raw: String): String {
        return raw.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "fichier" }
    }
}
