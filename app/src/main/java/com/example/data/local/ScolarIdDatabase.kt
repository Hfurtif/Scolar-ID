package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AcademicYearDefaults
import com.example.data.model.ClassroomEntity
import com.example.data.model.PendingDriveDeletionEntity
import com.example.data.model.PendingDriveUploadEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity

@Database(
    entities = [
        SchoolProfileEntity::class,
        ClassroomEntity::class,
        StudentEntity::class,
        TeacherEntity::class,
        PendingDriveUploadEntity::class,
        PendingDriveDeletionEntity::class
    ],
    version = 5,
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
                        MIGRATION_1_3,
                        MIGRATION_2_4,
                        MIGRATION_1_4,
                        MIGRATION_3_5,
                        MIGRATION_2_5,
                        MIGRATION_1_5
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
