package com.example.data.repository

import android.net.Uri
import com.example.data.backup.LocalBackupManager
import com.example.data.local.MediaStorageManager
import com.example.data.local.ScolarIdDao
import com.example.data.local.SessionManager
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.BackupRestoreMode
import com.example.data.model.BackupRestoreResult
import com.example.data.model.BackupSummary
import com.example.data.model.CardValidityStatus
import com.example.data.model.CardValidityUtils
import com.example.data.model.ClassroomEntity
import com.example.data.model.ClassroomSummary
import com.example.data.model.DashboardStats
import com.example.data.model.ExistingStudentAction
import com.example.data.model.ImportCandidate
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.SexUtils
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import java.util.Locale
import java.util.UUID

data class BatchPhotoImportReport(
    val matchedCount: Int,
    val unmatchedNames: List<String>
)

/**
 * Référentiel centralisé 100 % local gérant la base Room, les médias internes
 * et l'export / restauration manuelle par archive ZIP.
 */
class SchoolRepository(
    private val dao: ScolarIdDao,
    private val sessionManager: SessionManager,
    val mediaStorage: MediaStorageManager,
    private val localBackupManager: LocalBackupManager,
    private val onLocalDataMutated: () -> Unit = {}
) {
    val activeSchoolId: Flow<String?> = sessionManager.currentSchoolId
    val lastBackupAt: Flow<Long> = sessionManager.lastBackupAt

    /**
     * Garantit l'existence d'un identifiant d'école local actif dès le premier lancement,
     * ou réutilise automatiquement l'école déjà présente en base Room lors d'une mise à jour.
     */
    suspend fun ensureActiveLocalSchool(): String {
        val storedId = sessionManager.currentSchoolId.firstOrNull()
        if (!storedId.isNullOrBlank()) {
            val profile = dao.getSchoolProfile(storedId)
            if (profile != null) {
                return storedId
            }
        }

        val existingAny = dao.getAnySchoolProfile()
        if (existingAny != null) {
            sessionManager.setActiveSchoolId(existingAny.schoolId)
            return existingAny.schoolId
        }

        val localUuid = UUID.randomUUID().toString()
        dao.upsertSchoolProfile(
            SchoolProfileEntity(
                schoolId = localUuid,
                isSetupComplete = false
            )
        )
        sessionManager.setActiveSchoolId(localUuid)
        return localUuid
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

        val now = System.currentTimeMillis()
        dao.upsertSchoolProfile(profile.copy(updatedAt = now))
        onLocalDataMutated()
        return Result.success(Unit)
    }

    // --- Sauvegarde & Restauration manuelle (ZIP) ---

    fun buildSuggestedBackupFileName(schoolName: String): String =
        localBackupManager.buildDefaultBackupFileName(schoolName)

    suspend fun exportBackupToUri(
        schoolId: String,
        targetUri: Uri,
        password: String? = null
    ): Result<Long> {
        val profile = dao.getSchoolProfile(schoolId)
            ?: return Result.failure(IllegalStateException("Aucun profil d'établissement trouvé."))
        val classrooms = dao.getClassrooms(schoolId)
        val students = dao.getStudentsBySchool(schoolId)
        val teachers = dao.getTeachersBySchool(schoolId)

        return localBackupManager.exportBackupToUri(
            targetUri = targetUri,
            profile = profile,
            classrooms = classrooms,
            students = students,
            teachers = teachers,
            password = password
        ).onSuccess { exportedAt ->
            sessionManager.setLastBackupAt(exportedAt)
        }
    }

    suspend fun inspectBackupZip(sourceUri: Uri, password: String? = null): Result<BackupSummary> =
        localBackupManager.inspectBackupZip(sourceUri, password = password)

    suspend fun restoreBackupFromZip(
        schoolId: String,
        sourceUri: Uri,
        mode: BackupRestoreMode,
        password: String? = null
    ): Result<BackupRestoreResult> {
        val extracted = localBackupManager.extractBackupZip(
            sourceUri = sourceUri,
            targetSchoolId = schoolId,
            password = password
        ).getOrElse { return Result.failure(it) }

        return try {
            val data = extracted.data
            when (mode) {
                BackupRestoreMode.REPLACE -> {
                    mediaStorage.deleteSchoolDirectory(schoolId)

                    val restoredLogoPath = extracted.resolveMediaFile(data.logoZipEntry)?.let { file ->
                        mediaStorage.copyLocalFileToSchoolMedia(
                            schoolId = schoolId,
                            sourceFile = file,
                            subFolder = "school",
                            fileNamePrefix = "logo"
                        )
                    }
                    val restoredSignaturePath = extracted.resolveMediaFile(data.signatureZipEntry)?.let { file ->
                        mediaStorage.copyLocalFileToSchoolMedia(
                            schoolId = schoolId,
                            sourceFile = file,
                            subFolder = "school",
                            fileNamePrefix = "signature"
                        )
                    }
                    val restoredBuildingPath = extracted.resolveMediaFile(data.buildingPhotoZipEntry)?.let { file ->
                        mediaStorage.copyLocalFileToSchoolMedia(
                            schoolId = schoolId,
                            sourceFile = file,
                            subFolder = "school",
                            fileNamePrefix = "building"
                        )
                    }

                    val now = System.currentTimeMillis()
                    val restoredProfile = data.profile.copy(
                        schoolId = schoolId,
                        logoPath = restoredLogoPath,
                        signaturePath = restoredSignaturePath,
                        buildingPhotoPath = restoredBuildingPath,
                        isSetupComplete = data.profile.isSetupComplete || data.profile.name.isNotBlank(),
                        updatedAt = now
                    )

                    val validClassroomIds = data.classrooms.map { it.id }.toSet()
                    val seenStudentMatricules = mutableSetOf<String>()
                    val restoredStudents = mutableListOf<StudentEntity>()
                    var skippedStudents = 0

                    for (st in data.students) {
                        val mat = st.matricule.trim().uppercase(Locale.ROOT)
                        if (mat.isBlank() || !seenStudentMatricules.add(mat) || !validClassroomIds.contains(st.classroomId)) {
                            skippedStudents++
                            continue
                        }
                        val zipEntry = data.studentPhotoZipEntries[st.id]
                        val photoPath = extracted.resolveMediaFile(zipEntry)?.let { file ->
                            mediaStorage.copyLocalFileToSchoolMedia(
                                schoolId = schoolId,
                                sourceFile = file,
                                subFolder = "students",
                                fileNamePrefix = "stu"
                            )
                        }
                        restoredStudents.add(
                            st.copy(
                                schoolId = schoolId,
                                matricule = mat,
                                photoPath = photoPath
                            )
                        )
                    }

                    val seenTeacherMatricules = mutableSetOf<String>()
                    val restoredTeachers = mutableListOf<TeacherEntity>()
                    var skippedTeachers = 0

                    for (teacher in data.teachers) {
                        val mat = teacher.matricule.trim().uppercase(Locale.ROOT)
                        if (mat.isBlank() || !seenTeacherMatricules.add(mat)) {
                            skippedTeachers++
                            continue
                        }
                        val zipEntry = data.teacherPhotoZipEntries[teacher.id]
                        val photoPath = extracted.resolveMediaFile(zipEntry)?.let { file ->
                            mediaStorage.copyLocalFileToSchoolMedia(
                                schoolId = schoolId,
                                sourceFile = file,
                                subFolder = "teachers",
                                fileNamePrefix = "ens"
                            )
                        }
                        restoredTeachers.add(
                            teacher.copy(
                                schoolId = schoolId,
                                matricule = mat,
                                photoPath = photoPath
                            )
                        )
                    }

                    dao.replaceAllLocalSchoolData(
                        profile = restoredProfile,
                        classrooms = data.classrooms,
                        students = restoredStudents,
                        teachers = restoredTeachers
                    )
                    sessionManager.setActiveSchoolId(schoolId)
                    onLocalDataMutated()

                    Result.success(
                        BackupRestoreResult(
                            mode = BackupRestoreMode.REPLACE,
                            schoolName = restoredProfile.name,
                            importedClassrooms = data.classrooms.size,
                            importedStudents = restoredStudents.size,
                            skippedStudents = skippedStudents,
                            importedTeachers = restoredTeachers.size,
                            skippedTeachers = skippedTeachers
                        )
                    )
                }

                BackupRestoreMode.MERGE -> {
                    val currentProfile = dao.getSchoolProfile(schoolId)
                    val now = System.currentTimeMillis()
                    val mergedProfile = if (currentProfile == null || !currentProfile.isSetupComplete) {
                        val logo = currentProfile?.logoPath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.logoZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "logo")
                            }
                        val signature = currentProfile?.signaturePath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.signatureZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "signature")
                            }
                        val building = currentProfile?.buildingPhotoPath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.buildingPhotoZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "building")
                            }
                        data.profile.copy(
                            schoolId = schoolId,
                            logoPath = logo,
                            signaturePath = signature,
                            buildingPhotoPath = building,
                            isSetupComplete = data.profile.isSetupComplete || data.profile.name.isNotBlank(),
                            updatedAt = now
                        )
                    } else {
                        val logo = currentProfile.logoPath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.logoZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "logo")
                            }
                        val signature = currentProfile.signaturePath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.signatureZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "signature")
                            }
                        val building = currentProfile.buildingPhotoPath?.takeIf { java.io.File(it).exists() }
                            ?: extracted.resolveMediaFile(data.buildingPhotoZipEntry)?.let { file ->
                                mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "school", "building")
                            }
                        currentProfile.copy(
                            logoPath = logo,
                            signaturePath = signature,
                            buildingPhotoPath = building,
                            motto = currentProfile.motto.ifBlank { data.profile.motto },
                            secondarySlogan = currentProfile.secondarySlogan.ifBlank { data.profile.secondarySlogan },
                            footerExcellenceText = currentProfile.footerExcellenceText.ifBlank { data.profile.footerExcellenceText },
                            footerBottomSlogan = currentProfile.footerBottomSlogan.ifBlank { data.profile.footerBottomSlogan },
                            cityAddress = currentProfile.cityAddress.ifBlank { data.profile.cityAddress },
                            phones = currentProfile.phones.ifBlank { data.profile.phones },
                            email = currentProfile.email.ifBlank { data.profile.email },
                            website = currentProfile.website.ifBlank { data.profile.website },
                            directorName = currentProfile.directorName.ifBlank { data.profile.directorName },
                            updatedAt = now
                        )
                    }

                    val existingClassrooms = dao.getClassrooms(schoolId)
                    val classByName = existingClassrooms.associateBy {
                        it.name.trim().lowercase(Locale.ROOT)
                    }.toMutableMap()
                    val classroomIdMap = mutableMapOf<String, String>()
                    val newClassrooms = mutableListOf<ClassroomEntity>()

                    for (cls in data.classrooms) {
                        val key = cls.name.trim().lowercase(Locale.ROOT)
                        val match = classByName[key]
                        if (match != null) {
                            classroomIdMap[cls.id] = match.id
                        } else {
                            val newId = if (existingClassrooms.none { it.id == cls.id }) {
                                cls.id
                            } else {
                                UUID.randomUUID().toString()
                            }
                            val created = cls.copy(id = newId, schoolId = schoolId)
                            classByName[key] = created
                            classroomIdMap[cls.id] = newId
                            newClassrooms.add(created)
                        }
                    }

                    val existingStudentMatricules = getAllExistingMatricules(schoolId).toMutableSet()
                    val existingStudentIds = dao.getStudentsBySchool(schoolId).map { it.id }.toMutableSet()
                    val newStudents = mutableListOf<StudentEntity>()
                    var skippedStudents = 0

                    for (st in data.students) {
                        val mat = st.matricule.trim().uppercase(Locale.ROOT)
                        val mappedClassId = classroomIdMap[st.classroomId]
                        if (mat.isBlank() || mappedClassId == null || existingStudentMatricules.contains(mat)) {
                            skippedStudents++
                            continue
                        }
                        existingStudentMatricules.add(mat)
                        val newStudentId = if (!existingStudentIds.contains(st.id)) st.id else UUID.randomUUID().toString()
                        existingStudentIds.add(newStudentId)

                        val photoPath = extracted.resolveMediaFile(data.studentPhotoZipEntries[st.id])?.let { file ->
                            mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "students", "stu")
                        }
                        newStudents.add(
                            st.copy(
                                id = newStudentId,
                                schoolId = schoolId,
                                classroomId = mappedClassId,
                                matricule = mat,
                                photoPath = photoPath
                            )
                        )
                    }

                    val existingTeacherMatricules = getAllExistingTeacherMatricules(schoolId).toMutableSet()
                    val existingTeacherIds = dao.getTeachersBySchool(schoolId).map { it.id }.toMutableSet()
                    val newTeachers = mutableListOf<TeacherEntity>()
                    var skippedTeachers = 0

                    for (teacher in data.teachers) {
                        val mat = teacher.matricule.trim().uppercase(Locale.ROOT)
                        if (mat.isBlank() || existingTeacherMatricules.contains(mat)) {
                            skippedTeachers++
                            continue
                        }
                        existingTeacherMatricules.add(mat)
                        val newTeacherId = if (!existingTeacherIds.contains(teacher.id)) teacher.id else UUID.randomUUID().toString()
                        existingTeacherIds.add(newTeacherId)

                        val photoPath = extracted.resolveMediaFile(data.teacherPhotoZipEntries[teacher.id])?.let { file ->
                            mediaStorage.copyLocalFileToSchoolMedia(schoolId, file, "teachers", "ens")
                        }
                        newTeachers.add(
                            teacher.copy(
                                id = newTeacherId,
                                schoolId = schoolId,
                                matricule = mat,
                                photoPath = photoPath
                            )
                        )
                    }

                    dao.mergeLocalSchoolData(
                        profile = mergedProfile,
                        newClassrooms = newClassrooms,
                        newStudents = newStudents,
                        newTeachers = newTeachers
                    )
                    onLocalDataMutated()

                    Result.success(
                        BackupRestoreResult(
                            mode = BackupRestoreMode.MERGE,
                            schoolName = data.profile.name.ifBlank { mergedProfile.name },
                            importedClassrooms = newClassrooms.size,
                            importedStudents = newStudents.size,
                            skippedStudents = skippedStudents,
                            importedTeachers = newTeachers.size,
                            skippedTeachers = skippedTeachers
                        )
                    )
                }
            }
        } catch (err: Exception) {
            Result.failure(err)
        } finally {
            extracted.cleanup()
        }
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
            dao.observeSchoolProfile(schoolId),
            dao.observeClassrooms(schoolId),
            dao.observeStudentsBySchool(schoolId),
            dao.observeTeachersBySchool(schoolId)
        ) { profile, classrooms, students, teachers ->
            val generated = students.count { it.isCardComplete }
            val completeTeachers = teachers.count { it.isCardComplete }
            val studentYears = CardValidityUtils.clampValidityYears(
                profile?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
            )
            val teacherYears = CardValidityUtils.clampValidityYears(
                profile?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
                CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
            )
            val nowCal = java.util.Calendar.getInstance()
            var expiredStudents = 0
            var expiringSoonStudents = 0
            for (st in students) {
                val (_, expiry) = CardValidityUtils.resolveDates(
                    issueDate = st.issueDate,
                    expiryDate = st.expiryDate,
                    createdAtMillis = st.createdAt,
                    validityYears = studentYears
                )
                when (CardValidityUtils.getValidityStatus(expiry, nowCal)) {
                    CardValidityStatus.EXPIRED -> expiredStudents++
                    CardValidityStatus.EXPIRING_SOON -> expiringSoonStudents++
                    else -> Unit
                }
            }
            var expiredTeachers = 0
            var expiringSoonTeachers = 0
            for (teacher in teachers) {
                val (_, expiry) = CardValidityUtils.resolveDates(
                    issueDate = teacher.issueDate,
                    expiryDate = teacher.expiryDate,
                    createdAtMillis = teacher.createdAt,
                    validityYears = teacherYears
                )
                when (CardValidityUtils.getValidityStatus(expiry, nowCal)) {
                    CardValidityStatus.EXPIRED -> expiredTeachers++
                    CardValidityStatus.EXPIRING_SOON -> expiringSoonTeachers++
                    else -> Unit
                }
            }
            DashboardStats(
                totalStudents = students.size,
                totalClasses = classrooms.size,
                generatedCardsCount = generated,
                incompleteCardsCount = students.size - generated,
                totalBoys = students.count { it.sex.equals("M", ignoreCase = true) },
                totalGirls = students.count { it.sex.equals("F", ignoreCase = true) },
                totalTeachers = teachers.size,
                completeTeacherCardsCount = completeTeachers,
                incompleteTeacherCardsCount = teachers.size - completeTeachers,
                expiredStudentCardsCount = expiredStudents,
                expiredTeacherCardsCount = expiredTeachers,
                expiringSoonStudentCardsCount = expiringSoonStudents,
                expiringSoonTeacherCardsCount = expiringSoonTeachers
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
        onLocalDataMutated()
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
        onLocalDataMutated()
        return Result.success(Unit)
    }

    suspend fun deleteClassroom(schoolId: String, classroom: ClassroomEntity): Result<Unit> {
        if (classroom.schoolId != schoolId) {
            return Result.failure(SecurityException("Accès refusé à cette classe."))
        }
        val students = dao.getStudentsByClassroom(schoolId, classroom.id)
        students.forEach { st ->
            mediaStorage.deleteFileIfOwned(st.photoPath)
        }
        dao.deleteStudentsByClassroom(schoolId, classroom.id)
        dao.deleteClassroom(classroom)
        onLocalDataMutated()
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
        val profile = dao.getSchoolProfile(student.schoolId)
        val validityYears = CardValidityUtils.clampValidityYears(
            profile?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
        )
        val createdAt = existing?.createdAt ?: now
        val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
            issueDate = student.issueDate,
            expiryDate = student.expiryDate,
            createdAtMillis = if (existing == null) now else createdAt,
            validityYears = validityYears,
            fallbackNowMillis = now
        )
        val studentId = existing?.id ?: student.id.ifBlank { UUID.randomUUID().toString() }
        val normalized = student.copy(
            id = studentId,
            lastName = cleanLast,
            firstName = cleanFirst,
            birthDateAndPlace = cleanBirth,
            matricule = cleanMatricule,
            parentContact = cleanParent,
            sex = SexUtils.normalizeSex(student.sex),
            issueDate = resolvedIssue,
            expiryDate = resolvedExpiry,
            createdAt = createdAt,
            updatedAt = now
        )

        if (existing == null) {
            dao.insertStudent(normalized)
        } else {
            dao.updateStudent(normalized)
        }
        onLocalDataMutated()
        return Result.success(normalized.id)
    }

    suspend fun renewStudentCard(
        schoolId: String,
        student: StudentEntity,
        issueDate: String,
        expiryDate: String
    ): Result<Unit> {
        if (student.schoolId != schoolId) {
            return Result.failure(SecurityException("Accès refusé à cet élève."))
        }
        if (!CardValidityUtils.isValidDateString(issueDate) || !CardValidityUtils.isValidDateString(expiryDate)) {
            return Result.failure(IllegalArgumentException("Format de date invalide (attendu : JJ/MM/AAAA)."))
        }
        val now = System.currentTimeMillis()
        dao.updateStudentCardDates(
            schoolId = schoolId,
            studentId = student.id,
            issueDate = issueDate.trim(),
            expiryDate = expiryDate.trim(),
            updatedAt = now
        )
        onLocalDataMutated()
        return Result.success(Unit)
    }

    suspend fun updateClassroomCardDates(
        schoolId: String,
        classroomId: String,
        issueDate: String,
        expiryDate: String
    ): Result<Int> {
        if (!CardValidityUtils.isValidDateString(issueDate) || !CardValidityUtils.isValidDateString(expiryDate)) {
            return Result.failure(IllegalArgumentException("Format de date invalide (attendu : JJ/MM/AAAA)."))
        }
        val now = System.currentTimeMillis()
        val updatedCount = dao.updateClassroomStudentsCardDates(
            schoolId = schoolId,
            classroomId = classroomId,
            issueDate = issueDate.trim(),
            expiryDate = expiryDate.trim(),
            updatedAt = now
        )
        if (updatedCount > 0) {
            onLocalDataMutated()
        }
        return Result.success(updatedCount)
    }

    suspend fun deleteStudent(schoolId: String, student: StudentEntity) {
        if (student.schoolId == schoolId) {
            mediaStorage.deleteFileIfOwned(student.photoPath)
            dao.deleteStudent(schoolId, student.id)
            onLocalDataMutated()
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
        val validityYears = CardValidityUtils.clampValidityYears(
            profile?.studentCardValidityYears ?: CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
        )
        val existingMatricules = getAllExistingMatricules(schoolId).toMutableSet()
        val batchSeen = mutableSetOf<String>()
        val toInsert = mutableListOf<StudentEntity>()
        val toUpdate = mutableListOf<StudentEntity>()
        val now = System.currentTimeMillis()
        val todayIssue = CardValidityUtils.formatDate(now)
        val todayExpiry = CardValidityUtils.computeExpiryDate(todayIssue, validityYears)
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
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = current.issueDate,
                        expiryDate = current.expiryDate,
                        createdAtMillis = current.createdAt,
                        validityYears = validityYears,
                        fallbackNowMillis = now
                    )
                    toUpdate.add(
                        current.copy(
                            classroomId = classroomId,
                            lastName = cleanLast.ifBlank { current.lastName },
                            firstName = cleanFirst.ifBlank { current.firstName },
                            birthDateAndPlace = candidate.birthDateAndPlace.trim().ifBlank { current.birthDateAndPlace },
                            matricule = targetMat,
                            parentContact = candidate.parentContact.trim().ifBlank { current.parentContact },
                            sex = cleanSex.ifBlank { current.sex },
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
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
                    issueDate = todayIssue,
                    expiryDate = todayExpiry,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        if (toInsert.isNotEmpty()) dao.insertStudents(toInsert)
        toUpdate.forEach { dao.updateStudent(it) }
        if (toInsert.isNotEmpty() || toUpdate.isNotEmpty()) {
            onLocalDataMutated()
        }
        return Result.success(toInsert.size + toUpdate.size)
    }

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
                matched++
            } else {
                unmatched.add(displayName)
            }
        }
        if (matched > 0) {
            onLocalDataMutated()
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
                updatedAt = now
            )
        )
        onLocalDataMutated()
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
        val profile = dao.getSchoolProfile(teacher.schoolId)
        val validityYears = CardValidityUtils.clampValidityYears(
            profile?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
        )
        val createdAt = existing?.createdAt ?: now
        val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
            issueDate = teacher.issueDate,
            expiryDate = teacher.expiryDate,
            createdAtMillis = if (existing == null) now else createdAt,
            validityYears = validityYears,
            fallbackNowMillis = now
        )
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
            issueDate = resolvedIssue,
            expiryDate = resolvedExpiry,
            createdAt = createdAt,
            updatedAt = now
        )

        if (existing == null) {
            dao.insertTeacher(normalized)
        } else {
            dao.updateTeacher(normalized)
        }
        onLocalDataMutated()
        return Result.success(normalized.id)
    }

    suspend fun renewTeacherCard(
        schoolId: String,
        teacher: TeacherEntity,
        issueDate: String,
        expiryDate: String
    ): Result<Unit> {
        if (teacher.schoolId != schoolId) {
            return Result.failure(SecurityException("Accès refusé à cet enseignant."))
        }
        if (!CardValidityUtils.isValidDateString(issueDate) || !CardValidityUtils.isValidDateString(expiryDate)) {
            return Result.failure(IllegalArgumentException("Format de date invalide (attendu : JJ/MM/AAAA)."))
        }
        val now = System.currentTimeMillis()
        dao.updateTeacherCardDates(
            schoolId = schoolId,
            teacherId = teacher.id,
            issueDate = issueDate.trim(),
            expiryDate = expiryDate.trim(),
            updatedAt = now
        )
        onLocalDataMutated()
        return Result.success(Unit)
    }

    suspend fun deleteTeacher(schoolId: String, teacher: TeacherEntity) {
        if (teacher.schoolId == schoolId) {
            mediaStorage.deleteFileIfOwned(teacher.photoPath)
            dao.deleteTeacher(schoolId, teacher.id)
            onLocalDataMutated()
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
        val validityYears = CardValidityUtils.clampValidityYears(
            profile?.teacherCardValidityYears ?: CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
            CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
        )
        val existingMatricules = getAllExistingTeacherMatricules(schoolId).toMutableSet()
        val batchSeen = mutableSetOf<String>()
        val toInsert = mutableListOf<TeacherEntity>()
        val toUpdate = mutableListOf<TeacherEntity>()
        val now = System.currentTimeMillis()
        val todayIssue = CardValidityUtils.formatDate(now)
        val todayExpiry = CardValidityUtils.computeExpiryDate(todayIssue, validityYears)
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
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = current.issueDate,
                        expiryDate = current.expiryDate,
                        createdAtMillis = current.createdAt,
                        validityYears = validityYears,
                        fallbackNowMillis = now
                    )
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
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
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
                    issueDate = todayIssue,
                    expiryDate = todayExpiry,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }

        if (toInsert.isNotEmpty()) dao.insertTeachers(toInsert)
        toUpdate.forEach { dao.updateTeacher(it) }
        if (toInsert.isNotEmpty() || toUpdate.isNotEmpty()) {
            onLocalDataMutated()
        }
        return Result.success(toInsert.size + toUpdate.size)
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
                matched++
            } else {
                unmatched.add(displayName)
            }
        }
        if (matched > 0) {
            onLocalDataMutated()
        }
        return BatchPhotoImportReport(matchedCount = matched, unmatchedNames = unmatched)
    }
}
