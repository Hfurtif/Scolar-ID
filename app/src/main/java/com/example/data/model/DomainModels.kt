package com.example.data.model

/**
 * Action à appliquer lorsqu'un élève importé correspond déjà à un élève existant
 * (même Nom + Prénom + Date/Lieu de naissance).
 */
enum class ExistingStudentAction {
    IGNORE,
    UPDATE
}

enum class ImportTargetMode {
    STUDENT,
    TEACHER
}

object TeacherRolePresets {
    val roles = listOf(
        "Enseignant",
        "Directeur",
        "Surveillant",
        "Censeur",
        "Secrétaire",
        "Comptable",
        "Autre"
    )
}

object TeacherAccentColorPresets {
    val colors = listOf(
        "#14532D" to "Vert foncé",
        "#881337" to "Bordeaux",
        "#0F766E" to "Sarcelle",
        "#4338CA" to "Indigo",
        "#7C2D12" to "Terre cuite"
    )
}

/**
 * Ligne extraite lors de l'import collectif (PDF, Excel .xlsx ou CSV)
 * pour vérification et correction avant enregistrement définitif (élève ou enseignant).
 */
data class ImportCandidate(
    val tempId: String,
    val lastName: String,
    val firstName: String,
    val birthDateAndPlace: String,
    val matricule: String,
    val parentContact: String,
    val role: String = "",
    val subjects: String = "",
    val startDate: String = "",
    val targetMode: ImportTargetMode = ImportTargetMode.STUDENT,
    val isDuplicateInBatch: Boolean = false,
    val isDuplicateInSchool: Boolean = false,
    val existingStudentId: String? = null,
    val existingMatricule: String? = null,
    val existingAction: ExistingStudentAction = ExistingStudentAction.IGNORE
) {
    val missingFields: List<String>
        get() = buildList {
            if (lastName.isBlank()) add("Nom")
            if (firstName.isBlank()) add("Prénom")
            if (birthDateAndPlace.isBlank()) add("Naissance")
            if (targetMode == ImportTargetMode.TEACHER) {
                if (role.isBlank()) add("Fonction")
                if (subjects.isBlank()) add("Matière(s)")
            }
            if (matricule.isBlank()) add("Matricule")
            if (parentContact.isBlank()) {
                add(if (targetMode == ImportTargetMode.TEACHER) "Téléphone" else "Contact parents")
            }
        }

    val isIncomplete: Boolean
        get() = missingFields.isNotEmpty()

    val isExistingIdentityMatch: Boolean
        get() = !existingStudentId.isNullOrBlank()

    val hasBlockingDuplicates: Boolean
        get() = isDuplicateInBatch || (isDuplicateInSchool && !isExistingIdentityMatch)

    val hasIssues: Boolean
        get() = missingFields.isNotEmpty() || isDuplicateInBatch || isDuplicateInSchool || isExistingIdentityMatch
}

data class ClassroomSummary(
    val classroom: ClassroomEntity,
    val studentCount: Int,
    val completeCardsCount: Int,
    val missingPhotosCount: Int
)

data class DashboardStats(
    val totalStudents: Int = 0,
    val totalClasses: Int = 0,
    val generatedCardsCount: Int = 0,
    val incompleteCardsCount: Int = 0,
    val totalTeachers: Int = 0,
    val completeTeacherCardsCount: Int = 0,
    val incompleteTeacherCardsCount: Int = 0
)

enum class DriveSyncStatus(val label: String) {
    SYNCED("Synchronisé"),
    PENDING("En attente de synchronisation"),
    SYNCING("Synchronisation avec Drive..."),
    NEEDS_REAUTH("Autorisation Drive requise"),
    QUOTA_EXCEEDED("Quota Google Drive atteint"),
    CONFLICT("Conflit de synchronisation détecté")
}

data class DriveSyncConflict(
    val schoolId: String,
    val localUpdatedAt: Long,
    val remoteUpdatedAt: Long
)

enum class SyncConflictResolution {
    KEEP_LOCAL_OVERWRITE_DRIVE,
    LOAD_DRIVE_OVERWRITE_LOCAL
}

data class DriveSyncUiState(
    val status: DriveSyncStatus = DriveSyncStatus.PENDING,
    val isOnline: Boolean = true,
    val pendingUploadsCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val accountEmail: String = "",
    val errorMessage: String? = null,
    val conflict: DriveSyncConflict? = null
)

data class GoogleUserSession(
    val schoolId: String,
    val email: String,
    val displayName: String
)
