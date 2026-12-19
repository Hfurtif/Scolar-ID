package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.ClassroomEntity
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

    @Query("SELECT * FROM school_profiles ORDER BY isSetupComplete DESC, updatedAt DESC LIMIT 1")
    suspend fun getAnySchoolProfile(): SchoolProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSchoolProfile(profile: SchoolProfileEntity)

    @Query("DELETE FROM school_profiles WHERE schoolId = :schoolId")
    suspend fun deleteSchoolProfile(schoolId: String)

    @Query("DELETE FROM school_profiles")
    suspend fun deleteAllSchoolProfiles()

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

    @Query("DELETE FROM classrooms")
    suspend fun deleteAllClassroomsTable()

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

    @Query("UPDATE students SET issueDate = :issueDate, expiryDate = :expiryDate, updatedAt = :updatedAt WHERE schoolId = :schoolId AND id = :studentId")
    suspend fun updateStudentCardDates(
        schoolId: String,
        studentId: String,
        issueDate: String,
        expiryDate: String,
        updatedAt: Long
    )

    @Query("UPDATE students SET issueDate = :issueDate, expiryDate = :expiryDate, updatedAt = :updatedAt WHERE schoolId = :schoolId AND classroomId = :classroomId")
    suspend fun updateClassroomStudentsCardDates(
        schoolId: String,
        classroomId: String,
        issueDate: String,
        expiryDate: String,
        updatedAt: Long
    ): Int

    @Query("DELETE FROM students WHERE id = :studentId AND schoolId = :schoolId")
    suspend fun deleteStudent(schoolId: String, studentId: String)

    @Query("DELETE FROM students WHERE classroomId = :classroomId AND schoolId = :schoolId")
    suspend fun deleteStudentsByClassroom(schoolId: String, classroomId: String)

    @Query("DELETE FROM students WHERE schoolId = :schoolId")
    suspend fun deleteAllStudents(schoolId: String)

    @Query("DELETE FROM students")
    suspend fun deleteAllStudentsTable()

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

    @Query("UPDATE teachers SET issueDate = :issueDate, expiryDate = :expiryDate, updatedAt = :updatedAt WHERE schoolId = :schoolId AND id = :teacherId")
    suspend fun updateTeacherCardDates(
        schoolId: String,
        teacherId: String,
        issueDate: String,
        expiryDate: String,
        updatedAt: Long
    )

    @Query("DELETE FROM teachers WHERE id = :teacherId AND schoolId = :schoolId")
    suspend fun deleteTeacher(schoolId: String, teacherId: String)

    @Query("DELETE FROM teachers WHERE schoolId = :schoolId")
    suspend fun deleteAllTeachers(schoolId: String)

    @Query("DELETE FROM teachers")
    suspend fun deleteAllTeachersTable()

    @Transaction
    suspend fun replaceAllLocalSchoolData(
        profile: SchoolProfileEntity,
        classrooms: List<ClassroomEntity>,
        students: List<StudentEntity>,
        teachers: List<TeacherEntity>
    ) {
        deleteAllStudentsTable()
        deleteAllTeachersTable()
        deleteAllClassroomsTable()
        deleteAllSchoolProfiles()
        upsertSchoolProfile(profile)
        if (classrooms.isNotEmpty()) insertClassrooms(classrooms)
        if (students.isNotEmpty()) insertStudents(students)
        if (teachers.isNotEmpty()) insertTeachers(teachers)
    }

    @Transaction
    suspend fun mergeLocalSchoolData(
        profile: SchoolProfileEntity?,
        newClassrooms: List<ClassroomEntity>,
        newStudents: List<StudentEntity>,
        newTeachers: List<TeacherEntity>
    ) {
        if (profile != null) upsertSchoolProfile(profile)
        if (newClassrooms.isNotEmpty()) insertClassrooms(newClassrooms)
        if (newStudents.isNotEmpty()) insertStudents(newStudents)
        if (newTeachers.isNotEmpty()) insertTeachers(newTeachers)
    }
}
