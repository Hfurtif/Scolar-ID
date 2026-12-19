package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.CardValidityUtils
import com.example.data.model.ClassroomEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity

@Database(
    entities = [
        SchoolProfileEntity::class,
        ClassroomEntity::class,
        StudentEntity::class,
        TeacherEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class ScolarIdDatabase : RoomDatabase() {
    abstract fun scolarIdDao(): ScolarIdDao

    companion object {
        @Volatile
        private var INSTANCE: ScolarIdDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "school_profiles", "googleEmail", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "school_profiles", "driveRootFolderId", "TEXT")
                addColumnIfMissing(db, "school_profiles", "driveJsonFileId", "TEXT")
                addColumnIfMissing(db, "school_profiles", "driveLogoFileId", "TEXT")
                addColumnIfMissing(db, "school_profiles", "driveSignatureFileId", "TEXT")
                addColumnIfMissing(db, "school_profiles", "pendingSync", "INTEGER NOT NULL DEFAULT 1")
                addColumnIfMissing(db, "school_profiles", "lastSyncedAt", "INTEGER NOT NULL DEFAULT 0")

                addColumnIfMissing(db, "classrooms", "driveSnapshotFileId", "TEXT")
                addColumnIfMissing(db, "students", "drivePhotoFileId", "TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_drive_uploads` (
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
                    "CREATE INDEX IF NOT EXISTS `index_pending_drive_uploads_schoolId` ON `pending_drive_uploads` (`schoolId`)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "school_profiles", "lastRemoteUpdatedAt", "INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pending_drive_deletions` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_pending_drive_deletions_schoolId` ON `pending_drive_deletions` (`schoolId`)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val defaultTeacherPrefix = AcademicYearDefaults.defaultTeacherMatriculePrefix()
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "teacherMatriculePrefix",
                    "TEXT NOT NULL DEFAULT '$defaultTeacherPrefix'"
                )
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "teacherAccentColorHex",
                    "TEXT NOT NULL DEFAULT '#14532D'"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `teachers` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `lastName` TEXT NOT NULL,
                        `firstName` TEXT NOT NULL,
                        `birthDateAndPlace` TEXT NOT NULL,
                        `role` TEXT NOT NULL,
                        `subjects` TEXT NOT NULL,
                        `matricule` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `photoPath` TEXT,
                        `drivePhotoFileId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_teachers_schoolId` ON `teachers` (`schoolId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_teachers_schoolId_matricule` ON `teachers` (`schoolId`, `matricule`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "students", "sex", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "teachers", "sex", "TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * Migration sans perte (v5 -> v6) : supprime les tables et colonnes Google Drive
         * tout en conservant intégralement l'école, les classes, les élèves et les enseignants.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `pending_drive_uploads`")
                db.execSQL("DROP TABLE IF EXISTS `pending_drive_deletions`")

                // 1. Recréation propre de school_profiles sans les colonnes Drive
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `school_profiles_new` (
                        `schoolId` TEXT NOT NULL,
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
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`schoolId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `school_profiles_new` (
                        `schoolId`, `name`, `logoPath`, `motto`, `countryCode`, `cityAddress`,
                        `phones`, `email`, `website`, `directorName`, `directorTitle`,
                        `signaturePath`, `academicYear`, `matriculePrefix`, `teacherMatriculePrefix`,
                        `cardTemplate`, `primaryColorHex`, `accentColorHex`, `teacherAccentColorHex`,
                        `isSetupComplete`, `updatedAt`
                    )
                    SELECT
                        `schoolId`, `name`, `logoPath`, `motto`, `countryCode`, `cityAddress`,
                        `phones`, `email`, `website`, `directorName`, `directorTitle`,
                        `signaturePath`, `academicYear`, `matriculePrefix`, `teacherMatriculePrefix`,
                        `cardTemplate`, `primaryColorHex`, `accentColorHex`, `teacherAccentColorHex`,
                        `isSetupComplete`, `updatedAt`
                    FROM `school_profiles`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `school_profiles`")
                db.execSQL("ALTER TABLE `school_profiles_new` RENAME TO `school_profiles`")

                // 2. Recréation propre de classrooms sans driveSnapshotFileId
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `classrooms_new` (
                        `id` TEXT NOT NULL,
                        `schoolId` TEXT NOT NULL,
                        `level` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `classrooms_new` (`id`, `schoolId`, `level`, `name`, `createdAt`, `updatedAt`)
                    SELECT `id`, `schoolId`, `level`, `name`, `createdAt`, `updatedAt`
                    FROM `classrooms`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `classrooms`")
                db.execSQL("ALTER TABLE `classrooms_new` RENAME TO `classrooms`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_classrooms_schoolId` ON `classrooms` (`schoolId`)")

                // 3. Recréation propre de students sans drivePhotoFileId
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `students_new` (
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
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `students_new` (
                        `id`, `schoolId`, `classroomId`, `lastName`, `firstName`,
                        `birthDateAndPlace`, `matricule`, `parentContact`, `sex`,
                        `photoPath`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `schoolId`, `classroomId`, `lastName`, `firstName`,
                        `birthDateAndPlace`, `matricule`, `parentContact`, `sex`,
                        `photoPath`, `createdAt`, `updatedAt`
                    FROM `students`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `students`")
                db.execSQL("ALTER TABLE `students_new` RENAME TO `students`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_students_schoolId` ON `students` (`schoolId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_students_classroomId` ON `students` (`classroomId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_students_schoolId_matricule` ON `students` (`schoolId`, `matricule`)")

                // 4. Recréation propre de teachers sans drivePhotoFileId
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `teachers_new` (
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
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `teachers_new` (
                        `id`, `schoolId`, `lastName`, `firstName`, `birthDateAndPlace`,
                        `role`, `subjects`, `matricule`, `phone`, `sex`,
                        `startDate`, `photoPath`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        `id`, `schoolId`, `lastName`, `firstName`, `birthDateAndPlace`,
                        `role`, `subjects`, `matricule`, `phone`, `sex`,
                        `startDate`, `photoPath`, `createdAt`, `updatedAt`
                    FROM `teachers`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `teachers`")
                db.execSQL("ALTER TABLE `teachers_new` RENAME TO `teachers`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_teachers_schoolId` ON `teachers` (`schoolId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_teachers_schoolId_matricule` ON `teachers` (`schoolId`, `matricule`)")
            }
        }

        val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2.migrate(db)
                MIGRATION_2_3.migrate(db)
            }
        }

        val MIGRATION_2_4 = object : Migration(2, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
            }
        }

        val MIGRATION_1_4 = object : Migration(1, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2.migrate(db)
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
            }
        }

        val MIGRATION_3_5 = object : Migration(3, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
            }
        }

        val MIGRATION_2_5 = object : Migration(2, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
            }
        }

        val MIGRATION_1_5 = object : Migration(1, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2.migrate(db)
                MIGRATION_2_3.migrate(db)
                MIGRATION_3_4.migrate(db)
                MIGRATION_4_5.migrate(db)
            }
        }

        val MIGRATION_4_6 = object : Migration(4, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        val MIGRATION_3_6 = object : Migration(3, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        val MIGRATION_2_6 = object : Migration(2, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        val MIGRATION_1_6 = object : Migration(1, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_5.migrate(db)
                MIGRATION_5_6.migrate(db)
            }
        }

        /**
         * Migration sans perte (v6 -> v7) : ajoute les slogans personnalisables des cartes
         * et la photo optionnelle du bâtiment de l'école sans modifier les données existantes.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "secondarySlogan",
                    "TEXT NOT NULL DEFAULT 'Apprendre aujourd''hui, réussir demain.'"
                )
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "footerExcellenceText",
                    "TEXT NOT NULL DEFAULT 'Ensemble pour une éducation d''excellence'"
                )
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "footerBottomSlogan",
                    "TEXT NOT NULL DEFAULT 'Une école, un avenir meilleur.'"
                )
                addColumnIfMissing(db, "school_profiles", "buildingPhotoPath", "TEXT")
            }
        }

        val MIGRATION_5_7 = object : Migration(5, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_5_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        val MIGRATION_4_7 = object : Migration(4, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        val MIGRATION_3_7 = object : Migration(3, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        val MIGRATION_2_7 = object : Migration(2, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        val MIGRATION_1_7 = object : Migration(1, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_6.migrate(db)
                MIGRATION_6_7.migrate(db)
            }
        }

        /**
         * Migration sans perte (v7 -> v8) : ajoute les durées de validité des cartes sur le profil école
         * ainsi que les dates d'émission et de validité sur les élèves et les enseignants, puis calcule
         * automatiquement les dates pour les fiches existantes à partir de createdAt (ou aujourd'hui).
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "studentCardValidityYears",
                    "INTEGER NOT NULL DEFAULT 1"
                )
                addColumnIfMissing(
                    db,
                    "school_profiles",
                    "teacherCardValidityYears",
                    "INTEGER NOT NULL DEFAULT 2"
                )
                addColumnIfMissing(db, "students", "issueDate", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "students", "expiryDate", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "teachers", "issueDate", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "teachers", "expiryDate", "TEXT NOT NULL DEFAULT ''")

                val nowMillis = System.currentTimeMillis()
                backfillCardDates(
                    db = db,
                    tableName = "students",
                    defaultValidityYears = CardValidityUtils.DEFAULT_STUDENT_VALIDITY_YEARS,
                    fallbackNowMillis = nowMillis
                )
                backfillCardDates(
                    db = db,
                    tableName = "teachers",
                    defaultValidityYears = CardValidityUtils.DEFAULT_TEACHER_VALIDITY_YEARS,
                    fallbackNowMillis = nowMillis
                )
            }
        }

        val MIGRATION_6_8 = object : Migration(6, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_6_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        val MIGRATION_5_8 = object : Migration(5, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_5_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        val MIGRATION_4_8 = object : Migration(4, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        val MIGRATION_3_8 = object : Migration(3, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_3_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        val MIGRATION_2_8 = object : Migration(2, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        val MIGRATION_1_8 = object : Migration(1, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_7.migrate(db)
                MIGRATION_7_8.migrate(db)
            }
        }

        private fun backfillCardDates(
            db: SupportSQLiteDatabase,
            tableName: String,
            defaultValidityYears: Int,
            fallbackNowMillis: Long
        ) {
            val updates = mutableListOf<Triple<String, String, String>>()
            db.query("SELECT `id`, `createdAt`, `issueDate`, `expiryDate` FROM `$tableName`")
                .use { cursor ->
                    val idIdx = cursor.getColumnIndex("id")
                    val createdIdx = cursor.getColumnIndex("createdAt")
                    val issueIdx = cursor.getColumnIndex("issueDate")
                    val expiryIdx = cursor.getColumnIndex("expiryDate")
                    while (cursor.moveToNext()) {
                        if (idIdx < 0) continue
                        val id = cursor.getString(idIdx)
                        val createdAt = if (createdIdx >= 0) cursor.getLong(createdIdx) else 0L
                        val existingIssue = if (issueIdx >= 0) cursor.getString(issueIdx).orEmpty() else ""
                        val existingExpiry = if (expiryIdx >= 0) cursor.getString(expiryIdx).orEmpty() else ""
                        if (existingIssue.isBlank() || existingExpiry.isBlank()) {
                            val (issue, expiry) = CardValidityUtils.resolveDates(
                                issueDate = existingIssue,
                                expiryDate = existingExpiry,
                                createdAtMillis = createdAt,
                                validityYears = defaultValidityYears,
                                fallbackNowMillis = fallbackNowMillis
                            )
                            updates.add(Triple(id, issue, expiry))
                        }
                    }
                }
            for ((id, issue, expiry) in updates) {
                db.execSQL(
                    "UPDATE `$tableName` SET `issueDate` = ?, `expiryDate` = ? WHERE `id` = ?",
                    arrayOf<Any>(issue, expiry, id)
                )
            }
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0) {
                        existingColumns.add(cursor.getString(nameIndex))
                    }
                }
            }
            if (!existingColumns.contains(columnName)) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        fun getInstance(context: Context): ScolarIdDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScolarIdDatabase::class.java,
                    "scolarid_database.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_1_3,
                        MIGRATION_2_4,
                        MIGRATION_1_4,
                        MIGRATION_3_5,
                        MIGRATION_2_5,
                        MIGRATION_1_5,
                        MIGRATION_4_6,
                        MIGRATION_3_6,
                        MIGRATION_2_6,
                        MIGRATION_1_6,
                        MIGRATION_6_7,
                        MIGRATION_5_7,
                        MIGRATION_4_7,
                        MIGRATION_3_7,
                        MIGRATION_2_7,
                        MIGRATION_1_7,
                        MIGRATION_7_8,
                        MIGRATION_6_8,
                        MIGRATION_5_8,
                        MIGRATION_4_8,
                        MIGRATION_3_8,
                        MIGRATION_2_8,
                        MIGRATION_1_8
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
