package com.example.domain.card

import android.content.Context
import android.graphics.Bitmap
import com.example.data.model.CardTemplateType
import com.example.data.model.CardValidityUtils
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import java.util.Locale

/**
 * Moteur de rendu haute définition (300 DPI, format CR80 : 85,6 × 54 mm -> 1011 × 638 px)
 * générant le Recto et le Verso des deux modèles de carte (« Classique » et « Moderne »)
 * pour les élèves (« CARTE D'IDENTITÉ SCOLAIRE ») et le personnel enseignant (« CARTE PROFESSIONNELLE »).
 *
 * Règle stricte : seul le logo importé par l'école (et la photo du bâtiment si fournie) est dessiné.
 */
class CardBitmapRenderer(context: Context) {

    companion object {
        const val CARD_WIDTH_PX = 1011
        const val CARD_HEIGHT_PX = 638
        const val CORNER_RADIUS_PX = 36f
    }

    private val toolkit = CardDrawToolkit(context)
    private val classicTemplate = ClassicCardTemplate(toolkit)
    private val modernTemplate = ModernCardTemplate(toolkit)

    fun renderRecto(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildStudentSpec(school, student, classroomName)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> classicTemplate.renderRecto(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> modernTemplate.renderRecto(school, spec, clipRoundedCorners)
        }
    }

    fun renderVerso(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildStudentSpec(school, student, classroomName)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> classicTemplate.renderVerso(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> modernTemplate.renderVerso(school, spec, clipRoundedCorners)
        }
    }

    fun renderTeacherRecto(
        school: SchoolProfileEntity,
        teacher: TeacherEntity,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildTeacherSpec(school, teacher)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> classicTemplate.renderRecto(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> modernTemplate.renderRecto(school, spec, clipRoundedCorners)
        }
    }

    fun renderTeacherVerso(
        school: SchoolProfileEntity,
        teacher: TeacherEntity,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildTeacherSpec(school, teacher)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> classicTemplate.renderVerso(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> modernTemplate.renderVerso(school, spec, clipRoundedCorners)
        }
    }

    private fun buildStudentSpec(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String
    ): CardRenderSpec {
        val upperLast = student.lastName.uppercase(Locale.FRENCH)
        val validityYears = CardValidityUtils.clampValidityYears(
            school.studentCardValidityYears,
            CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
        )
        val (_, effectiveExpiry) = CardValidityUtils.resolveDates(
            issueDate = student.issueDate,
            expiryDate = student.expiryDate,
            createdAtMillis = student.createdAt,
            validityYears = validityYears
        )
        return CardRenderSpec(
            isTeacher = false,
            accentColorHex = school.accentColorHex,
            photoPath = student.photoPath,
            qrContent = "MATRICULE:${student.matricule}|NOM:${student.lastName} ${student.firstName}|ECOLE:${school.name}|VALIDE_JUSQU_AU:$effectiveExpiry",
            cardTitle = "CARTE D'IDENTITÉ SCOLAIRE",
            expiryDate = effectiveExpiry,
            rectoFields = listOf(
                CardField("Nom", CardFieldKind.TextValue(upperLast, isBold = true)),
                CardField("Prénom", CardFieldKind.TextValue(student.firstName, isBold = true)),
                CardField("Sexe", CardFieldKind.SexChoice(student.sex)),
                CardField("Date et lieu de naissance", CardFieldKind.TextValue(student.birthDateAndPlace)),
                CardField("Classe", CardFieldKind.TextValue(classroomName, isBold = true)),
                CardField("Matricule", CardFieldKind.TextValue(student.matricule, isMono = true, isBold = true)),
                CardField("Contact des parents", CardFieldKind.TextValue(student.parentContact))
            ),
            versoFields = listOf(
                CardField("Année scolaire", CardFieldKind.TextValue(school.academicYear, isBold = true)),
                CardField("Matricule", CardFieldKind.TextValue(student.matricule, isMono = true, isBold = true)),
                CardField("Classe", CardFieldKind.TextValue(classroomName, isBold = true)),
                CardField("Contact des parents", CardFieldKind.TextValue(student.parentContact))
            )
        )
    }

    private fun buildTeacherSpec(
        school: SchoolProfileEntity,
        teacher: TeacherEntity
    ): CardRenderSpec {
        val upperLast = teacher.lastName.uppercase(Locale.FRENCH)
        val roleText = teacher.role.ifBlank { "Enseignant" }
        val subjectsText = teacher.subjects.ifBlank { "Toutes matières / Administration" }
        val validityYears = CardValidityUtils.clampValidityYears(
            school.teacherCardValidityYears,
            CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
        )
        val (_, effectiveExpiry) = CardValidityUtils.resolveDates(
            issueDate = teacher.issueDate,
            expiryDate = teacher.expiryDate,
            createdAtMillis = teacher.createdAt,
            validityYears = validityYears
        )
        val fourthVerso = if (teacher.startDate.isNotBlank()) {
            CardField("En service depuis", CardFieldKind.TextValue(teacher.startDate, isBold = true))
        } else {
            CardField("Matricule", CardFieldKind.TextValue(teacher.matricule, isMono = true, isBold = true))
        }
        return CardRenderSpec(
            isTeacher = true,
            accentColorHex = school.teacherAccentColorHex.ifBlank { "#14532D" },
            photoPath = teacher.photoPath,
            qrContent = "MATRICULE:${teacher.matricule}|NOM:${teacher.lastName} ${teacher.firstName}|FONCTION:$roleText|ECOLE:${school.name}|VALIDE_JUSQU_AU:$effectiveExpiry",
            cardTitle = "CARTE PROFESSIONNELLE",
            expiryDate = effectiveExpiry,
            rectoFields = listOf(
                CardField("Nom", CardFieldKind.TextValue(upperLast, isBold = true)),
                CardField("Prénom", CardFieldKind.TextValue(teacher.firstName, isBold = true)),
                CardField("Sexe", CardFieldKind.SexChoice(teacher.sex)),
                CardField("Fonction", CardFieldKind.TextValue(roleText, isBold = true)),
                CardField("Matière(s)", CardFieldKind.TextValue(subjectsText)),
                CardField("Matricule", CardFieldKind.TextValue(teacher.matricule, isMono = true, isBold = true)),
                CardField("Téléphone", CardFieldKind.TextValue(teacher.phone))
            ),
            versoFields = listOf(
                CardField("Année scolaire", CardFieldKind.TextValue(school.academicYear, isBold = true)),
                CardField("Téléphone", CardFieldKind.TextValue(teacher.phone, isBold = true)),
                CardField("Date et lieu de naissance", CardFieldKind.TextValue(teacher.birthDateAndPlace)),
                fourthVerso
            )
        )
    }
}
