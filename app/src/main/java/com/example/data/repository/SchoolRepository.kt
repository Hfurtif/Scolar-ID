package com.example.data.repository

import android.net.Uri
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDao
import com.example.data.local.SessionManager
import com.example.data.model.ClassroomEntity
import com.example.data.model.ClassroomSummary
import com.example.data.model.DashboardStats
import com.example.data.model.DriveSyncUiState
import com.example.data.model.GoogleUserSession
import com.example.data.model.ImportCandidate
import com.example.data.model.PendingDriveUploadEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.remote.DriveFolderHierarchy
import com.example.data.remote.DriveSyncManager
import com.example.data.remote.GoogleSignInAccountInfo
import com.example.data.remote.PendingUploadTypes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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

    suspend fun logout() {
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
                    missingPhotosCount = classStudents.count { it.photoPath.isNullOrBlank() }
                )
            }
        }
    }

    fun observeDashboardStats(schoolId: String): Flow<DashboardStats> {
        return combine(
            dao.observeClassrooms(schoolId),
            dao.observeStudentsBySchool(schoolId)
        ) { classrooms, students ->
            val generated = students.count { it.isCardComplete }
            DashboardStats(
                totalStudents = students.size,
                totalClasses = classrooms.size,
                generatedCardsCount = generated,
                incompleteCardsCount = students.size - generated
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
        students.forEach {
            mediaStorage.deleteFileIfOwned(it.photoPath)
            dao.deletePendingUploadsForEntity(schoolId, PendingUploadTypes.STUDENT_PHOTO, it.id)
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

    suspend fun getStudentById(schoolId: String, studentId: String): StudentEntity? =
        dao.getStudentById(schoolId, studentId)

    suspend fun getAllExistingMatricules(schoolId: String): Set<String> =
        dao.getAllMatricules(schoolId).map { it.trim().uppercase(Locale.ROOT) }.toSet()

    /**
     * Génère un matricule unique avec le préfixe configuré par l'école (ex. EL-2026-0001).
     */
    suspend fun generateNextMatricule(schoolId: String, customPrefix: String? = null): String {
        val profile = dao.getSchoolProfile(schoolId)
        val prefix = (customPrefix ?: profile?.matriculePrefix ?: "EL-2026-").trim()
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

        if (cleanLast.isBlank() || cleanFirst.isBlank() || cleanBirth.isBlank() ||
            cleanMatricule.isBlank() || cleanParent.isBlank()
        ) {
            return Result.failure(IllegalArgumentException("Tous les champs obligatoires de l'élève doivent être remplis."))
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
        val existingMatricules = getAllExistingMatricules(schoolId).toMutableSet()
        val batchSeen = mutableSetOf<String>()
        val entities = mutableListOf<StudentEntity>()
        val now = System.currentTimeMillis()

        for (candidate in candidates) {
            val mat = candidate.matricule.trim().uppercase(Locale.ROOT)
            if (candidate.lastName.isBlank() || candidate.firstName.isBlank() ||
                candidate.birthDateAndPlace.isBlank() || mat.isBlank() ||
                candidate.parentContact.isBlank()
            ) {
                return Result.failure(IllegalArgumentException("Certaines lignes ont encore des champs manquants."))
            }
            if (!batchSeen.add(mat) || existingMatricules.contains(mat)) {
                return Result.failure(IllegalStateException("Doublon détecté sur le matricule « $mat »."))
            }
            existingMatricules.add(mat)
            entities.add(
                StudentEntity(
                    id = UUID.randomUUID().toString(),
                    schoolId = schoolId,
                    classroomId = classroomId,
                    lastName = candidate.lastName.trim().uppercase(Locale.FRENCH),
                    firstName = candidate.firstName.trim(),
                    birthDateAndPlace = candidate.birthDateAndPlace.trim(),
                    matricule = mat,
                    parentContact = candidate.parentContact.trim(),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        dao.insertStudents(entities)
        dao.markProfilePendingSync(schoolId, true, now)
        driveSyncManager.triggerBackgroundSync(schoolId)
        return Result.success(entities.size)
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
            val student = byMatricule[baseName]
                ?: classStudents.firstOrNull {
                    baseName.contains(it.matricule.trim().uppercase(Locale.ROOT))
                }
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
            entityType == PendingUploadTypes.CARD_PDF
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
