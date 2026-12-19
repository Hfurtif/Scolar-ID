package com.example.data.model

import java.text.Normalizer
import java.util.Locale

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

object SexUtils {
    fun normalizeSex(raw: String): String {
        val withoutAccents = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return when (withoutAccents.lowercase(Locale.ROOT).trim()) {
            "m", "masculin", "garcon", "homme", "male", "g", "h" -> "M"
            "f", "feminin", "femelle", "fille", "femme", "female" -> "F"
            else -> ""
        }
    }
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
    val sex: String = "",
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
    val missingPhotosCount: Int,
    val boysCount: Int = 0,
    val girlsCount: Int = 0
)

data class DashboardStats(
    val totalStudents: Int = 0,
    val totalClasses: Int = 0,
    val generatedCardsCount: Int = 0,
    val incompleteCardsCount: Int = 0,
    val totalBoys: Int = 0,
    val totalGirls: Int = 0,
    val totalTeachers: Int = 0,
    val completeTeacherCardsCount: Int = 0,
    val incompleteTeacherCardsCount: Int = 0,
    val expiredStudentCardsCount: Int = 0,
    val expiredTeacherCardsCount: Int = 0,
    val expiringSoonStudentCardsCount: Int = 0,
    val expiringSoonTeacherCardsCount: Int = 0
) {
    val expiredCardsCount: Int
        get() = expiredStudentCardsCount + expiredTeacherCardsCount

    val expiringSoonCardsCount: Int
        get() = expiringSoonStudentCardsCount + expiringSoonTeacherCardsCount
}

enum class BackupRestoreMode {
    REPLACE,
    MERGE
}

data class BackupSummary(
    val schoolName: String,
    val academicYear: String,
    val classroomCount: Int,
    val studentCount: Int,
    val teacherCount: Int,
    val exportedAt: Long,
    val hasLogo: Boolean,
    val hasSignature: Boolean,
    val photoCount: Int
)

data class BackupRestoreResult(
    val mode: BackupRestoreMode,
    val schoolName: String,
    val importedClassrooms: Int,
    val importedStudents: Int,
    val skippedStudents: Int,
    val importedTeachers: Int,
    val skippedTeachers: Int
)
