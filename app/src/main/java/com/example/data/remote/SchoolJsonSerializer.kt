package com.example.data.remote

import com.example.data.model.AcademicYearDefaults
import com.example.data.model.CardTemplateType
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.SexUtils
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import org.json.JSONArray
import org.json.JSONObject

data class CloudSchoolBackup(
    val updatedAt: Long,
    val profile: SchoolProfileEntity,
    val classrooms: List<ClassroomEntity>,
    val students: List<StudentEntity>,
    val teachers: List<TeacherEntity> = emptyList()
)

/**
 * Sérialisation JSON structurée pour le fichier principal `scolarid_donnees.json`
 * dans le dossier `Cartes scolaires`, les fichiers par classe dans `Élèves`
 * et `enseignants.json` dans `Enseignants`.
 */
object SchoolJsonSerializer {

    const val MASTER_JSON_FILE_NAME = "scolarid_donnees.json"
    const val TEACHERS_SNAPSHOT_FILE_NAME = "enseignants.json"

    fun serializeSchoolBackup(
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity> = emptyList(),
        updatedAt: Long
    ): String {
        val root = JSONObject()
        root.put("schemaVersion", 2)
        root.put("updatedAt", updatedAt)

        root.put("school", JSONObject().apply {
            put("schoolId", profile.schoolId)
            put("googleEmail", profile.googleEmail)
            put("name", profile.name)
            put("motto", profile.motto)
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
            put("isSetupComplete", profile.isSetupComplete)
            put("driveLogoFileId", profile.driveLogoFileId ?: JSONObject.NULL)
            put("driveSignatureFileId", profile.driveSignatureFileId ?: JSONObject.NULL)
            put("updatedAt", profile.updatedAt)
        })

        val classesArray = JSONArray()
        classrooms.forEach { classroom ->
            classesArray.put(JSONObject().apply {
                put("id", classroom.id)
                put("level", classroom.level)
                put("name", classroom.name)
                put("driveSnapshotFileId", classroom.driveSnapshotFileId ?: JSONObject.NULL)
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
                put("drivePhotoFileId", student.drivePhotoFileId ?: JSONObject.NULL)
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
                put("drivePhotoFileId", teacher.drivePhotoFileId ?: JSONObject.NULL)
                put("createdAt", teacher.createdAt)
                put("updatedAt", teacher.updatedAt)
            })
        }
        root.put("teachers", teachersArray)

        return root.toString(2)
    }

    fun deserializeSchoolBackup(
        rawJson: String,
        targetSchoolId: String,
        googleEmail: String,
        driveRootFolderId: String,
        driveJsonFileId: String
    ): CloudSchoolBackup? {
        return runCatching {
            val root = JSONObject(rawJson)
            val backupUpdatedAt = root.optLong("updatedAt", 0L)
            val schoolObj = root.optJSONObject("school") ?: return@runCatching null

            val profile = SchoolProfileEntity(
                schoolId = targetSchoolId,
                googleEmail = schoolObj.optString("googleEmail").ifBlank { googleEmail },
                name = schoolObj.optString("name"),
                logoPath = null,
                motto = schoolObj.optString("motto"),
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
                isSetupComplete = schoolObj.optBoolean("isSetupComplete", false),
                driveRootFolderId = driveRootFolderId,
                driveJsonFileId = driveJsonFileId,
                driveLogoFileId = schoolObj.optNullableString("driveLogoFileId"),
                driveSignatureFileId = schoolObj.optNullableString("driveSignatureFileId"),
                pendingSync = false,
                lastSyncedAt = System.currentTimeMillis(),
                lastRemoteUpdatedAt = backupUpdatedAt.coerceAtLeast(schoolObj.optLong("updatedAt", 0L)),
                updatedAt = schoolObj.optLong("updatedAt", backupUpdatedAt)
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
                            driveSnapshotFileId = obj.optNullableString("driveSnapshotFileId"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val students = mutableListOf<StudentEntity>()
            val studentsArray = root.optJSONArray("students") ?: JSONArray()
            for (i in 0 until studentsArray.length()) {
                val obj = studentsArray.getJSONObject(i)
                val id = obj.optString("id")
                val classroomId = obj.optString("classroomId")
                if (id.isNotBlank() && classroomId.isNotBlank()) {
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
                            drivePhotoFileId = obj.optNullableString("drivePhotoFileId"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            val teachers = mutableListOf<TeacherEntity>()
            val teachersArray = root.optJSONArray("teachers") ?: JSONArray()
            for (i in 0 until teachersArray.length()) {
                val obj = teachersArray.getJSONObject(i)
                val id = obj.optString("id")
                val matricule = obj.optString("matricule")
                if (id.isNotBlank() && matricule.isNotBlank()) {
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
                            drivePhotoFileId = obj.optNullableString("drivePhotoFileId"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            CloudSchoolBackup(
                updatedAt = backupUpdatedAt.coerceAtLeast(profile.updatedAt),
                profile = profile,
                classrooms = classrooms,
                students = students,
                teachers = teachers
            )
        }.getOrNull()
    }

    fun serializeClassroomStudentsSnapshot(
        schoolName: String,
        academicYear: String,
        classroom: ClassroomEntity,
        students: List<StudentEntity>
    ): String {
        val root = JSONObject().apply {
            put("schoolName", schoolName)
            put("academicYear", academicYear)
            put("classroomId", classroom.id)
            put("classroomName", classroom.name)
            put("level", classroom.level)
            put("updatedAt", System.currentTimeMillis())
            put("studentsCount", students.size)
            val arr = JSONArray()
            students.forEach { st ->
                arr.put(JSONObject().apply {
                    put("id", st.id)
                    put("matricule", st.matricule)
                    put("lastName", st.lastName)
                    put("firstName", st.firstName)
                    put("birthDateAndPlace", st.birthDateAndPlace)
                    put("parentContact", st.parentContact)
                    put("sex", st.sex)
                    put("hasPhoto", !st.photoPath.isNullOrBlank() || !st.drivePhotoFileId.isNullOrBlank())
                    put("drivePhotoFileId", st.drivePhotoFileId ?: JSONObject.NULL)
                })
            }
            put("students", arr)
        }
        return root.toString(2)
    }

    fun serializeTeachersSnapshot(
        schoolName: String,
        academicYear: String,
        teachers: List<TeacherEntity>
    ): String {
        val root = JSONObject().apply {
            put("schoolName", schoolName)
            put("academicYear", academicYear)
            put("updatedAt", System.currentTimeMillis())
            put("teachersCount", teachers.size)
            val arr = JSONArray()
            teachers.forEach { t ->
                arr.put(JSONObject().apply {
                    put("id", t.id)
                    put("matricule", t.matricule)
                    put("lastName", t.lastName)
                    put("firstName", t.firstName)
                    put("birthDateAndPlace", t.birthDateAndPlace)
                    put("role", t.role)
                    put("subjects", t.subjects)
                    put("phone", t.phone)
                    put("sex", t.sex)
                    put("startDate", t.startDate)
                    put("hasPhoto", !t.photoPath.isNullOrBlank() || !t.drivePhotoFileId.isNullOrBlank())
                    put("drivePhotoFileId", t.drivePhotoFileId ?: JSONObject.NULL)
                })
            }
            put("teachers", arr)
        }
        return root.toString(2)
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }
}
