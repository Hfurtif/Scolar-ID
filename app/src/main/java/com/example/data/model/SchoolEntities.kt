package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Profil complet et configuration visuelle d'un établissement scolaire stocké localement.
 * [schoolId] est un identifiant UUID généré localement (ou conservé lors d'une mise à jour).
 */
@Entity(tableName = "school_profiles")
data class SchoolProfileEntity(
    @PrimaryKey val schoolId: String,
    val name: String = "",
    val logoPath: String? = null,
    val motto: String = "",
    val secondarySlogan: String = "Apprendre aujourd'hui, réussir demain.",
    val footerExcellenceText: String = "Ensemble pour une éducation d'excellence",
    val footerBottomSlogan: String = "Une école, un avenir meilleur.",
    val buildingPhotoPath: String? = null,
    val countryCode: String = "FR",
    val cityAddress: String = "",
    val phones: String = "",
    val email: String = "",
    val website: String = "",
    val directorName: String = "",
    val directorTitle: String = "Le Directeur / La Directrice",
    val signaturePath: String? = null,
    val academicYear: String = AcademicYearDefaults.currentAcademicYear(),
    val matriculePrefix: String = AcademicYearDefaults.defaultMatriculePrefix(),
    val teacherMatriculePrefix: String = AcademicYearDefaults.defaultTeacherMatriculePrefix(),
    val cardTemplate: String = CardTemplateType.CLASSIC.name,
    val primaryColorHex: String = "#0F2744",
    val accentColorHex: String = "#D4AF37",
    val teacherAccentColorHex: String = "#14532D",
    val studentCardValidityYears: Int = CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
    val teacherCardValidityYears: Int = CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
    val isSetupComplete: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Niveau et classe d'un établissement (ex. Niveau: "Terminale", Nom: "Terminale S1").
 */
@Entity(
    tableName = "classrooms",
    indices = [Index(value = ["schoolId"])]
)
data class ClassroomEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val schoolId: String,
    val level: String = "",
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Élève enregistré dans une classe d'un établissement.
 * Le couple (schoolId, matricule) est unique pour empêcher tout doublon de matricule dans l'école.
 */
@Entity(
    tableName = "students",
    indices = [
        Index(value = ["schoolId"]),
        Index(value = ["classroomId"]),
        Index(value = ["schoolId", "matricule"], unique = true)
    ]
)
data class StudentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val schoolId: String,
    val classroomId: String,
    val lastName: String,
    val firstName: String,
    val birthDateAndPlace: String,
    val matricule: String,
    val parentContact: String,
    val sex: String = "",
    val photoPath: String? = null,
    val issueDate: String = "",
    val expiryDate: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Une carte est considérée comme complète lorsque tous les champs texte et la photo sont renseignés.
     */
    val isCardComplete: Boolean
        get() = lastName.isNotBlank() &&
            firstName.isNotBlank() &&
            birthDateAndPlace.isNotBlank() &&
            matricule.isNotBlank() &&
            parentContact.isNotBlank() &&
            !photoPath.isNullOrBlank()
}

/**
 * Enseignant ou membre du personnel de l'établissement.
 * Le couple (schoolId, matricule) est unique pour empêcher tout doublon dans l'école.
 */
@Entity(
    tableName = "teachers",
    indices = [
        Index(value = ["schoolId"]),
        Index(value = ["schoolId", "matricule"], unique = true)
    ]
)
data class TeacherEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val schoolId: String,
    val lastName: String,
    val firstName: String,
    val birthDateAndPlace: String = "",
    val role: String = "Enseignant",
    val subjects: String = "",
    val matricule: String,
    val phone: String = "",
    val sex: String = "",
    val startDate: String = "",
    val photoPath: String? = null,
    val issueDate: String = "",
    val expiryDate: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /**
     * Une carte professionnelle est complète lorsque les informations essentielles et la photo sont renseignées
     * (la date de début de service est optionnelle).
     */
    val isCardComplete: Boolean
        get() = lastName.isNotBlank() &&
            firstName.isNotBlank() &&
            birthDateAndPlace.isNotBlank() &&
            role.isNotBlank() &&
            subjects.isNotBlank() &&
            matricule.isNotBlank() &&
            phone.isNotBlank() &&
            !photoPath.isNullOrBlank()
}
