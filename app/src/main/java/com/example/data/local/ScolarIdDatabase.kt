package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.ClassroomEntity
import com.example.data.model.PendingDriveUploadEntity
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity

@Database(
    entities = [
        SchoolProfileEntity::class,
        ClassroomEntity::class,
        StudentEntity::class,
        PendingDriveUploadEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ScolarIdDatabase : RoomDatabase() {
    abstract fun scolarIdDao(): ScolarIdDao

    companion object {
        @Volatile
        private var INSTANCE: ScolarIdDatabase? = null

        fun getInstance(context: Context): ScolarIdDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScolarIdDatabase::class.java,
                    "scolarid_database.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
