package com.example.data.backup

import com.example.data.model.AcademicYearDefaults
import com.example.data.model.CardTemplateType
import com.example.data.model.CardValidityUtils
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.SexUtils
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import org.json.JSONArray
import org.json.JSONObject

data class LocalSchoolBackupData(
    val exportedAt: Long,
    val profile: SchoolProfileEntity,
    val classrooms: List<ClassroomEntity>,
    val students: List<StudentEntity>,
    val teachers: List<TeacherEntity>,
    val logoZipEntry: String? = null,
    val signatureZipEntry: String? = null,
    val buildingPhotoZipEntry: String? = null,
    val studentPhotoZipEntries: Map<String, String> = emptyMap(),
    val teacherPhotoZipEntries: Map<String, String> = emptyMap()
)

/**
 * Sérialisation et désérialisation JSON structurée pour les archives de sauvegarde locale ZIP
 * (`scolarid_backup.json`), avec rétrocompatibilité pour d'anciens exports `scolarid_donnees.json`.
 */
object SchoolJsonSerializer {

    const val BACKUP_JSON_FILE_NAME = "scolarid_backup.json"
    const val LEGACY_JSON_FILE_NAME = "scolarid_donnees.json"

    fun serializeLocalBackup(
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>,
        exportedAt: Long,
        logoZipEntry: String?,
        signatureZipEntry: String?,
        buildingPhotoZipEntry: String? = null,
        studentPhotoZipEntries: Map<String, String>,
        teacherPhotoZipEntries: Map<String, String>
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", 5)
        root.put("app", "ScolarID")
        root.put("exportedAt", exportedAt)
        root.put("updatedAt", exportedAt)

        root.put("school", JSONObject().apply {
            put("schoolId", profile.schoolId)
            put("name", profile.name)
            put("motto", profile.motto)
            put("secondarySlogan", profile.secondarySlogan)
            put("footerExcellenceText", profile.footerExcellenceText)
            put("footerBottomSlogan", profile.footerBottomSlogan)
            put("countryCode", profile.countryCode)
            put("cityAddress", profile.cityAddress)
            put("phones", profile.phones)
            put("email", profile.email)
            put("website", profile.website)
            put("directorName", profile.directorName)
            put("directorTitle", profile.directorTitle)
            put("academicYear", profile.academicYear)
            put("matriculePrefix", profile.matriculePrefix)
            put("teacherMatriculePrefix", profile.teacherMatriculePrefix)
            put("cardTemplate", profile.cardTemplate)
            put("primaryColorHex", profile.primaryColorHex)
            put("accentColorHex", profile.accentColorHex)
            put("teacherAccentColorHex", profile.teacherAccentColorHex)
            put("studentCardValidityYears", profile.studentCardValidityYears)
            put("teacherCardValidityYears", profile.teacherCardValidityYears)
            put("isSetupComplete", profile.isSetupComplete)
            put("logoEntry", logoZipEntry ?: JSONObject.NULL)
            put("signatureEntry", signatureZipEntry ?: JSONObject.NULL)
            put("buildingPhotoEntry", buildingPhotoZipEntry ?: JSONObject.NULL)
            put("updatedAt", profile.updatedAt)
        })

        val classesArray = JSONArray()
        classrooms.forEach { classroom ->
            classesArray.put(JSONObject().apply {
                put("id", classroom.id)
                put("level", classroom.level)
                put("name", classroom.name)
                put("createdAt", classroom.createdAt)
                put("updatedAt", classroom.updatedAt)
            })
        }
        root.put("classrooms", classesArray)

        val studentsArray = JSONArray()
        students.forEach { student ->
            studentsArray.put(JSONObject().apply {
                put("id", student.id)
                put("classroomId", student.classroomId)
                put("lastName", student.lastName)
                put("firstName", student.firstName)
                put("birthDateAndPlace", student.birthDateAndPlace)
                put("matricule", student.matricule)
                put("parentContact", student.parentContact)
                put("sex", student.sex)
                put("issueDate", student.issueDate)
                put("expiryDate", student.expiryDate)
                put("photoEntry", studentPhotoZipEntries[student.id] ?: JSONObject.NULL)
                put("createdAt", student.createdAt)
                put("updatedAt", student.updatedAt)
            })
        }
        root.put("students", studentsArray)

        val teachersArray = JSONArray()
        teachers.forEach { teacher ->
            teachersArray.put(JSONObject().apply {
                put("id", teacher.id)
                put("lastName", teacher.lastName)
                put("firstName", teacher.firstName)
                put("birthDateAndPlace", teacher.birthDateAndPlace)
                put("role", teacher.role)
                put("subjects", teacher.subjects)
                put("matricule", teacher.matricule)
                put("phone", teacher.phone)
                put("sex", teacher.sex)
                put("startDate", teacher.startDate)
                put("issueDate", teacher.issueDate)
                put("expiryDate", teacher.expiryDate)
                put("photoEntry", teacherPhotoZipEntries[teacher.id] ?: JSONObject.NULL)
                put("createdAt", teacher.createdAt)
                put("updatedAt", teacher.updatedAt)
            })
        }
        root.put("teachers", teachersArray)

        return root.toString(2)
    }

    fun deserializeLocalBackup(
        rawJson: String,
        targetSchoolId: String
    ): LocalSchoolBackupData? {
        return runCatching {
            val root = JSONObject(rawJson)
            val exportedAt = root.optLong("exportedAt", root.optLong("updatedAt", 0L))
            val schoolObj = root.optJSONObject("school") ?: return@runCatching null

            val profile = SchoolProfileEntity(
                schoolId = targetSchoolId,
                name = schoolObj.optString("name"),
                logoPath = null,
                motto = schoolObj.optString("motto"),
                secondarySlogan = if (schoolObj.has("secondarySlogan")) {
                    schoolObj.optString("secondarySlogan")
                } else {
                    "Apprendre aujourd'hui, réussir demain."
                },
                footerExcellenceText = if (schoolObj.has("footerExcellenceText")) {
                    schoolObj.optString("footerExcellenceText")
                } else {
                    "Ensemble pour une éducation d'excellence"
                },
                footerBottomSlogan = if (schoolObj.has("footerBottomSlogan")) {
                    schoolObj.optString("footerBottomSlogan")
                } else {
                    "Une école, un avenir meilleur."
                },
                buildingPhotoPath = null,
                countryCode = schoolObj.optString("countryCode").ifBlank { "FR" },
                cityAddress = schoolObj.optString("cityAddress"),
                phones = schoolObj.optString("phones"),
                email = schoolObj.optString("email"),
                website = schoolObj.optString("website"),
                directorName = schoolObj.optString("directorName"),
                directorTitle = schoolObj.optString("directorTitle").ifBlank { "Le Directeur / La Directrice" },
                signaturePath = null,
                academicYear = schoolObj.optString("academicYear").ifBlank { AcademicYearDefaults.currentAcademicYear() },
                matriculePrefix = schoolObj.optString("matriculePrefix").ifBlank { AcademicYearDefaults.defaultMatriculePrefix() },
                teacherMatriculePrefix = schoolObj.optString("teacherMatriculePrefix")
                    .ifBlank { AcademicYearDefaults.defaultTeacherMatriculePrefix() },
                cardTemplate = schoolObj.optString("cardTemplate").ifBlank { CardTemplateType.CLASSIC.name },
                primaryColorHex = schoolObj.optString("primaryColorHex").ifBlank { "#0F2744" },
                accentColorHex = schoolObj.optString("accentColorHex").ifBlank { "#D4AF37" },
                teacherAccentColorHex = schoolObj.optString("teacherAccentColorHex").ifBlank { "#14532D" },
                studentCardValidityYears = CardValidityUtils.clampValidityYears(
                    schoolObj.optInt("studentCardValidityYears", CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS),
                    CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS
                ),
                teacherCardValidityYears = CardValidityUtils.clampValidityYears(
                    schoolObj.optInt("teacherCardValidityYears", CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS),
                    CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS
                ),
                isSetupComplete = schoolObj.optBoolean("isSetupComplete", false),
                updatedAt = schoolObj.optLong("updatedAt", exportedAt)
            )

            val classrooms = mutableListOf<ClassroomEntity>()
            val classesArray = root.optJSONArray("classrooms") ?: JSONArray()
            for (i in 0 until classesArray.length()) {
                val obj = classesArray.getJSONObject(i)
                val id = obj.optString("id")
                val name = obj.optString("name")
                if (id.isNotBlank() && name.isNotBlank()) {
                    classrooms.add(
                        ClassroomEntity(
                            id = id,
                            schoolId = targetSchoolId,
                            level = obj.optString("level"),
                            name = name,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val studentPhotoEntries = mutableMapOf<String, String>()
            val students = mutableListOf<StudentEntity>()
            val studentsArray = root.optJSONArray("students") ?: JSONArray()
            for (i in 0 until studentsArray.length()) {
                val obj = studentsArray.getJSONObject(i)
                val id = obj.optString("id")
                val classroomId = obj.optString("classroomId")
                if (id.isNotBlank() && classroomId.isNotBlank()) {
                    val photoEntry = obj.optNullableString("photoEntry")
                    if (!photoEntry.isNullOrBlank()) {
                        studentPhotoEntries[id] = photoEntry
                    }
                    val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = obj.optString("issueDate"),
                        expiryDate = obj.optString("expiryDate"),
                        createdAtMillis = createdAt,
                        validityYears = profile.studentCardValidityYears
                    )
                    students.add(
                        StudentEntity(
                            id = id,
                            schoolId = targetSchoolId,
                            classroomId = classroomId,
                            lastName = obj.optString("lastName"),
                            firstName = obj.optString("firstName"),
                            birthDateAndPlace = obj.optString("birthDateAndPlace"),
                            matricule = obj.optString("matricule"),
                            parentContact = obj.optString("parentContact"),
                            sex = SexUtils.normalizeSex(obj.optString("sex")),
                            photoPath = null,
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
                            createdAt = createdAt,
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val teacherPhotoEntries = mutableMapOf<String, String>()
            val teachers = mutableListOf<TeacherEntity>()
            val teachersArray = root.optJSONArray("teachers") ?: JSONArray()
            for (i in 0 until teachersArray.length()) {
                val obj = teachersArray.getJSONObject(i)
                val id = obj.optString("id")
                val matricule = obj.optString("matricule")
                if (id.isNotBlank() && matricule.isNotBlank()) {
                    val photoEntry = obj.optNullableString("photoEntry")
                    if (!photoEntry.isNullOrBlank()) {
                        teacherPhotoEntries[id] = photoEntry
                    }
                    val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    val (resolvedIssue, resolvedExpiry) = CardValidityUtils.resolveDates(
                        issueDate = obj.optString("issueDate"),
                        expiryDate = obj.optString("expiryDate"),
                        createdAtMillis = createdAt,
                        validityYears = profile.teacherCardValidityYears
                    )
                    teachers.add(
                        TeacherEntity(
                            id = id,
                            schoolId = targetSchoolId,
                            lastName = obj.optString("lastName"),
                            firstName = obj.optString("firstName"),
                            birthDateAndPlace = obj.optString("birthDateAndPlace"),
                            role = obj.optString("role").ifBlank { "Enseignant" },
                            subjects = obj.optString("subjects"),
                            matricule = matricule,
                            phone = obj.optString("phone"),
                            sex = SexUtils.normalizeSex(obj.optString("sex")),
                            startDate = obj.optString("startDate"),
                            photoPath = null,
                            issueDate = resolvedIssue,
                            expiryDate = resolvedExpiry,
                            createdAt = createdAt,
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            LocalSchoolBackupData(
                exportedAt = exportedAt.coerceAtLeast(profile.updatedAt),
                profile = profile,
                classrooms = classrooms,
                students = students,
                teachers = teachers,
                logoZipEntry = schoolObj.optNullableString("logoEntry"),
                signatureZipEntry = schoolObj.optNullableString("signatureEntry"),
                buildingPhotoZipEntry = schoolObj.optNullableString("buildingPhotoEntry"),
                studentPhotoZipEntries = studentPhotoEntries,
                teacherPhotoZipEntries = teacherPhotoEntries
            )
        }.getOrNull()
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }
}
