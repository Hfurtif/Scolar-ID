package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ClassroomEntity
import com.example.data.model.PendingDriveDeletionEntity
import com.example.data.model.PendingDriveUploadEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScolarIdDao {

    // --- Profil École ---
    @Query("SELECT * FROM school_profiles WHERE schoolId = :schoolId LIMIT 1")
    fun observeSchoolProfile(schoolId: String): Flow<SchoolProfileEntity?>

    @Query("SELECT * FROM school_profiles WHERE schoolId = :schoolId LIMIT 1")
    suspend fun getSchoolProfile(schoolId: String): SchoolProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchoolProfile(profile: SchoolProfileEntity)

    @Query("UPDATE school_profiles SET pendingSync = :pending, updatedAt = :updatedAt WHERE schoolId = :schoolId")
    suspend fun markProfilePendingSync(schoolId: String, pending: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE school_profiles SET pendingSync = 0, lastSyncedAt = :syncedAt, lastRemoteUpdatedAt = :remoteUpdatedAt WHERE schoolId = :schoolId")
    suspend fun markProfileSynced(schoolId: String, syncedAt: Long, remoteUpdatedAt: Long = syncedAt)

    @Query("DELETE FROM school_profiles WHERE schoolId = :schoolId")
    suspend fun deleteSchoolProfile(schoolId: String)

    // --- Classes ---
    @Query("SELECT * FROM classrooms WHERE schoolId = :schoolId ORDER BY level ASC, name ASC")
    fun observeClassrooms(schoolId: String): Flow<List<ClassroomEntity>>

    @Query("SELECT * FROM classrooms WHERE schoolId = :schoolId ORDER BY level ASC, name ASC")
    suspend fun getClassrooms(schoolId: String): List<ClassroomEntity>

    @Query("SELECT * FROM classrooms WHERE id = :classroomId AND schoolId = :schoolId LIMIT 1")
    fun observeClassroom(schoolId: String, classroomId: String): Flow<ClassroomEntity?>

    @Query("SELECT * FROM classrooms WHERE id = :classroomId AND schoolId = :schoolId LIMIT 1")
    suspend fun getClassroom(schoolId: String, classroomId: String): ClassroomEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassroom(classroom: ClassroomEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClassrooms(classrooms: List<ClassroomEntity>)

    @Update
    suspend fun updateClassroom(classroom: ClassroomEntity)

    @Delete
    suspend fun deleteClassroom(classroom: ClassroomEntity)

    @Query("DELETE FROM classrooms WHERE schoolId = :schoolId")
    suspend fun deleteAllClassrooms(schoolId: String)

    // --- Élèves ---
    @Query("SELECT * FROM students WHERE schoolId = :schoolId ORDER BY lastName ASC, firstName ASC")
    fun observeStudentsBySchool(schoolId: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE schoolId = :schoolId AND classroomId = :classroomId ORDER BY lastName ASC, firstName ASC")
    fun observeStudentsByClassroom(schoolId: String, classroomId: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE schoolId = :schoolId AND classroomId = :classroomId ORDER BY lastName ASC, firstName ASC")
    suspend fun getStudentsByClassroom(schoolId: String, classroomId: String): List<StudentEntity>

    @Query("SELECT * FROM students WHERE schoolId = :schoolId ORDER BY lastName ASC, firstName ASC")
    suspend fun getStudentsBySchool(schoolId: String): List<StudentEntity>

    @Query("SELECT * FROM students WHERE id = :studentId AND schoolId = :schoolId LIMIT 1")
    suspend fun getStudentById(schoolId: String, studentId: String): StudentEntity?

    @Query("SELECT * FROM students WHERE schoolId = :schoolId AND LOWER(matricule) = LOWER(:matricule) LIMIT 1")
    suspend fun getStudentByMatricule(schoolId: String, matricule: String): StudentEntity?

    @Query("SELECT matricule FROM students WHERE schoolId = :schoolId")
    suspend fun getAllMatricules(schoolId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStudent(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudents(students: List<StudentEntity>)

    @Update
    suspend fun updateStudent(student: StudentEntity)

    @Query("DELETE FROM students WHERE id = :studentId AND schoolId = :schoolId")
    suspend fun deleteStudent(schoolId: String, studentId: String)

    @Query("DELETE FROM students WHERE classroomId = :classroomId AND schoolId = :schoolId")
    suspend fun deleteStudentsByClassroom(schoolId: String, classroomId: String)

    @Query("DELETE FROM students WHERE schoolId = :schoolId")
    suspend fun deleteAllStudents(schoolId: String)

    // --- Enseignants ---
    @Query("SELECT * FROM teachers WHERE schoolId = :schoolId ORDER BY lastName ASC, firstName ASC")
    fun observeTeachersBySchool(schoolId: String): Flow<List<TeacherEntity>>

    @Query("SELECT * FROM teachers WHERE schoolId = :schoolId ORDER BY lastName ASC, firstName ASC")
    suspend fun getTeachersBySchool(schoolId: String): List<TeacherEntity>

    @Query("SELECT * FROM teachers WHERE id = :teacherId AND schoolId = :schoolId LIMIT 1")
    suspend fun getTeacherById(schoolId: String, teacherId: String): TeacherEntity?

    @Query("SELECT * FROM teachers WHERE schoolId = :schoolId AND LOWER(matricule) = LOWER(:matricule) LIMIT 1")
    suspend fun getTeacherByMatricule(schoolId: String, matricule: String): TeacherEntity?

    @Query("SELECT matricule FROM teachers WHERE schoolId = :schoolId")
    suspend fun getAllTeacherMatricules(schoolId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTeacher(teacher: TeacherEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeachers(teachers: List<TeacherEntity>)

    @Update
    suspend fun updateTeacher(teacher: TeacherEntity)

    @Query("DELETE FROM teachers WHERE id = :teacherId AND schoolId = :schoolId")
    suspend fun deleteTeacher(schoolId: String, teacherId: String)

    @Query("DELETE FROM teachers WHERE schoolId = :schoolId")
    suspend fun deleteAllTeachers(schoolId: String)

    // --- File d'attente Google Drive ---
    @Query("SELECT * FROM pending_drive_uploads WHERE schoolId = :schoolId ORDER BY createdAt ASC")
    fun observePendingUploads(schoolId: String): Flow<List<PendingDriveUploadEntity>>

    @Query("SELECT * FROM pending_drive_uploads WHERE schoolId = :schoolId ORDER BY createdAt ASC")
    suspend fun getPendingUploads(schoolId: String): List<PendingDriveUploadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingUpload(upload: PendingDriveUploadEntity)

    @Query("DELETE FROM pending_drive_uploads WHERE id = :id")
    suspend fun deletePendingUpload(id: String)

    @Query("DELETE FROM pending_drive_uploads WHERE schoolId = :schoolId AND entityType = :entityType AND entityId = :entityId")
    suspend fun deletePendingUploadsForEntity(schoolId: String, entityType: String, entityId: String)

    @Query("DELETE FROM pending_drive_uploads WHERE schoolId = :schoolId")
    suspend fun deleteAllPendingUploads(schoolId: String)

    // --- File d'attente suppressions Google Drive ---
    @Query("SELECT * FROM pending_drive_deletions WHERE schoolId = :schoolId ORDER BY createdAt ASC")
    fun observePendingDeletions(schoolId: String): Flow<List<PendingDriveDeletionEntity>>

    @Query("SELECT * FROM pending_drive_deletions WHERE schoolId = :schoolId ORDER BY createdAt ASC")
    suspend fun getPendingDeletions(schoolId: String): List<PendingDriveDeletionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingDeletion(deletion: PendingDriveDeletionEntity)

    @Query("DELETE FROM pending_drive_deletions WHERE id = :id")
    suspend fun deletePendingDeletion(id: String)

    @Query("DELETE FROM pending_drive_deletions WHERE schoolId = :schoolId")
    suspend fun deleteAllPendingDeletions(schoolId: String)

    @Transaction
    suspend fun replaceSchoolDataFromCloud(
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity> = emptyList()
    ) {
        deleteAllStudents(profile.schoolId)
        deleteAllTeachers(profile.schoolId)
        deleteAllClassrooms(profile.schoolId)
        upsertSchoolProfile(profile)
        if (classrooms.isNotEmpty()) insertClassrooms(classrooms)
        if (students.isNotEmpty()) insertStudents(students)
        if (teachers.isNotEmpty()) insertTeachers(teachers)
    }

    @Transaction
    suspend fun wipeLocalSchoolData(schoolId: String) {
        deleteAllStudents(schoolId)
        deleteAllTeachers(schoolId)
        deleteAllClassrooms(schoolId)
        deleteAllPendingUploads(schoolId)
        deleteAllPendingDeletions(schoolId)
        deleteSchoolProfile(schoolId)
    }
}
