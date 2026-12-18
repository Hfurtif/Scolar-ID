package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ScolarIdDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertTrue("Expected non-blank app_name", appName.isNotBlank())
    }

    @Test
    fun `migration 5 to 6 removes Drive tables and columns without losing data`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_5_6.db"
        context.deleteDatabase(dbName)

        // Créer manuellement une base v5 avec des données école, classe, élève, enseignant et tables Drive
        val callback = object : SupportSQLiteOpenHelper.Callback(5) {
            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE `school_profiles` (
                        `schoolId` TEXT NOT NULL,
                        `googleEmail` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `logoPath` TEXT,
                        `motto` TEXT NOT NULL,
                        `countryCode` TEXT NOT NULL,
                        `cityAddress` TEXT NOT NULL,
                        `phones` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `website` TEXT NOT NULL,
                        `directorName` TEXT NOT NULL,
                        `directorTitle` TEXT NOT NULL,
                        `signaturePath` TEXT,
                        `academicYear` TEXT NOT NULL,
                        `matriculePrefix` TEXT NOT NULL,
                        `teacherMatriculePrefix` TEXT NOT NULL,
                        `cardTemplate` TEXT NOT NULL,
                        `primaryColorHex` TEXT NOT NULL,
                        `accentColorHex` TEXT NOT NULL,
                        `teacherAccentColorHex` TEXT NOT NULL,
                        `isSetupComplete` INTEGER NOT NULL,
                        `driveRootFolderId` TEXT,
                        `driveJsonFileId` TEXT,
                        `driveLogoFileId` TEXT,
                        `driveSignatureFileId` TEXT,
                        `pendingSync` INTEGER NOT NULL,
                        `lastSyncedAt` INTEGER NOT NULL,
                        `lastRemoteUpdatedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`schoolId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE `classrooms` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `driveSnapshotFileId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX `index_classrooms_schoolId` ON `classrooms` (`schoolId`)")
                db.execSQL(
                    """
                    CREATE TABLE `students` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `classroomId` TEXT NOT NULL,
                        `lastName` TEXT NOT NULL,
                        `firstName` TEXT NOT NULL,
                        `birthDateAndPlace` TEXT NOT NULL,
                        `matricule` TEXT NOT NULL,
                        `parentContact` TEXT NOT NULL,
                        `sex` TEXT NOT NULL,
                        `photoPath` TEXT,
                        `drivePhotoFileId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX `index_students_schoolId` ON `students` (`schoolId`)")
                db.execSQL("CREATE INDEX `index_students_classroomId` ON `students` (`classroomId`)")
                db.execSQL("CREATE UNIQUE INDEX `index_students_schoolId_matricule` ON `students` (`schoolId`, `matricule`)")
                db.execSQL(
                    """
                    CREATE TABLE `teachers` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `lastName` TEXT NOT NULL,
                        `firstName` TEXT NOT NULL,
                        `birthDateAndPlace` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `subjects` TEXT NOT NULL,
                        `matricule` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `sex` TEXT NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `photoPath` TEXT,
                        `drivePhotoFileId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX `index_teachers_schoolId` ON `teachers` (`schoolId`)")
                db.execSQL("CREATE UNIQUE INDEX `index_teachers_schoolId_matricule` ON `teachers` (`schoolId`, `matricule`)")
                db.execSQL(
                    """
                    CREATE TABLE `pending_drive_uploads` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `localFilePath` TEXT NOT NULL,
                        `driveSubfolder` TEXT NOT NULL,
                        `remoteFileName` TEXT NOT NULL,
                        `mimeType` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `existingDriveFileId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE `pending_drive_deletions` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO `school_profiles` VALUES (
                        'school_1', 'old@gmail.com', 'Lycée Test', '/tmp/logo.png', 'Savoir',
                        'FR', 'Paris', '0102030405', 'contact@lycee.fr', '', 'Mme Diallo',
                        'La Directrice', NULL, '2025-2026', 'EL-2026-', 'ENS-2026-', 'CLASSIC',
                        '#0F2744', '#D4AF37', '#14532D', 1, 'root_id', 'json_id', 'logo_id',
                        NULL, 1, 100, 100, 200
                    )
                    """.trimIndent()
                )
                db.execSQL("INSERT INTO `classrooms` VALUES ('cls_1', 'school_1', 'Terminale', 'Tle S1', 'snap_id', 10, 20)")
                db.execSQL(
                    "INSERT INTO `students` VALUES ('stu_1', 'school_1', 'cls_1', 'KONÉ', 'Amina', '01/01/2008', 'EL-2026-0001', '06000000', 'F', '/tmp/a.jpg', 'drv_stu', 10, 20)"
                )
                db.execSQL(
                    "INSERT INTO `teachers` VALUES ('tea_1', 'school_1', 'MARTIN', 'Paul', '10/03/1980', 'Enseignant', 'Maths', 'ENS-2026-0001', '07000000', 'M', '2015', '/tmp/p.jpg', 'drv_tea', 10, 20)"
                )
            }

            override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        ).writableDatabase.close()

        val roomDb = Room.databaseBuilder(context, ScolarIdDatabase::class.java, dbName)
            .addMigrations(ScolarIdDatabase.MIGRATION_5_6, ScolarIdDatabase.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()

        runBlocking {
            val dao = roomDb.scolarIdDao()
            val school = dao.getAnySchoolProfile()
            assertNotNull(school)
            assertEquals("Lycée Test", school!!.name)
            assertEquals("Apprendre aujourd'hui, réussir demain.", school.secondarySlogan)
            assertEquals("Ensemble pour une éducation d'excellence", school.footerExcellenceText)
            assertEquals("Une école, un avenir meilleur.", school.footerBottomSlogan)

            val classrooms = dao.getClassrooms("school_1")
            assertEquals(1, classrooms.size)
            assertEquals("Tle S1", classrooms.first().name)

            val students = dao.getStudentsBySchool("school_1")
            assertEquals(1, students.size)
            assertEquals("EL-2026-0001", students.first().matricule)
            assertEquals("F", students.first().sex)

            val teachers = dao.getTeachersBySchool("school_1")
            assertEquals(1, teachers.size)
            assertEquals("ENS-2026-0001", teachers.first().matricule)
            assertEquals("M", teachers.first().sex)
        }

        val sqliteDb = SQLiteDatabase.openDatabase(
            context.getDatabasePath(dbName).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )
        sqliteDb.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('pending_drive_uploads', 'pending_drive_deletions')",
            null
        ).use { cursor ->
            assertFalse("Drive tables should be dropped", cursor.moveToFirst())
        }
        sqliteDb.close()
        roomDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `classic and modern cards render CR80 bitmaps for students and teachers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = com.example.domain.card.CardBitmapRenderer(context)

        val baseSchool = com.example.data.model.SchoolProfileEntity(
            schoolId = "sch_1",
            name = "Lycée Moderne d'Excellence Jean-Baptiste Poquelin",
            motto = "Discipline • Travail • Excellence",
            countryCode = "CI",
            phones = "+225 07 00 00 00",
            directorName = "Mme Koné Aminata",
            directorTitle = "La Proviseure"
        )
        val student = com.example.data.model.StudentEntity(
            id = "stu_1",
            schoolId = "sch_1",
            classroomId = "cls_1",
            lastName = "KOUASSI",
            firstName = "Amina",
            birthDateAndPlace = "14/05/2009 à Abidjan",
            matricule = "EL-2026-0001",
            parentContact = "+225 01 23 45 67",
            sex = "F"
        )
        val teacher = com.example.data.model.TeacherEntity(
            id = "tea_1",
            schoolId = "sch_1",
            lastName = "TRAORE",
            firstName = "Ibrahim",
            birthDateAndPlace = "10/03/1982 à Bouaké",
            role = "Professeur principal",
            subjects = "Mathématiques & Physique-Chimie",
            matricule = "ENS-2026-0001",
            phone = "+225 05 99 88 77",
            sex = "M",
            startDate = "2018"
        )

        listOf(
            com.example.data.model.CardTemplateType.CLASSIC.name,
            com.example.data.model.CardTemplateType.MODERN.name
        ).forEach { templateName ->
            val school = baseSchool.copy(cardTemplate = templateName)
            val sr = renderer.renderRecto(school, student, "Terminale S1", clipRoundedCorners = true)
            val sv = renderer.renderVerso(school, student, "Terminale S1", clipRoundedCorners = true)
            val tr = renderer.renderTeacherRecto(school, teacher, clipRoundedCorners = true)
            val tv = renderer.renderTeacherVerso(school, teacher, clipRoundedCorners = true)

            listOf(sr, sv, tr, tv).forEach { bmp ->
                assertEquals(1011, bmp.width)
                assertEquals(638, bmp.height)
                bmp.recycle()
            }
        }
    }
}
